import { CurrencyPipe, DatePipe, NgTemplateOutlet } from '@angular/common';
import { Component, DestroyRef, computed, inject, input, linkedSignal, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { catchError, of } from 'rxjs';
import { AdminApi } from '../admin.api';
import { mensajeDeError } from '../autorizacion';
import { PantallasTv } from '../pantallas-tv';
import { NegocioTabs } from '../negocios/negocio-tabs';
import { SesionService } from '../sesion';
import { Avatar } from '../../compartido/avatar';
import { ChatViaje } from '../../catalogo/chat-viaje';
import { enlaceTelefono } from '../../catalogo/contacto';
import { ESTADOS_VIAJE, Nocturno, ViajeTaxi, cuandoTexto, minutosDesde, notaRecargo } from '../../catalogo/viaje';
import { Marca, MapaViaje } from '../../mapa/mapa-viaje';
import { km, minutosEnTaxi } from '../../mapa/ubicacion';
import { esFoto } from '../../compartido/avatares';
import { ESTADOS, conteo, detalleDia, serviciosPorFuera, textoAccion } from './asistencia';
import { OpinionesSitio } from './opiniones-sitio';
import { TableroSitioView } from './tablero-sitio';
import { AlertaPanel, ChoferTaxi, EdicionChofer, EdicionUnidad, EstadoChofer, FilaLista, RutaViaje, TaxisApi, TipoMovimiento, UnidadTaxi, ViajesSitio } from './taxis.api';
import { Dialogo } from '../../compartido/dialogo';

type Vista = 'viajes' | 'mapa' | 'lista' | 'hoy' | 'unidades' | 'choferes' | 'opiniones' | 'tablero' | 'turno';

const RAPIDOS_BASE = ['Ya va la unidad', 'Llega en 5 minutos', 'Por ahora no hay unidades libres'];

const UNIDAD_VACIA: EdicionUnidad = { numero: '', placas: null, modelo: null, color: null, titularId: null, activa: true };
const CHOFER_VACIO: EdicionChofer = { nombre: '', telefono: '', licencia: null, licenciaVence: null, notas: null, activo: true };

/** «Unidad 7 · ABC-123-A · Tsuru». */
/** «Centro → Universitaria · Chofer: Juan Pérez · hace 2 min · ubicación de hace 10 s». */
export function textoAlerta(a: Pick<AlertaPanel, 'origen' | 'destino' | 'chofer' | 'creada' | 'ubicacionDe' | 'lat'>, ahora: number): string {
  const min = Math.max(0, Math.floor((ahora - new Date(a.creada).getTime()) / 60_000));
  const seg = Math.max(0, Math.round((ahora - new Date(a.ubicacionDe).getTime()) / 1000));
  const ubic = a.lat == null ? 'sin ubicación' : seg < 90 ? `ubicación de hace ${seg} s` : `ubicación de hace ${Math.round(seg / 60)} min`;
  return `${a.origen} → ${a.destino}` + (a.chofer ? ` · Chofer: ${a.chofer}` : '')
    + ` · activada hace ${min} min · ${ubic}`;
}

/** «de 10:05 a 10:32 · 3.4 km a bordo», para la leyenda del recorrido. */
export function textoRuta(r: Pick<RutaViaje, 'puntos' | 'kmABordo'>): string {
  const hora = (t: string) => new Date(t).toLocaleTimeString('es-MX', { hour: '2-digit', minute: '2-digit', hourCycle: 'h23', timeZone: 'America/Mexico_City' });
  const p = r.puntos;
  if (!p.length) return '';
  return `de ${hora(p[0].registrado)} a ${hora(p[p.length - 1].registrado)}` + (r.kmABordo != null ? ` · ${r.kmABordo} km a bordo` : '');
}

export function etiquetaUnidad(u: Pick<UnidadTaxi, 'numero' | 'placas' | 'modelo'>): string {
  return ['Unidad ' + u.numero, u.placas, u.modelo].filter(Boolean).join(' · ');
}

const mismoNocturno = (a: Nocturno, b: Nocturno) => a.monto === b.monto && a.inicio === b.inicio && a.fin === b.fin;

/** Los números de arriba: cómo va el sitio en este momento. */
export function indicadoresBase(
  viajes: { activos: Pick<ViajeTaxi, 'estado'>[]; programados: unknown[] } | null | undefined,
  lista: Pick<FilaLista, 'chofer' | 'dia' | 'enViaje'>[] | null | undefined,
) {
  const con = (lista ?? []).filter((f) => f.chofer);
  return {
    esperan: (viajes?.activos ?? []).filter((v) => v.estado === 'SOLICITADO').length,
    programados: viajes?.programados.length ?? 0,
    libres: con.filter((f) => f.dia?.estado === 'EN_SERVICIO' && !f.enViaje).length,
    enViaje: con.filter((f) => f.enViaje).length,
    ocupados: con.filter((f) => f.dia?.estado === 'OCUPADO').length,
    pausa: con.filter((f) => f.dia?.estado === 'COMIDA' || f.dia?.estado === 'PERMISO').length,
  };
}

/** Días que faltan para que venza la licencia (negativo si ya venció); null si no se capturó. */
export function diasParaVencer(vence: string | null, hoy: string): number | null {
  if (!vence) return null;
  return Math.round((Date.parse(vence + 'T00:00:00') - Date.parse(hoy + 'T00:00:00')) / 86_400_000);
}

/**
 * Panel del sitio de taxis: quién maneja cada unidad hoy (rotación de choferes), las unidades, los
 * choferes y el turno. Lo usan la base, el presidente del sitio y el administrador. Todo cambio queda
 * en el historial con el antes y el después.
 */
@Component({
  selector: 'app-taxis-page',
  imports: [NegocioTabs, OpinionesSitio, TableroSitioView, PantallasTv, NgTemplateOutlet, DatePipe, CurrencyPipe, Avatar, ChatViaje, MapaViaje],
  template: `
    @if (!sesion.esBase()) { <app-negocio-tabs [slug]="slug()" [negocio]="negocio.value()" seccion="taxis" /> }

    @if (resumen.error(); as e) {
      <p class="error" role="alert">{{ mensaje(e) }}</p>
    } @else if (resumen.value(); as r) {
      <header class="sitio">
        <h1><i [style.background]="r.color" aria-hidden="true"></i>Base · {{ r.nombre }}</h1>
        <p><span class="chip" [class]="'chip ' + (r.enTurno ? 'verde' : 'gris')">{{ r.enTurno ? 'En turno' : 'Fuera de turno' }}</span>
          {{ r.turnoInicio }} a {{ r.turnoFin }} · {{ r.hoy | date: "EEEE d 'de' MMMM" }}</p>
      </header>

      @let k = indicadores();
      <dl class="kpis">
        <div [class.atender]="k.esperan"><dt>Viajes en espera</dt><dd>{{ k.esperan }}</dd></div>
        <div class="bien"><dt>Choferes libres</dt><dd>{{ k.libres }}</dd></div>
        <div><dt>En viaje</dt><dd>{{ k.enViaje }}</dd></div>
        <div><dt>Ocupados</dt><dd>{{ k.ocupados }}</dd></div>
        <div><dt>Comida o permiso</dt><dd>{{ k.pausa }}</dd></div>
        <div><dt>Unidades con chofer</dt><dd>{{ r.conChoferHoy }}<small> de {{ r.unidades }}</small></dd></div>
        <div><dt>Programados</dt><dd>{{ k.programados }}</dd></div>
      </dl>

      @if (sesion.esDueno()) {
        <div class="mapa-pasajero" role="group" aria-label="Mapa de taxis para pasajeros">
          <span><b>Mapa de taxis libres para pasajeros:</b> {{ r.mapaPasajero ? 'Activo' : 'Apagado' }}
            <small>El pasajero ve los taxis en servicio y libres, en ubicación aproximada, y puede filtrar por sitio.</small></span>
          <button type="button" class="btn" [class.primario]="!r.mapaPasajero" [disabled]="ocupado()"
            (click)="cambiarMapaPasajero(!r.mapaPasajero)">{{ r.mapaPasajero ? 'Apagar' : 'Activar' }}</button>
        </div>
      }

      <app-pantallas-tv [slug]="slug()" modulo="taxis" />

      <nav class="vistas" aria-label="Secciones del sitio">
        @for (v of vistas(); track v[0]) {
          <button type="button" [class.on]="vista() === v[0]" (click)="vista.set(v[0])">{{ v[1] }}</button>
        }
      </nav>
      @if (aviso(); as a) { <p class="exito" role="status">{{ a }}</p> }
      @if (error(); as e) { <p class="error" role="alert">{{ e }}</p> }
      @for (a of alertas(); track a.id) {
        <section class="sos-alerta" role="alert">
          <h2>🚨 SOS {{ a.quien === 'CHOFER' ? 'del chofer' : 'del pasajero' }} · {{ a.folio }}@if (a.unidad) { · Unidad {{ a.unidad }} }</h2>
          <p>{{ textoAlerta(a, ahora()) }}</p>
          <div class="fila">
            <a class="btn peligro" [href]="telefono(a.telefonoPasajero)">Llamar a {{ a.pasajero }}</a>
            @if (a.telefonoChofer) { <a class="btn" [href]="telefono(a.telefonoChofer)">Llamar a {{ a.chofer }}</a> }
            <a class="btn" href="tel:911">Llamar al 911</a>
            <button type="button" class="btn" (click)="verRuta(a.viajeId)" [attr.aria-expanded]="rutaDe() === a.viajeId">{{ rutaDe() === a.viajeId ? 'Ocultar mapa' : 'Ver dónde va' }}</button>
            <button type="button" class="btn primario" (click)="atenderSos(a)" [disabled]="ocupado()">Ya se atendió</button>
          </div>
          @if (rutaDe() === a.viajeId) { <ng-container [ngTemplateOutlet]="rutaViaje" /> }
        </section>
      }

      <ng-template #rutaViaje>
        <div class="ruta-viaje">
          @if (ruta.value(); as r) {
            <app-mapa-viaje [marcas]="marcasRuta()" [ruta]="r.puntos" alto="16rem" [descripcion]="'Recorrido del viaje ' + r.folio" />
            @if (r.puntos.length) {
              <p class="leyenda"><span class="linea recoger"></span> camino a recoger <span class="linea abordo"></span> con el pasajero a bordo
                · {{ textoRuta(r) }}</p>
            } @else {
              <p class="ayuda">Todavía no hay recorrido: se anota mientras el chofer comparte su ubicación durante el viaje.</p>
            }
          } @else if (ruta.error(); as e) {
            <p class="error" role="alert">{{ mensaje(e) }}</p>
          } @else {
            <p class="ayuda" role="status">Cargando recorrido…</p>
          }
        </div>
      </ng-template>

      <ng-template #mapaSitio let-alto="alto">
            <app-mapa-viaje [marcas]="marcasSitio()" [alto]="alto" descripcion="Mapa con los taxis del sitio y los viajes que esperan chofer" />
            <p class="leyenda">
              <span class="chip verde">Libre</span> <span class="chip azul">En viaje</span> <span class="chip ambar">Comida / permiso</span>
              <span class="chip gris">Sin señal reciente</span> <span class="chip ambar">Espera chofer</span>
            </p>
            @if (sinUbicacion().length) {
              <p class="ayuda">En servicio sin ubicación en el mapa: {{ sinUbicacion().join(', ') }}. Pídeles abrir «Mi turno» y
                permitir la ubicación.</p>
            }
      </ng-template>

      @switch (vista()) {
        @case ('viajes') {
          <div class="despacho">
          <section class="ficha">
            <h2>Solicitudes y viajes</h2>
            @if (rol(); as rs) {
              <p class="ayuda">Los pasajeros piden desde la app y cada viaje se le ofrece al primero del rol, con {{ rs.segundos }}
                segundos para contestar. También puedes asignarlo tú. Esta pantalla se actualiza sola.</p>
            } @else {
              <p class="ayuda">Los pasajeros piden desde la app. Asigna cada viaje a un chofer en servicio y libre, o deja que
                un chofer lo tome desde su celular. Esta pantalla se actualiza sola.</p>
            }
            @if (viajes.value(); as vs) {
              <ul class="lista viajes">
                @for (v of vs.activos; track v.id) {
                  <li class="viaje" [class.espera]="v.estado === 'SOLICITADO'">
                    <div class="cab">
                      <span [class]="'chip ' + estadosViaje[v.estado].clase">{{ estadosViaje[v.estado].texto }}</span>
                      <strong>{{ v.folio }} · {{ v.pasajero.nombre }}</strong>
                      @if (v.prueba) { <span class="tag">prueba</span> }
                      @if (v.invitado) { <span class="tag">sin cuenta</span> }
                      <small>hace {{ minutos(v.creado) }} min · <a [href]="telefono(v.pasajero.telefono)">{{ v.pasajero.telefono }}</a></small>
                    </div>
                    <p class="ruta-b"><b>{{ v.origen }}</b>@if (v.origenReferencia) { ({{ v.origenReferencia }}) } → <b>{{ v.destino }}</b>
                      · {{ v.pasajeros }} pas.@if (v.estimado != null) { · aprox. {{ v.estimado | currency: 'MXN' : 'symbol-narrow' : '1.0-0' }} }@if (nota(v); as n) { ({{ n }}) }</p>
                    @if (v.oferta; as o) {
                      <p class="turno-de">{{ o.abierto ? 'Nadie del rol lo tomó: asígnalo o espera a que alguien lo tome.'
                        : 'Le toca a ' + o.chofer?.nombre + ' · le quedan ' + o.restan + ' s para contestar' }}</p>
                    }
                    @if (v.chofer; as c) {
                      <div class="quien"><app-avatar [avatar]="c.avatar" [nombre]="c.nombre" />
                        <span>{{ c.nombre }} · Unidad {{ v.unidad?.numero }}@if (v.asignadoPor) { · asignó {{ v.asignadoPor }} } @else { · lo tomó él }</span></div>
                    }
                    <div class="fila">
                      @if (v.estado !== 'A_BORDO') {
                        <select #sel [attr.aria-label]="'Chofer para el viaje ' + v.folio" [disabled]="ocupado()">
                          <option value="">{{ libres().length ? 'Elegir chofer libre…' : 'No hay choferes libres' }}</option>
                          @for (o of opcionesPara(v); track o.id) {
                            <option [value]="o.id">{{ o.texto }}</option>
                          }
                        </select>
                        <button type="button" class="btn primario" (click)="asignarViaje(v, sel.value)" [disabled]="ocupado()">{{ v.chofer ? 'Reasignar' : 'Asignar' }}</button>
                      }
                      <button type="button" class="btn" (click)="chatDe.set(chatDe() === v.id ? null : v.id)">Mensajes ({{ v.mensajes.length }})</button>
                      @if (v.chofer && veRuta()) {
                        <button type="button" class="btn" (click)="verRuta(v.id)" [attr.aria-expanded]="rutaDe() === v.id">{{ rutaDe() === v.id ? 'Ocultar ruta' : 'Ruta' }}</button>
                      }
                      <button type="button" class="btn peligro" (click)="cancelarViaje(v)" [disabled]="ocupado()">Cancelar</button>
                    </div>
                    @if (chatDe() === v.id) {
                      <app-chat-viaje class="chat" [mensajes]="v.mensajes" yo="BASE" [rapidos]="rapidosBase" [ocupado]="ocupado()"
                                      [nombres]="{ PASAJERO: v.pasajero.nombre, CHOFER: v.chofer?.nombre ?? 'Chofer', BASE: 'Base' }"
                                      (enviar)="escribirViaje(v, $event)" />
                    }
                    @if (rutaDe() === v.id && !conSos(v.id)) { <ng-container [ngTemplateOutlet]="rutaViaje" /> }
                  </li>
                } @empty {
                  <li class="vacio">No hay viajes en curso.</li>
                }
              </ul>
              @if (vs.programados.length) {
                <h3>Programados</h3>
                <p class="ayuda">Aparta un chofer con anticipación: 20 minutos antes de la hora se le asigna solo si está en
                  servicio y libre; si no, el viaje queda libre para otro chofer. Al pasajero y al chofer se les recuerda 1 hora antes.</p>
                <ul class="lista viajes">
                  @for (v of vs.programados; track v.id) {
                    <li class="viaje programado">
                      <div class="cab">
                        <span class="chip azul">{{ cuando(v.programadoPara!) }}</span>
                        <strong>{{ v.folio }} · {{ v.pasajero.nombre }}</strong>
                        @if (v.prueba) { <span class="tag">prueba</span> }
                        <small><a [href]="telefono(v.pasajero.telefono)">{{ v.pasajero.telefono }}</a></small>
                      </div>
                      <p class="ruta-b"><b>{{ v.origen }}</b>@if (v.origenReferencia) { ({{ v.origenReferencia }}) } → <b>{{ v.destino }}</b>
                        · {{ v.pasajeros }} pas.@if (v.estimado != null) { · aprox. {{ v.estimado | currency: 'MXN' : 'symbol-narrow' : '1.0-0' }} }@if (nota(v); as n) { ({{ n }}) }</p>
                      <div class="fila">
                        <select #res [attr.aria-label]="'Chofer apartado para ' + v.folio" [disabled]="ocupado()">
                          <option value="">Sin chofer apartado</option>
                          @for (c of choferesActivos(); track c.id) {
                            <option [value]="c.id" [selected]="c.id === v.chofer?.id">{{ c.nombre }}@if (c.unidadTitular) { · unidad {{ c.unidadTitular }} }</option>
                          }
                        </select>
                        <button type="button" class="btn primario" (click)="reservarViaje(v, res.value)" [disabled]="ocupado()">Apartar</button>
                        <button type="button" class="btn" (click)="chatDe.set(chatDe() === v.id ? null : v.id)">Mensajes ({{ v.mensajes.length }})</button>
                        <button type="button" class="btn peligro" (click)="cancelarViaje(v)" [disabled]="ocupado()">Cancelar</button>
                      </div>
                      @if (chatDe() === v.id) {
                        <app-chat-viaje class="chat" [mensajes]="v.mensajes" yo="BASE" [rapidos]="rapidosBase" [ocupado]="ocupado()"
                                        [nombres]="{ PASAJERO: v.pasajero.nombre, CHOFER: v.chofer?.nombre ?? 'Chofer', BASE: 'Base' }"
                                        (enviar)="escribirViaje(v, $event)" />
                      }
                    </li>
                  }
                </ul>
              }
              @if (vs.deHoy.length) {
                <h3>Terminados y cancelados hoy</h3>
                <ul class="lista compacta">
                  @for (v of vs.deHoy; track v.id) {
                    <li><span [class]="'chip ' + estadosViaje[v.estado].clase">{{ estadosViaje[v.estado].texto }}</span>
                      <span>{{ v.creado | date: 'HH:mm' }} · {{ v.folio }} · {{ v.origen }} → {{ v.destino }}
                        @if (v.chofer) { · {{ v.chofer.nombre }} }
                        @if (v.cobrado != null) { · {{ v.cobrado | currency: 'MXN' : 'symbol-narrow' : '1.0-0' }} }
                        @if (v.motivoCancelacion) { · {{ v.motivoCancelacion }} }
                        @if (v.cancelacionTardia) { <span class="tag tarde">tardía</span> }</span>
                      @if (v.chofer && veRuta()) {
                        <button type="button" class="btn chico" (click)="verRuta(v.id)" [attr.aria-expanded]="rutaDe() === v.id">{{ rutaDe() === v.id ? 'Ocultar ruta' : 'Ruta' }}</button>
                      }
                      @if (rutaDe() === v.id && !conSos(v.id)) { <ng-container [ngTemplateOutlet]="rutaViaje" /> }</li>
                  }
                </ul>
              }
            } @else if (viajes.error(); as e) {
              <p class="error" role="alert">{{ mensaje(e) }}</p>
            } @else {
              <p class="ayuda" role="status">Cargando…</p>
            }
          </section>
          <div class="lado">
            <section class="ficha">
              <h2>Mapa en vivo</h2>
              <ng-container [ngTemplateOutlet]="mapaSitio" [ngTemplateOutletContext]="{ alto: '19rem' }" />
            </section>
            @if (rol(); as rs) {
              <section class="ficha">
                <h2>Rol de turnos</h2>
                <p class="ayuda">El primero toma el siguiente viaje. Si mueves a alguien, queda en el historial.</p>
                <ol class="lista rol">
                  @for (l of rs.fila; track l.chofer.id) {
                    <li [class.toca]="l.ofrecido">
                      <div class="quien"><b class="puesto">{{ l.lugar }}</b>
                        <span class="unidad" [style.background]="r.color">{{ l.unidad ?? '–' }}</span>
                        <div><strong>{{ l.chofer.nombre }}</strong>
                          <small>{{ l.ofrecido ? 'Contestando ' + l.ofrecido + ' · ' + l.restan + ' s' : 'Libre desde las ' + (l.desde | date: 'HH:mm') }}</small></div></div>
                      <div class="mover">
                        <button type="button" class="btn" (click)="moverEnRol(l.chofer.id, l.lugar - 1)" [disabled]="ocupado() || $first"
                                [attr.aria-label]="'Subir a ' + l.chofer.nombre + ' en el rol'">↑</button>
                        <button type="button" class="btn" (click)="moverEnRol(l.chofer.id, l.lugar + 1)" [disabled]="ocupado() || $last"
                                [attr.aria-label]="'Bajar a ' + l.chofer.nombre + ' en el rol'">↓</button>
                      </div>
                    </li>
                  } @empty { <li class="vacio">Nadie en el rol por ahora. Pasa lista para ponerlos en servicio.</li> }
                </ol>
              </section>
            } @else {
            <section class="ficha">
              <h2>Choferes libres</h2>
              <ul class="lista">
                @for (f of libres(); track f.chofer?.id) {
                  <li><div class="quien"><span class="unidad" [style.background]="r.color">{{ f.unidad?.numero ?? '–' }}</span>
                    <div><strong>{{ f.chofer?.nombre }}</strong><small>{{ f.unidad?.placas ?? 'Sin placas capturadas' }}</small></div></div></li>
                } @empty { <li class="vacio">Nadie libre por ahora. Pasa lista para ponerlos en servicio.</li> }
              </ul>
            </section>
            }
          </div>
          </div>
        }

        @case ('mapa') {
          <section class="ficha">
            <h2>Mapa del sitio</h2>
            <p class="ayuda">Taxis que comparten su ubicación (se actualiza sola) y viajes que esperan chofer.</p>
            <ng-container [ngTemplateOutlet]="mapaSitio" [ngTemplateOutletContext]="{ alto: '30rem' }" />
          </section>
        }

        @case ('lista') {
          <section class="ficha">
            <h2>Pase de lista</h2>
            <p class="ayuda">Al pasarle lista a un titular sugerido queda como chofer del día de su unidad. La comida es de
              1 hora, una vez al día; el permiso lleva motivo. «Ocupado» es con pasaje de la calle o de una llamada. El chofer
              también puede marcarlo, salir a comer, pedir permiso y reactivarse desde su celular.</p>
            @if (lista.value(); as filas) {
              @let c = cuenta();
              <div class="conteo" role="group" aria-label="Filtrar el pase de lista">
                <button type="button" [class.on]="!filtroLista()" [attr.aria-pressed]="!filtroLista()" (click)="filtroLista.set(null)">Todos <b>{{ filas.length }}</b></button>
                @for (e of ordenEstados; track e) {
                  <button type="button" [class.on]="filtroLista() === e" [attr.aria-pressed]="filtroLista() === e" (click)="filtroLista.set(e)">{{ estados[e].texto }} <b>{{ c[e] }}</b></button>
                }
              </div>
              @if (porFuera(); as n) { <p class="ayuda">Servicios por fuera de la app hoy: <b>{{ n }}</b></p> }
              <ul class="lista">
                @for (f of filasVisibles(); track f.chofer?.id ?? 'u' + f.unidad?.id) {
                  <li class="fila-lista" [class.sin-confirmar]="f.unidad && !f.confirmado">
                    <div class="quien">
                      <span class="unidad" [style.background]="r.color" [class.sin]="!f.unidad">{{ f.unidad?.numero ?? '–' }}</span>
                      <app-avatar [avatar]="f.chofer?.avatar" [nombre]="f.chofer?.nombre ?? '?'" />
                      <div>
                        <strong>{{ f.chofer?.nombre ?? 'Sin chofer' }}@if (!f.unidad) { <span class="tag">sin unidad hoy</span> }</strong>
                        @if (f.enViaje) { <span class="tag viaje-tag">en viaje {{ f.enViaje }}</span> }
                        @if (f.dia; as d) {
                          <small><span [class]="'chip ' + estados[d.estado].clase">{{ estados[d.estado].texto }}</span>
                            {{ detalle(d, ahora()) }}@if (f.unidad && !f.confirmado && d.estado === 'SIN_LISTA') { · titular sugerido }</small>
                        } @else {
                          <small>Sin chofer hoy.</small>
                        }
                      </div>
                    </div>
                    <div class="fila">
                      @if (f.chofer; as ch) {
                        @for (a of f.acciones; track a) {
                          <button type="button" class="btn" [class.primario]="a === 'LLEGADA' || a === 'REGRESO'" [class.peligro]="a === 'FALTA'"
                                  [disabled]="ocupado()" (click)="accion(ch.id, ch.nombre, a)">{{ textoAccion(a, f.dia?.estado) }}</button>
                        }
                      } @else {
                        <button type="button" class="btn" (click)="vista.set('hoy')">Asignar chofer</button>
                      }
                    </div>
                    @if (f.chofer && permisoPara() === f.chofer.id) {
                      <form class="permiso" (submit)="$event.preventDefault(); accion(f.chofer.id, f.chofer.nombre, 'PERMISO', motivo())">
                        <label>Motivo del permiso de {{ f.chofer.nombre }}
                          <input maxlength="200" [value]="motivo()" (input)="motivo.set($any($event.target).value)" placeholder="Trámite, cita médica, asunto familiar…" /></label>
                        <button type="submit" class="btn primario" [disabled]="ocupado() || !motivo().trim()">Dar permiso</button>
                        <button type="button" class="btn" (click)="permisoPara.set(null)">Cancelar</button>
                      </form>
                    }
                  </li>
                } @empty {
                  <li class="vacio">{{ filas.length ? 'Nadie en este estado.' : 'Aún no hay unidades. Agrégalas en «Unidades».' }}</li>
                }
              </ul>
            } @else if (lista.error(); as e) {
              <p class="error" role="alert">{{ mensaje(e) }}</p>
            } @else {
              <p class="ayuda" role="status">Cargando…</p>
            }
          </section>
        }

        @case ('hoy') {
          <section class="ficha">
            <h2>Chofer del día</h2>
            <p class="ayuda">Elige quién maneja cada unidad hoy. Es lo que verá el pasajero en la app. Si no se confirma, se sugiere al titular.</p>
            <ul class="lista">
              @for (h of r.unidadesHoy; track h.unidad.id) {
                <li [class.sin-confirmar]="!h.confirmado">
                  <div class="quien"><span class="unidad" [style.background]="r.color">{{ h.unidad.numero }}</span><div>
                    <strong>{{ etiqueta(h.unidad) }}</strong>
                    <small>
                      @if (h.confirmado) { Confirmado por {{ h.asignadoPor }} · {{ h.actualizado | date: 'HH:mm' }} }
                      @else if (h.chofer) { Sin confirmar · titular sugerido }
                      @else { Sin chofer hoy }
                    </small>
                  </div></div>
                  <div class="fila">
                    <select (change)="asignar(h.unidad.id, $any($event.target).value)" [disabled]="ocupado()"
                            [attr.aria-label]="'Chofer de hoy de la unidad ' + h.unidad.numero">
                      <option value="" [selected]="!h.chofer">— Sin chofer —</option>
                      @for (c of choferesActivos(); track c.id) {
                        <option [value]="c.id" [selected]="c.id === h.chofer?.id">{{ c.nombre }}{{ c.unidadHoy && c.unidadHoy !== h.unidad.numero ? ' (ya en la ' + c.unidadHoy + ')' : '' }}</option>
                      }
                    </select>
                    @if (!h.confirmado && h.chofer) {
                      <button type="button" class="btn primario" (click)="asignar(h.unidad.id, h.chofer.id)" [disabled]="ocupado()">Confirmar</button>
                    }
                  </div>
                </li>
              } @empty {
                <li class="ayuda">Aún no hay unidades. Agrégalas en «Unidades».</li>
              }
            </ul>
          </section>
        }

        @case ('unidades') {
          <section class="ficha dos">
            <h2>Unidades</h2>
            <ul class="lista">
              @for (u of unidades.value() ?? []; track u.id) {
                <li [class.apagada]="!u.activa">
                  <div class="quien"><span class="unidad" [style.background]="r.color">{{ u.numero }}</span><div><strong>{{ etiqueta(u) }}</strong>
                    <small>{{ u.color ?? '' }}{{ u.color ? ' · ' : '' }}Titular: {{ u.titular?.nombre ?? 'sin asignar' }}{{ u.activa ? '' : ' · fuera de servicio' }}</small></div></div>
                  <button type="button" class="btn" (click)="editarUnidad(u)">Editar</button>
                </li>
              } @empty { <li class="ayuda">Sin unidades todavía.</li> }
            </ul>
            <form class="form" (submit)="$event.preventDefault(); guardarUnidad()" novalidate>
              <p class="titulo">{{ unidadId() ? 'Editar unidad ' + unidad().numero : 'Nueva unidad' }}</p>
              <label>Número económico <input maxlength="10" [value]="unidad().numero" (input)="campoU('numero', $any($event.target).value)" placeholder="12" /></label>
              <label>Placas <input maxlength="12" [value]="unidad().placas ?? ''" (input)="campoU('placas', $any($event.target).value || null)" placeholder="ABC-123-A" /></label>
              <label>Modelo <input maxlength="60" [value]="unidad().modelo ?? ''" (input)="campoU('modelo', $any($event.target).value || null)" placeholder="Nissan Tsuru 2015" /></label>
              <label>Color <input maxlength="30" [value]="unidad().color ?? ''" (input)="campoU('color', $any($event.target).value || null)" placeholder="Naranja" /></label>
              <label class="ancho">Chofer titular
                <select (change)="campoU('titularId', $any($event.target).value ? +$any($event.target).value : null)">
                  <option value="" [selected]="!unidad().titularId">Sin asignar</option>
                  @for (c of choferesActivos(); track c.id) {
                    @let otra = titularDeOtra(c.id);
                    <option [value]="c.id" [selected]="c.id === unidad().titularId" [disabled]="!!otra">{{ c.nombre }}{{ otra ? ' · ya es titular de la ' + otra : '' }}</option>
                  }
                </select>
              </label>
              <label class="en-linea"><input type="checkbox" [checked]="unidad().activa" (change)="campoU('activa', $any($event.target).checked)" /> En servicio</label>
              <div class="acciones ancho">
                @if (unidadId()) { <button type="button" class="btn" (click)="nuevaUnidad()">Cancelar</button> }
                <button type="submit" class="btn primario" [disabled]="ocupado()">{{ unidadId() ? 'Guardar unidad' : 'Agregar unidad' }}</button>
              </div>
            </form>
          </section>
        }

        @case ('choferes') {
          <section class="ficha dos">
            <h2>Choferes</h2>
            @if (contrasena(); as k) {
              <p class="alerta" role="status"><strong>Contraseña de {{ k.nombre }}: <code>{{ k.contrasena }}</code></strong><br />
                Entra con su teléfono {{ k.telefono }} en sierrasurenlinea.com.mx/admin. Anótala ahora: no se vuelve a mostrar.</p>
            }
            <ul class="lista">
              @for (c of choferes.value() ?? []; track c.id) {
                <li [class.apagada]="!c.activo">
                  <div class="quien"><app-avatar [avatar]="c.avatar" [nombre]="c.nombre" />
                  <div><strong>{{ c.nombre }}</strong>@if (c.dePrueba) { <span class="tag">prueba</span> }
                    <small>{{ c.telefono }} · Licencia {{ c.licencia ?? 'sin capturar' }}
                      @if (c.licenciaVence) {
                        @let d = dias(c.licenciaVence, r.hoy);
                        <span [class.vencida]="c.licenciaVencida" [class.por-vencer]="!c.licenciaVencida && d !== null && d <= 30">
                          · {{ c.licenciaVencida ? 'vencida' : 'vence' }} {{ c.licenciaVence | date: 'd MMM yyyy' }}</span>
                      }
                      @if (c.unidadTitular) { · titular de la {{ c.unidadTitular }} }
                      @if (c.unidadHoy) { · hoy en la {{ c.unidadHoy }} }
                      @if (!c.activo) { · sin acceso }
                      @if (!foto(c.avatar)) { · <span class="por-vencer">sin foto</span> }
                    </small></div></div>
                  <div class="fila">
                    <button type="button" class="btn" (click)="editarChofer(c)">Editar</button>
                    <button type="button" class="btn" (click)="nuevaContrasena(c)" [disabled]="ocupado()">Contraseña nueva</button>
                  </div>
                </li>
              } @empty { <li class="ayuda">Sin choferes todavía.</li> }
            </ul>
            <form class="form" (submit)="$event.preventDefault(); guardarChofer()" novalidate>
              <p class="titulo">{{ choferId() ? 'Editar chofer' : 'Nuevo chofer' }}</p>
              <div class="foto-chofer ancho">
                <app-avatar class="grande" [avatar]="fotoVista()" [nombre]="chofer().nombre || '?'" />
                <div>
                  <label class="btn secundario" [class.deshabilitado]="subiendo()">
                    {{ subiendo() ? 'Subiendo…' : fotoVista() ? 'Cambiar foto' : 'Agregar foto' }}
                    <input type="file" accept="image/*" hidden (change)="elegirFoto($event)" [disabled]="subiendo()" />
                  </label>
                  @if (fotoVista()) { <button type="button" class="btn secundario" (click)="quitarFoto()" [disabled]="subiendo()">Quitar</button> }
                  <small>Foto de frente, sin lentes oscuros. Es la que verá el pasajero cuando le toque este chofer.</small>
                </div>
              </div>
              <label>Nombre <input maxlength="80" [value]="chofer().nombre" (input)="campoC('nombre', $any($event.target).value)" /></label>
              <label>Teléfono (para entrar) <input type="tel" inputmode="tel" maxlength="15" [value]="chofer().telefono" (input)="campoC('telefono', $any($event.target).value)" placeholder="951 123 4567" /></label>
              <label>Licencia <input maxlength="30" [value]="chofer().licencia ?? ''" (input)="campoC('licencia', $any($event.target).value || null)" /></label>
              <label>Vence <input type="date" [value]="chofer().licenciaVence ?? ''" (input)="campoC('licenciaVence', $any($event.target).value || null)" /></label>
              <label class="ancho">Notas <input maxlength="300" [value]="chofer().notas ?? ''" (input)="campoC('notas', $any($event.target).value || null)" placeholder="Turno preferido, contacto de emergencia…" /></label>
              @if (choferId()) {
                <label class="en-linea"><input type="checkbox" [checked]="chofer().activo !== false" (change)="campoC('activo', $any($event.target).checked)" /> Con acceso</label>
              }
              <div class="acciones ancho">
                @if (choferId()) { <button type="button" class="btn" (click)="nuevoChofer()">Cancelar</button> }
                <button type="submit" class="btn primario" [disabled]="ocupado()">{{ choferId() ? 'Guardar chofer' : 'Dar de alta' }}</button>
              </div>
              @if (!choferId()) { <p class="ayuda ancho">Al darlo de alta se genera su contraseña para entrar al panel con su teléfono.</p> }
            </form>
          </section>
        }

        @case ('opiniones') { <app-opiniones-sitio [slug]="slug()" (cambio)="quejas.reload()" /> }
        @case ('tablero') { <app-tablero-sitio [slug]="slug()" /> }

        @case ('turno') {
          <section class="ficha">
            <h2>Turno del sitio</h2>
            <form class="form" (submit)="$event.preventDefault(); guardarTurno()">
              <label>Empieza <input type="time" [value]="inicio() ?? r.turnoInicio" (input)="inicio.set($any($event.target).value)" /></label>
              <label>Termina <input type="time" [value]="fin() ?? r.turnoFin" (input)="fin.set($any($event.target).value)" /></label>
              <div class="acciones ancho"><button type="submit" class="btn primario" [disabled]="ocupado()">Guardar turno</button></div>
            </form>
          </section>
          <section class="ficha">
            <h2>Rol de turnos</h2>
            <p class="ayuda">Con el rol activo, cada viaje se le ofrece al primero de la fila. Si lo rechaza o no contesta a tiempo,
              pasa al final y se le ofrece al que sigue. Apagado, cualquier chofer libre puede tomar cualquier viaje.</p>
            <form class="form" (submit)="$event.preventDefault(); guardarRol()">
              <label class="marca"><input type="checkbox" [checked]="rolActivo() ?? r.rolTurnos" (change)="rolActivo.set($any($event.target).checked)" /> Usar el rol de turnos</label>
              <label>Segundos para contestar
                <input type="number" min="15" max="120" step="5" inputmode="numeric" [value]="rolSegundos() ?? r.rolSegundos" (input)="rolSegundos.set(+$any($event.target).value)" /></label>
              <div class="acciones ancho"><button type="submit" class="btn primario" [disabled]="ocupado()">Guardar rol</button></div>
            </form>
          </section>
          <section class="ficha">
            <h2>Recargo nocturno</h2>
            <p class="ayuda">Se suma a la tarifa de cada viaje dentro de este horario, y el pasajero lo ve antes de pedir.
              En $0 no se cobra. Los viajes ya pedidos no cambian.</p>
            <form class="form" (submit)="$event.preventDefault(); guardarNocturno()">
              <label>Recargo por viaje (pesos)
                <input type="number" min="0" max="500" step="1" inputmode="numeric" [value]="nocturno().monto" (input)="cambiarNocturno({ monto: +$any($event.target).value })" /></label>
              <label>Desde <input type="time" [value]="nocturno().inicio" (input)="cambiarNocturno({ inicio: $any($event.target).value })" /></label>
              <label>Hasta <input type="time" [value]="nocturno().fin" (input)="cambiarNocturno({ fin: $any($event.target).value })" /></label>
              <div class="acciones ancho"><button type="submit" class="btn primario" [disabled]="ocupado()">Guardar recargo</button></div>
            </form>
          </section>
          <section class="ficha">
            <h2>Pedir sin cuenta: {{ r.invitados ? 'activo' : 'apagado' }}</h2>
            <p class="ayuda">El pasajero pide con su nombre y su celular, solo para ahora y a menos de 15 km de la base. De noche se
              le pide una cuenta, y también si deja plantado al chofer 2 veces. <b>Su celular no se confirma con un código</b>: en
              «Viajes» sale con la etiqueta «sin cuenta» para que la base le llame si tiene dudas.</p>
            <div class="acciones"><button type="button" class="btn" [class.primario]="!r.invitados" [disabled]="ocupado()"
              (click)="cambiarInvitados(!r.invitados)">{{ r.invitados ? 'Apagar' : 'Activar' }}</button></div>
          </section>
          <section class="ficha">
            <h2>Ruta de los viajes para la base: {{ r.rutaBase ? 'la ve' : 'no la ve' }}</h2>
            <p class="ayuda">Tú y el administrador siempre ven el recorrido de cada viaje (el camino a recoger y el trayecto
              con el pasajero) con el botón «Ruta». Actívalo si quieres que la base también lo vea. Los recorridos se borran a
              los 90 días.</p>
            <div class="acciones"><button type="button" class="btn" [class.primario]="!r.rutaBase" [disabled]="ocupado()"
              (click)="cambiarRutaBase(!r.rutaBase)">{{ r.rutaBase ? 'Quitársela a la base' : 'Que la base la vea' }}</button></div>
          </section>
        }
      }
    } @else {
      <p class="ayuda" role="status">Cargando…</p>
    }
  `,
  styles: `
    .sitio { margin: .4rem 0 1rem; }
    .sitio h1 { display: flex; align-items: center; gap: .6rem; margin: 0; }
    .sitio h1 i { flex: none; width: 1.1rem; height: 1.1rem; border-radius: .35rem; }
    .sitio p { margin: .45rem 0 0; color: var(--tinta-suave); }
    .kpis { display: grid; grid-template-columns: repeat(auto-fit, minmax(9.2rem, 1fr)); gap: .7rem; margin: 0 0 1.1rem; }
    .kpis div { background: var(--superficie); border: 1px solid var(--linea); border-radius: .9rem; padding: .75rem .95rem; box-shadow: 0 1px 2px rgb(42 31 26 / .06); }
    .kpis dt { font-size: .85rem; font-weight: 600; color: var(--tinta-suave); }
    .kpis dd { margin: 0; font-family: var(--font-display); font-weight: 700; font-size: 1.8rem; line-height: 1.15; font-variant-numeric: tabular-nums; }
    .kpis dd small { font-family: var(--font-body); font-size: .9rem; font-weight: 600; color: var(--tinta-suave); }
    .kpis .atender { border-color: #e08a00; background: color-mix(in srgb, #e08a00 14%, var(--superficie)); }
    .mapa-pasajero { display: flex; flex-wrap: wrap; gap: .6rem 1rem; align-items: center; justify-content: space-between;
      padding: .75rem 1rem; border: 1px solid var(--linea); background: var(--superficie); border-radius: .9rem; margin: 0 0 1rem; }
    .mapa-pasajero > span { flex: 1 1 18rem; }
    .mapa-pasajero small { display: block; color: var(--tinta-suave); }
    .vistas, .conteo { display: flex; gap: .4rem; flex-wrap: wrap; margin: 0 0 1rem; }
    .vistas button, .conteo button { font: inherit; font-weight: 600; color: inherit; padding: .55rem 1rem; border-radius: 999px; border: 1px solid var(--linea); background: var(--superficie); cursor: pointer; }
    .conteo button { padding: .45rem .85rem; font-size: .92rem; } .conteo b { margin-left: .2rem; }
    .vistas button.on, .conteo button.on { background: var(--tinta); color: var(--fondo); border-color: var(--tinta); }

    .despacho { display: grid; gap: 1.1rem; align-items: start; }
    .lado { display: grid; gap: 1.1rem; min-width: 0; }
    .ficha + .ficha { margin-top: 1.1rem; } .lado .ficha { margin-top: 0; }
    .ficha { min-width: 0; padding: 1.15rem; background: var(--superficie); border: 1px solid var(--linea); border-radius: 1rem;
      box-shadow: 0 1px 2px rgb(42 31 26 / .06), 0 6px 20px rgb(42 31 26 / .07); }
    .ficha h2 { margin: 0 0 .5rem; font-family: var(--font-display); font-size: 1.3rem; }
    .ficha h3 { font-family: var(--font-display); font-size: 1.1rem; margin: 1.2rem 0 .4rem; }
    .ficha .ayuda { margin: 0 0 .9rem; }
    @media (min-width: 80rem) {
      .despacho { grid-template-columns: minmax(0, 1.45fr) minmax(0, 1fr); }
      .dos { display: grid; grid-template-columns: minmax(0, 1.5fr) minmax(0, 1fr); column-gap: 1.4rem; align-items: start; }
      .dos > h2, .dos > .alerta { grid-column: 1 / -1; }
    }

    .lista { list-style: none; margin: 0; padding: 0; display: grid; gap: .6rem; }
    .lista li { display: flex; flex-wrap: wrap; justify-content: space-between; align-items: center; gap: .7rem; padding: .75rem .9rem; border: 1px solid var(--linea); border-radius: .85rem; }
    .lista li.sin-confirmar { border-style: dashed; }
    .lista li.apagada { opacity: .6; }
    .lista li.vacio { justify-content: center; text-align: center; border-style: dashed; color: var(--tinta-suave); padding: 1.4rem; }
    .lista small { display: block; color: var(--tinta-suave); }
    .fila { display: flex; gap: .45rem; align-items: center; flex-wrap: wrap; }
    .fila select { min-width: 12rem; flex: 1 1 12rem; }
    .quien { display: flex; gap: .7rem; align-items: center; min-width: 0; }
    .quien > div { min-width: 0; }
    .unidad { flex: none; display: grid; place-items: center; min-width: 2.5rem; height: 2.5rem; padding: 0 .3rem; box-sizing: border-box; border-radius: .75rem; color: #fff;
      font-weight: 700; font-variant-numeric: tabular-nums; text-shadow: 0 1px 2px rgb(0 0 0 / .45); }
    .unidad.sin { background: var(--fondo-alt) !important; color: var(--tinta-suave); text-shadow: none; }

    .form { display: grid; grid-template-columns: repeat(auto-fit, minmax(10rem, 1fr)); gap: .75rem; align-items: end; margin-top: 1rem; padding: 1rem; background: var(--fondo); border: 1px solid var(--linea); border-radius: .9rem; }
    .dos .form { margin-top: 0; }
    .form .ancho, .form .titulo { grid-column: 1 / -1; }
    .form .titulo { margin: 0; font-family: var(--font-display); font-size: 1.1rem; font-weight: 700; }
    .alerta { background: #fdf3df; color: #5c3d00; border: 1px solid #ecd6a4; border-radius: .8rem; padding: .75rem .9rem; }
    .vencida { color: #c92a2a; font-weight: 700; } .por-vencer { color: #b8500b; font-weight: 700; }
    .foto-chofer { display: flex; gap: .9rem; align-items: center; }
    .foto-chofer label.btn { display: inline-flex; margin: 0 .4rem 0 0; }
    .foto-chofer small { display: block; color: var(--tinta-suave); margin-top: .3rem; max-width: 30rem; }
    .grande { width: 4.5rem; height: 4.5rem; }
    .btn.deshabilitado { opacity: .6; pointer-events: none; }
    .chip { display: inline-block; font-size: .8rem; font-weight: 700; padding: .18rem .65rem; border-radius: 999px; }
    .chip.verde { background: #e0f1e6; color: #1d6b3c; } .chip.ambar { background: #fdefd2; color: #8a4b00; }
    .chip.azul { background: #dcebfa; color: #1a5a96; } .chip.rojo { background: #fde4e4; color: #b02525; }
    .chip.gris { background: #ece8e2; color: #5c5148; }
    .btn.peligro { color: #c92a2a; }
    .permiso { flex-basis: 100%; display: flex; flex-wrap: wrap; gap: .5rem; align-items: end; }
    .permiso label { flex: 1 1 16rem; }
    .viajes .viaje { display: grid; gap: .6rem; justify-content: stretch; }
    .viajes .viaje.espera { border-color: #e08a00; background: color-mix(in srgb, #e08a00 8%, var(--superficie)); }
    .cab { display: flex; flex-wrap: wrap; gap: .45rem; align-items: center; }
    .cab small { margin-left: auto; }
    .ruta-b { margin: 0; }
    .viaje .quien span { color: var(--tinta-suave); }
    .viaje .chat { max-width: 34rem; }
    .turno-de { margin: 0; font-weight: 600; color: #8a4b00; }
    @media (prefers-color-scheme: dark) { .turno-de { color: #ffc078; } }
    .rol .toca { border-color: #e08a00; background: color-mix(in srgb, #e08a00 8%, var(--superficie)); }
    .rol li { flex-wrap: nowrap; }
    .puesto { flex: none; min-width: 1.4rem; text-align: center; font-family: var(--font-display); font-size: 1.25rem; font-variant-numeric: tabular-nums; }
    .mover { flex: none; display: flex; gap: .3rem; } .mover .btn { min-width: 2.75rem; min-height: 2.75rem; padding: 0; justify-content: center; }
    .form .marca { display: flex; flex-direction: row; align-items: center; gap: .55rem; min-height: 2.75rem; } .marca input { width: 1.25rem; height: 1.25rem; }
    .compacta li { justify-content: flex-start; padding: .55rem .8rem; font-size: .92rem; }
    .leyenda { display: flex; flex-wrap: wrap; gap: .35rem; margin: .7rem 0 0; }
    app-mapa-viaje { display: block; border-radius: .9rem; overflow: hidden; }
    .compacta li { flex-wrap: wrap; }
    .compacta li .btn.chico { margin-left: auto; padding: .2rem .7rem; font-size: .85rem; }
    .ruta-viaje { flex-basis: 100%; margin-top: .6rem; }
    .sos-alerta { border: 2px solid #c92a2a; background: #fff5f5; color: #8a1c1c; border-radius: 1rem; padding: .9rem 1.1rem; margin: 0 0 1rem; }
    .sos-alerta h2 { margin: 0 0 .3rem; font-size: 1.15rem; color: #c92a2a; }
    .sos-alerta p { margin: 0 0 .6rem; }
    .sos-alerta .fila { display: flex; flex-wrap: wrap; gap: .5rem; }
    .ruta-viaje .leyenda { margin-top: .4rem; }
    .linea { display: inline-block; width: 1.6rem; height: 0; vertical-align: middle; margin: 0 .2rem 0 .5rem; }
    .linea.recoger { border-top: 3px dashed #495057; }
    .linea.abordo { border-top: 4px solid #e8590c; }
    .tag { font-size: .75rem; font-weight: 700; padding: .1rem .5rem; border-radius: 999px; background: #fdefd2; color: #8a4b00; margin-left: .35rem; }
    .tag.tarde { background: #fde4e4; color: #b02525; }
    .viaje-tag { background: #dcebfa; color: #1a5a96; }
  `,
})
export class TaxisPage {
  readonly slug = input.required<string>();
  private readonly dialogo = inject(Dialogo);
  protected readonly sesion = inject(SesionService);
  private readonly api = inject(TaxisApi);
  private readonly admin = inject(AdminApi);
  protected readonly mensaje = mensajeDeError;
  protected readonly etiqueta = etiquetaUnidad;
  protected readonly dias = diasParaVencer;

  protected readonly vista = signal<Vista>('viajes');
  protected readonly viajes = rxResource({ params: () => this.slug(), stream: ({ params }) => this.api.viajes(params) });
  protected readonly estadosViaje = ESTADOS_VIAJE;
  protected readonly rapidosBase = RAPIDOS_BASE;
  protected readonly telefono = enlaceTelefono;
  protected readonly chatDe = signal<number | null>(null);
  /** El viaje cuyo recorrido se está viendo. */
  protected readonly rutaDe = signal<number | null>(null);
  protected readonly ruta = rxResource({
    params: () => { const id = this.rutaDe(); return id == null ? undefined : { slug: this.slug(), id }; },
    stream: ({ params }) => this.api.ruta(params.slug, params.id),
  });
  protected readonly marcasRuta = computed<Marca[]>(() => {
    const r = this.ruta.value();
    if (!r) return [];
    const m: Marca[] = [];
    if (r.origenLat != null && r.origenLng != null) m.push({ id: 'o', tipo: 'origen', lat: +r.origenLat, lng: +r.origenLng, etiqueta: 'Recoger' });
    if (r.destinoLat != null && r.destinoLng != null) m.push({ id: 'd', tipo: 'destino', lat: +r.destinoLat, lng: +r.destinoLng, etiqueta: 'Destino' });
    const ultimo = r.puntos[r.puntos.length - 1];
    if (ultimo && r.estado !== 'TERMINADO' && r.estado !== 'CANCELADO') {
      m.push({ id: 't', tipo: 'taxi', lat: +ultimo.lat, lng: +ultimo.lng, detalle: 'Último punto del recorrido' });
    }
    return m;
  });
  protected readonly veRuta = computed(() => this.resumen.value()?.veRuta ?? false);
  /** Alertas SOS activas del sitio; al atender una se quita al momento, sin esperar a que se recarguen los viajes. */
  protected readonly alertas = linkedSignal(() => this.viajes.value()?.sos ?? []);
  protected conSos(viajeId: number): boolean {
    return this.alertas().some((a) => a.viajeId === viajeId);
  }
  protected readonly textoAlerta = textoAlerta;
  protected async atenderSos(a: AlertaPanel): Promise<void> {
    const nota = await this.dialogo.pedirTexto('Escribe qué se hizo. Queda en el historial.', {
      titulo: `Atender SOS del viaje ${a.folio}`, etiqueta: 'Qué se hizo', multilinea: true, obligatorio: true,
      aceptar: 'Ya se atendió', cancelar: 'Regresar' });
    if (!nota) return;
    this.empezar();
    this.api.atenderSos(this.slug(), a.id, nota).subscribe({
      next: (activas) => {
        this.ocupado.set(false);
        this.alertas.set(activas);
        this.viajes.reload();
        this.aviso.set(`SOS del viaje ${a.folio} atendido. Queda en el historial.`);
      },
      error: this.fallo,
    });
  }
  protected verRuta(id: number): void {
    this.rutaDe.set(this.rutaDe() === id ? null : id);
  }
  protected readonly textoRuta = textoRuta;
  protected readonly mapa = rxResource({ params: () => this.slug(), stream: ({ params }) => this.api.mapa(params) });
  /** Taxis (color según cómo están) y viajes esperando chofer con punto marcado. */
  protected readonly marcasSitio = computed<Marca[]>(() => {
    const ahora = this.ahora();
    const taxis: Marca[] = (this.mapa.value() ?? []).map((t) => ({
      id: 't' + t.chofer.id, tipo: 'taxi', lat: +t.lat, lng: +t.lng, etiqueta: t.unidad ?? undefined, apagado: !t.vigente,
      color: t.enViaje ? '#1864ab' : t.estado === 'EN_SERVICIO' ? '#2b8a3e' : t.estado === 'OCUPADO' ? '#1864ab' : '#f08c00',
      detalle: `${t.chofer.nombre} · ${t.enViaje ? 'en viaje ' + t.enViaje : ESTADOS[t.estado].texto} · hace ${minutosDesde(t.actualizado, ahora)} min`,
    }));
    const esperan: Marca[] = (this.viajes.value()?.activos ?? [])
      .filter((v) => v.estado === 'SOLICITADO' && v.origenLat != null && v.origenLng != null)
      .map((v) => ({ id: 'v' + v.id, tipo: 'espera', lat: +v.origenLat!, lng: +v.origenLng!, etiqueta: v.folio,
        detalle: `${v.pasajero.nombre} · espera desde hace ${minutosDesde(v.creado, ahora)} min` }));
    return [...esperan, ...taxis];
  });
  /** En servicio pero sin ubicación reciente en el mapa. */
  protected readonly sinUbicacion = computed(() => {
    const con = new Set((this.mapa.value() ?? []).filter((t) => t.vigente).map((t) => t.chofer.id));
    return (this.lista.value() ?? []).filter((f) => f.chofer && (f.dia?.estado === 'EN_SERVICIO' || f.dia?.estado === 'OCUPADO') && !con.has(f.chofer.id))
      .map((f) => f.chofer!.nombre);
  });
  /** Choferes en servicio y sin viaje: a quienes se les puede asignar. */
  protected readonly libres = computed(() =>
    (this.lista.value() ?? []).filter((f) => f.chofer && f.dia?.estado === 'EN_SERVICIO' && !f.enViaje));
  /** El rol de turnos, si el sitio lo usa. */
  protected readonly rol = computed(() => {
    const r = this.viajes.value()?.rol;
    return r?.activo ? r : null;
  });
  protected readonly nota = notaRecargo;
  /** Lo que se está editando del recargo; al recargar el resumen se conserva mientras el sitio no cambie el suyo. */
  protected readonly nocturno = linkedSignal<Nocturno, Nocturno>({
    source: computed(() => this.resumen.value()?.nocturno ?? { monto: 0, inicio: '22:00', fin: '06:00' }, { equal: mismoNocturno }),
    computation: (n) => n,
  });
  protected readonly rolActivo = signal<boolean | null>(null);
  protected readonly rolSegundos = signal<number | null>(null);
  protected readonly lista = rxResource({ params: () => this.slug(), stream: ({ params }) => this.api.lista(params) });
  /** Pase de lista: null = todos. */
  protected readonly filtroLista = signal<EstadoChofer | null>(null);
  protected readonly filasVisibles = computed(() => {
    const e = this.filtroLista();
    return (this.lista.value() ?? []).filter((f) => !e || f.dia?.estado === e);
  });
  protected readonly indicadores = computed(() => indicadoresBase(this.viajes.value(), this.lista.value()));
  protected readonly porFuera = computed(() => serviciosPorFuera(this.lista.value() ?? []));
  protected readonly cuenta = computed(() => conteo(this.lista.value() ?? []));
  protected readonly estados = ESTADOS;
  protected readonly ordenEstados = ['EN_SERVICIO', 'OCUPADO', 'COMIDA', 'PERMISO', 'SIN_LISTA', 'FALTA', 'TERMINO'] as const;
  protected readonly detalle = detalleDia;
  protected readonly textoAccion = textoAccion;
  protected readonly foto = esFoto;
  /** Reloj para la cuenta regresiva de la comida; la lista se refresca sola cada minuto. */
  protected readonly ahora = signal(Date.now());
  protected readonly permisoPara = signal<number | null>(null);
  protected readonly motivo = signal('');
  protected readonly resumen = rxResource({ params: () => this.slug(), stream: ({ params }) => this.api.resumen(params) });
  protected readonly unidades = rxResource({ params: () => this.slug(), stream: ({ params }) => this.api.unidades(params) });
  protected readonly choferes = rxResource({ params: () => this.slug(), stream: ({ params }) => this.api.choferes(params) });
  protected readonly negocio = rxResource({
    params: () => (this.sesion.esBase() ? undefined : this.slug()),
    stream: ({ params }) => (params ? this.admin.negocio(params) : of(undefined)),
  });

  protected readonly quejas = rxResource({
    params: () => (this.resumen.value()?.esPresidente ? this.slug() : undefined),
    stream: ({ params }) => this.api.quejas(params).pipe(catchError(() => of([]))),
  });
  protected readonly sinResolver = computed(() => (this.quejas.value() ?? []).filter((q) => q.estado !== 'RESUELTA').length);

  protected readonly vistas = computed<[Vista, string][]>(() => [
    ['viajes', 'Viajes' + (this.viajes.value()?.activos.length ? ` (${this.viajes.value()!.activos.length})` : '')],
    ['mapa', 'Mapa'],
    ['lista', 'Pase de lista'], ['hoy', 'Chofer del día'], ['unidades', 'Unidades'], ['choferes', 'Choferes'],
    ...(this.resumen.value()?.esPresidente ? [['tablero', 'Tablero'] as [Vista, string], ['opiniones', 'Quejas y calificaciones' + (this.sinResolver() ? ` (${this.sinResolver()})` : '')] as [Vista, string], ['turno', 'Turno'] as [Vista, string]] : []),
  ]);
  protected readonly choferesActivos = computed(() => (this.choferes.value() ?? []).filter((c) => c.activo));

  protected readonly ocupado = signal(false);
  protected readonly aviso = signal<string | null>(null);
  protected readonly error = signal<string | null>(null);

  protected readonly unidad = signal<EdicionUnidad>({ ...UNIDAD_VACIA });
  protected readonly unidadId = signal<number | null>(null);
  protected readonly chofer = signal<EdicionChofer>({ ...CHOFER_VACIO });
  protected readonly choferId = signal<number | null>(null);
  protected readonly contrasena = signal<{ nombre: string; telefono: string; contrasena: string } | null>(null);
  protected readonly inicio = signal<string | null>(null);
  protected readonly fin = signal<string | null>(null);
  protected readonly subiendo = signal(false);
  /** Foto elegida para un chofer nuevo: se sube al darlo de alta. */
  private readonly fotoPendiente = signal<File | null>(null);
  private readonly fotoPendienteUrl = signal<string | null>(null);
  private readonly fotoActual = signal<string | null>(null);
  protected readonly fotoVista = computed(() => this.fotoPendienteUrl() ?? this.fotoActual());

  constructor() {
    let vueltas = 0;
    const reloj = setInterval(() => {
      this.ahora.set(Date.now());
      if (this.ocupado() || this.chatEscribiendo()) return;
      vueltas++;
      if (vueltas % 3 !== 0) {
        // Con rol de turnos las ofertas duran segundos: los viajes y la fila se ven cada 5 s.
        if (this.vista() === 'viajes' && this.rol()) this.viajes.reload();
        return;
      }
      // Viajes: cada 15 s (la lista también, para saber quién está libre); el resto, cada minuto.
      if (this.vista() !== 'viajes' && this.vista() !== 'mapa' && vueltas % 12 !== 0) {
        // En otras secciones también se revisan los viajes cada 15 s, para que un SOS salga pronto.
        this.viajes.reload();
      } else {
        const r = this.rutaDe();
        if (r != null && (this.conSos(r) || this.viajes.value()?.activos.some((v) => v.id === r))) this.ruta.reload();
        this.viajes.reload();
        this.lista.reload();
        this.mapa.reload();
      }
    }, 5_000);
    inject(DestroyRef).onDestroy(() => clearInterval(reloj));
  }

  private empezar(): void {
    this.ocupado.set(true);
    this.aviso.set(null);
    this.error.set(null);
  }
  private fallo = (e: unknown) => {
    this.error.set(mensajeDeError(e));
    this.ocupado.set(false);
  };
  private recargar(): void {
    this.lista.reload();
    this.resumen.reload();
    this.unidades.reload();
    this.choferes.reload();
  }

  protected asignar(unidadId: number, valor: string | number): void {
    this.empezar();
    this.api.asignar(this.slug(), unidadId, valor === '' ? null : +valor).subscribe({
      next: () => {
        this.ocupado.set(false);
        this.aviso.set('Guardado. Queda en el historial.');
        this.recargar();
      },
      error: (e) => {
        this.fallo(e);
        this.resumen.reload();
      },
    });
  }

  /** Para no recargar mientras se escribe (el chat queda abierto). */
  private chatEscribiendo(): boolean {
    const a = document.activeElement;
    return !!a && a.tagName === 'INPUT' && !!a.closest('app-chat-viaje');
  }

  /** Choferes libres para el viaje: por su lugar en el rol o, sin rol, del más cercano al más lejano. */
  protected opcionesPara(v: ViajeTaxi): { id: number; texto: string }[] {
    const donde = new Map((this.mapa.value() ?? []).filter((t) => t.vigente).map((t) => [t.chofer.id, { lat: +t.lat, lng: +t.lng }]));
    const origen = v.origenLat != null && v.origenLng != null ? { lat: +v.origenLat, lng: +v.origenLng } : null;
    const lugares = new Map((this.rol()?.fila ?? []).map((l) => [l.chofer.id, l.lugar]));
    return this.libres().map((f) => {
      const lugar = lugares.get(f.chofer!.id);
      const p = donde.get(f.chofer!.id);
      const d = p && origen ? km(p, origen) : null;
      return {
        id: f.chofer!.id, d, lugar,
        texto: (lugar ? `${lugar}.º del rol · ` : '') + `Unidad ${f.unidad?.numero ?? '?'} · ${f.chofer!.nombre}` +
          (d != null ? ` · ${d.toFixed(1)} km (~${minutosEnTaxi(d)} min)` : p ? '' : ' · sin ubicación'),
      };
    }).sort((a, b) => (a.lugar ?? 1e9) - (b.lugar ?? 1e9) || (a.d ?? 1e9) - (b.d ?? 1e9));
  }

  protected minutos(iso: string): number {
    return minutosDesde(iso, this.ahora());
  }

  private alViajes = (vs: ViajesSitio) => {
    this.ocupado.set(false);
    this.viajes.set(vs);
    this.lista.reload();
  };

  protected asignarViaje(v: ViajeTaxi, choferId: string): void {
    if (!choferId) {
      this.error.set('Elige un chofer libre.');
      return;
    }
    this.empezar();
    this.api.asignarViaje(this.slug(), v.id, +choferId).subscribe({
      next: (vs) => {
        this.alViajes(vs);
        this.aviso.set(`Viaje ${v.folio} asignado. Al chofer le llega el aviso.`);
      },
      error: (e) => {
        this.fallo(e);
        this.viajes.reload();
      },
    });
  }
  protected readonly cuando = cuandoTexto;

  protected reservarViaje(v: ViajeTaxi, choferId: string): void {
    this.empezar();
    this.api.reservarViaje(this.slug(), v.id, choferId ? +choferId : null).subscribe({
      next: (vs) => {
        this.alViajes(vs);
        this.aviso.set(choferId ? `Chofer apartado para el viaje ${v.folio}. Le llega el aviso.` : `Viaje ${v.folio} sin chofer apartado.`);
      },
      error: (e) => {
        this.fallo(e);
        this.viajes.reload();
      },
    });
  }

  protected async cancelarViaje(v: ViajeTaxi): Promise<void> {
    const motivo = await this.dialogo.pedirTexto('El pasajero verá el motivo.', {
      titulo: `Cancelar el viaje ${v.folio}`, etiqueta: 'Motivo', multilinea: true, obligatorio: true,
      aceptar: 'Cancelar viaje', cancelar: 'No, regresar', peligro: true });
    if (!motivo) return;
    this.empezar();
    this.api.cancelarViaje(this.slug(), v.id, motivo.trim()).subscribe({
      next: (vs) => {
        this.alViajes(vs);
        this.aviso.set(`Viaje ${v.folio} cancelado.`);
      },
      error: this.fallo,
    });
  }
  protected escribirViaje(v: ViajeTaxi, texto: string): void {
    this.empezar();
    this.api.escribirViaje(this.slug(), v.id, texto).subscribe({ next: this.alViajes, error: this.fallo });
  }

  protected async accion(choferId: number, nombre: string, tipo: TipoMovimiento, motivo: string | null = null): Promise<void> {
    if (tipo === 'PERMISO' && motivo === null) {
      this.motivo.set('');
      this.permisoPara.set(choferId);
      return;
    }
    if (tipo === 'FALTA' && !(await this.dialogo.confirmar(`${nombre} quedará con falta el día de hoy.`,
      { titulo: 'Marcar falta', aceptar: 'Marcar falta', peligro: true }))) return;
    this.empezar();
    this.api.marcar(this.slug(), choferId, tipo, motivo).subscribe({
      next: (filas: FilaLista[]) => {
        this.ocupado.set(false);
        this.permisoPara.set(null);
        this.lista.set(filas);
        this.aviso.set(`${nombre}: ${textoAccion(tipo, undefined).toLowerCase()} registrado. Queda en el historial.`);
        if (tipo === 'LLEGADA') this.resumen.reload();
      },
      error: (e) => {
        this.fallo(e);
        this.lista.reload();
      },
    });
  }

  /** Número de la otra unidad de la que el chofer ya es titular (un chofer, una unidad). */
  protected titularDeOtra(choferId: number): string | null {
    const otra = (this.unidades.value() ?? []).find((u) => u.titular?.id === choferId && u.id !== this.unidadId());
    return otra ? otra.numero : null;
  }

  protected campoU<K extends keyof EdicionUnidad>(k: K, v: EdicionUnidad[K]): void {
    this.unidad.update((u) => ({ ...u, [k]: v }));
  }
  protected editarUnidad(u: UnidadTaxi): void {
    this.unidadId.set(u.id);
    this.unidad.set({ numero: u.numero, placas: u.placas, modelo: u.modelo, color: u.color, titularId: u.titular?.id ?? null, activa: u.activa });
  }
  protected nuevaUnidad(): void {
    this.unidadId.set(null);
    this.unidad.set({ ...UNIDAD_VACIA });
  }
  protected guardarUnidad(): void {
    if (!this.unidad().numero.trim()) {
      this.error.set('Escribe el número económico.');
      return;
    }
    this.empezar();
    const id = this.unidadId();
    (id ? this.api.editarUnidad(this.slug(), id, this.unidad()) : this.api.crearUnidad(this.slug(), this.unidad())).subscribe({
      next: (u) => {
        this.ocupado.set(false);
        this.aviso.set(`${etiquetaUnidad(u)} guardada.`);
        this.nuevaUnidad();
        this.recargar();
      },
      error: this.fallo,
    });
  }

  protected campoC<K extends keyof EdicionChofer>(k: K, v: EdicionChofer[K]): void {
    this.chofer.update((c) => ({ ...c, [k]: v }));
  }
  protected editarChofer(c: ChoferTaxi): void {
    this.choferId.set(c.id);
    this.chofer.set({ nombre: c.nombre, telefono: c.telefono, licencia: c.licencia, licenciaVence: c.licenciaVence, notas: c.notas, activo: c.activo });
    this.limpiarFotoPendiente();
    this.fotoActual.set(c.avatar);
  }
  protected nuevoChofer(): void {
    this.choferId.set(null);
    this.chofer.set({ ...CHOFER_VACIO });
    this.limpiarFotoPendiente();
    this.fotoActual.set(null);
  }
  private limpiarFotoPendiente(): void {
    const u = this.fotoPendienteUrl();
    if (u) URL.revokeObjectURL(u);
    this.fotoPendiente.set(null);
    this.fotoPendienteUrl.set(null);
  }

  /** Chofer existente: la foto se sube y guarda al momento. Nuevo: se sube al darlo de alta. */
  protected elegirFoto(evento: Event): void {
    const entrada = evento.target as HTMLInputElement;
    const archivo = entrada.files?.[0];
    entrada.value = '';
    if (!archivo) return;
    const id = this.choferId();
    if (!id) {
      this.limpiarFotoPendiente();
      this.fotoPendiente.set(archivo);
      this.fotoPendienteUrl.set(URL.createObjectURL(archivo));
      return;
    }
    void this.subirFoto(id, archivo);
  }
  private async subirFoto(id: number, archivo: File): Promise<void> {
    this.subiendo.set(true);
    this.error.set(null);
    try {
      const c = await this.api.subirFoto(this.slug(), id, archivo);
      if (this.choferId() === id) this.fotoActual.set(c.avatar);
      this.aviso.set(`Foto de ${c.nombre} guardada.`);
      this.recargar();
    } catch (e) {
      this.error.set(e instanceof Error ? e.message : mensajeDeError(e));
    } finally {
      this.subiendo.set(false);
    }
  }
  protected quitarFoto(): void {
    const id = this.choferId();
    if (!id) {
      this.limpiarFotoPendiente();
      return;
    }
    this.empezar();
    this.api.guardarFoto(this.slug(), id, null).subscribe({
      next: (c) => {
        this.ocupado.set(false);
        this.fotoActual.set(null);
        this.aviso.set(`Se quitó la foto de ${c.nombre}.`);
        this.recargar();
      },
      error: this.fallo,
    });
  }
  protected guardarChofer(): void {
    const c = this.chofer();
    if (!c.nombre.trim() || !c.telefono.trim()) {
      this.error.set('Escribe el nombre y el teléfono.');
      return;
    }
    this.empezar();
    const id = this.choferId();
    if (id) {
      this.api.editarChofer(this.slug(), id, c).subscribe({
        next: (x) => {
          this.ocupado.set(false);
          this.aviso.set(`${x.nombre} guardado. El cambio queda en el historial.`);
          this.nuevoChofer();
          this.recargar();
        },
        error: this.fallo,
      });
    } else {
      this.api.crearChofer(this.slug(), c).subscribe({
        next: (r) => {
          this.ocupado.set(false);
          this.contrasena.set({ nombre: r.chofer.nombre, telefono: r.chofer.telefono, contrasena: r.contrasena });
          const foto = this.fotoPendiente();
          this.nuevoChofer();
          this.recargar();
          if (foto) void this.subirFoto(r.chofer.id, foto);
        },
        error: this.fallo,
      });
    }
  }
  protected async nuevaContrasena(c: ChoferTaxi): Promise<void> {
    if (!(await this.dialogo.confirmar(`La contraseña anterior de ${c.nombre} deja de servir y se cierra su sesión en el celular.`,
      { titulo: 'Contraseña nueva', aceptar: 'Generar contraseña' }))) return;
    this.empezar();
    this.api.contrasenaChofer(this.slug(), c.id).subscribe({
      next: (r) => {
        this.ocupado.set(false);
        this.contrasena.set({ nombre: r.chofer.nombre, telefono: r.chofer.telefono, contrasena: r.contrasena });
      },
      error: this.fallo,
    });
  }

  /** Solo el administrador lo ve y lo cambia. */
  protected cambiarMapaPasajero(activo: boolean): void {
    this.empezar();
    this.api.mapaPasajero(this.slug(), activo).subscribe({
      next: (n) => {
        this.ocupado.set(false);
        this.resumen.set(n);
        this.aviso.set(activo ? 'Los pasajeros ya ven en el mapa los taxis libres de este sitio.' : 'El mapa de taxis libres quedó apagado para este sitio.');
      },
      error: this.fallo,
    });
  }

  protected cambiarRutaBase(activo: boolean): void {
    this.empezar();
    this.api.rutaBase(this.slug(), activo).subscribe({
      next: (n) => {
        this.ocupado.set(false);
        this.resumen.set(n);
        this.aviso.set(activo ? 'La base ya ve la ruta de los viajes.' : 'La ruta de los viajes la ven solo tú y el administrador.');
      },
      error: this.fallo,
    });
  }

  protected cambiarInvitados(activo: boolean): void {
    this.empezar();
    this.api.invitados(this.slug(), activo).subscribe({
      next: (n) => {
        this.ocupado.set(false);
        this.resumen.set(n);
        this.aviso.set(activo ? 'Ya se puede pedir taxi sin cuenta.' : 'Para pedir taxi se necesita una cuenta.');
      },
      error: this.fallo,
    });
  }

  protected cambiarNocturno(c: Partial<Nocturno>): void {
    this.nocturno.update((n) => ({ ...n, ...c }));
  }

  protected guardarNocturno(): void {
    this.empezar();
    this.api.configurarNocturno(this.slug(), this.nocturno()).subscribe({
      next: (r) => {
        this.ocupado.set(false);
        this.resumen.set(r);
        const n = r.nocturno;
        this.aviso.set(n.monto > 0 ? `Recargo nocturno: $${n.monto} por viaje, de ${n.inicio} a ${n.fin}.` : 'El sitio ya no cobra recargo nocturno.');
      },
      error: this.fallo,
    });
  }

  protected guardarRol(): void {
    const r = this.resumen.value();
    if (!r) return;
    this.empezar();
    this.api.configurarRol(this.slug(), this.rolActivo() ?? r.rolTurnos, this.rolSegundos() ?? r.rolSegundos).subscribe({
      next: (n) => {
        this.ocupado.set(false);
        this.resumen.set(n);
        this.rolActivo.set(null);
        this.rolSegundos.set(null);
        this.viajes.reload();
        this.aviso.set(n.rolTurnos ? `Rol de turnos activo: ${n.rolSegundos} segundos para contestar.` : 'Rol de turnos apagado.');
      },
      error: this.fallo,
    });
  }

  protected moverEnRol(choferId: number, lugar: number): void {
    this.empezar();
    this.api.moverEnRol(this.slug(), choferId, lugar).subscribe({
      next: this.alViajes,
      error: (e) => {
        this.fallo(e);
        this.viajes.reload();
      },
    });
  }

  protected guardarTurno(): void {
    const r = this.resumen.value();
    if (!r) return;
    this.empezar();
    this.api.turno(this.slug(), this.inicio() ?? r.turnoInicio, this.fin() ?? r.turnoFin).subscribe({
      next: (n) => {
        this.ocupado.set(false);
        this.resumen.set(n);
        this.aviso.set(`Turno guardado: ${n.turnoInicio} a ${n.turnoFin}.`);
      },
      error: this.fallo,
    });
  }
}
