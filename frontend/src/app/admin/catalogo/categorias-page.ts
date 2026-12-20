import { Component, inject, input, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { Observable, finalize } from 'rxjs';
import { CategoriaAdmin } from '../admin.model';
import { AdminApi } from '../admin.api';
import { mensajeDeError } from '../autorizacion';
import { NegocioTabs } from '../negocios/negocio-tabs';
import { Paginacion, Paginador } from '../paginacion';

/** Categorías del negocio en una tabla paginada: editar en la fila, eliminar las vacías y agregar. */
@Component({
  selector: 'app-categorias-page',
  imports: [NegocioTabs, Paginador],
  template: `
    <app-negocio-tabs [slug]="slug()" [negocio]="negocio.value()" seccion="categorias" />

    <p class="ayuda">Aparecen como filtros en la página del negocio, de menor a mayor número de orden.</p>
    @if (aviso(); as a) { <p class="exito" role="status">{{ a }}</p> }
    @if (error(); as e) { <p class="error" role="alert">{{ e }}</p> }
    @if (categorias.error(); as e) { <p class="error" role="alert">{{ mensaje(e) }}</p> }

    <table class="tabla-panel">
      <thead>
        <tr><th class="col-orden">Orden</th><th>Categoría</th><th class="col-productos solo-pc">Productos</th><th class="col-accion"><span class="oculto">Acciones</span></th></tr>
      </thead>
      <tbody>
        @for (c of pag.visibles(); track c.id) {
          <tr [class.abierta]="abierta() === c.id">
            <td class="tenue">{{ c.orden }}</td>
            <td>
              <strong>{{ c.nombre }}</strong>
              <small class="tenue">{{ c.descripcion || 'Sin descripción' }}</small>
              <small class="tenue solo-cel">{{ productos(c) }}</small>
            </td>
            <td class="tenue solo-pc sin-corte">{{ productos(c) }}</td>
            <td class="col-accion">
              <button type="button" class="abre" (click)="abrir(c.id)" [attr.aria-expanded]="abierta() === c.id"
                      [attr.aria-label]="(abierta() === c.id ? 'Cerrar ' : 'Editar ') + c.nombre">{{ abierta() === c.id ? '▴' : '✎' }}</button>
            </td>
          </tr>
          @if (abierta() === c.id) {
            <tr class="abierta detalle"><td colspan="4">
              <form class="edicion" (submit)="$event.preventDefault(); guardar(c, nombre.value, descripcion.value, orden.value)">
                <label>Nombre <input #nombre [value]="c.nombre" maxlength="80" /></label>
                <label>Orden <input #orden type="number" min="0" max="999" [value]="c.orden" /></label>
                <label class="ancho">
                  <span>Descripción <span class="opcional">(opcional)</span></span>
                  <input #descripcion [value]="c.descripcion ?? ''" maxlength="255" />
                </label>
                <div class="pie ancho">
                  <span class="ayuda">/{{ slug() }}?categoria={{ c.slug }}</span>
                  <span class="botones">
                    <button type="button" class="btn secundario" (click)="cerrar()">Cancelar</button>
                    <button type="submit" class="btn primario" [disabled]="ocupado()">Guardar</button>
                  </span>
                </div>
              </form>
              <div class="acciones-fila eliminar">
                @if (c.productos > 0) {
                  <span class="ayuda">Para eliminarla, primero cambia sus {{ productos(c) }} a otra categoría.</span>
                } @else if (confirmando() === c.id) {
                  <span>¿Eliminar «{{ c.nombre }}»? No se puede deshacer.</span>
                  <button type="button" class="btn primario peligro" (click)="eliminar(c)" [disabled]="ocupado()">Sí, eliminar</button>
                  <button type="button" class="btn secundario" (click)="confirmando.set(null)">No</button>
                } @else {
                  <button type="button" class="btn secundario" (click)="confirmando.set(c.id)">🗑️ Eliminar categoría</button>
                }
              </div>
            </td></tr>
          }
        } @empty {
          <tr><td colspan="4" class="ayuda vacio">
            {{ categorias.isLoading() ? 'Cargando… (si el servidor estaba dormido, tarda hasta un minuto)' : categorias.error() ? 'No se pudieron cargar.' : 'Todavía no hay categorías. Agrega la primera abajo.' }}
          </td></tr>
        }
      </tbody>
    </table>
    <app-paginador [p]="pag" nombre="categorías" />

    <form class="ficha agregar" (submit)="$event.preventDefault(); crear(nuevaNombre, nuevaDescripcion)">
      <h2 class="subtitulo">＋ Agregar categoría</h2>
      <div class="agregar-campos">
        <label>Nombre <input #nuevaNombre maxlength="80" placeholder="Ej. Tratamientos" /></label>
        <label>
          <span>Descripción <span class="opcional">(opcional)</span></span>
          <input #nuevaDescripcion maxlength="255" placeholder="Texto corto que ve el cliente" />
        </label>
        <button class="btn primario" type="submit" [disabled]="ocupado()">Agregar</button>
      </div>
    </form>
  `,
  styleUrl: '../tabla-panel.scss',
  styles: `
    .col-orden { width: 4.5rem; }
    .col-productos { width: 7.5rem; }
    .sin-corte { white-space: nowrap; }
    .col-accion { width: 2.5rem; text-align: right; }
    td strong, td small { display: block; }
    td small { font-size: .8rem; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; max-width: 32rem; }
    .abre { background: none; border: 0; color: var(--tinta-suave); font-size: 1rem; cursor: pointer; padding: .25rem .4rem; border-radius: .4rem; }
    .abre:hover { background: var(--fondo-alt); }
    .edicion { display: grid; grid-template-columns: minmax(0, 1fr) 7rem; gap: .5rem .75rem; align-items: end; }
    .edicion .ancho { grid-column: 1 / -1; }
    .pie { display: flex; flex-wrap: wrap; justify-content: space-between; align-items: center; gap: .5rem; }
    .botones { display: flex; gap: .5rem; }
    .eliminar { margin-top: .75rem; padding-top: .75rem; border-top: 1px dashed var(--linea); align-items: center; }
    .btn.primario.peligro { background: #c2255c; }
    .vacio { text-align: center; padding: 1.25rem !important; }
    .agregar { margin-top: 1.5rem; }
    .agregar-campos { display: grid; grid-template-columns: minmax(0, 1fr) minmax(0, 1.6fr) auto; gap: .75rem; align-items: end; }
    .oculto { position: absolute; width: 1px; height: 1px; overflow: hidden; clip: rect(0 0 0 0); }
    .solo-cel { display: none !important; }
    @media (max-width: 640px) {
      .solo-pc { display: none; }
      .solo-cel { display: block !important; }
      .agregar-campos { grid-template-columns: 1fr; }
      .edicion { grid-template-columns: minmax(0, 1fr) 5rem; }
    }
  `,
})
export class CategoriasPage {
  readonly slug = input.required<string>();
  private readonly api = inject(AdminApi);
  protected readonly mensaje = mensajeDeError;

  protected readonly negocio = rxResource({ params: () => this.slug(), stream: ({ params }) => this.api.negocio(params) });
  protected readonly categorias = rxResource({ params: () => this.slug(), stream: ({ params }) => this.api.categorias(params) });
  protected readonly pag = new Paginacion(() => this.categorias.value() ?? []);
  protected readonly abierta = signal<number | null>(null);
  protected readonly confirmando = signal<number | null>(null);
  protected readonly ocupado = signal(false);
  protected readonly aviso = signal<string | null>(null);
  protected readonly error = signal<string | null>(null);

  protected productos(c: CategoriaAdmin): string {
    return `${c.productos} ${c.productos === 1 ? 'producto' : 'productos'}`;
  }

  protected abrir(id: number): void {
    this.confirmando.set(null);
    this.abierta.set(this.abierta() === id ? null : id);
  }

  protected cerrar(): void {
    this.abierta.set(null);
    this.confirmando.set(null);
  }

  protected guardar(c: CategoriaAdmin, nombre: string, descripcion: string, orden: string): void {
    if (!nombre.trim()) return this.falla('El nombre es obligatorio.');
    const n = orden === '' ? null : Number(orden);
    this.ejecutar(this.api.editarCategoria(this.slug(), c.id, { nombre, descripcion, orden: n }), (r) => {
      this.cerrar();
      return `Guardada: ${r.nombre}.`;
    });
  }

  protected eliminar(c: CategoriaAdmin): void {
    this.ejecutar(this.api.eliminarCategoria(this.slug(), c.id), () => {
      this.cerrar();
      return `Eliminada: ${c.nombre}.`;
    });
  }

  protected crear(nombre: HTMLInputElement, descripcion: HTMLInputElement): void {
    if (!nombre.value.trim()) return this.falla('Escribe el nombre de la categoría.');
    const datos = { nombre: nombre.value, descripcion: descripcion.value };
    this.ejecutar(this.api.crearCategoria(this.slug(), datos), (r) => {
      nombre.value = '';
      descripcion.value = '';
      this.cerrar();
      // La nueva queda con el orden más alto: al final de la tabla.
      this.pag.irALaUltima();
      return `Agregada: ${r.nombre}.`;
    });
  }

  private ejecutar<R>(op: Observable<R>, exito: (r: R) => string): void {
    this.aviso.set(null);
    this.error.set(null);
    this.ocupado.set(true);
    op.pipe(finalize(() => this.ocupado.set(false))).subscribe({
      next: (r) => {
        this.aviso.set(exito(r));
        this.categorias.reload();
      },
      error: (e) => this.error.set(mensajeDeError(e)),
    });
  }

  private falla(texto: string): void {
    this.aviso.set(null);
    this.error.set(texto);
  }
}
