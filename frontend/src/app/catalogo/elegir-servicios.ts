import { NgTemplateOutlet } from '@angular/common';
import { Component, ElementRef, Injector, afterNextRender, computed, inject, input, linkedSignal, output, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Categoria, Producto } from './catalogo.model';
import { precioConUnidad } from './contacto';
import { GrupoServicios, VISIBLES, agrupar, buscar, conFotoPropia, tieneDetalles } from './servicios';

/** Lista larga de servicios: por categoría, con una sola abierta a la vez, y un buscador. */
@Component({
  selector: 'app-elegir-servicios',
  imports: [RouterLink, NgTemplateOutlet],
  template: `
    <input class="buscar" type="search" aria-label="Buscar un servicio" placeholder="Buscar un servicio"
           [value]="texto()" (input)="texto.set($any($event.target).value)" />
    <p class="sr-only" role="status">{{ buscando() ? encontrados().length + (encontrados().length === 1 ? ' servicio encontrado' : ' servicios encontrados') : '' }}</p>

    @if (buscando()) {
      <ul>
        @for (p of encontrados(); track p.id) {
          <ng-container [ngTemplateOutlet]="renglon" [ngTemplateOutletContext]="{ $implicit: p, conCategoria: true }" />
        } @empty {
          <li class="vacio">No hay servicios con «{{ texto().trim() }}».</li>
        }
      </ul>
    } @else {
      @for (g of grupos(); track g.slug) {
        @let abierto = abierta() === g.slug;
        @let cuantos = elegidosDe(g);
        <section class="grupo" [class.abierto]="abierto">
          <h3><button type="button" class="cabeza" [attr.aria-expanded]="abierto" [attr.aria-controls]="'servicios-' + g.slug" (click)="abrir(g.slug, $event)">
            <span class="nombre">{{ g.nombre }}</span>
            <span class="dato">@if (cuantos) { <strong>{{ cuantos }} {{ cuantos === 1 ? 'elegido' : 'elegidos' }}</strong> · }{{ g.servicios.length }} · desde {{ pesos(g.desde) }}</span>
            <svg viewBox="0 0 24 24" width="20" height="20" aria-hidden="true"><path d="m6 9 6 6 6-6" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" /></svg>
          </button></h3>
          <div [id]="'servicios-' + g.slug" [hidden]="!abierto">
            @if (abierto) {
              <ul>
                @for (p of visibles(g); track p.id) {
                  <ng-container [ngTemplateOutlet]="renglon" [ngTemplateOutletContext]="{ $implicit: p, conCategoria: false }" />
                }
              </ul>
              @if (visibles(g).length < g.servicios.length) {
                <button type="button" class="ver-mas" (click)="verTodos(g)">Ver {{ g.servicios.length - visibles(g).length }} más</button>
              }
            }
          </div>
        </section>
      }
    }

    <ng-template #renglon let-p let-conCategoria="conCategoria">
      @let elegido = elegidos().has(p.id);
      @let foto = fotos().has(p.id);
      <li [class.elegido]="elegido">
        <button type="button" class="servicio" [attr.data-servicio]="p.id" (click)="alternar.emit(p)" [attr.aria-pressed]="elegido">
          @if (foto) { <img [src]="p.imagenUrl" alt="" width="48" height="48" loading="lazy" /> }
          <span class="texto"><strong>{{ p.nombre }}</strong>
            @if (conCategoria) { <span>{{ p.categoriaNombre }}</span> }
            @if (p.descripcion) { <span>{{ p.descripcion }}</span> }</span>
          <span class="precio">{{ precio(p) }}</span>
          <span class="marca" aria-hidden="true">{{ elegido ? '✓' : '+' }}</span>
        </button>
        @if (detalles(p, foto)) {
          <a [class.con-foto]="foto" [routerLink]="['/', slug(), 'producto', p.id]" [attr.aria-label]="'Ver detalles de ' + p.nombre">Ver detalles</a>
        }
      </li>
    </ng-template>
  `,
  styleUrl: './elegir-servicios.scss',
})
export class ElegirServicios {
  readonly slug = input.required<string>();
  readonly servicios = input.required<Producto[]>();
  readonly categorias = input.required<Pick<Categoria, 'slug' | 'nombre'>[]>();
  readonly elegidos = input.required<Set<number>>();
  /** La que pide la dirección (?categoria=…); si no hay, se abre la primera. */
  readonly categoria = input<string | undefined>();
  readonly alternar = output<Producto>();

  private readonly injector = inject(Injector);
  private readonly el = inject<ElementRef<HTMLElement>>(ElementRef);

  protected readonly precio = precioConUnidad;
  protected readonly detalles = tieneDetalles;
  protected readonly texto = signal('');
  protected readonly buscando = computed(() => !!this.texto().trim());
  protected readonly encontrados = computed(() => buscar(this.servicios(), this.texto()));
  protected readonly fotos = computed(() => conFotoPropia(this.servicios()));
  protected readonly grupos = computed(() => agrupar(this.servicios(), this.categorias()));
  private readonly inicial = computed(() => {
    const g = this.grupos();
    return (g.find((x) => x.slug === this.categoria()) ?? g[0])?.slug ?? null;
  });
  protected readonly abierta = linkedSignal<string | null>(() => this.inicial());
  private readonly completa = linkedSignal(() => { this.abierta(); return false; });

  protected pesos(n: number): string {
    return precioConUnidad({ precio: n, unidadPrecio: null });
  }

  protected elegidosDe(g: GrupoServicios): number {
    return g.servicios.filter((p) => this.elegidos().has(p.id)).length;
  }

  /** «Ver 1 más» ocupa lo mismo que el servicio: con uno de sobra salen todos. */
  protected visibles(g: GrupoServicios): Producto[] {
    return this.completa() || g.servicios.length <= VISIBLES + 1 ? g.servicios : g.servicios.slice(0, VISIBLES);
  }

  /** Al cerrarse la de arriba, la que se tocó se recorre: se regresa a donde estaba bajo el dedo. */
  protected abrir(slug: string, e: Event): void {
    const boton = e.currentTarget as HTMLElement;
    const antes = boton.getBoundingClientRect().top;
    this.abierta.set(this.abierta() === slug ? null : slug);
    afterNextRender(() => {
      const movio = boton.getBoundingClientRect().top - antes;
      if (Math.abs(movio) > 1) window.scrollBy({ top: movio, behavior: 'instant' });
    }, { injector: this.injector });
  }

  protected verTodos(g: GrupoServicios): void {
    const siguiente = g.servicios[VISIBLES].id;
    this.completa.set(true);
    afterNextRender(() => this.el.nativeElement.querySelector<HTMLElement>(`[data-servicio="${siguiente}"]`)?.focus({ preventScroll: true }),
      { injector: this.injector });
  }
}
