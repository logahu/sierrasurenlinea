import { Component, DestroyRef, computed, inject, linkedSignal, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { AdminApi } from '../admin.api';
import { AgendaPanel, BloqueoAgenda, CitaAgenda, EstadoPedido, Profesional } from '../admin.model';
import { PantallasTv } from '../pantallas-tv';
import { mensajeDeError } from '../autorizacion';
import { PedidosService } from '../pedidos';
import { SesionService } from '../sesion';
import { Avatar } from '../../compartido/avatar';
import { telefonoLegible } from '../usuarios/usuarios-filtros';
import { NuevaCita } from './nueva-cita';
import { Carril, VISTAS, Vista, carriles, mismoMes, moverVista, rangoDeVista, tituloDeMes, tituloDeRango } from './vistas-agenda';

const CLAVE_VISTA = 'ssl:agenda-vista';

function vistaGuardada(): Vista {
  try {
    const v = localStorage.getItem(CLAVE_VISTA);
    return v === 'tres' || v === 'semana' || v === 'mes' ? v : 'dia';
  } catch {
    return 'dia';
  }
}

/** 2026-11-18 de una fecha local. */
export function fechaLocal(d: Date): string {
  const p = (n: number) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}`;
}

export function sumarDias(fecha: string, dias: number): string {
  const [a, m, d] = fecha.split('-').map(Number);
  return fechaLocal(new Date(a, m - 1, d + dias));
}

/** «Lunes 18 de noviembre» (con «Hoy» y «Mañana»). */
export function nombreDelDia(fecha: string, hoy = fechaLocal(new Date())): string {
  if (fecha === hoy) return 'Hoy';
  if (fecha === sumarDias(hoy, 1)) return 'Mañana';
  const [a, m, d] = fecha.split('-').map(Number);
  const t = new Date(a, m - 1, d).toLocaleDateString('es-MX', { weekday: 'long', day: 'numeric', month: 'long' });
  return t.charAt(0).toUpperCase() + t.slice(1);
}

/** «Martes 17 de noviembre», siempre con la fecha. */
export function fechaCompleta(fecha: string): string {
  const [a, m, d] = fecha.split('-').map(Number);
  const t = new Date(a, m - 1, d).toLocaleDateString('es-MX', { weekday: 'long', day: 'numeric', month: 'long' });
  return t.charAt(0).toUpperCase() + t.slice(1);
}

/** «10:00» de «2026-11-18T10:00:00». */
export function hora(iso: string): string {
  return iso.slice(11, 16);
}

/** Minutos desde la medianoche: «10:30» → 630 (también acepta la fecha completa). */
export function minutos(h: string): number {
  const t = h.length > 5 ? hora(h) : h;
  const [hh, mm] = t.split(':').map(Number);
  return hh * 60 + mm;
}

/** Citas agrupadas por día (en orden), incluidos los días sin citas del rango. */
export function citasPorDia(citas: CitaAgenda[], desde: string, dias: number): { fecha: string; citas: CitaAgenda[] }[] {
  const r: { fecha: string; citas: CitaAgenda[] }[] = [];
  for (let i = 0; i < dias; i++) {
    const f = sumarDias(desde, i);
    r.push({ fecha: f, citas: citas.filter((c) => c.inicio.slice(0, 10) === f) });
  }
  return r;
}

/** 1 = lunes … 7 = domingo, como el horario de citas. */
export function diaDeLaSemana(fecha: string): number {
  const [a, m, d] = fecha.split('-').map(Number);
  return ((new Date(a, m - 1, d).getDay() + 6) % 7) + 1;
}

/**
 * Horas que abarca el tablero de un día: las del horario de citas, estiradas para que quepa
 * cualquier cita fuera de él. `abierto` dice si ese día hay horario.
 */
export function rangoDelDia(
  fecha: string,
  horario: AgendaPanel['horario'],
  citas: CitaAgenda[],
): { abre: number; cierra: number; abierto: boolean } {
  const turno = horario?.[String(diaDeLaSemana(fecha))] ?? null;
  let abre = turno ? minutos(turno[0]) : 10 * 60;
  let cierra = turno ? minutos(turno[1]) : 19 * 60;
  for (const c of citas) {
    abre = Math.min(abre, minutos(c.inicio));
    cierra = Math.max(cierra, minutos(c.fin));
  }
  // A horas cerradas, para que la rejilla empiece y termine en punto.
  return { abre: Math.floor(abre / 60) * 60, cierra: Math.ceil(cierra / 60) * 60, abierto: !!turno };
}

/**
 * Inicios de los huecos libres de una persona: cada bloque del horario que no choca con
 * ninguna de sus citas y que aún no pasa (si `ahora` no es null).
 */
export function huecosLibres(citas: CitaAgenda[], abre: number, cierra: number, paso: number, ahora: number | null): number[] {
  const ocupadas = citas.map((c) => [minutos(c.inicio), minutos(c.fin)] as const);
  const r: number[] = [];
  for (let t = abre; t + paso <= cierra; t += paso) {
    if (ahora !== null && t < ahora) continue;
    if (!ocupadas.some(([i, f]) => t < f && t + paso > i)) r.push(t);
  }
  return r;
}

/** Un tramo sin servicio dentro de un día, en minutos desde la medianoche. */
export interface FranjaSinServicio {
  desde: number;
  hasta: number;
  motivo: string | null;
  /** Aplica a todo el negocio (no solo a una persona). */
  deTodos: boolean;
}

/**
 * Tramos sin servicio de una fecha para una persona (null = solo los de todo el negocio),
 * recortados a ese día.
 */
export function franjasSinServicio(bloqueos: BloqueoAgenda[] | undefined, fecha: string, persona: number | null): FranjaSinServicio[] {
  const dia = `${fecha}T00:00:00`;
  const sig = `${sumarDias(fecha, 1)}T00:00:00`;
  return (bloqueos ?? [])
    .filter((b) => (b.empleadoId === null || b.empleadoId === persona) && b.inicio < sig && b.fin > dia)
    .map((b) => ({
      desde: b.inicio <= dia ? 0 : minutos(b.inicio),
      hasta: b.fin >= sig ? 24 * 60 : minutos(b.fin),
      motivo: b.motivo,
      deTodos: b.empleadoId === null,
    }));
}

/** «Sin servicio · Vacaciones», «Sin servicio de 12:00 a 14:00 · Ana». */
export function textoBloqueo(b: BloqueoAgenda, fecha?: string): string {
  const todoElDia = (!fecha || b.inicio <= `${fecha}T00:00:00`) && (!fecha || b.fin >= `${sumarDias(fecha, 1)}T00:00:00`);
  const horas = todoElDia ? '' : ` de ${b.inicio.slice(0, 10) === fecha || !fecha ? hora(b.inicio) : '00:00'} a ${b.fin.slice(0, 10) === fecha || !fecha ? hora(b.fin) : '24:00'}`;
  return `Sin servicio${horas}${b.empleadoNombre ? ' · ' + b.empleadoNombre : ''}${b.motivo ? ' · ' + b.motivo : ''}`;
}

/** «Ana María» → «AM». */
export function iniciales(nombre: string): string {
  const p = nombre.trim().split(/\s+/).filter(Boolean);
  return ((p[0]?.[0] ?? '') + (p[1]?.[0] ?? '')).toUpperCase() || '?';
}

/** Número de color (0…5) de una categoría según su lugar en el negocio; -1 si no se sabe. */
export function colorDeCategoria(categoria: string | null | undefined, categorias: string[] | undefined): number {
  if (!categoria) return -1;
  const i = (categorias ?? []).indexOf(categoria);
  return i < 0 ? -1 : i % COLORES_CATEGORIA;
}

/** Botón del siguiente paso de una cita. */
export function siguientePasoCita(estado: EstadoPedido): { estado: EstadoPedido; texto: string } | null {
  switch (estado) {
    case 'NUEVO': return { estado: 'ACEPTADO', texto: 'Confirmar cita' };
    case 'ACEPTADO': return { estado: 'EN_CAMINO', texto: 'Llegó el cliente' };
    case 'EN_CAMINO': return { estado: 'ENTREGADO', texto: 'Marcar realizada' };
    default: return null;
  }
}

const COLORES_CATEGORIA = 6;
const COLORES_PERSONA = 6;
/** Alto en píxeles de una hora en el tablero. */
const HORA_PX = 64;

const ESTADO: Record<EstadoPedido, string> = {
  POR_PAGAR: 'Esperando anticipo', NUEVO: 'Por confirmar', ACEPTADO: 'Confirmada', EN_CAMINO: 'En atención', ENTREGADO: 'Realizada', CANCELADO: 'Cancelada',
};

interface Columna {
  /** null = citas sin persona asignada. */
  id: number | null;
  nombre: string;
  especialidades: string | null;
  color: number;
  avatar: string | null;
  citas: CitaAgenda[];
  libres: number[];
  /** Tramos sin servicio de esa persona (o de todo el negocio). */
  franjas: FranjaSinServicio[];
}

/** Los números de arriba en la vista Día. Las canceladas no cuentan. */
export function indicadoresDelDia(columnas: { citas: Pick<CitaAgenda, 'estado'>[]; libres: number[] }[]) {
  const citas = columnas.flatMap((c) => c.citas).filter((c) => c.estado !== 'CANCELADO');
  return {
    citas: citas.length,
    porConfirmar: citas.filter((c) => c.estado === 'NUEVO').length,
    realizadas: citas.filter((c) => c.estado === 'ENTREGADO').length,
    libres: columnas.reduce((s, c) => s + c.libres.length, 0),
  };
}

/** Lo que contestó el cliente a su recordatorio, para marcar la cita. */
export interface RespuestaCliente {
  icono: string;
  corto: string;
  texto: string;
}

export function respuestaCliente(c: Pick<CitaAgenda, 'respuestaCliente' | 'estado'>): RespuestaCliente | null {
  if (c.estado === 'CANCELADO' || c.estado === 'ENTREGADO') return null;
  switch (c.respuestaCliente) {
    case 'CONFIRMADA':
      return { icono: '👍', corto: 'Confirmó', texto: 'El cliente confirmó que viene (recordatorio de WhatsApp).' };
    case 'CAMBIO':
      return { icono: '🔁', corto: 'Cambió', texto: 'El cliente cambió el horario desde su recordatorio; quedó confirmada.' };
    default:
      return null;
  }
}

/**
 * Agenda de citas. Vista Día: un tablero con una columna por persona (en el celular, una a la
 * vez). Vista Semana: la lista por día. El encargado ve las de todos; el empleado, solo las suyas.
 */
@Component({
  selector: 'app-agenda-page',
  imports: [RouterLink, Avatar, NuevaCita, PantallasTv],
  template: `
    <header class="cabecera">
      <div>
        <h1>{{ sesion.esEmpleado() ? 'Mi agenda' : 'Agenda' }}</h1>
        <p class="ayuda">{{ sesion.esEmpleado() ? 'Toca una cita para ver sus datos.' : 'Toca una cita para confirmarla, cambiarla de horario o escribirle al cliente.' }}</p>
      </div>
      @if (datos(); as a) {
        @if (!a.soloMias) { <a class="btn secundario" [routerLink]="['/admin/negocios', a.negocioSlug, 'equipo']" fragment="sin-servicio">Días y horas sin servicio</a> }
      }
    </header>

    @if (sesion.esDueno()) {
      <label class="negocio">Negocio
        <select (change)="negocio.set($any($event.target).value)">
          @for (n of negociosConCitas(); track n.slug) {
            <option [value]="n.slug" [selected]="n.slug === negocio()">{{ n.nombre }}{{ n.agendaActiva ? '' : ' (agenda apagada)' }}</option>
          }
        </select>
      </label>
    }

    @if (negocio() && !sesion.esEmpleado()) { <app-pantallas-tv [slug]="negocio()" modulo="agenda" /> }

    @if (vista() === 'dia' && datos()) {
      <dl class="indicadores">
        <div><dt>{{ enHoy() ? 'Citas de hoy' : 'Citas del día' }}</dt><dd>{{ indicadores().citas }}</dd></div>
        <div [class.atender]="indicadores().porConfirmar"><dt>Por confirmar</dt><dd>{{ indicadores().porConfirmar }}</dd></div>
        <div><dt>Realizadas</dt><dd>{{ indicadores().realizadas }}</dd></div>
        <div class="libres"><dt>Espacios libres</dt><dd>{{ indicadores().libres }}</dd></div>
      </dl>
    }

    <div class="controles">
      <div class="navegacion">
        <button type="button" class="btn secundario" (click)="mover(-1)" aria-label="Antes">‹</button>
        <button type="button" class="btn secundario" (click)="desde.set(hoy())" [disabled]="enHoy()">Hoy</button>
        <button type="button" class="btn secundario" (click)="mover(1)" aria-label="Después">›</button>
        <strong class="fecha">{{ titulo() }}</strong>
      </div>
      <div class="vista" role="group" aria-label="Vista">
        @for (v of vistas; track v.id) {
          <button type="button" [class.elegida]="vista() === v.id" [attr.aria-pressed]="vista() === v.id" (click)="elegirVista(v.id)">{{ v.nombre }}</button>
        }
      </div>
    </div>

    @if (datos(); as a) {
      @if (!a.soloMias && a.profesionales.length) {
        @if (capturando()) {
          <app-nueva-cita [slug]="a.negocioSlug" [profesionales]="a.profesionales" [hoy]="hoy()" [dia]="desde()"
                          (creada)="citaCreada($event)" (cerrar)="capturando.set(false)" />
        } @else {
          <p><button type="button" class="btn primario" (click)="abierta.set(null); capturando.set(true)">＋ Nueva cita</button></p>
        }
      }
    }

    @if (error(); as e) { <p class="error" role="alert">{{ e }} <button type="button" class="btn secundario" (click)="agenda.reload()">Reintentar</button></p> }

    @if (datos(); as a) {
      @if (!a.soloMias && !a.profesionales.length) {
        <p class="aviso-agenda">
          Aún no hay quién atienda citas. Agrega empleados (o marca que el encargado atiende) en
          <a [routerLink]="['/admin/negocios', a.negocioSlug, 'equipo']">Equipo y agenda</a>.
        </p>
      }

      @if (porReprogramar() && !a.soloMias) {
        <p class="aviso-reprogramar">⚠ {{ porReprogramar() === 1 ? 'Una cita quedó' : porReprogramar() + ' citas quedaron' }} en horario sin servicio.
          Ábrela para avisar al cliente y cambiarle el horario.</p>
      }
      @if (vista() === 'dia') {
        @if (leyenda().length) {
          <ul class="leyenda" aria-label="Colores">
            @for (l of leyenda(); track l.nombre) { <li><i [class]="'c' + l.color"></i>{{ l.nombre }}</li> }
            <li class="sep"><i class="e-NUEVO"></i>Por confirmar</li>
            <li><i class="e-ACEPTADO"></i>Confirmada</li>
            <li><i class="e-ENTREGADO"></i>Realizada</li>
          </ul>
        }
        @if (!rango().abierto) { <p class="ayuda cerrado-hoy">Este día no hay horario de citas.</p> }
        @if (cierreDelDia(); as motivo) { <p class="sin-servicio-dia">⛔ Sin servicio todo el día · {{ motivo }}</p> }

        <!-- En el celular: una persona a la vez. -->
        @if (columnas().length > 1) {
          <div class="personas" role="tablist" aria-label="Persona">
            @for (col of columnas(); track col.id) {
              <button type="button" role="tab" [attr.aria-selected]="col.id === enCelular()" [class.elegida]="col.id === enCelular()"
                      (click)="enCelular.set(col.id)">
                <app-avatar class="avatar" [avatar]="col.avatar" [nombre]="col.nombre" />
                <span class="nombre">{{ col.nombre }}</span>
                <small>{{ col.citas.length }}</small>
              </button>
            }
          </div>
        }

        <div class="tablero" [style.--columnas]="columnas().length || 1">
          <div class="fila cabezas">
          <div class="esquina"></div>
          @for (col of columnas(); track col.id) {
            <div class="cabeza" [class.en-celular]="col.id === enCelular()">
              <app-avatar class="avatar" [avatar]="col.avatar" [nombre]="col.nombre" />
              <strong>{{ col.nombre }}</strong>
              <small>{{ col.especialidades ? col.especialidades + ' · ' : '' }}{{ col.citas.length }} {{ col.citas.length === 1 ? 'cita' : 'citas' }}</small>
            </div>
          }
          </div>

          <div class="fila cuerpo">
          <div class="horas" [style.height.px]="altoTablero()">
            @for (h of horasDelDia(); track h) { <span [style.top.px]="(h - rango().abre) / 60 * HORA_PX">{{ hhmm(h) }}</span> }
          </div>
          @for (col of columnas(); track col.id) {
            <div class="columna" [class.en-celular]="col.id === enCelular()" [style.height.px]="altoTablero()">
              @for (f of col.franjas; track f.desde) {
                <span class="franja-bloqueo" [style.top.px]="y(f.desde)" [style.height.px]="(f.hasta - f.desde) / 60 * HORA_PX - 4">
                  Sin servicio{{ f.motivo ? ' · ' + f.motivo : '' }}
                </span>
              }
              @for (t of col.libres; track t) {
                <span class="libre" [style.top.px]="y(t)" [style.height.px]="paso() / 60 * HORA_PX - 4">Libre · {{ hhmm(t) }}</span>
              }
              @for (c of col.citas; track c.pedidoId) {
                <button type="button" [class]="'cita c' + color(c) + ' e-' + c.estado" [class.abierta]="abierta()?.pedidoId === c.pedidoId" [class.sin-servicio]="c.sinServicio"
                        [style.top.px]="y(minutos(c.inicio))" [style.height.px]="alto(c)" (click)="abrir(c)">
                  <strong>@if (c.sinServicio) { <span class="reprogramar" title="En horario sin servicio: reprogramar">⚠ </span> }{{ c.clienteNombre }}</strong>
                  <span class="servicios">{{ c.servicios.join(' · ') }}</span>
                  <span class="horario">{{ hora(c.inicio) }} – {{ hora(c.fin) }}</span>
                  @if (c.estado === 'NUEVO') { <span class="marca">Nueva</span> }
                  @if (respuesta(c); as r) { <span class="marca respuesta" [title]="r.texto">{{ r.icono }}</span> }
                  @if (c.estado === 'ENTREGADO') { <span class="marca hecha" aria-label="Realizada">✓</span> }
                  @if (c.prueba) { <span class="marca prueba">🧪</span> }
                </button>
              }
            </div>
          }
          @if (lineaAhora() !== null) { <div class="ahora" [style.top.px]="lineaAhora()" aria-hidden="true"></div> }
          </div>
        </div>

        @if (!columnas().length) { <p class="ayuda">{{ agenda.isLoading() ? 'Cargando…' : 'Sin citas este día.' }}</p> }
      } @else {
        @if (!a.soloMias && a.profesionales.length > 1) {
          <div class="chips" role="group" aria-label="Filtrar por persona">
            <button type="button" class="chip" [class.elegido]="persona() === null" (click)="persona.set(null)">Todos <b>{{ a.citas.length }}</b></button>
            @for (p of a.profesionales; track p.id) {
              <button type="button" class="chip" [class.elegido]="persona() === p.id" (click)="persona.set(p.id)">
                {{ p.nombre }} <b>{{ cuantas(a, p.id) }}</b>
              </button>
            }
          </div>
        }
        @if (vista() === 'tres') {
          <div class="tablero tres" style="--columnas: 3">
            <div class="fila cabezas">
              <div class="esquina"></div>
              @for (d of tresDias(); track d.fecha) {
                <button type="button" class="cabeza dia-cabeza" [class.hoy]="d.fecha === hoy()" (click)="irAlDia(d.fecha)" [attr.aria-label]="'Ver el ' + fechaCompleta(d.fecha)">
                  <strong>{{ nombreCorto(d.fecha) }}</strong>
                  <small>{{ d.citas.length ? d.citas.length + (d.citas.length === 1 ? ' cita' : ' citas') : d.abierto ? 'sin citas' : 'cerrado' }}</small>
                </button>
              }
            </div>
            <div class="fila cuerpo">
              <div class="horas" [style.height.px]="altoTablero()">
                @for (h of horasDelDia(); track h) { <span [style.top.px]="(h - rango().abre) / 60 * HORA_PX">{{ hhmm(h) }}</span> }
              </div>
              @for (d of tresDias(); track d.fecha) {
                <div class="columna" [class.cerrada]="!d.abierto" [style.height.px]="altoTablero()">
                  @for (f of d.franjas; track f.desde) {
                    <span class="franja-bloqueo" [style.top.px]="y(f.desde)" [style.height.px]="(f.hasta - f.desde) / 60 * HORA_PX - 4">
                      Sin servicio{{ f.motivo ? ' · ' + f.motivo : '' }}
                    </span>
                  }
                  @for (c of d.citas; track c.pedidoId) {
                    <button type="button" [class]="'cita compacta c' + color(c) + ' e-' + c.estado" [class.abierta]="abierta()?.pedidoId === c.pedidoId"
                            [class.corta]="minutos(c.fin) - minutos(c.inicio) < 30"
                            [class.sin-servicio]="c.sinServicio" [style.top.px]="y(minutos(c.inicio))" [style.height.px]="alto(c)"
                            [style.left]="izquierda(d.carriles, c)" [style.width]="ancho(d.carriles, c)" (click)="abrir(c)"
                            [attr.aria-label]="hora(c.inicio) + ' ' + c.clienteNombre + (c.empleadoNombre ? ' con ' + c.empleadoNombre : '')">
                      <strong>{{ c.clienteNombre }}</strong>
                      <span class="horario">{{ hora(c.inicio) }}@if (!a.soloMias && a.profesionales.length > 1 && c.empleadoNombre) { · {{ iniciales(c.empleadoNombre) }} }</span>
                      @if (respuesta(c); as r) { <span class="marca respuesta" [title]="r.texto">{{ r.icono }}</span> }
                    </button>
                  }
                  @if (d.fecha === hoy() && lineaAhora() !== null) { <div class="ahora en-columna" [style.top.px]="lineaAhora()" aria-hidden="true"></div> }
                </div>
              }
            </div>
          </div>
        } @else if (vista() === 'mes') {
          <div class="mes" role="grid" [attr.aria-label]="titulo()">
            <div class="mes-semana cabezas-mes" role="row">
              @for (n of ['Lun', 'Mar', 'Mié', 'Jue', 'Vie', 'Sáb', 'Dom']; track n) { <span role="columnheader">{{ n }}</span> }
            </div>
            @for (s of semanasDelMes(); track s[0].fecha) {
              <div class="mes-semana" role="row">
                @for (d of s; track d.fecha) {
                  <button type="button" role="gridcell" class="mes-dia" [class.fuera]="!d.enMes" [class.hoy]="d.fecha === hoy()"
                          [class.cerrado]="!d.abierto || d.sinServicio" (click)="irAlDia(d.fecha)"
                          [attr.aria-label]="fechaCompleta(d.fecha) + ': ' + (d.citas.length ? d.citas.length + ' citas' : 'sin citas')">
                    <span class="numero">{{ +d.fecha.slice(8) }}</span>
                    @if (d.citas.length) { <b class="cuantas">{{ d.citas.length }}</b> }
                    <span class="chips-mes">
                      @for (c of d.citas.slice(0, 3); track c.pedidoId) {
                        <span [class]="'chip-cita c' + color(c) + ' e-' + c.estado">{{ hora(c.inicio) }} {{ primerNombre(c.clienteNombre) }}</span>
                      }
                      @if (d.citas.length > 3) { <span class="mas">+{{ d.citas.length - 3 }} más</span> }
                    </span>
                    @if (d.sinServicio && d.abierto) { <span class="motivo">⛔ {{ d.sinServicio }}</span> }
                  </button>
                }
              </div>
            }
          </div>
          <p class="ayuda">Toca un día para verlo completo.</p>
        } @else {
        @for (g of grupos(); track g.fecha) {
          <h2 class="dia">{{ nombreDia(g.fecha) }} <small>· {{ g.citas.length ? g.citas.length + (g.citas.length === 1 ? ' cita' : ' citas') : 'sin citas' }}</small></h2>
          @for (b of bloqueosDelDia(g.fecha); track b.id) { <p class="bloqueo-dia">⛔ {{ textoBloqueo(b, g.fecha) }}</p> }
          <ul class="citas">
            @for (c of g.citas; track c.pedidoId) {
              <li>
                <button type="button" [class]="'renglon c' + color(c) + ' e-' + c.estado" (click)="abrir(c)">
                  <span class="hora"><strong>{{ hora(c.inicio) }}</strong><small>a {{ hora(c.fin) }}</small></span>
                  <span class="info">
                    <strong>{{ c.clienteNombre }}</strong>
                    <span>{{ c.servicios.join(' · ') }}</span>
                    @if (!a.soloMias && c.empleadoNombre) { <span class="con">con {{ c.empleadoNombre }}</span> }
                  </span>
                  <span class="estado">@if (c.sinServicio) { <b class="reprogramar">⚠ Reprogramar</b> }@if (respuesta(c); as r) { <b class="respuesta">{{ r.icono }} {{ r.corto }}</b> } {{ estado(c.estado) }}</span>
                </button>
              </li>
            }
          </ul>
        }
        }
      }
    } @else {
      <p class="ayuda">{{ agenda.isLoading() ? 'Cargando…' : '' }}</p>
    }

    @if (abierta(); as c) {
      <div class="fondo-ficha" (click)="abierta.set(null)" aria-hidden="true"></div>
      <aside class="ficha" role="dialog" aria-label="Detalle de la cita">
        <button type="button" class="cerrar" (click)="abierta.set(null)" aria-label="Cerrar">×</button>
        <span class="franja" [class]="'franja c' + color(c)"></span>
        <h2>{{ c.clienteNombre }} @if (c.prueba) { <span class="etiqueta-prueba">🧪 PRUEBA</span> }</h2>
        <p class="servicios">{{ c.servicios.join(' · ') }}</p>
        <p>{{ nombreDia(c.inicio.slice(0, 10)) }}, {{ hora(c.inicio) }} a {{ hora(c.fin) }}@if (c.empleadoNombre) { · con {{ c.empleadoNombre }} }</p>
        @if (c.notas) { <p class="notas">📝 {{ c.notas }}</p> }
        @if (c.sinServicio) {
          <p class="aviso-reprogramar">⚠ Esta cita quedó en un horario sin servicio.
            @if (!sesion.esEmpleado()) { Avísale al cliente y cámbiala de día u hora. } @else { El encargado le avisará al cliente. }</p>
        }
        <p class="estado-ficha" [class]="'estado-ficha e-' + c.estado">● {{ estado(c.estado) }} · Pedido {{ c.folio }}</p>
        @if (respuesta(c); as r) { <p class="respuesta-ficha">{{ r.icono }} {{ r.texto }}</p> }
        <div class="botones">
          <a class="btn wa" [href]="c.sinServicio && !sesion.esEmpleado() ? avisoWhatsapp(c) : 'https://wa.me/52' + c.clienteTelefono" target="_blank" rel="noopener">{{ c.sinServicio && !sesion.esEmpleado() ? 'Avisar por WhatsApp' : 'WhatsApp' }}</a>
          <a class="btn secundario" [href]="'tel:' + c.clienteTelefono" [attr.aria-label]="'Llamar al ' + tel(c.clienteTelefono)">Llamar</a>
        </div>
        @if (!sesion.esEmpleado()) {
          @if (pasoDe(c); as paso) {
            <button type="button" class="btn primario siguiente" [disabled]="guardando()" (click)="avanzar(c, paso.estado)">{{ paso.texto }}</button>
          }
          @if (c.estado !== 'ENTREGADO') {
            @if (!moviendo()) {
              <button type="button" class="btn secundario" (click)="empezarAMover(c)">🗓 Cambiar horario</button>
            } @else {
              <div class="mover">
                <label>Día <input type="date" [min]="hoy()" [value]="nuevaFecha()" (change)="nuevaFecha.set($any($event.target).value)" /></label>
                <label>Hora
                  <select (change)="nuevaHora.set($any($event.target).value)">
                    @for (h of horasParaMover(); track h) { <option [value]="h" [selected]="h === nuevaHora()">{{ h }}</option> }
                    @empty { <option value="">Cerrado ese día</option> }
                  </select>
                </label>
                @if (datos()?.profesionales?.length) {
                  <label>Con
                    <select (change)="nuevaPersona.set(+$any($event.target).value || null)">
                      @for (p of datos()!.profesionales; track p.id) { <option [value]="p.id" [selected]="p.id === nuevaPersona()">{{ p.nombre }}</option> }
                    </select>
                  </label>
                }
                <div class="botones">
                  <button type="button" class="btn primario" [disabled]="guardando() || !horasParaMover().length" (click)="mover2(c)">Mover cita</button>
                  <button type="button" class="btn secundario" (click)="moviendo.set(false)">Cancelar</button>
                </div>
              </div>
            }
          }
          @if (errorFicha(); as e) { <p class="error" role="alert">{{ e }}</p> }
          <a class="ver-pedido" routerLink="/admin/pedidos">Ver en Pedidos ›</a>
        }
      </aside>
    }
  `,
  styleUrl: './agenda-page.scss',
})
export class AgendaPage {
  private readonly api = inject(AdminApi);
  private readonly pedidos = inject(PedidosService);
  protected readonly sesion = inject(SesionService);
  protected readonly hora = hora;
  protected readonly minutos = minutos;
  protected readonly iniciales = iniciales;
  protected readonly fechaCompleta = fechaCompleta;
  protected readonly tel = telefonoLegible;
  protected readonly HORA_PX = HORA_PX;
  protected readonly nombreDia = (f: string) => nombreDelDia(f, this.hoy());

  protected readonly hoy = signal(fechaLocal(new Date()));
  /** Minutos desde la medianoche, para la línea de «ahora». */
  private readonly ahora = signal(minutosAhora());
  protected readonly desde = signal(this.hoy());
  protected readonly vistas = VISTAS;
  protected readonly vista = signal<Vista>(vistaGuardada());
  /** Qué días se piden según la vista: 1, 3, 7 o las semanas del mes. */
  protected readonly rangoVista = computed(() => rangoDeVista(this.vista(), this.desde()));
  protected readonly titulo = computed(() => {
    const d = this.desde();
    switch (this.vista()) {
      case 'tres':
        return tituloDeRango(d, 3);
      case 'semana':
        return 'Semana del ' + fechaCompleta(d);
      case 'mes':
        return tituloDeMes(d);
      default:
        return fechaCompleta(d);
    }
  });
  protected readonly enHoy = computed(() => (this.vista() === 'mes' ? mismoMes(this.desde(), this.hoy()) : this.desde() === this.hoy()));
  protected readonly persona = signal<number | null>(null);
  protected readonly abierta = signal<CitaAgenda | null>(null);
  protected readonly guardando = signal(false);
  /** El formulario de «Nueva cita» está abierto. */
  protected readonly capturando = signal(false);
  protected readonly errorFicha = signal<string | null>(null);

  /** Negocios de citas (para el administrador). */
  private readonly negocios = rxResource({
    params: () => (this.sesion.esDueno() ? true : undefined),
    stream: () => this.api.negocios(),
  });
  protected readonly negociosConCitas = computed(() =>
    ((this.negocios.hasValue() ? this.negocios.value() : []) ?? []).filter((n) => n.modoPedido === 'CITA'),
  );
  protected readonly negocio = linkedSignal(() => {
    const l = this.negociosConCitas();
    return (l.find((n) => n.agendaActiva) ?? l[0])?.slug ?? '';
  });

  protected readonly agenda = rxResource({
    params: () =>
      this.sesion.esDueno() && !this.negocio()
        ? undefined
        : { ...this.rangoVista(), negocio: this.sesion.esDueno() ? this.negocio() : undefined },
    stream: ({ params }) => this.api.agenda(params.desde, params.dias, params.negocio),
  });
  protected readonly datos = computed<AgendaPanel | undefined>(() => (this.agenda.hasValue() ? this.agenda.value() : undefined));
  protected readonly error = computed(() => (this.agenda.error() ? mensajeDeError(this.agenda.error()) : null));

  /** Las citas de la persona elegida en los chips (o de todos). */
  private readonly citasVisibles = computed(() => {
    const a = this.datos();
    if (!a) return [];
    const p = this.persona();
    return p === null ? a.citas : a.citas.filter((c) => c.empleadoId === p);
  });

  // ---- Vista Semana (lista)
  protected readonly grupos = computed(() => citasPorDia(this.citasVisibles(), this.rangoVista().desde, this.rangoVista().dias));

  // ---- Vista 3 días (tablero con una columna por día)
  protected readonly tresDias = computed(() => {
    const horario = this.datos()?.horario;
    const bloqueos = this.datos()?.bloqueos;
    return citasPorDia(this.citasVisibles(), this.desde(), 3).map((g) => {
      const { abre, cierra, abierto } = rangoDelDia(g.fecha, horario, g.citas);
      const franjas = franjasSinServicio(bloqueos, g.fecha, null)
        .map((f) => ({ ...f, desde: Math.max(f.desde, abre), hasta: Math.min(f.hasta, cierra) }))
        .filter((f) => f.hasta > f.desde);
      return { fecha: g.fecha, citas: g.citas, abierto, franjas, carriles: carriles(g.citas) };
    });
  });

  // ---- Vista Mes (calendario)
  protected readonly semanasDelMes = computed(() => {
    const horario = this.datos()?.horario;
    const bloqueos = this.datos()?.bloqueos;
    const enOrden = [...this.citasVisibles()].sort((x, y) => x.inicio.localeCompare(y.inicio));
    const dias = citasPorDia(enOrden, this.rangoVista().desde, this.rangoVista().dias).map((g) => {
      const { abre, cierra, abierto } = rangoDelDia(g.fecha, horario, []);
      const cierre = franjasSinServicio(bloqueos, g.fecha, null).find((x) => x.desde <= abre && x.hasta >= cierra);
      return {
        fecha: g.fecha, citas: g.citas, abierto, enMes: mismoMes(g.fecha, this.desde()),
        sinServicio: cierre ? (cierre.motivo ?? 'Sin servicio') : null,
      };
    });
    const semanas: (typeof dias)[] = [];
    for (let i = 0; i < dias.length; i += 7) semanas.push(dias.slice(i, i + 7));
    return semanas;
  });

  // ---- Vista Día (tablero)
  protected readonly paso = computed(() => this.datos()?.minutosCita ?? 60);
  protected readonly rango = computed(() => {
    if (this.vista() !== 'tres') return rangoDelDia(this.desde(), this.datos()?.horario, this.datos()?.citas ?? []);
    const dias = this.tresDias().map((d) => rangoDelDia(d.fecha, this.datos()?.horario, d.citas));
    return {
      abre: Math.min(...dias.map((d) => d.abre)),
      cierra: Math.max(...dias.map((d) => d.cierra)),
      abierto: dias.some((d) => d.abierto),
    };
  });
  protected readonly altoTablero = computed(() => ((this.rango().cierra - this.rango().abre) / 60) * HORA_PX);
  protected readonly horasDelDia = computed(() => {
    const r: number[] = [];
    for (let t = this.rango().abre; t <= this.rango().cierra; t += 60) r.push(t);
    return r;
  });
  protected readonly columnas = computed<Columna[]>(() => {
    const a = this.datos();
    if (!a) return [];
    const { abre, cierra, abierto } = this.rango();
    const esHoy = this.desde() === this.hoy();
    const yaPaso = this.desde() < this.hoy();
    const libres = (citas: CitaAgenda[]) =>
      !abierto || yaPaso ? [] : huecosLibres(citas, abre, cierra, this.paso(), esHoy ? this.ahora() : null);
    const cols: Columna[] = a.profesionales.map((p: Profesional) => {
      const citas = a.citas.filter((c) => c.empleadoId === p.id);
      const franjas = franjasSinServicio(a.bloqueos, this.desde(), p.id)
        .map((f) => ({ ...f, desde: Math.max(f.desde, abre), hasta: Math.min(f.hasta, cierra) }))
        .filter((f) => f.hasta > f.desde);
      return {
        id: p.id, nombre: p.nombre, especialidades: p.especialidades, color: p.id % COLORES_PERSONA, avatar: p.avatar ?? null,
        citas, franjas,
        libres: libres(citas).filter((t) => !franjas.some((f) => t < f.hasta && t + this.paso() > f.desde)),
      };
    });
    const ids = new Set(a.profesionales.map((p) => p.id));
    const sueltas = a.citas.filter((c) => c.empleadoId === null || !ids.has(c.empleadoId));
    if (sueltas.length) {
      cols.push({ id: null, nombre: 'Sin asignar', especialidades: null, color: 0, avatar: null, citas: sueltas, libres: [], franjas: [] });
    }
    return cols;
  });
  protected readonly indicadores = computed(() => indicadoresDelDia(this.columnas()));
  /** La persona que se ve en el celular (la primera, hasta que se elija otra). */
  protected readonly enCelular = linkedSignal<Columna[], number | null>({
    source: this.columnas,
    computation: (cols, previo) =>
      cols.some((c) => c.id === previo?.value) ? (previo?.value ?? null) : (cols[0]?.id ?? null),
  });
  protected readonly leyenda = computed(() => {
    const a = this.datos();
    const usadas = new Set((a?.citas ?? []).map((c) => c.categoria).filter(Boolean));
    return (a?.categorias ?? [])
      .filter((c) => usadas.has(c))
      .map((nombre) => ({ nombre, color: colorDeCategoria(nombre, a?.categorias) }));
  });
  /** Si todo el negocio está sin servicio ese día: el motivo (o «Sin servicio»). */
  protected readonly cierreDelDia = computed(() => {
    const { abre, cierra, abierto } = this.rango();
    if (!abierto) return null;
    const f = franjasSinServicio(this.datos()?.bloqueos, this.desde(), null).find((x) => x.desde <= abre && x.hasta >= cierra);
    return f ? (f.motivo ?? 'Sin servicio') : null;
  });
  /** Citas que caen en horario sin servicio (en la vista actual). */
  protected readonly porReprogramar = computed(() => (this.datos()?.citas ?? []).filter((c) => c.sinServicio).length);

  // ---- Cambiar el horario de una cita (encargado)
  protected readonly moviendo = signal(false);
  protected readonly nuevaFecha = signal('');
  protected readonly nuevaHora = signal('');
  protected readonly nuevaPersona = signal<number | null>(null);
  /** Horas del horario de citas en la fecha elegida. */
  protected readonly horasParaMover = computed(() => {
    const f = this.nuevaFecha();
    const turno = f ? this.datos()?.horario?.[String(diaDeLaSemana(f))] : null;
    if (!turno) return [];
    const r: string[] = [];
    for (let t = minutos(turno[0]); t + this.paso() <= minutos(turno[1]); t += this.paso()) r.push(this.hhmm(t));
    return r;
  });

  protected readonly lineaAhora = computed(() => {
    const visible = this.vista() === 'tres' ? this.tresDias().some((d) => d.fecha === this.hoy()) : this.desde() === this.hoy();
    if (!visible) return null;
    const t = this.ahora();
    const { abre, cierra } = this.rango();
    return t < abre || t > cierra ? null : this.y(t);
  });

  constructor() {
    // Se actualiza sola cada minuto (por si entra una cita nueva) y mueve la línea de «ahora».
    const t = setInterval(() => {
      this.hoy.set(fechaLocal(new Date()));
      this.ahora.set(minutosAhora());
      if (!this.agenda.isLoading()) this.agenda.reload();
    }, 60_000);
    inject(DestroyRef).onDestroy(() => clearInterval(t));
  }

  protected y(min: number): number {
    return ((min - this.rango().abre) / 60) * HORA_PX;
  }

  protected alto(c: CitaAgenda): number {
    return Math.max(28, ((minutos(c.fin) - minutos(c.inicio)) / 60) * HORA_PX - 4);
  }

  protected elegirVista(v: Vista): void {
    this.vista.set(v);
    try {
      localStorage.setItem(CLAVE_VISTA, v);
    } catch {
      // Sin almacenamiento (modo privado): la vista se elige cada vez.
    }
  }

  /** Del mes o de los 3 días, al tablero de ese día. */
  protected irAlDia(fecha: string): void {
    this.desde.set(fecha);
    this.elegirVista('dia');
  }

  /** «Mar 15» (o «Hoy»). */
  protected nombreCorto(fecha: string): string {
    if (fecha === this.hoy()) return 'Hoy';
    const [a, m, d] = fecha.split('-').map(Number);
    const t = new Date(a, m - 1, d).toLocaleDateString('es-MX', { weekday: 'short' }).replace('.', '');
    return `${t.charAt(0).toUpperCase()}${t.slice(1)} ${d}`;
  }

  protected primerNombre(n: string): string {
    return (n ?? '').trim().split(/\s+/)[0] ?? '';
  }

  protected izquierda(m: Map<number, Carril>, c: CitaAgenda): string {
    const k = m.get(c.pedidoId) ?? { carril: 0, de: 1 };
    return `calc(${(k.carril / k.de) * 100}% + .2rem)`;
  }

  protected ancho(m: Map<number, Carril>, c: CitaAgenda): string {
    const k = m.get(c.pedidoId) ?? { carril: 0, de: 1 };
    return `calc(${100 / k.de}% - .4rem)`;
  }

  protected hhmm(min: number): string {
    return `${String(Math.floor(min / 60)).padStart(2, '0')}:${String(min % 60).padStart(2, '0')}`;
  }

  protected color(c: CitaAgenda): number {
    return colorDeCategoria(c.categoria, this.datos()?.categorias);
  }

  protected mover(paso: number): void {
    this.desde.set(moverVista(this.vista(), this.desde(), paso));
  }

  protected cuantas(a: AgendaPanel, id: number): number {
    return a.citas.filter((c) => c.empleadoId === id).length;
  }

  protected respuesta(c: CitaAgenda): RespuestaCliente | null {
    return respuestaCliente(c);
  }

  protected estado(e: EstadoPedido): string {
    return ESTADO[e];
  }

  protected pasoDe(c: CitaAgenda): { estado: EstadoPedido; texto: string } | null {
    return siguientePasoCita(c.estado);
  }

  protected abrir(c: CitaAgenda): void {
    this.errorFicha.set(null);
    this.moviendo.set(false);
    this.abierta.set(c);
  }

  /** Recién capturada: la agenda va a su día y abre su ficha. */
  protected citaCreada(c: CitaAgenda): void {
    this.capturando.set(false);
    this.irAlDia(c.inicio.slice(0, 10));
    this.agenda.reload();
    this.abrir(c);
  }

  protected bloqueosDelDia(fecha: string): BloqueoAgenda[] {
    const dia = `${fecha}T00:00:00`;
    const sig = `${sumarDias(fecha, 1)}T00:00:00`;
    const p = this.persona();
    return (this.datos()?.bloqueos ?? []).filter(
      (b) => b.inicio < sig && b.fin > dia && (p === null || b.empleadoId === null || b.empleadoId === p),
    );
  }

  protected textoBloqueo(b: BloqueoAgenda, fecha: string): string {
    return textoBloqueo(b, fecha);
  }

  /** WhatsApp al cliente con el aviso ya escrito. */
  protected avisoWhatsapp(c: CitaAgenda): string {
    const t =
      `Hola ${c.clienteNombre}, te escribimos de ${this.datos()?.negocioNombre ?? 'el negocio'}. ` +
      `Tu cita del ${fechaCompleta(c.inicio.slice(0, 10)).toLowerCase()} a las ${hora(c.inicio)} no podrá atenderse en ese horario. ` +
      '¿Te parece si la cambiamos a otro día u hora?';
    return `https://wa.me/52${c.clienteTelefono}?text=${encodeURIComponent(t)}`;
  }

  protected empezarAMover(c: CitaAgenda): void {
    this.errorFicha.set(null);
    this.nuevaFecha.set(c.inicio.slice(0, 10) < this.hoy() ? this.hoy() : c.inicio.slice(0, 10));
    this.nuevaHora.set(hora(c.inicio));
    this.nuevaPersona.set(c.empleadoId);
    this.moviendo.set(true);
  }

  protected mover2(c: CitaAgenda): void {
    if (!this.nuevaFecha() || !this.nuevaHora()) {
      this.errorFicha.set('Elige el día y la hora.');
      return;
    }
    this.guardando.set(true);
    this.errorFicha.set(null);
    this.api
      .reprogramarCita(c.pedidoId, { fecha: this.nuevaFecha(), hora: this.nuevaHora(), empleadoId: this.nuevaPersona() })
      .subscribe({
        next: (nueva) => {
          this.guardando.set(false);
          this.moviendo.set(false);
          this.abierta.set(nueva);
          this.agenda.reload();
        },
        error: (e) => {
          this.guardando.set(false);
          this.errorFicha.set(mensajeDeError(e));
        },
      });
  }

  protected avanzar(c: CitaAgenda, estado: EstadoPedido): void {
    this.guardando.set(true);
    this.errorFicha.set(null);
    this.pedidos.cambiarEstado(c.pedidoId, estado).subscribe({
      next: () => {
        this.guardando.set(false);
        this.abierta.set({ ...c, estado });
        this.agenda.reload();
      },
      error: (e) => {
        this.guardando.set(false);
        this.errorFicha.set(mensajeDeError(e));
      },
    });
  }
}

function minutosAhora(): number {
  const d = new Date();
  return d.getHours() * 60 + d.getMinutes();
}
