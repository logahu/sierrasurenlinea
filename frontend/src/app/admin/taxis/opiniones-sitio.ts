import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, computed, inject, input, output, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { enlaceTelefono } from '../../catalogo/contacto';
import { ASUNTOS_QUEJA, ESTADOS_QUEJA, Queja } from '../../catalogo/viaje';
import { mensajeDeError } from '../autorizacion';
import { Paginacion, Paginador } from '../paginacion';
import { TaxisApi } from './taxis.api';

/**
 * Quejas y calificaciones del sitio, para el presidente y el administrador (la base no las ve). Las
 * quejas no se borran: quedan con su folio y su respuesta.
 */
@Component({
  selector: 'app-opiniones-sitio',
  imports: [DatePipe, DecimalPipe, Paginador],
  template: `
    <section class="ficha">
      <h2>Quejas y sugerencias</h2>
      <p class="ayuda">Primero las que faltan de resolver. Al contestar, el pasajero recibe la respuesta en su cuenta. No se pueden
        eliminar, para que siempre haya registro.</p>
      @if (aviso(); as a) { <p class="exito" role="status">{{ a }}</p> }
      @if (error(); as e) { <p class="error" role="alert">{{ e }}</p> }
      <table class="tabla-panel">
        <thead><tr><th class="col-folio">Folio</th><th>Qué pasó</th><th class="col-estado">Estado</th><th class="col-accion"><span class="oculto">Acciones</span></th></tr></thead>
        <tbody>
          @for (q of pagQuejas.visibles(); track q.id) {
            <tr [class.abierta]="abierta() === q.id">
              <td class="tenue">{{ q.folio }}<small>{{ q.creado | date: 'd MMM' }}</small></td>
              <td><strong>{{ q.tipo === 'QUEJA' ? 'Queja' : 'Sugerencia' }} · {{ asuntos[q.asunto] }}@if (q.prueba) { (prueba) }</strong>
                <small class="tenue">{{ q.texto }}</small></td>
              <td><span class="chip" [class.azul]="q.estado === 'NUEVA'" [class.ambar]="q.estado === 'EN_REVISION'" [class.verde]="q.estado === 'RESUELTA'">{{ estados[q.estado] }}</span></td>
              <td class="col-accion"><button type="button" class="abre" (click)="abrir(q)" [attr.aria-expanded]="abierta() === q.id"
                [attr.aria-label]="(abierta() === q.id ? 'Cerrar ' : 'Atender ') + q.folio">{{ abierta() === q.id ? '▴' : '✎' }}</button></td>
            </tr>
            @if (abierta() === q.id) {
              <tr class="abierta detalle"><td colspan="4">
                <p class="texto">{{ q.texto }}</p>
                <p class="ayuda">
                  @if (q.pasajero; as p) { {{ p.nombre }} · <a [href]="telefono(p.telefono)">{{ p.telefono }}</a> } @else { El pasajero borró su cuenta. }
                  @if (q.viaje) { · viaje {{ q.viaje }} } @if (q.nombreChofer) { · chofer {{ q.nombreChofer }} }
                  @if (q.respondio) { · atendió {{ q.respondio }} }</p>
                <form (submit)="$event.preventDefault(); guardar(q, 'RESUELTA')">
                  <label>Respuesta para el pasajero
                    <textarea rows="3" maxlength="500" [value]="respuesta()" (input)="respuesta.set($any($event.target).value)"></textarea></label>
                  <div class="botones">
                    <button type="button" class="btn secundario" [disabled]="ocupado()" (click)="guardar(q, 'EN_REVISION')">{{ q.estado === 'RESUELTA' ? 'Volver a revisión' : 'Marcar en revisión' }}</button>
                    <button type="submit" class="btn primario" [disabled]="ocupado() || !respuesta().trim()">{{ q.estado === 'RESUELTA' ? 'Guardar respuesta' : 'Responder y resolver' }}</button>
                  </div>
                </form>
              </td></tr>
            }
          } @empty {
            <tr><td colspan="4" class="ayuda vacio">{{ quejas.isLoading() ? 'Cargando…' : quejas.error() ? mensaje(quejas.error()) : 'No hay quejas ni sugerencias.' }}</td></tr>
          }
        </tbody>
      </table>
      <app-paginador [p]="pagQuejas" nombre="quejas y sugerencias" />
    </section>

    <section class="ficha">
      <h2>Calificaciones</h2>
      @if (calificaciones.value(); as c) {
        @if (c.sitio.total) {
          <p class="promedio"><b>★ {{ c.sitio.promedio | number: '1.1-1' }}</b> de 5 en {{ c.sitio.total }} {{ c.sitio.total === 1 ? 'viaje calificado' : 'viajes calificados' }}</p>
        }
        <p class="ayuda">El pasajero ve el promedio de su chofer desde 3 calificaciones. El chofer ve su promedio, no los comentarios. Las de prueba no cuentan.</p>
        @if (c.choferes.length) {
          <h3>Por chofer</h3>
          <table class="tabla-panel">
            <thead><tr><th>Chofer</th><th class="col-estado">Promedio</th><th class="col-estado">Viajes</th></tr></thead>
            <tbody>@for (x of pagChoferes.visibles(); track x.chofer.id) {
              <tr><td>{{ x.chofer.nombre }}</td><td><b>★ {{ x.promedio | number: '1.1-1' }}</b></td><td>{{ x.total }}</td></tr>
            }</tbody>
          </table>
          <app-paginador [p]="pagChoferes" nombre="choferes" />
        }
        <h3>Recientes</h3>
        <table class="tabla-panel">
          <thead><tr><th class="col-folio">Estrellas</th><th>Comentario</th><th class="col-estado">Fecha</th></tr></thead>
          <tbody>@for (x of pagRecientes.visibles(); track x.id) {
            <tr><td><b>★ {{ x.estrellas }}</b></td><td><strong>{{ x.nombreChofer }}@if (x.prueba) { (prueba) }</strong>
              <small class="tenue largo">{{ x.comentario || 'Sin comentario' }} · viaje {{ x.viaje }}</small></td><td class="tenue">{{ x.creado | date: 'd MMM' }}</td></tr>
          } @empty { <tr><td colspan="3" class="ayuda vacio">Todavía no hay calificaciones.</td></tr> }</tbody>
        </table>
        <app-paginador [p]="pagRecientes" nombre="calificaciones" />
      } @else if (calificaciones.error(); as e) { <p class="error" role="alert">{{ mensaje(e) }}</p> }
      @else { <p class="ayuda" role="status">Cargando…</p> }
    </section>
  `,
  styleUrl: '../tabla-panel.scss',
  styles: `
    :host { display: grid; gap: 1rem; }
    .ficha { min-width: 0; padding: 1.15rem; background: var(--superficie); border: 1px solid var(--linea); border-radius: 1.1rem; }
    .tabla-panel { table-layout: fixed; width: 100%; }
    h2 { margin-top: 0; } h3 { margin: 1.2rem 0 .5rem; }
    .col-folio { width: 6.5rem; } .col-estado { width: 7.5rem; } .col-accion { width: 2.5rem; text-align: right; }
    td strong, td small { display: block; }
    td small { font-size: .82rem; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; max-width: 100%; }
    td small.largo { white-space: normal; }
    .chip { display: inline-block; font-size: .8rem; font-weight: 700; padding: .15rem .6rem; border-radius: 999px; white-space: nowrap; }
    .chip.azul { background: #dcebfa; color: #1a5a96; } .chip.ambar { background: #fdefd2; color: #8a4b00; } .chip.verde { background: #e0f1e6; color: #1d6b3c; }
    .abre { background: none; border: 0; color: var(--tinta-suave); font-size: 1rem; cursor: pointer; padding: .25rem .4rem; border-radius: .4rem; }
    .abre:hover { background: var(--fondo-alt); }
    .texto { margin: 0 0 .5rem; white-space: pre-wrap; overflow-wrap: anywhere; }
    form, form label { display: grid; gap: .5rem; } textarea { font: inherit; resize: vertical; }
    .botones { display: flex; flex-wrap: wrap; gap: .5rem; }
    .promedio { margin: 0 0 .5rem; } .promedio b { font-family: var(--font-display); font-size: 1.6rem; }
    .vacio { text-align: center; padding: 1.25rem !important; }
    .oculto { position: absolute; width: 1px; height: 1px; overflow: hidden; clip: rect(0 0 0 0); }
    @media (max-width: 640px) { .col-folio { width: 4.6rem; } .col-estado { width: 6.2rem; } .ficha { padding: .8rem; } th, td { padding-inline: .5rem !important; } }
  `,
})
export class OpinionesSitio {
  readonly slug = input.required<string>();
  /** Cambió cuántas faltan de atender (para el número de la pestaña). */
  readonly cambio = output<void>();

