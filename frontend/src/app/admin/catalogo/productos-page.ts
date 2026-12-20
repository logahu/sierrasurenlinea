import { esTaxi } from '../../catalogo/taxi';
import { Component, computed, inject, input, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { precioConUnidad } from '../../catalogo/contacto';
import { ProductoAdmin } from '../admin.model';
import { AdminApi } from '../admin.api';
import { mensajeDeError } from '../autorizacion';
import { NegocioTabs } from '../negocios/negocio-tabs';
import { Paginacion, Paginador } from '../paginacion';
import { textosCatalogo } from './textos';

/** Normaliza para buscar sin importar acentos ni mayúsculas. */
export function paraBuscar(texto: string): string {
  return texto.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase().trim();
}

@Component({
  selector: 'app-productos-page',
  imports: [RouterLink, NegocioTabs, Paginador],
  template: `
    <app-negocio-tabs [slug]="slug()" [negocio]="negocio.value()" />

    <div class="barra-lista">
      <input type="search" [placeholder]="'Buscar ' + textos().singular" [value]="busqueda()"
             (input)="buscar($any($event.target).value)" aria-label="Buscar" />
      <a class="btn primario" [routerLink]="['/admin/negocios', slug(), 'productos', 'nuevo']">+ Agregar {{ textos().singular }}</a>
    </div>

    @if (categorias().length > 1) {
      <div class="chips" role="group" aria-label="Filtrar por categoría">
        <button type="button" [class.activo]="categoria() === null" (click)="filtrar(null)">Todas</button>
        @for (c of categorias(); track c.id) {
          <button type="button" [class.activo]="categoria() === c.id" (click)="filtrar(c.id)">{{ c.nombre }}</button>
        }
      </div>
    }

    @if (aviso(); as a) { <p class="exito" role="status">{{ a }}</p> }
    @if (error(); as e) {
      <p class="error" role="alert">{{ e }}</p>
    }
    @if (productos.error(); as e) {
      <p class="error" role="alert">{{ mensaje(e) }}</p>
    } @else if (productos.isLoading() && !productos.hasValue()) {
      <p class="ayuda" role="status">Cargando…</p>
    } @else {
      <p class="ayuda">{{ visibles() }} de {{ (productos.value() ?? []).length }} a la vista en el sitio.</p>
    }

    <table class="tabla-panel">
      <thead>
        <tr>
          <th class="col-foto"><span class="oculto">Foto</span></th>
          <th>{{ textos().singular }}</th>
          <th class="col-precio solo-pc">Precio</th>
          <th class="col-vista">En el sitio</th>
          <th class="col-acciones"><span class="oculto">Acciones</span></th>
        </tr>
      </thead>
      <tbody>
        @for (p of pag.visibles(); track p.id) {
          <tr [class.inactivo]="!p.disponible" [class.abierta]="borrando() === p.id">
            <td><img class="miniatura" [src]="p.imagenUrl" alt="" width="40" height="40" loading="lazy" /></td>
            <td>
              <a class="nombre" [routerLink]="['/admin/negocios', slug(), 'productos', p.id]">
                {{ p.nombre }}@if (p.destacado) { <span class="estrella" title="Destacado en la portada"> ★</span> }
              </a>
              <small class="tenue">{{ p.categoriaNombre }}<span class="solo-cel"> · {{ precio(p) }}</span></small>
            </td>
            <td class="solo-pc sin-corte">{{ precio(p) }}</td>
            <td>
              <label class="interruptor" [title]="p.disponible ? 'Se ve en el sitio' : 'Oculto'">
                <input type="checkbox" role="switch" [checked]="p.disponible" [disabled]="cambiando() === p.id"
                       (change)="alternar(p, $any($event.target).checked)" />
                <span>{{ p.disponible ? 'A la vista' : 'Oculto' }}</span>
              </label>
            </td>
            <td class="col-acciones sin-corte">
              <a class="accion" [routerLink]="['/admin/negocios', slug(), 'productos', p.id]" [attr.aria-label]="'Editar ' + p.nombre" title="Editar">✎</a>
              <button type="button" class="accion" (click)="pedirBorrar(p.id)" [attr.aria-expanded]="borrando() === p.id"
                      [attr.aria-label]="'Eliminar ' + p.nombre" title="Eliminar">🗑️</button>
            </td>
          </tr>
          @if (borrando() === p.id) {
            <tr class="abierta detalle"><td colspan="5">
              <div class="acciones-fila confirmar">
                @if (noSeBorra(); as motivo) {
                  <span>{{ motivo }}</span>
                  @if (p.disponible) {
                    <button type="button" class="btn primario" (click)="ocultar(p)" [disabled]="cambiando() === p.id">Ocultarlo</button>
                  }
                  <button type="button" class="btn secundario" (click)="cerrar()">Cerrar</button>
                } @else {
                  <span>¿Eliminar «{{ p.nombre }}»? No se puede deshacer.</span>
                  <button type="button" class="btn primario peligro" (click)="eliminar(p)" [disabled]="ocupado()">Sí, eliminar</button>
                  <button type="button" class="btn secundario" (click)="cerrar()">No</button>
                }
              </div>
            </td></tr>
          }
        } @empty {
          @if (productos.hasValue()) {
            <tr><td colspan="5" class="ayuda vacio">No hay {{ textos().plural.toLowerCase() }} que coincidan.</td></tr>
          }
        }
      </tbody>
    </table>
    <app-paginador [p]="pag" [nombre]="textos().plural.toLowerCase()" />
  `,
  styleUrl: '../tabla-panel.scss',
  styles: `
    .col-foto { width: 3.5rem; }
    .col-precio { width: 7rem; }
    .col-vista { width: 8.5rem; }
    .col-acciones { width: 5rem; text-align: right; }
    .miniatura { display: block; width: 40px; height: 40px; border-radius: .5rem; object-fit: cover; background: var(--fondo-alt); }
    .nombre { display: block; font-weight: 600; color: var(--tinta); text-decoration: none; }
    .nombre:hover { text-decoration: underline; }
    td small { display: block; font-size: .8rem; }
    tr.inactivo td:nth-child(-n+3) { opacity: .55; }
    .sin-corte { white-space: nowrap; }
    .accion { display: inline-block; background: none; border: 0; color: var(--tinta-suave); font-size: 1rem; line-height: 1; cursor: pointer; padding: .35rem; border-radius: .4rem; text-decoration: none; }
    .accion:hover { background: var(--fondo-alt); }
    .confirmar { align-items: center; }
    .btn.primario.peligro { background: #c2255c; }
    .vacio { text-align: center; padding: 1.25rem !important; }
    .oculto { position: absolute; width: 1px; height: 1px; overflow: hidden; clip: rect(0 0 0 0); }
    .solo-cel { display: none; }
    label.interruptor { margin: 0; }
    @media (max-width: 640px) {
      .solo-pc { display: none; }
      .solo-cel { display: inline; }
      .col-vista { width: 4.5rem; }
      label.interruptor span { display: none; }
    }
  `,
})
export class ProductosPage {
  readonly slug = input.required<string>();
  private readonly api = inject(AdminApi);
  protected readonly mensaje = mensajeDeError;
  protected readonly precio = precioConUnidad;

  protected readonly negocio = rxResource({ params: () => this.slug(), stream: ({ params }) => this.api.negocio(params) });
  protected readonly productos = rxResource({ params: () => this.slug(), stream: ({ params }) => this.api.productos(params) });
  protected readonly textos = computed(() => textosCatalogo(this.negocio.value()?.tipo, esTaxi(this.negocio.value()), this.negocio.value()?.modoPedido === 'COTIZA', this.negocio.value()?.modoPedido === 'INFORMES'));

  protected readonly busqueda = signal('');
  protected readonly categoria = signal<number | null>(null);
  protected readonly cambiando = signal<number | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly aviso = signal<string | null>(null);
  /** Producto con la confirmación de borrar abierta, y por qué no se pudo (si el servidor dijo que no). */
  protected readonly borrando = signal<number | null>(null);
  protected readonly noSeBorra = signal<string | null>(null);
  protected readonly ocupado = signal(false);

  /** Categorías que tienen productos, en el orden en que llegan. */
  protected readonly categorias = computed(() => {
    const vistas = new Map<number, { id: number; nombre: string }>();
    for (const p of this.productos.value() ?? []) vistas.set(p.categoriaId, { id: p.categoriaId, nombre: p.categoriaNombre });
    return [...vistas.values()];
  });
  protected readonly filtrados = computed(() => {
    const q = paraBuscar(this.busqueda());
    const cat = this.categoria();
    return (this.productos.value() ?? []).filter(
      (p) => (cat === null || p.categoriaId === cat) && (!q || paraBuscar(p.nombre).includes(q)),
    );
  });
  protected readonly pag = new Paginacion(() => this.filtrados());
  protected readonly visibles = computed(() => (this.productos.value() ?? []).filter((p) => p.disponible).length);

  protected buscar(texto: string): void {
    this.busqueda.set(texto);
    this.pag.ir(0);
  }

  protected filtrar(categoria: number | null): void {
    this.categoria.set(categoria);
    this.pag.ir(0);
  }

  protected pedirBorrar(id: number): void {
    this.noSeBorra.set(null);
    this.borrando.set(this.borrando() === id ? null : id);
  }

  protected cerrar(): void {
    this.borrando.set(null);
    this.noSeBorra.set(null);
  }

  protected eliminar(p: ProductoAdmin): void {
    this.aviso.set(null);
    this.error.set(null);
    this.ocupado.set(true);
    this.api.eliminarProducto(this.slug(), p.id).subscribe({
      next: () => {
        this.ocupado.set(false);
        this.cerrar();
        this.aviso.set(`Eliminado: ${p.nombre}.`);
        this.productos.update((lista) => lista?.filter((x) => x.id !== p.id));
      },
      error: (e) => {
        this.ocupado.set(false);
        // 409: ya está en pedidos o citas; se explica en la misma fila y se ofrece ocultarlo.
        this.noSeBorra.set(mensajeDeError(e));
      },
    });
  }

  protected ocultar(p: ProductoAdmin): void {
    this.alternar(p, false);
    this.cerrar();
    this.aviso.set(`Oculto: ${p.nombre}. Ya no se ve en el sitio.`);
  }

  protected alternar(p: ProductoAdmin, disponible: boolean): void {
    this.error.set(null);
    this.cambiando.set(p.id);
    this.api.cambiarDisponible(this.slug(), p.id, disponible).subscribe({
      next: (nuevo) => {
        this.productos.update((lista) => lista?.map((x) => (x.id === nuevo.id ? nuevo : x)));
        this.cambiando.set(null);
      },
      error: (e) => {
        this.error.set(mensajeDeError(e));
        this.cambiando.set(null);
        this.productos.reload();
      },
    });
  }
}
