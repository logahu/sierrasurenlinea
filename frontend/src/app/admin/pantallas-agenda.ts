import { Component, inject, input, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { AdminApi } from './admin.api';
import { PantallaNueva } from './admin.model';
import { mensajeDeError } from './autorizacion';

/**
 * Pantallas (TV) de la agenda: crea un enlace de solo lectura para dejar la agenda abierta en una TV, sin dejar
 * la sesión de nadie abierta. Muestra solo nombre corto del cliente, servicio y hora; se puede desactivar.
 */
@Component({
  selector: 'app-pantallas-agenda',
  template: `
    <details class="pantallas-agenda">
      <summary>📺 Ver la agenda en una TV</summary>
      <p class="ayuda">
        Crea un enlace y ábrelo en la TV del negocio: muestra la agenda (día o semana) y se actualiza sola cada minuto.
        No abre el panel ni deja tu sesión abierta, y no muestra teléfonos ni notas de los clientes.
      </p>

      @if (nueva(); as n) {
        <div class="enlace-nuevo" role="status">
          <p><strong>Enlace de «{{ n.nombre }}»</strong>: ábrelo en la TV. Cópialo ahora, no se vuelve a mostrar.</p>
          <input type="text" readonly [value]="n.url" (focus)="$any($event.target).select()" aria-label="Enlace de la pantalla" />
          <div class="acciones">
            <button type="button" class="btn primario" (click)="copiar(n)">{{ copiado() ? '✓ Copiado' : 'Copiar enlace' }}</button>
            <a class="btn secundario" [href]="n.url" target="_blank" rel="noopener">Abrir aquí</a>
          </div>
        </div>
      }

      <form class="crear" (submit)="$event.preventDefault(); crear()">
        <input type="text" maxlength="60" placeholder="Nombre, p. ej. TV de recepción" [value]="nombre()"
               (input)="nombre.set($any($event.target).value)" aria-label="Nombre de la pantalla" />
        <button type="submit" class="btn secundario" [disabled]="guardando()">Crear enlace</button>
      </form>

      @if (error(); as e) { <p class="error" role="alert">{{ e }}</p> }

      @if (lista.value()?.length) {
        <ul class="lista">
          @for (p of lista.value(); track p.id) {
            <li>
              <span><strong>{{ p.nombre }}</strong>
                <small> · {{ p.ultimoUso ? 'en uso, visto ' + fecha(p.ultimoUso) : 'aún no se abre' }}</small></span>
              <button type="button" class="btn secundario" [disabled]="guardando()" (click)="desactivar(p.id, p.nombre)">Desactivar</button>
            </li>
          }
        </ul>
      }
    </details>
  `,
  styles: `
    .pantallas-agenda { margin: 0 0 1rem; padding: .75rem 1rem; border: 1px solid var(--borde, #3a332f); border-radius: 12px; }
    summary { cursor: pointer; font-weight: 600; }
    .ayuda { font-size: .9rem; opacity: .8; }
    .crear, .acciones { display: flex; gap: .5rem; flex-wrap: wrap; margin: .5rem 0; }
    .crear input, .enlace-nuevo input { flex: 1; min-width: 14rem; padding: .5rem .75rem; border-radius: 8px; }
    .enlace-nuevo input { width: 100%; box-sizing: border-box; }
    .enlace-nuevo { padding: .75rem; border-radius: 10px; background: rgba(95, 177, 135, .12); margin: .5rem 0; }
    .lista { list-style: none; padding: 0; margin: .5rem 0 0; display: grid; gap: .4rem; }
    .lista li { display: flex; justify-content: space-between; align-items: center; gap: .5rem; }
    .error { color: #e03131; }
  `,
})
export class PantallasAgenda {
  /** Slug del negocio. */
  readonly negocio = input.required<string>();

  private readonly api = inject(AdminApi);
  protected readonly nombre = signal('TV de recepción');
  protected readonly nueva = signal<PantallaNueva | null>(null);
  protected readonly copiado = signal(false);
  protected readonly guardando = signal(false);
  protected readonly error = signal<string | null>(null);

  protected readonly lista = rxResource({
    params: () => this.negocio(),
    stream: ({ params }) => this.api.pantallas(params),
  });

  protected fecha(iso: string): string {
    return new Date(iso).toLocaleString('es-MX', { day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit' });
  }

  protected crear(): void {
    const nombre = this.nombre().trim();
    if (!nombre) {
      this.error.set('Ponle un nombre, por ejemplo «TV de recepción».');
      return;
    }
    this.error.set(null);
    this.guardando.set(true);
    this.api.crearPantalla(this.negocio(), nombre).subscribe({
      next: (n) => {
        this.nueva.set(n);
        this.copiado.set(false);
        this.guardando.set(false);
        this.lista.reload();
      },
      error: (e) => {
        this.error.set(mensajeDeError(e));
        this.guardando.set(false);
      },
    });
  }

  protected copiar(n: PantallaNueva): void {
    void navigator.clipboard?.writeText(n.url).then(() => this.copiado.set(true));
  }

  protected desactivar(id: number, nombre: string): void {
    if (!confirm(`¿Desactivar «${nombre}»? La TV que lo use dejará de mostrar la agenda.`)) return;
    this.guardando.set(true);
    this.api.desactivarPantalla(this.negocio(), id).subscribe({
      next: () => {
        if (this.nueva()?.id === id) this.nueva.set(null);
        this.guardando.set(false);
        this.lista.reload();
      },
      error: (e) => {
        this.error.set(mensajeDeError(e));
        this.guardando.set(false);
      },
    });
  }
}