  private readonly api = inject(TaxisApi);
  protected readonly mensaje = mensajeDeError;
  protected readonly telefono = enlaceTelefono;
  protected readonly asuntos = ASUNTOS_QUEJA;
  protected readonly estados = ESTADOS_QUEJA;
  protected readonly quejas = rxResource({ params: () => this.slug(), stream: ({ params }) => this.api.quejas(params) });
  protected readonly calificaciones = rxResource({ params: () => this.slug(), stream: ({ params }) => this.api.calificaciones(params) });
  protected readonly pagQuejas = new Paginacion(() => (this.quejas.hasValue() ? this.quejas.value()! : []));
  private readonly resumen = computed(() => (this.calificaciones.hasValue() ? this.calificaciones.value() : undefined));
  protected readonly pagChoferes = new Paginacion(() => this.resumen()?.choferes ?? []);
  protected readonly pagRecientes = new Paginacion(() => this.resumen()?.recientes ?? []);
  protected readonly abierta = signal<number | null>(null);
  protected readonly respuesta = signal('');
  protected readonly ocupado = signal(false);
  protected readonly aviso = signal<string | null>(null);
  protected readonly error = signal<string | null>(null);

  protected abrir(q: Queja): void {
    this.abierta.set(this.abierta() === q.id ? null : q.id);
    this.respuesta.set(q.respuesta ?? '');
  }

  protected guardar(q: Queja, estado: 'EN_REVISION' | 'RESUELTA'): void {
    this.ocupado.set(true);
    this.aviso.set(null);
    this.error.set(null);
    this.api.responderQueja(this.slug(), q.id, estado, this.respuesta().trim() || null).subscribe({
      next: (l) => {
        this.ocupado.set(false);
        this.quejas.set(l);
        this.abierta.set(null);
        this.aviso.set(`${q.folio} quedó ${estado === 'RESUELTA' ? 'resuelta' : 'en revisión'}.`);
        this.cambio.emit();
      },
      error: (e) => {
        this.ocupado.set(false);
        this.error.set(mensajeDeError(e));
      },
    });
  }
}
