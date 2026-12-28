import { acentoLegible } from '../color';
import { CurrencyPipe } from '@angular/common';
import { Component, DestroyRef, computed, inject, input, output, signal } from '@angular/core';
import { mensajeDeError } from '../admin/autorizacion';
import { Avatar } from '../compartido/avatar';
import { BotonAvisos } from '../cuenta/boton-avisos';
import { CalificarViaje } from './calificar-viaje';
import { ChatViaje } from './chat-viaje';
import { QuejasTaxi } from './quejas-taxi';
import { Marca, MapaViaje } from '../mapa/mapa-viaje';
import { RouterLink } from '@angular/router';
import { enlaceTelefono } from './contacto';
import {
  ESTADOS_VIAJE, PASOS_VIAJE, RAPIDOS_PASAJERO, ViajeTaxi, ViajesApi, activo, describirUnidad, minutosDesde, pasoDe,
  notaRecargo,
} from './viaje';
import { Dialogo } from '../compartido/dialogo';
import { BotonSos } from './boton-sos';
import { ubicacionRapida } from '../mapa/ubicacion';

const PASOS: Record<string, string> = {
  SOLICITADO: 'Pedido', ASIGNADO: 'Chofer asignado', LLEGO: 'Llegó', A_BORDO: 'A bordo', TERMINADO: 'Terminado',
};

/**
 * El viaje del pasajero: en qué va, quién lo recoge (foto, unidad y placas), mensajes con el chofer y
 * la base, y cancelar antes de subir. Se actualiza solo cada pocos segundos.
 */
