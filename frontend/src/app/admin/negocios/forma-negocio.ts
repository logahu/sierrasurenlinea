import { Component, computed, inject, input, linkedSignal, output, signal } from '@angular/core';
import { AdminApi } from '../admin.api';
import { FormaAtencion, NegocioAdmin } from '../admin.model';
import { mensajeDeError } from '../autorizacion';
import { FORMAS_DE_ATENCION, opcionDe } from './formas-de-atencion';

/** «¿Cómo lo contactan sus clientes?» de un negocio ya dado de alta (solo el administrador). */
@Component({
  selector: 'app-forma-negocio',
  template: `
    <section class="ficha" aria-labelledby="titulo-forma">
      <h2 id="titulo-forma" class="subtitulo">¿Cómo lo contactan sus clientes?</h2>
      @if (esServicio()) {
        <p><strong>{{ actual()?.nombre }}</strong> · {{ actual()?.ayuda }}</p>
        <p class="ayuda">Los mandados y viajes usan su propio formulario y tarifas por zona; no se cambian a otra forma.</p>
      } @else {
        <p class="ayuda">Decide cómo se ve y funciona su página. Sus productos o servicios se conservan al cambiarla.</p>
        <div class="fila">
          <select (change)="elegida.set($any($event.target).value)" aria-label="Cómo lo contactan sus clientes">
            @for (f of opciones; track f.clave) { <option [value]="f.clave" [selected]="f.clave === elegida()">{{ f.nombre }}</option> }
          </select>
          <button type="button" class="btn primario" [disabled]="guardando() || elegida() === negocio().forma" (click)="guardar()">Cambiar</button>
        </div>
        @if (opcion(elegida()); as o) { <p class="ayuda">{{ o.ayuda }} <em>Ej.: {{ o.ejemplos }}.</em></p> }
      }
      @if (error()) { <p class="error" role="alert">{{ error() }}</p> }
    </section>
  `,
  styles: `
    .fila { display: flex; gap: .5rem; flex-wrap: wrap; align-items: center; }
    .fila select { width: auto; min-width: 14rem; }
  `,
})
export class FormaNegocio {
  readonly negocio = input.required<NegocioAdmin>();
  readonly cambiado = output<NegocioAdmin>();
  private readonly api = inject(AdminApi);
  protected readonly opciones = FORMAS_DE_ATENCION.filter((f) => f.clave !== 'SERVICIO');
  protected readonly opcion = opcionDe;
  protected readonly actual = computed(() => opcionDe(this.negocio().forma));
  protected readonly esServicio = computed(() => this.negocio().forma === 'SERVICIO');
  protected readonly elegida = linkedSignal<FormaAtencion>(() => this.negocio().forma ?? 'COMPRA');
  protected readonly guardando = signal(false);
  protected readonly error = signal<string | null>(null);

  protected guardar(): void {
    this.error.set(null);
    this.guardando.set(true);
    this.api.cambiarForma(this.negocio().slug, this.elegida()).subscribe({
      next: (n) => {
        this.guardando.set(false);
        this.cambiado.emit(n);
      },
      error: (e) => {
        this.guardando.set(false);
        this.error.set(mensajeDeError(e));
      },
    });
  }
}
