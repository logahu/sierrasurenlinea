import { CurrencyPipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Component, DestroyRef, computed, effect, inject, input, output, signal } from '@angular/core';
import { environment } from '../../environments/environment';
import { mensajeDeError } from '../admin/autorizacion';
import { Avatar } from '../compartido/avatar';
import { Dialogo } from '../compartido/dialogo';
import { Negocio } from './catalogo.model';
import { enlaceTelefono, enlaceWhatsapp } from './contacto';
import { Encargo, avanceDe, pasosDe, textoEncargo } from './encargo-seguimiento';

/** Seguimiento de un encargo: en qué va, quién lo lleva y cancelar antes de que lo acepten. */
@Component({
  selector: 'app-mi-encargo',
  imports: [Avatar, CurrencyPipe],
  template: `
    @if (encargo(); as e) {
      <section class="encargo" [class.cancelado]="e.estado === 'CANCELADO'" aria-live="polite">
        <header><strong>{{ e.tipo }}</strong><small>{{ e.folio }}@if (e.prueba) { · prueba }</small></header>
        <h3>{{ texto() }}</h3>
        @if (avance() >= 0) {
          <ol class="pasos" aria-label="Avance del encargo">
            @for (p of pasos(); track p; let i = $index) {
              <li [class.hecho]="i <= avance()" [attr.aria-current]="i === avance() ? 'step' : null">{{ p }}</li>
            }
          </ol>
        }
        @if (e.repartidor; as r) {
          <div class="repartidor">
            <app-avatar class="foto" [avatar]="r.avatar" [nombre]="r.nombre" />
            <div><small>{{ e.modo === 'VIAJE' ? 'Te lleva' : 'Lo lleva' }}</small><strong>{{ r.nombre }}</strong></div>
            @if (r.telefono) { <a class="btn llamar" [href]="tel(r.telefono)">Llamar</a> }
          </div>
        }
        <p class="datos">{{ e.entregar }}@if (e.colonia) { · {{ e.colonia }} }
          @if (e.cuando) { <br />{{ e.cuando }} }
          @if (e.totalEstimado) { · aprox. {{ e.totalEstimado | currency: 'MXN' : 'symbol-narrow' : '1.0-2' }} }</p>
        @if (error(); as m) { <p class="error" role="alert">{{ m }}</p> }
        @if (activo()) {
          <div class="acciones">
            <a class="btn" [href]="whatsapp()" target="_blank" rel="noopener">Escribir por WhatsApp</a>
            @if (e.puedeCancelar) {
              <button type="button" class="btn peligro" (click)="cancelar()" [disabled]="ocupado()">{{ ocupado() ? 'Cancelando…' : 'Cancelar encargo' }}</button>
            }
          </div>
        }
      </section>
    }
  `,
  styles: `
    :host { display: block; }
    .encargo { display: grid; gap: .85rem; padding: 1.25rem; color: #1d2433; background: #fff; border: 1px solid var(--t-linea); border-left: 5px solid #d9480f; border-radius: 1.1rem;
      box-shadow: 0 1px 2px rgb(29 36 51 / .06), 0 6px 20px rgb(29 36 51 / .07); }
    .encargo.cancelado { border-left-color: #868e96; }
    header { display: flex; justify-content: space-between; gap: 1rem; }
    small, .datos { color: #556072; }
    h3 { margin: 0; font-family: var(--t-fuente-titulo); font-size: 1.6rem; line-height: 1.1; }
    p { margin: 0; line-height: 1.45; }
    .pasos { list-style: none; margin: 0; padding: 0; display: grid; grid-template-columns: repeat(4, 1fr); gap: .3rem; font-size: .85rem; text-align: center; }
    .pasos li { padding-top: .45rem; border-top: 4px solid var(--t-linea); color: #556072; }
    .pasos li.hecho { border-color: #d9480f; color: inherit; }
    .pasos li[aria-current] { font-weight: 700; }
    .repartidor { display: flex; align-items: center; gap: .8rem; padding: .7rem; border-radius: .8rem; background: #fff4ec; }
    .repartidor > div { display: grid; flex: 1; min-width: 0; }
    .foto { width: 3.2rem; height: 3.2rem; }
    .acciones { display: flex; flex-wrap: wrap; gap: .5rem; }
    .btn { font: inherit; font-weight: 700; text-align: center; text-decoration: none; padding: .6rem 1.1rem; border: 1px solid #cfd8e3; border-radius: 999px; background: #fff; color: #0d7a3f; cursor: pointer; }
    .btn.llamar { background: #d9480f; border-color: #d9480f; color: #fff; }
    .btn.peligro { color: #c92a2a; border-color: #f3c4c4; }
    .btn:disabled { opacity: .6; cursor: default; }
    .btn:focus-visible { outline: 3px solid #1864ab; outline-offset: 2px; }
    .error { color: #a51111; font-weight: 600; }
  `,
})
export class MiEncargo {
  readonly id = input.required<number>();
  readonly negocio = input.required<Pick<Negocio, 'whatsapp' | 'nombre'>>();
  /** Si ya se tiene, se pinta de inmediato. */
  readonly inicial = input<Encargo | null>(null);

