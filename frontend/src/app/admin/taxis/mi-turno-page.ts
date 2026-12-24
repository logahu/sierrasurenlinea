import { DatePipe } from '@angular/common';
import { Component, DestroyRef, inject, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { Observable } from 'rxjs';
import { acentoLegible } from '../../color';
import { Avatar } from '../../compartido/avatar';
import { esFoto } from '../../compartido/avatares';
import { ESTADOS, PREGUNTAR_OCUPADO, detalleDia, hora, minutosOcupado, textoAccion } from './asistencia';
import { mensajeDeError } from '../autorizacion';
import { MiTurno, TaxisApi, TipoMovimiento, UnidadTaxi } from './taxis.api';
import { ViajesChofer } from './viajes-chofer';
import { CompartirUbicacion } from './compartir-ubicacion';
import { Dialogo } from '../../compartido/dialogo';

const MOVIMIENTOS: Record<TipoMovimiento, string> = {
  LLEGADA: 'Pase de lista', FALTA: 'Falta', COMIDA: 'Salió a comer', PERMISO: 'Permiso', OCUPADO: 'Ocupado',
  REGRESO: 'Reactivó su servicio', SALIDA: 'Terminó su turno',
};

/**
 * Página de inicio del chofer: su unidad de hoy, el turno y su estado. Desde aquí se marca ocupado, sale a comer
 * (1 hora, una vez al día), pide permiso con motivo, reactiva su servicio o termina su turno.
 */
@Component({
  selector: 'app-mi-turno-page',
  imports: [DatePipe, Avatar, ViajesChofer, CompartirUbicacion],
  template: `
    @if (turno.error(); as e) {
      <p class="error" role="alert">{{ mensaje(e) }}</p>
    } @else if (turno.value(); as t) {
      <section class="turno" [style.--sitio]="legible(t.color)">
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
        <p class="horario">Turno de {{ t.turnoInicio }} a {{ t.turnoFin }} · <strong>{{ t.enTurno ? 'En turno' : 'Fuera de turno' }}</strong></p>
        @if (t.calificacion; as c) { <p class="horario">Tu calificación: <strong>★ {{ c.promedio }}</strong> de 5 en {{ c.total }} viajes</p> }
        @if (!foto(t.avatar)) {
          <p class="nota foto">Aún no tienes foto. Pídele a la base que te tome una: es la que verá el pasajero.</p>
        }
      </section>

      @if (t.dia.estado === 'OCUPADO') {
        <section class="ocupado si" aria-live="polite">
          <p class="chip azul">Ocupado</p>
          <p class="detalle">Desde las {{ hora(t.dia.desde!) }}</p>
          <p class="nota">No se te ofrecen viajes y el pasajero no te ve libre.</p>
          @if (minutosOcupado(t.dia, ahora()) >= preguntar) {
            <p class="alerta" role="alert"><b>¿Sigues ocupado?</b> Llevas {{ minutosOcupado(t.dia, ahora()) }} min. Si ya bajó tu pasaje, márcate libre.</p>
          }
          @if (t.proximoProgramado; as p) {
            <p class="alerta">Tienes un viaje programado a las <b>{{ hora(p) }}</b>. Si sigues ocupado 20 minutos antes, pasa a otro chofer.</p>
          }
          <button type="button" class="btn primario enorme" [disabled]="ocupado()" (click)="accion('REGRESO')">Ya quedé libre</button>
          <div class="motivos" role="group" aria-label="¿Cómo salió el servicio? Opcional">
            <span>¿Cómo salió? (opcional)</span>
            @for (m of motivosOcupado; track m) {
              <button type="button" class="btn" [class.on]="t.dia.motivo === m" [attr.aria-pressed]="t.dia.motivo === m" [disabled]="ocupado()"
                      (click)="motivoOcupado(m)">{{ m }}</button>
            }
          </div>
        </section>
      } @else if (t.acciones.includes('OCUPADO')) {
        <section class="ocupado">
          <button type="button" class="btn enorme" [disabled]="ocupado()" (click)="accion('OCUPADO')">Subí pasaje: marcarme ocupado</button>
          <p class="nota">Úsalo si te hacen la parada o te llaman. Con un viaje de la app no hace falta.</p>
        </section>
      }
      @if (t.dia.estado === 'OCUPADO' || t.acciones.includes('OCUPADO')) {
        @if (error(); as e) { <p class="error" role="alert">{{ e }}</p> }
      }

      @if (t.dia.estado !== 'OCUPADO') { <app-viajes-chofer (cambio)="turno.reload()" /> }

      @if (t.dia.estado !== 'OCUPADO') {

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
          @for (a of otrasAcciones(t.acciones); track a) {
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
        @if (!t.acciones.includes('OCUPADO') && error(); as e) { <p class="error" role="alert">{{ e }}</p> }
      </section>
      }

      @if (t.ubicacionPorApp) {
        <p class="por-app" role="status">📱 <b>La app Sierra Sur Chofer comparte tu ubicación.</b> Puedes apagar la pantalla o cambiar de app.</p>
      }
      <app-compartir-ubicacion [enServicio]="!t.ubicacionPorApp && (t.dia.estado === 'EN_SERVICIO' || t.dia.estado === 'OCUPADO')" />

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
    :host { display: block; max-width: 34rem; }
    .turno { --sitio: #c74a07; padding: 1.2rem; border-radius: 1.1rem; background: var(--sitio); color: #fff; display: grid; gap: .7rem; margin-bottom: 1rem;
      box-shadow: 0 6px 20px rgb(42 31 26 / .14); }
    .yo { display: flex; gap: 1rem; align-items: center; }
    .grande { flex: none; width: 4.5rem; height: 4.5rem; border-radius: 50%; box-shadow: 0 0 0 3px rgb(255 255 255 / .85); }
    h1 { margin: 0; font-size: 1.55rem; line-height: 1.15; color: inherit; } h1 span { white-space: nowrap; }
    h2 { margin: 0 0 .4rem; font-family: var(--font-display); font-size: 1.2rem; }
    p { margin: 0; line-height: 1.4; }
    .horario, .turno .foto { padding-top: .7rem; border-top: 1px solid rgb(255 255 255 / .35); }
    .nota { color: var(--tinta-suave); } .turno .nota { color: inherit; }
    .estado, .dia { padding: 1.15rem; border-radius: 1.1rem; background: var(--superficie); border: 1px solid var(--linea); display: grid; gap: .65rem; margin-bottom: 1rem;
      box-shadow: 0 1px 2px rgb(42 31 26 / .06), 0 6px 20px rgb(42 31 26 / .07); }
    .detalle { font-family: var(--font-display); font-size: 1.35rem; font-weight: 700; line-height: 1.25; }
    p.chip { justify-self: start; }
    .chip { display: inline-block; font-size: .8rem; font-weight: 700; padding: .18rem .65rem; border-radius: 999px; }
    .chip.verde { background: #e0f1e6; color: #1d6b3c; } .chip.ambar { background: #fdefd2; color: #8a4b00; }
    .chip.azul { background: #dcebfa; color: #1a5a96; } .chip.rojo { background: #fde4e4; color: #b02525; }
    .chip.gris { background: #ece8e2; color: #5c5148; }
    .acciones { display: grid; grid-template-columns: repeat(auto-fit, minmax(9rem, 1fr)); gap: .55rem; }
    .acciones .btn { min-height: 3.1rem; padding-inline: 1rem; font-size: 1rem; }
    .permiso { display: grid; gap: .6rem; }
    .ocupado { display: grid; gap: .65rem; margin-bottom: 1rem; }
    .ocupado.si { padding: 1.15rem; border-radius: 1.1rem; background: #eaf3fc; border: 2px solid #1a5a96; color: #173a5c; }
    .ocupado.si .nota { color: inherit; }
    .enorme { min-height: 3.8rem; font-size: 1.15rem; font-weight: 700; }
    .por-app { padding: .8rem 1rem; margin-bottom: 1rem; border-radius: var(--panel-radio); background: #e0f1e6; color: #1d5b35; }
    .alerta { padding: .7rem .85rem; border-radius: .7rem; background: #fdefd2; color: #6b3a00; }
    .motivos { display: flex; flex-wrap: wrap; align-items: center; gap: .5rem; }
    .motivos span { flex-basis: 100%; font-size: .9rem; }
    .motivos .btn { min-height: 2.75rem; } .motivos .btn.on { background: #1a5a96; border-color: #1a5a96; color: #fff; }
    .permiso input { width: 100%; box-sizing: border-box; }
    .dia ol { list-style: none; margin: 0; padding: 0; display: grid; }
    .dia li { padding: .55rem 0; border-bottom: 1px solid var(--linea); } .dia li:last-child { border-bottom: 0; }
    .dia li b { margin-right: .5rem; font-variant-numeric: tabular-nums; }
    .dia small { margin-left: .35rem; color: var(--tinta-suave); }
  `,
})
export class MiTurnoPage {
  private readonly dialogo = inject(Dialogo);
  private readonly api = inject(TaxisApi);
  protected readonly mensaje = mensajeDeError;
  protected readonly legible = acentoLegible;
  protected readonly estados = ESTADOS;
  protected readonly movimientos = MOVIMIENTOS;
  protected readonly detalle = detalleDia;
  protected readonly textoAccion = textoAccion;
  protected readonly hora = hora;
  protected readonly minutosOcupado = minutosOcupado;
  protected readonly preguntar = PREGUNTAR_OCUPADO;
  protected readonly motivosOcupado = ['Me hizo la parada', 'Me llamaron'];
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

  /** «Ocupado» tiene su propio botón arriba. */
  protected otrasAcciones(acciones: TipoMovimiento[]): TipoMovimiento[] {
    return acciones.filter((a) => a !== 'OCUPADO');
  }

  protected motivoOcupado(motivo: string): void {
    this.guardar(this.api.motivoOcupado(motivo));
  }

  protected async accion(tipo: TipoMovimiento, motivo: string | null = null): Promise<void> {
    if (tipo === 'PERMISO' && motivo === null) {
      this.motivo.set('');
      this.pidiendoPermiso.set(true);
      return;
    }
    if (tipo === 'SALIDA' && !(await this.dialogo.confirmar('Dejarás de recibir viajes por hoy.',
      { titulo: '¿Terminar tu turno?', aceptar: 'Terminar turno' }))) return;
    this.guardar(this.api.miEstado(tipo, motivo));
  }

  private guardar(cambio: Observable<MiTurno>): void {
    this.ocupado.set(true);
    this.error.set(null);
    cambio.subscribe({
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