@Component({
  selector: 'app-mi-viaje',
  imports: [CalificarViaje, QuejasTaxi, Avatar, ChatViaje, CurrencyPipe, BotonAvisos, MapaViaje, RouterLink, BotonSos],
  template: `
    @let v = viaje();
    <section class="viaje" [style.--sitio]="legible(v.color)" aria-live="polite">
      <header>
        <span class="chip" [class]="'chip ' + estados[v.estado].clase">{{ estados[v.estado].texto }}</span>
        <small>Viaje {{ v.folio }}@if (v.prueba) { · prueba }</small>
      </header>

      @if (v.estado === 'SOLICITADO') {
        <h2>Buscando un taxi para ti…</h2>
        <p class="nota">{{ v.sitio }} ya recibió tu viaje. Hace {{ minutos(v.creado) }} min.</p>
      } @else if (v.estado === 'CANCELADO') {
        <h2>Tu viaje se canceló</h2>
        @if (v.motivoCancelacion) { <p class="nota">Motivo: {{ v.motivoCancelacion }}</p> }
      } @else if (v.estado === 'TERMINADO') {
        <h2>¡Llegaste! Gracias por viajar con {{ v.sitio }}</h2>
        @if (v.cobrado != null) { <p class="nota">Total: {{ v.cobrado | currency: 'MXN' : 'symbol-narrow' : '1.0-0' }}</p> }
      }

      @if (v.chofer; as c) {
        <div class="chofer">
          <app-avatar class="foto" [avatar]="c.avatar" [nombre]="c.nombre" />
          <div>
            <strong>{{ c.nombre }}@if (v.promedioChofer; as p) { <span class="prom" [attr.aria-label]="p.promedio + ' de 5 en ' + p.total + ' viajes'">★ {{ p.promedio }}</span> }</strong>
            <span class="unidad">{{ unidad() }}</span>
            @if (v.estado === 'ASIGNADO') { <span class="nota">Va por ti · asignado hace {{ minutos(v.asignado!) }} min</span> }
            @if (v.estado === 'LLEGO') { <span class="llego">Ya está afuera. Busca la unidad {{ v.unidad?.numero }}.</span> }
          </div>
        </div>
        @if (v.etaMinutos != null && (v.estado === 'ASIGNADO' || v.estado === 'A_BORDO')) {
          <p class="eta" role="status">{{ v.estado === 'ASIGNADO' ? 'Llega en unos' : 'Llegas en unos' }} <b>{{ v.etaMinutos }} min</b>
            <small>· a {{ v.distanciaKm }} km</small></p>
        } @else if (!v.taxi && (v.estado === 'ASIGNADO' || v.estado === 'A_BORDO')) {
          <p class="nota">La ubicación del taxi aparecerá aquí cuando el celular del chofer la comparta.</p>
        }
      }
      @if (vivo() && marcas().length) {
        <app-mapa-viaje [marcas]="marcas()" alto="15rem" descripcion="Mapa con tu taxi, el punto de recogida y el destino" />
      }

      @if (paso() >= 0) {
        <ol class="pasos" aria-label="Avance del viaje">
          @for (p of pasos; track p; let i = $index) {
            <li [class.hecho]="i <= paso()" [class.actual]="i === paso()">{{ textos[p] }}</li>
          }
        </ol>
      }

      <dl class="ruta">
        <div><dt><i class="a" aria-hidden="true">A</i>Recoger en</dt><dd>{{ v.origen }}@if (v.origenReferencia) { · {{ v.origenReferencia }} }</dd></div>
        <div><dt><i class="b" aria-hidden="true">B</i>Destino</dt><dd>{{ v.destino }}@if (v.destinoReferencia) { · {{ v.destinoReferencia }} }</dd></div>
        @if (v.estimado != null && v.cobrado == null) {
          <div><dt>Aprox.</dt><dd>{{ v.estimado | currency: 'MXN' : 'symbol-narrow' : '1.0-0' }}@if (nota(v); as r) { <small>&ngsp;· {{ r }}</small> }</dd></div>
        } @else if (v.cobrado == null && v.recargo) {
          <div><dt>Precio</dt><dd>Tarifa del sitio {{ nota(v) }}</dd></div>
        }
      </dl>

      @if (vivo()) {
        <h3>Mensajes</h3>
        <app-chat-viaje [mensajes]="v.mensajes" yo="PASAJERO" [rapidos]="rapidos" [ocupado]="ocupado()"
                        [nombres]="{ PASAJERO: 'Tú', CHOFER: v.chofer?.nombre ?? 'Chofer', BASE: 'Base ' + v.sitio }"
                        vacio="Escríbele al chofer o a la base si necesitas algo." (enviar)="escribir($event)" />
        @if (!clave()) { <app-boton-avisos titulo="Recibe un aviso cuando tu taxi vaya en camino y cuando llegue." /> }
        @else { <p class="nota">Deja abierta esta página: sin cuenta no te llegan avisos cuando el taxi llegue.</p> }
      }
      @if (v.estado === 'TERMINADO' && v.chofer) {
        <app-calificar-viaje [viaje]="v" [clave]="clave()" (hecho)="actual.set($event)" />
        @if (!clave()) { <app-quejas-taxi [slug]="v.sitioSlug" [viajeId]="v.id" /> }
        @else { <p class="nota">Para mandar una queja con folio y recibir respuesta necesitas una cuenta.</p> }
      }
      @if (clave() && v.estado !== 'CANCELADO') {
        <p class="nota">Pediste sin cuenta. Si <a routerLink="/cuenta/registro" [queryParams]="{ volver: '/' + v.sitioSlug }">creas tu cuenta</a>
          con el mismo celular, este viaje queda en tu historial y cuenta para el programa de lealtad del sitio, si lo tiene.</p>
      }
      @if (error(); as e) { <p class="error" role="alert">{{ e }}</p> }

      @if (conChofer()) {
        <app-boton-sos quien="PASAJERO" [alerta]="v.sos" [ocupado]="ocupado()" (activar)="pedirAyuda()" (cancelar)="estoyBien()" />
      }

      <div class="acciones">
        @if (vivo()) {
          @if (v.telefonoBase) { <a class="btn-sec" [href]="telefono(v.telefonoBase)">Llamar a la base</a> }
          @if (v.estado !== 'A_BORDO') {
            <button type="button" class="btn-cancelar" (click)="cancelar()" [disabled]="ocupado()">Cancelar viaje</button>
          }
        } @else {
          <button type="button" class="btn-otro" (click)="otro.emit()">Pedir otro taxi</button>
        }
      </div>
    </section>
  `,
  styles: `
    .viaje { --sitio: #e8590c; background: var(--superficie, #fff); border: 1px solid var(--linea, #e5ddd2); border-radius: 1.1rem; padding: 1.15rem; display: grid; gap: .95rem;
      box-shadow: 0 1px 2px rgb(42 31 26 / .06), 0 6px 20px rgb(42 31 26 / .07); }
    header { display: flex; justify-content: space-between; align-items: center; gap: .5rem; }
    header small { color: var(--tinta-suave, #6b6259); }
    h2, h3 { margin: 0; font-family: var(--font-display); font-weight: 700; } h2 { font-size: 1.45rem; } h3 { font-size: 1.1rem; }
    .ruta i { display: inline-grid; place-items: center; width: 1.5rem; height: 1.5rem; margin-right: .5rem; border-radius: 50%; color: #fff; font-style: normal; font-weight: 700; font-size: .8rem; }
    .ruta i.a { background: #0e7c86; } .ruta i.b { background: #c92a60; }
    app-mapa-viaje { display: block; border-radius: .9rem; overflow: hidden; }
    .nota { margin: 0; color: var(--tinta-suave, #6b6259); font-size: .9rem; }
    .chip { font-size: .85rem; font-weight: 700; padding: .15rem .7rem; border-radius: 999px; }
    .chip.verde { background: #d3f9d8; color: #2b8a3e; } .chip.ambar { background: #fff3bf; color: #a35f00; }
    .chip.azul { background: #d0ebff; color: #1864ab; } .chip.rojo { background: #ffe3e3; color: #c92a2a; }
    .chip.gris { background: #e9ecef; color: #495057; }
    .chofer { display: flex; gap: .9rem; align-items: center; padding: .7rem; border-radius: .8rem;
      background: color-mix(in srgb, var(--sitio) 10%, transparent); }
    .chofer > div { display: grid; gap: .15rem; }
    .chofer strong { font-size: 1.15rem; }
    .foto { width: 4.5rem; height: 4.5rem; }
    .unidad { font-weight: 600; }
    .llego { font-weight: 700; color: #2b8a3e; }
    .eta { margin: 0; font-size: 1.05rem; } .eta b { font-family: var(--font-display); font-size: 1.9rem; line-height: 1; } .eta small { color: var(--tinta-suave, #6b6259); font-size: .85rem; margin-left: .3rem; }
    .pasos { list-style: none; margin: 0; padding: 0; display: grid; grid-template-columns: repeat(5, 1fr); gap: .25rem; font-size: .72rem; text-align: center; }
    .pasos li { padding-top: .45rem; border-top: 4px solid var(--linea, #e5ddd2); color: var(--tinta-suave, #6b6259); }
    .pasos li.hecho { border-color: var(--sitio); color: inherit; }
    .pasos li.actual { font-weight: 700; }
    .ruta { margin: 0; display: grid; gap: .35rem; }
    .ruta div { display: grid; grid-template-columns: 8.5rem 1fr; gap: .5rem; }
    .ruta dt { color: var(--tinta-suave, #6b6259); } .ruta dd { margin: 0; font-weight: 600; }
    .error { color: #c92a2a; margin: 0; }
    .acciones { display: flex; flex-wrap: wrap; gap: .5rem; }
    .acciones > * { flex: 1 1 10rem; text-align: center; font: inherit; font-weight: 700; padding: .7rem 1rem; border-radius: 999px; cursor: pointer; text-decoration: none; }
    .prom { margin-left: .4rem; color: #b36b00; white-space: nowrap; }
    .btn-sec { border: 1px solid var(--linea); color: inherit; background: var(--superficie); }
    .btn-cancelar { border: 1px solid #f3c4c4; color: #c92a2a; background: var(--superficie); }
    .btn-otro { border: 0; background: var(--sitio); color: #fff; }
  `,
})
export class MiViaje {
  protected readonly legible = acentoLegible;
  readonly inicial = input.required<ViajeTaxi>();
  /** Clave del viaje si se pidió sin cuenta. */
  readonly clave = input<string | null>(null);
  /** El pasajero quiere pedir otro (el viaje ya terminó o se canceló). */
  readonly otro = output<void>();

