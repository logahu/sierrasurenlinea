import { Component, inject, input, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { AdminApi } from '../admin.api';
import { RetoqueServicio } from '../admin.model';
import { mensajeDeError } from '../autorizacion';

/** Días que se ofrecen para el aviso de retoque (el servidor acepta de 7 a 365). */
export const DIAS_RETOQUE = [7, 10, 14, 15, 21, 30, 45, 60, 90, 180];

/** «Cada 15 días», «Cada 3 meses»… o «Sin aviso». */
export function textoRetoque(dias: number | null): string {
  if (dias === null) return 'Sin aviso';
  if (dias % 30 === 0 && dias >= 60) return `A los ${dias / 30} meses`;
  return `A los ${dias} días`;
}

/**
 * Aviso de retoque por WhatsApp: a los N días de una cita realizada se invita al cliente a volver por
 * el servicio (p. ej. retoque de pestañas a los 15 días). Solo a clientes que aceptaron promociones.
 */
@Component({
  selector: 'app-retoques-servicio',
  template: `
    <section class="ficha">
      <h2>Aviso de retoque</h2>
      <p class="ayuda">
        A los días que elijas después de una cita realizada, le llega al cliente un WhatsApp para volver
        a apartar, con botones «Apartar mi cita», «Ahora no» y «No recibir avisos». Solo a clientes que
        aceptaron promociones, y no si ya apartaron otra cita. Necesita el WhatsApp del negocio conectado.
      </p>
      @if (retoques.hasValue()) {
        @if (retoques.value().length) {
          <ul class="retoques">
            @for (r of retoques.value(); track r.productoId) {
              <li>
                <span><strong>{{ r.servicio }}</strong><small>{{ r.categoria }}</small></span>
                <select [attr.aria-label]="'Aviso de retoque de ' + r.servicio" [disabled]="guardando() === r.productoId"
                        (change)="cambiar(r, $any($event.target).value)">
                  <option value="" [selected]="r.dias === null">Sin aviso</option>
                  @for (d of opciones(r); track d) { <option [value]="d" [selected]="d === r.dias">{{ texto(d) }}</option> }
                </select>
              </li>
            }
          </ul>
        } @else {
          <p class="ayuda">Agrega servicios en el catálogo para configurar sus avisos.</p>
        }
      } @else if (retoques.isLoading()) {
        <p class="ayuda">Cargando…</p>
      }
      @if (aviso(); as a) { <p class="exito" role="status">{{ a }}</p> }
      @if (error(); as e) { <p class="error" role="alert">{{ e }}</p> }
    </section>
  `,
  styles: `
    .ficha h2 { margin: 0 0 .25rem; font-size: 1.15rem; }
    .retoques { list-style: none; margin: .75rem 0 0; padding: 0; border: 1px solid var(--linea); border-radius: .75rem; overflow: hidden; }
    .retoques li { display: flex; justify-content: space-between; align-items: center; gap: 1rem; padding: .55rem .8rem; border-bottom: 1px solid var(--linea); }
    .retoques li:last-child { border-bottom: 0; }
    .retoques small { display: block; color: var(--tinta-suave); font-size: .8rem; }
    .retoques select { width: auto; }
  `,
})
export class RetoquesServicio {
  readonly slug = input.required<string>();
  private readonly api = inject(AdminApi);

  protected readonly retoques = rxResource({ params: () => this.slug(), stream: ({ params }) => this.api.retoques(params) });
  protected readonly guardando = signal<number | null>(null);
  protected readonly aviso = signal<string | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly texto = textoRetoque;

  /** Las opciones de siempre, más el valor guardado si no es una de ellas. */
  protected opciones(r: RetoqueServicio): number[] {
    return r.dias !== null && !DIAS_RETOQUE.includes(r.dias) ? [...DIAS_RETOQUE, r.dias].sort((a, b) => a - b) : DIAS_RETOQUE;
  }

  protected cambiar(r: RetoqueServicio, valor: string): void {
    const dias = valor === '' ? null : +valor;
    this.guardando.set(r.productoId);
    this.aviso.set(null);
    this.error.set(null);
    this.api.cambiarRetoque(this.slug(), r.productoId, dias).subscribe({
      next: (n) => {
        this.guardando.set(null);
        this.retoques.update((l) => l?.map((x) => (x.productoId === n.productoId ? n : x)));
        this.aviso.set(dias === null ? `${n.servicio}: sin aviso de retoque.` : `${n.servicio}: aviso ${textoRetoque(dias).toLowerCase()}.`);
      },
      error: (e) => {
        this.guardando.set(null);
        this.error.set(mensajeDeError(e));
        this.retoques.reload();
      },
    });
  }
}
