import { Component, Signal, computed, input, signal } from '@angular/core';

/** Cuántas filas muestran las tablas del panel por página. */
export const FILAS_POR_PAGINA = 10;

/**
 * Pagina en el navegador una lista que ya llegó completa. Úsala en toda pantalla del panel que
 * muestre una lista que puede crecer (categorías, servicios, etc.), junto con `<app-paginador>`:
 *
 *   protected readonly pag = new Paginacion(() => this.datos.value() ?? []);
 *   @for (x of pag.visibles(); track x.id) { ... }
 *   <app-paginador [p]="pag" nombre="categorías" />
 *
 * Si la lista se achica (se borró algo), la página se ajusta sola a la última que exista.
 */
export class Paginacion<T> {
  private readonly elegida = signal(0);

  readonly total: Signal<number>;
  readonly paginas: Signal<number>;
  readonly pagina: Signal<number>;
  readonly visibles: Signal<T[]>;
  readonly desde: Signal<number>;
  readonly hasta: Signal<number>;
  /** Números de página a mostrar (empiezan en 1); `null` es un «…». */
  readonly botones: Signal<(number | null)[]>;

  constructor(lista: () => T[], readonly porPagina = FILAS_POR_PAGINA) {
    this.total = computed(() => lista().length);
    this.paginas = computed(() => Math.max(1, Math.ceil(this.total() / porPagina)));
    this.pagina = computed(() => Math.min(this.elegida(), this.paginas() - 1));
    this.visibles = computed(() => {
      const inicio = this.pagina() * porPagina;
      return lista().slice(inicio, inicio + porPagina);
    });
    this.desde = computed(() => (this.total() === 0 ? 0 : this.pagina() * porPagina + 1));
    this.hasta = computed(() => Math.min(this.total(), (this.pagina() + 1) * porPagina));
    this.botones = computed(() => botonesDePagina(this.pagina() + 1, this.paginas()));
  }

  /** `p` empieza en 0. */
  ir(p: number): void {
    this.elegida.set(Math.max(0, Math.min(p, this.paginas() - 1)));
  }

  /** Para después de agregar: la fila nueva queda al final. Se ajusta cuando llega la lista. */
  irALaUltima(): void {
    this.elegida.set(Number.MAX_SAFE_INTEGER);
  }
}

/** 1 … 4 5 6 … 12: siempre la primera, la última y las vecinas de la actual. */
export function botonesDePagina(actual: number, paginas: number): (number | null)[] {
  if (paginas <= 7) return Array.from({ length: paginas }, (_, i) => i + 1);
  const numeros = new Set([1, paginas, actual - 1, actual, actual + 1]);
  const lista = [...numeros].filter((n) => n >= 1 && n <= paginas).sort((a, b) => a - b);
  const salida: (number | null)[] = [];
  lista.forEach((n, i) => {
    if (i > 0 && n - lista[i - 1] > 1) salida.push(null);
    salida.push(n);
  });
  return salida;
}

/** Pie de una tabla paginada: «Mostrando 1–10 de 23» y ‹ 1 2 3 ›. */
@Component({
  selector: 'app-paginador',
  template: `
    @if (p().total() > 0) {
      <nav class="paginador" [attr.aria-label]="'Páginas de ' + nombre()">
        <span role="status">Mostrando {{ p().desde() }}–{{ p().hasta() }} de {{ p().total() }} {{ nombre() }}</span>
        @if (p().paginas() > 1) {
          <div class="paginador-botones">
            <button type="button" (click)="p().ir(p().pagina() - 1)" [disabled]="p().pagina() === 0" aria-label="Página anterior">‹</button>
            @for (b of p().botones(); track $index) {
              @if (b === null) {
                <span class="paginador-salto" aria-hidden="true">…</span>
              } @else {
                <button type="button" (click)="p().ir(b - 1)" [attr.aria-current]="b === p().pagina() + 1 ? 'page' : null"
                        [attr.aria-label]="'Página ' + b">{{ b }}</button>
              }
            }
            <button type="button" (click)="p().ir(p().pagina() + 1)" [disabled]="p().pagina() === p().paginas() - 1"
                    aria-label="Página siguiente">›</button>
          </div>
        }
      </nav>
    }
  `,
  styles: `
    .paginador {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      justify-content: space-between;
      gap: .5rem;
      margin: .6rem 0 0;
      font-size: .85rem;
      color: var(--tinta-suave);
    }
    .paginador-botones { display: flex; align-items: center; gap: .25rem; }
    .paginador-botones button {
      min-width: 2rem;
      height: 2rem;
      padding: 0 .5rem;
      border: 1px solid var(--linea);
      border-radius: .5rem;
      background: var(--superficie);
      color: var(--tinta);
      font: inherit;
      cursor: pointer;
    }
    .paginador-botones button:hover:not(:disabled) { background: var(--fondo-alt); }
    .paginador-botones button[aria-current='page'] { background: var(--panel-acento); border-color: var(--panel-acento); color: #fff; }
    .paginador-botones button:disabled { opacity: .4; cursor: default; }
    .paginador-salto { padding: 0 .15rem; }
  `,
})
export class Paginador {
  readonly p = input.required<Paginacion<unknown>>();
  /** En plural, para el texto: «de 23 categorías». */
  readonly nombre = input('registros');
}
