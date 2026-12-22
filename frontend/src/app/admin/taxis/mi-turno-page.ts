import { DatePipe } from '@angular/common';
import { Component, DestroyRef, inject, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { Avatar } from '../../compartido/avatar';
import { esFoto } from '../../compartido/avatares';
import { ESTADOS, detalleDia, hora, textoAccion } from './asistencia';
import { mensajeDeError } from '../autorizacion';
import { TaxisApi, TipoMovimiento, UnidadTaxi } from './taxis.api';
import { ViajesChofer } from './viajes-chofer';
import { CompartirUbicacion } from './compartir-ubicacion';
import { Dialogo } from '../../compartido/dialogo';

const MOVIMIENTOS: Record<TipoMovimiento, string> = {
  LLEGADA: 'Pase de lista', FALTA: 'Falta', COMIDA: 'Salió a comer', PERMISO: 'Permiso',
  REGRESO: 'Reactivó su servicio', SALIDA: 'Terminó su turno',
};

/**
 * Página de inicio del chofer: su unidad de hoy, el turno y su estado. Desde aquí sale a comer
 * (1 hora, una vez al día), pide permiso con motivo, reactiva su servicio o termina su turno.
 */
@Component({
  selector: 'app-mi-turno-page',
  imports: [DatePipe, Avatar, ViajesChofer, CompartirUbicacion],
  template: `
    @if (turno.error(); as e) {
      <p class="error" role="alert">{{ mensaje(e) }}</p>
    } @else if (turno.value(); as t) {
      <section class="turno" [style.--sitio]="t.color">
        <div class="yo">
          <app-avatar class="grande" [avatar]="t.avatar" [nombre]="t.nombre" />
          <div>
            <p class="sitio">{{ t.sitio }} · {{ t.hoy | date: "EEEE d 'de' MMMM" }}</p>
            @if (t.unidad; as u) {
              <h1>Hoy manejas la <span>Unidad {{ u.numero }}</span></h1>
              <p>{{ datos(u) }}</p>
              <p class="nota">{{ t.esTitular ? 'Eres su titular.' : 'Hoy cubres esta unidad.' }}@if (t.asignadoPor) { Te asignó {{ t.asignadoPor }}. }</p>
            } @else {
              <h1>Hoy no tienes unidad asignada</h1>
              <p class="nota">La base te asigna una al pasarte lista.</p>
            }
          </div>
        </div>
        <p class="horario">Turno de {{ t.turnoInicio }} a {{ t.turnoFin }} ·
          <strong [class.on]="t.enTurno">{{ t.enTurno ? 'En turno' : 'Fuera de turno' }}</strong></p>
        @if (!foto(t.avatar)) {
          <p class="nota">Aún no tienes foto. Pídele a la base que te tome una: es la que verá el pasajero.</p>
        }
      </section>

      <section class="estado" [attr.data-estado]="t.dia.estado" aria-live="polite">
        <p class="chip" [class]="'chip ' + estados[t.dia.estado].clase">{{ estados[t.dia.estado].texto }}</p>
        <p class="detalle">{{ detalle(t.dia, ahora()) }}</p>
        @if (t.dia.estado === 'SIN_LISTA') {
          <p class="nota">Preséntate con la base para que te pase lista.</p>
        }
        @if (t.dia.estado === 'EN_SERVICIO' && !t.dia.comidaUsada) {
          <p class="nota">Tienes {{ t.minutosComida }} minutos de comida hoy.</p>
        }
        <div class="acciones">
          @for (a of t.acciones; track a) {
            <button type="button" class="btn" [class.primario]="a === 'REGRESO' || a === 'COMIDA'" [disabled]="ocupado()"
                    (click)="accion(a)">{{ textoAccion(a, t.dia.estado) }}</button>
          }
        </div>
        @if (pidiendoPermiso()) {
          <form class="permiso" (submit)="$event.preventDefault(); accion('PERMISO', motivo())">
            <label>¿Para qué necesitas el permiso?
              <input maxlength="200" [value]="motivo()" (input)="motivo.set($any($event.target).value)" placeholder="Trámite, cita médica, asunto familiar…" /></label>
            <div class="acciones">
              <button type="submit" class="btn primario" [disabled]="ocupado() || !motivo().trim()">Pedir permiso</button>
              <button type="button" class="btn" (click)="pidiendoPermiso.set(false)">Cancelar</button>
            </div>
          </form>
        }
        @if (error(); as e) { <p class="error" role="alert">{{ e }}</p> }
      </section>

      <app-compartir-ubicacion [enServicio]="t.dia.estado === 'EN_SERVICIO'" />
      <app-viajes-chofer (cambio)="turno.reload()" />

      @if (t.dia.movimientos.length) {
        <section class="dia">
          <h2>Tu día</h2>
          <ol>
            @for (m of t.dia.movimientos; track $index) {
              <li><b>{{ hora(m.hora) }}</b> {{ movimientos[m.tipo] }}@if (m.motivo) { : {{ m.motivo }} }
                @if (m.registradoPor && m.registradoPor !== t.nombre) { <small>· {{ m.registradoPor }}</small> }</li>
            }
          </ol>
        </section>
      }
      @if (t.licenciaVencida) {
        <p class="error" role="alert">Tu licencia venció el {{ t.licenciaVence | date: 'd MMM yyyy' }}. Avisa a la base para actualizarla.</p>
      }
    } @else {
      <p class="ayuda" role="status">Cargando…</p>
    }
  `,
  styles: `
    .turno { --sitio: #e8590c; padding: 1.2rem; border-radius: var(--panel-radio); background: var(--superficie);
      border: 1px solid var(--linea); border-top: 8px solid var(--sitio); display: grid; gap: .5rem; margin-bottom: 1rem; }
    .yo { display: flex; gap: 1rem; align-items: center; }
    .grande { width: 4.5rem; height: 4.5rem; }
    .sitio { margin: 0; color: var(--tinta-suave); }
    h1 { margin: 0; font-size: 1.5rem; } h1 span { color: var(--sitio); }
    h2 { margin: 0 0 .4rem; font-size: 1.05rem; }
    p { margin: 0; }
    .nota { color: var(--tinta-suave); }
    .horario strong { color: #868e96; } .horario strong.on { color: var(--follaje); }
    .estado, .dia { padding: 1rem 1.2rem; border-radius: var(--panel-radio); background: var(--superficie);
      border: 1px solid var(--linea); display: grid; gap: .55rem; margin-bottom: 1rem; }
    .detalle { font-size: 1.1rem; font-weight: 600; }
    .chip { justify-self: start; font-size: .85rem; font-weight: 700; padding: .15rem .7rem; border-radius: 999px; }
    .chip.verde { background: #d3f9d8; color: #2b8a3e; } .chip.ambar { background: #fff3bf; color: #a35f00; }
    .chip.azul { background: #d0ebff; color: #1864ab; } .chip.rojo { background: #ffe3e3; color: #c92a2a; }
    .chip.gris { background: #e9ecef; color: #495057; }
    .acciones { display: flex; flex-wrap: wrap; gap: .5rem; }
    .acciones .btn { min-height: 2.8rem; padding-inline: 1.1rem; }
    .permiso { display: grid; gap: .5rem; }
    .permiso input { width: 100%; }
    .dia ol { margin: 0; padding-left: 1.1rem; display: grid; gap: .25rem; }
    .dia small { color: var(--tinta-suave); }
  `,
})
export class MiTurnoPage {
  private readonly dialogo = inject(Dialogo);
  private readonly api = inject(TaxisApi);
  protected readonly mensaje = mensajeDeError;
  protected readonly estados = ESTADOS;
  protected readonly movimientos = MOVIMIENTOS;
  protected readonly detalle = detalleDia;
  protected readonly textoAccion = textoAccion;
  protected readonly hora = hora;
  protected readonly foto = esFoto;
  protected readonly turno = rxResource({ stream: () => this.api.miTurno() });
  protected readonly ahora = signal(Date.now());
  protected readonly ocupado = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly pidiendoPermiso = signal(false);
  protected readonly motivo = signal('');

  constructor() {
    // Cuenta regresiva de la comida; cada minuto se vuelve a leer por si la base cambió algo.
    let vueltas = 0;
    const reloj = setInterval(() => {
      this.ahora.set(Date.now());
      if (++vueltas % 4 === 0 && !this.ocupado() && !this.pidiendoPermiso()) this.turno.reload();
    }, 15_000);
    inject(DestroyRef).onDestroy(() => clearInterval(reloj));
  }

  protected datos(u: UnidadTaxi): string {
    return [u.placas, u.modelo, u.color].filter((x) => !!x).join(' · ');
  }

  protected async accion(tipo: TipoMovimiento, motivo: string | null = null): Promise<void> {
    if (tipo === 'PERMISO' && motivo === null) {
      this.motivo.set('');
      this.pidiendoPermiso.set(true);
      return;
    }
    if (tipo === 'SALIDA' && !(await this.dialogo.confirmar('Dejarás de recibir viajes por hoy.',
      { titulo: '¿Terminar tu turno?', aceptar: 'Terminar turno' }))) return;
    this.ocupado.set(true);
    this.error.set(null);
    this.api.miEstado(tipo, motivo).subscribe({
      next: (t) => {
        this.ocupado.set(false);
        this.pidiendoPermiso.set(false);
        this.turno.set(t);
      },
      error: (e) => {
        this.ocupado.set(false);
        this.error.set(mensajeDeError(e));
        this.turno.reload();
      },
    });
  }
}
