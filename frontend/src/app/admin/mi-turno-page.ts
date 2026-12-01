import { DatePipe } from '@angular/common';
import { Component, inject } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { mensajeDeError } from './autorizacion';
import { TaxisApi, UnidadTaxi } from './taxis.api';

/** Página de inicio del chofer: su sitio, el turno y la unidad que maneja hoy. */
@Component({
  selector: 'app-mi-turno-page',
  imports: [DatePipe],
  template: `
    @if (turno.error(); as e) {
      <p class="error" role="alert">{{ mensaje(e) }}</p>
    } @else if (turno.value(); as t) {
      <section class="turno" [style.--sitio]="t.color">
        <p class="sitio">{{ t.sitio }} · {{ t.hoy | date: "EEEE d 'de' MMMM" }}</p>
        @if (t.unidad; as u) {
          <h1>Hoy manejas la <span>Unidad {{ u.numero }}</span></h1>
          <p>{{ datos(u) }}</p>
          <p class="nota">{{ t.esTitular ? 'Eres su titular.' : 'Hoy cubres esta unidad.' }}@if (t.asignadoPor) { Te asignó {{ t.asignadoPor }}. }</p>
        } @else {
          <h1>Hoy no tienes unidad asignada</h1>
          <p class="nota">Pide a la base que te asigne una para aparecer en la app del pasajero.</p>
        }
        <p class="horario">Turno de {{ t.turnoInicio }} a {{ t.turnoFin }} ·
          <strong [class.on]="t.enTurno">{{ t.enTurno ? 'En turno' : 'Fuera de turno' }}</strong></p>
      </section>
      @if (t.licenciaVencida) {
        <p class="error" role="alert">Tu licencia venció el {{ t.licenciaVence | date: 'd MMM yyyy' }}. Avisa a la base para actualizarla.</p>
      }
      <p class="ayuda">Muy pronto recibirás aquí los viajes, podrás pedir tu hora de comida o un permiso y ver tus ganancias del día.</p>
    } @else {
      <p class="ayuda" role="status">Cargando…</p>
    }
  `,
  styles: `
    .turno { --sitio: #e8590c; padding: 1.2rem; border-radius: var(--panel-radio); background: var(--superficie);
      border: 1px solid var(--linea); border-top: 8px solid var(--sitio); display: grid; gap: .35rem; margin-bottom: 1rem; }
    .sitio { margin: 0; color: var(--tinta-suave); }
    h1 { margin: 0; font-size: 1.5rem; } h1 span { color: var(--sitio); }
    p { margin: 0; }
    .nota { color: var(--tinta-suave); }
    .horario strong { color: #868e96; } .horario strong.on { color: var(--follaje); }
  `,
})
export class MiTurnoPage {
  private readonly api = inject(TaxisApi);
  protected readonly mensaje = mensajeDeError;
  protected readonly turno = rxResource({ stream: () => this.api.miTurno() });
  protected datos(u: UnidadTaxi): string {
    return [u.placas, u.modelo, u.color].filter((x) => !!x).join(' · ');
  }
}
