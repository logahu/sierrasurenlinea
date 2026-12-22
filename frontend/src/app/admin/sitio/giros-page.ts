import { Component, computed, inject, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { Observable } from 'rxjs';
import { IconoGiro } from '../../catalogo/icono-giro';
import { AdminApi } from '../admin.api';
import { mensajeDeError } from '../autorizacion';
import { GiroAdmin, direccionGiro, moverGiro } from './giros';
import { Dialogo } from '../../compartido/dialogo';

/**
 * Giros de la portada: las «calles» en que se agrupan los negocios. Se agregan, se renombran, se les
 * cambia el ícono y se ordenan. La dirección no cambia (va en los enlaces). Uno con negocios no se
 * elimina: primero se mueven a otro giro desde la ficha de cada negocio.
 */
@Component({
  selector: 'app-giros-page',
  imports: [IconoGiro],
  template: `
    <h1>Giros</h1>
    <p class="ayuda">Agrupan los negocios en la portada y en el alta de un negocio nuevo. Un giro sin negocios publicados no se
      muestra en la portada.</p>

    <section class="ficha" aria-labelledby="t-nuevo">
      <h2 id="t-nuevo">Nuevo giro</h2>
      <form class="nuevo" (submit)="$event.preventDefault(); crear()" novalidate>
        <label>Nombre <input maxlength="60" [value]="nombre()" (input)="nombre.set($any($event.target).value)"
                             placeholder="Servicios educativos" /></label>
        <p class="direccion">Dirección: <code>sierrasurenlinea.com.mx/giro/{{ direccion() || '…' }}</code></p>
        <fieldset class="galeria">
          <legend>Ícono</legend>
          @for (i of iconos(); track i) {
            <button type="button" class="icono" [class.elegido]="icono() === i" [attr.aria-pressed]="icono() === i"
                    [attr.aria-label]="i" [title]="i" (click)="icono.set(i)"><app-icono-giro [icono]="i" /></button>
          }
        </fieldset>
        @if (error(); as e) { <p class="error" role="alert">{{ e }}</p> }
        @if (aviso(); as a) { <p class="exito" role="status">{{ a }}</p> }
        <div><button type="submit" class="btn primario" [disabled]="ocupado()">Agregar giro</button></div>
      </form>
    </section>

    <section aria-labelledby="t-lista">
      <h2 id="t-lista">En la portada, en este orden</h2>
      <ol class="giros">
        @for (g of giros(); track g.slug; let primero = $first; let ultimo = $last) {
          <li>
            @if (editando() === g.slug) {
              <form class="edicion" (submit)="$event.preventDefault(); guardar(g)">
                <label>Nombre <input maxlength="60" [value]="nombreEdicion()" (input)="nombreEdicion.set($any($event.target).value)" /></label>
                <fieldset class="galeria">
                  <legend>Ícono</legend>
                  @for (i of iconos(); track i) {
                    <button type="button" class="icono" [class.elegido]="iconoEdicion() === i" [attr.aria-pressed]="iconoEdicion() === i"
                            [attr.aria-label]="i" [title]="i" (click)="iconoEdicion.set(i)"><app-icono-giro [icono]="i" /></button>
                  }
                </fieldset>
                <div class="acciones">
                  <button type="submit" class="btn primario" [disabled]="ocupado()">Guardar</button>
                  <button type="button" class="btn" (click)="editando.set(null)">Cancelar</button>
                </div>
              </form>
            } @else {
              <span class="dibujo"><app-icono-giro [icono]="g.icono" /></span>
              <div class="datos">
                <strong>{{ g.nombre }}</strong>
                <small>/giro/{{ g.slug }} · {{ g.negocios === 0 ? 'sin negocios' : g.negocios === 1 ? '1 negocio' : g.negocios + ' negocios' }}</small>
                @if (g.negocios) { <small class="nombres">{{ g.nombres.join(', ') }}</small> }
              </div>
              <span class="acciones">
                <button type="button" class="btn chico" [disabled]="primero || ocupado()" (click)="mover(g.slug, -1)"
                        [attr.aria-label]="'Subir ' + g.nombre">↑</button>
                <button type="button" class="btn chico" [disabled]="ultimo || ocupado()" (click)="mover(g.slug, 1)"
                        [attr.aria-label]="'Bajar ' + g.nombre">↓</button>
                <button type="button" class="btn" (click)="editar(g)">Editar</button>
                <button type="button" class="btn peligro" [disabled]="ocupado()" (click)="eliminar(g)"
                        [title]="g.negocios ? 'Primero mueve sus negocios a otro giro' : ''">Eliminar</button>
              </span>
            }
          </li>
        }
      </ol>
      @if (datos.error(); as e) { <p class="error" role="alert">{{ mensaje(e) }}</p> }
      @if (errorLista(); as e) { <p class="error" role="alert">{{ e }}</p> }
    </section>
  `,
  styles: `
    .ficha { border: 1px solid var(--linea); border-radius: .75rem; background: var(--superficie); padding: .9rem 1rem; margin-bottom: 1.25rem; }
    h2 { font-size: 1.05rem; margin: 0 0 .6rem; }
    .nuevo, .edicion { display: grid; gap: .6rem; }
    label { display: grid; gap: .25rem; font-size: .85rem; font-weight: 600; max-width: 28rem; }
    .direccion { margin: 0; font-size: .85rem; color: var(--tinta-suave); }
    .galeria { border: 0; padding: 0; margin: 0; display: flex; flex-wrap: wrap; gap: .35rem; }
    .galeria legend { font-size: .85rem; font-weight: 600; margin-bottom: .3rem; }
    .icono { width: 2.6rem; height: 2.6rem; display: grid; place-items: center; border: 1px solid var(--linea); border-radius: .6rem;
             background: var(--superficie); color: var(--tinta); cursor: pointer; font-size: 1.1rem; }
    .icono.elegido { border-color: var(--follaje); color: var(--follaje); background: color-mix(in srgb, var(--follaje) 12%, var(--superficie));
                     box-shadow: 0 0 0 2px color-mix(in srgb, var(--follaje) 35%, transparent); }
    .giros { list-style: none; margin: 0; padding: 0; border: 1px solid var(--linea); border-radius: .75rem; background: var(--superficie); }
    .giros > li { display: flex; align-items: center; gap: .8rem; padding: .6rem .9rem; border-bottom: 1px solid var(--linea); flex-wrap: wrap; }
    .giros > li:last-child { border-bottom: 0; }
    .dibujo { font-size: 1.3rem; color: var(--follaje); width: 2rem; display: grid; place-items: center; }
    .datos { flex: 1 1 14rem; display: grid; }
    .datos small { color: var(--tinta-suave); }
    .nombres { font-size: .8rem; }
    .acciones { display: inline-flex; flex-wrap: wrap; gap: .35rem; }
    .btn.chico { min-width: 2.2rem; padding-inline: .5rem; }
    .edicion { flex: 1 1 100%; }
  `,
})
export class GirosPage {
  private readonly dialogo = inject(Dialogo);
  private readonly api = inject(AdminApi);
  protected readonly mensaje = mensajeDeError;

  protected readonly datos = rxResource({ stream: () => this.api.giros() });
  protected readonly giros = computed(() => (this.datos.hasValue() ? this.datos.value().giros : []));
  protected readonly iconos = computed(() => (this.datos.hasValue() ? this.datos.value().iconos : []));

  protected readonly nombre = signal('');
  protected readonly icono = signal('');
  protected readonly direccion = computed(() => direccionGiro(this.nombre()));
  protected readonly editando = signal<string | null>(null);
  protected readonly nombreEdicion = signal('');
  protected readonly iconoEdicion = signal('');
  protected readonly ocupado = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly errorLista = signal<string | null>(null);
  protected readonly aviso = signal<string | null>(null);

  protected crear(): void {
    this.aviso.set(null);
    if (!this.nombre().trim()) return this.error.set('Escribe el nombre.');
    if (!this.icono()) return this.error.set('Elige el ícono.');
    this.hacer(this.api.crearGiro({ nombre: this.nombre().trim(), icono: this.icono() }), this.error, (g) => {
      this.nombre.set('');
      this.icono.set('');
      this.aviso.set(`Listo: «${g.nombre}» ya se puede elegir al dar de alta un negocio.`);
    });
  }

  protected editar(g: GiroAdmin): void {
    this.errorLista.set(null);
    this.nombreEdicion.set(g.nombre);
    this.iconoEdicion.set(g.icono);
    this.editando.set(g.slug);
  }

  protected guardar(g: GiroAdmin): void {
    this.hacer(this.api.editarGiro(g.slug, { nombre: this.nombreEdicion().trim(), icono: this.iconoEdicion() }),
      this.errorLista, () => this.editando.set(null));
  }

  protected mover(slug: string, paso: -1 | 1): void {
    const orden = moverGiro(this.giros().map((g) => g.slug), slug, paso);
    this.hacer(this.api.ordenarGiros(orden), this.errorLista, () => {});
  }

  protected async eliminar(g: GiroAdmin): Promise<void> {
    this.errorLista.set(null);
    if (g.negocios) {
      this.errorLista.set(`«${g.nombre}» tiene ${g.negocios === 1 ? '1 negocio' : g.negocios + ' negocios'} (${g.nombres.join(', ')}). `
        + 'Cámbialos a otro giro desde la ficha de cada negocio y luego elimínalo.');
      return;
    }
    if (!(await this.dialogo.confirmar(`Se eliminará el giro «${g.nombre}».`,
      { titulo: '¿Eliminar el giro?', aceptar: 'Eliminar', peligro: true }))) return;
    this.hacer(this.api.eliminarGiro(g.slug), this.errorLista, () => {});
  }

  private hacer<T>(op: Observable<T>, error: ReturnType<typeof signal<string | null>>, listo: (r: T) => void): void {
    this.ocupado.set(true);
    error.set(null);
    op.subscribe({
      next: (r) => {
        this.ocupado.set(false);
        listo(r);
        this.datos.reload();
      },
      error: (e: unknown) => {
        this.ocupado.set(false);
        error.set(mensajeDeError(e));
      },
    });
  }
}
