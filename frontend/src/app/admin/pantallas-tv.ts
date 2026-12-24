import { HttpClient } from '@angular/common/http';
import { DatePipe } from '@angular/common';
import { Component, computed, inject, input, linkedSignal, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { environment } from '../../environments/environment';
import { Dialogo } from '../compartido/dialogo';
import { mensajeDeError } from './autorizacion';

interface Pantalla { id: number; nombre: string; creado: string; ultimoUso: string | null }
interface PantallaNueva { id: number; nombre: string; url: string }

/**
 * Crea y cancela los enlaces para dejar abierta en una TV la agenda (`agenda`) o la base (`taxis`). El
 * enlace es de solo lectura, no abre el panel y solo se ve al crearlo.
 */
@Component({
  selector: 'app-pantallas-tv',
  imports: [DatePipe],
  template: `
    <details class="pantallas-tv">
      <summary>Pantalla para TV</summary>
      <p class="ayuda">Crea un enlace y ábrelo en el navegador de la TV. Muestra {{ deTaxis()
        ? 'los viajes, las unidades y el rol de turnos, sin el nombre ni el teléfono del pasajero'
        : 'las citas de hoy, sin teléfonos ni notas de los clientes' }}, y se actualiza sola. No abre el panel ni deja tu sesión abierta.</p>
      @if (nueva(); as n) {
        <div class="nueva" role="status">
          <p><strong>Enlace de «{{ n.nombre }}».</strong> Cópialo ahora: no se vuelve a mostrar.</p>
          <input type="text" readonly [value]="n.url" (focus)="$any($event.target).select()" aria-label="Enlace de la pantalla" />
          <div class="fila">
            <button type="button" class="btn primario" (click)="copiar(n)">{{ copiado() ? 'Copiado' : 'Copiar enlace' }}</button>
            <a class="btn" [href]="n.url" target="_blank" rel="noopener">Abrir aquí</a>
          </div>
        </div>
      }
      <form class="fila" (submit)="$event.preventDefault(); crear()">
        <label>Nombre de la pantalla
          <input type="text" maxlength="60" [value]="nombre()" (input)="nombre.set($any($event.target).value)" /></label>
        <button type="submit" class="btn" [class.primario]="!nueva()" [disabled]="ocupado() || !nombre().trim()">Crear enlace</button>
      </form>
      @if (error() ?? (lista.error() ? mensaje(lista.error()) : null); as e) { <p class="error" role="alert">{{ e }}</p> }
      @if (lista.hasValue() && lista.value().length) {
        <ul>
          @for (p of lista.value(); track p.id) {
            <li><span><strong>{{ p.nombre }}</strong>
                <small>{{ p.ultimoUso ? 'Se usó el ' + (p.ultimoUso | date: "d 'de' MMMM, h:mm a") : 'Todavía no se abre' }}</small></span>
              <button type="button" class="btn peligro" [disabled]="ocupado()" (click)="cancelar(p)">Cancelar</button></li>
          }
        </ul>
      }
    </details>
  `,
  styles: `
    .pantallas-tv { margin: 0 0 1rem; padding: .8rem 1rem; border: 1px solid var(--linea); border-radius: .9rem; background: var(--superficie); }
    summary { cursor: pointer; font-weight: 700; }
    .fila { display: flex; flex-wrap: wrap; align-items: end; gap: .6rem; margin: .6rem 0 0; }
    .fila label { flex: 1 1 14rem; max-width: 24rem; }
    .nueva { padding: .8rem 1rem; border-radius: .8rem; background: color-mix(in srgb, var(--follaje) 12%, var(--superficie)); }
    .nueva p { margin: 0 0 .5rem; } .nueva input { width: 100%; }
    ul { list-style: none; margin: .9rem 0 0; padding: 0; display: grid; gap: .4rem; }
    li { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: .6rem; padding: .5rem 0; border-top: 1px solid var(--linea); }
    small { display: block; color: var(--tinta-suave); }
    a.btn { text-decoration: none; }
  `,
})
export class PantallasTv {
  readonly slug = input.required<string>();
  readonly modulo = input.required<'agenda' | 'taxis'>();

  private readonly http = inject(HttpClient);
  private readonly dialogo = inject(Dialogo);
  protected readonly mensaje = mensajeDeError;
  protected readonly deTaxis = computed(() => this.modulo() === 'taxis');
  private readonly url = computed(() => `${environment.apiUrl}/admin/pantallas/${this.slug()}/${this.modulo()}`);
  protected readonly lista = rxResource({ params: () => this.url(), stream: ({ params }) => this.http.get<Pantalla[]>(params) });
  protected readonly nombre = linkedSignal(() => (this.deTaxis() ? 'TV de la base' : 'TV de recepción'));
  protected readonly nueva = linkedSignal<PantallaNueva | null>(() => { void this.url(); return null; });
  protected readonly copiado = signal(false);
  protected readonly ocupado = signal(false);
  protected readonly error = signal<string | null>(null);

  protected crear(): void {
    this.empezar();
    this.http.post<PantallaNueva>(this.url(), { nombre: this.nombre().trim() }).subscribe({
      next: (n) => {
        this.nueva.set(n);
        this.copiado.set(false);
        this.terminar();
      },
      error: (e: unknown) => this.fallo(e),
    });
  }

  protected async cancelar(p: Pantalla): Promise<void> {
    if (!(await this.dialogo.confirmar(`La TV que use «${p.nombre}» dejará de mostrarse. Para volver a usarla se crea otro enlace.`,
      { titulo: 'Cancelar pantalla', aceptar: 'Cancelar pantalla', cancelar: 'Regresar', peligro: true }))) return;
    this.empezar();
    this.http.delete(`${this.url()}/${p.id}`).subscribe({
      next: () => {
        if (this.nueva()?.id === p.id) this.nueva.set(null);
        this.terminar();
      },
      error: (e: unknown) => this.fallo(e),
    });
  }

  protected copiar(n: PantallaNueva): void {
    navigator.clipboard?.writeText(n.url).then(() => this.copiado.set(true), () => undefined);
  }

  private empezar(): void {
    this.ocupado.set(true);
    this.error.set(null);
  }

  private terminar(): void {
    this.ocupado.set(false);
    this.lista.reload();
  }

  private fallo(e: unknown): void {
    this.ocupado.set(false);
    this.error.set(mensajeDeError(e));
  }
}