  private readonly dialogo = inject(Dialogo);
  private readonly api = inject(ViajesApi);
  protected readonly actual = signal<ViajeTaxi | null>(null);
  protected readonly viaje = computed(() => this.actual() ?? this.inicial());
  protected readonly vivo = computed(() => activo(this.viaje().estado));
  /** Con chofer y sin terminar: se puede pedir ayuda con el SOS. */
  protected readonly conChofer = computed(() => ['ASIGNADO', 'LLEGO', 'A_BORDO'].includes(this.viaje().estado));
  protected readonly paso = computed(() => pasoDe(this.viaje().estado));
  protected readonly unidad = computed(() => describirUnidad(this.viaje().unidad));
  /** El taxi (si comparte ubicación), el punto de recogida y el destino (si se marcaron). */
  protected readonly marcas = computed<Marca[]>(() => {
    const v = this.viaje();
    const m: Marca[] = [];
    if (v.origenLat != null && v.origenLng != null && v.estado !== 'A_BORDO') {
      m.push({ id: 'origen', tipo: 'origen', lat: +v.origenLat, lng: +v.origenLng, etiqueta: 'Te recoge aquí' });
    }
    if (v.destinoLat != null && v.destinoLng != null) {
      m.push({ id: 'destino', tipo: 'destino', lat: +v.destinoLat, lng: +v.destinoLng, etiqueta: 'Destino' });
    }
    if (v.taxi) {
      m.push({ id: 'taxi', tipo: 'taxi', lat: +v.taxi.lat, lng: +v.taxi.lng, etiqueta: v.unidad?.numero, color: v.color });
    }
    return m;
  });
  protected readonly ahora = signal(Date.now());
  protected readonly ocupado = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly estados = ESTADOS_VIAJE;
  protected readonly pasos = PASOS_VIAJE;
  protected readonly textos = PASOS;
  protected readonly rapidos = RAPIDOS_PASAJERO;
  protected readonly telefono = enlaceTelefono;
  protected readonly nota = notaRecargo;