  /** El cliente lo acaba de cancelar. */
  readonly cancelado = output<void>();

  private readonly http = inject(HttpClient);
  private readonly dialogo = inject(Dialogo);
  private readonly base = `${environment.apiUrl}/clientes/encargos`;
  private readonly visto = signal<Encargo | null>(null);
  protected readonly encargo = computed(() => this.visto() ?? this.inicial());
  protected readonly activo = computed(() => ['NUEVO', 'ACEPTADO', 'EN_CAMINO'].includes(this.encargo()?.estado ?? ''));
  protected readonly texto = computed(() => textoEncargo(this.encargo()!));
  protected readonly pasos = computed(() => pasosDe(this.encargo()!.modo));
  protected readonly avance = computed(() => avanceDe(this.encargo()!.estado));
  protected readonly ocupado = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly tel = enlaceTelefono;
  protected readonly whatsapp = computed(() =>
    enlaceWhatsapp(this.negocio().whatsapp, `Hola ${this.negocio().nombre}, escribo por mi encargo ${this.encargo()?.folio}.`));

  constructor() {
    effect(() => {
      if (!this.inicial()) this.actualizar(this.id());
    });
    // Cada 15 s, solo con la página a la vista y mientras siga en curso; al volver, de inmediato.
    const revisar = () => {
      if (document.visibilityState === 'visible' && !this.ocupado() && (this.activo() || !this.encargo())) this.actualizar(this.id());
    };
    const reloj = setInterval(revisar, 15_000);
    document.addEventListener('visibilitychange', revisar);
    inject(DestroyRef).onDestroy(() => {
      clearInterval(reloj);
      document.removeEventListener('visibilitychange', revisar);
    });
  }

  private actualizar(id: number): void {
    this.http.get<Encargo>(`${this.base}/${id}`).subscribe({ next: (e) => this.visto.set(e), error: () => undefined });
  }

  protected async cancelar(): Promise<void> {
    const e = this.encargo();
    if (!e || this.ocupado()) return;
    const si = await this.dialogo.confirmar(`${e.tipo} · ${e.folio}. Todavía nadie lo ha aceptado.`,
      { titulo: '¿Cancelar tu encargo?', aceptar: 'Sí, cancelar', cancelar: 'No, regresar', peligro: true });
    if (!si) return;
    this.ocupado.set(true);
    this.error.set(null);
    this.http.post<Encargo>(`${this.base}/${e.id}/cancelar`, {}).subscribe({
      next: (x) => {
        this.visto.set(x);
        this.ocupado.set(false);
        this.cancelado.emit();
      },
      error: (err) => {
        // Lo más común: lo aceptaron en ese momento. Se muestra el motivo y en qué quedó.
        this.error.set(mensajeDeError(err));
        this.ocupado.set(false);
        this.actualizar(e.id);
      },
    });
  }
}