  constructor() {
    // Cada 6 s se pregunta en qué va (mientras el viaje siga vivo).
    const reloj = setInterval(() => {
      this.ahora.set(Date.now());
      if (this.vivo() && !this.ocupado()) {
        this.ver().subscribe({ next: (v) => this.actual.set(v), error: () => undefined });
      }
    }, 6_000);
    inject(DestroyRef).onDestroy(() => clearInterval(reloj));
  }

  protected minutos(iso: string): number {
    return minutosDesde(iso, this.ahora());
  }

  protected escribir(texto: string): void {
    const k = this.clave();
    this.hacer(k ? this.api.escribirSinCuenta(k, texto) : this.api.escribir(this.viaje().id, texto));
  }

  protected async cancelar(): Promise<void> {
    const motivo = await this.dialogo.pedirTexto('Si quieres, dinos por qué cancelas.', {
      titulo: '¿Cancelar tu taxi?', etiqueta: 'Motivo (opcional)', multilinea: true,
      aceptar: 'Cancelar taxi', cancelar: 'No, regresar', peligro: true });
    if (motivo === null) return;
    const k = this.clave();
    this.hacer(k ? this.api.cancelarSinCuenta(k, motivo || null) : this.api.cancelar(this.viaje().id, motivo || null));
  }

  /** Manda la alerta al momento y, si el celular da su ubicación pronto, la agrega. */
  protected pedirAyuda(): void {
    const k = this.clave();
    const id = this.viaje().id;
    this.hacer(k ? this.api.sosSinCuenta(k, null) : this.api.sos(id, null));
    void ubicacionRapida().then((p) => {
      if (!p) return;
      (k ? this.api.sosSinCuenta(k, p) : this.api.sos(id, p)).subscribe({ next: (v) => this.actual.set(v), error: () => undefined });
    });
  }

  protected estoyBien(): void {
    const k = this.clave();
    this.hacer(k ? this.api.cancelarSosSinCuenta(k) : this.api.cancelarSos(this.viaje().id));
  }

  private ver() {
    const k = this.clave();
    return k ? this.api.verSinCuenta(k) : this.api.ver(this.viaje().id);
  }

  private hacer(peticion: ReturnType<ViajesApi['ver']>): void {
    this.ocupado.set(true);
    this.error.set(null);
    peticion.subscribe({
      next: (v) => {
        this.ocupado.set(false);
        this.actual.set(v);
      },
      error: (e) => {
        this.ocupado.set(false);
        this.error.set(mensajeDeError(e));
      },
    });
  }
}
