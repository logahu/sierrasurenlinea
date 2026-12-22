import { Component, computed, inject, input, linkedSignal, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { Observable } from 'rxjs';
import { AdminApi } from '../admin.api';
import { mensajeDeError } from '../autorizacion';
import { NegocioTabs } from '../negocios/negocio-tabs';
import { EdicionPeriodo, Materia, Periodo } from './academico.model';
import { EscolarApi } from './escolar.api';
import { ESTILOS_ESCOLAR } from './escolar.estilos';
import { ClaveNivel, gradosDe } from './escolar.model';
import { Dialogo } from '../../compartido/dialogo';

/**
 * Materias de cada grado (en el orden en que salen en la boleta) y periodos de evaluación del ciclo
 * actual, con el atajo de crear tres trimestres y el cierre de cada periodo.
 */
@Component({
  selector: 'app-materias-page',
  imports: [NegocioTabs],
  template: `
    <app-negocio-tabs [slug]="slug()" [negocio]="negocio.value()" seccion="escolar-materias" />

    <header class="escolar-cabeza"><h2 class="subtitulo">Materias y periodos</h2></header>
    @if (error(); as e) { <p class="error" role="alert">{{ e }}</p> }

    <section class="ficha" aria-labelledby="t-materias">
      <h3 id="t-materias">Materias</h3>
      @if (nivelesActivos().length) {
        <div class="formulario">
          <label>Nivel
            <select [value]="nivel()" (change)="nivel.set($any($event.target).value); grado.set(1)">
              @for (n of nivelesActivos(); track n.nivel) { <option [value]="n.nivel">{{ n.nombre }}</option> }
            </select>
          </label>
          <label>Grado
            <select [value]="grado()" (change)="grado.set(+$any($event.target).value)">
              @for (g of grados(); track g) { <option [value]="g">{{ g }}.º</option> }
            </select>
          </label>
        </div>
        <ol class="lista materias">
          @for (m of materias.value() ?? []; track m.id) {
            <li [class.apagado]="!m.activa">
              <span><strong>{{ m.nombre }}</strong>@if (!m.activa) { <small>desactivada</small> }</span>
              <span class="acciones-fila">
                <button type="button" class="btn" [disabled]="ocupado() || $first" (click)="mover(m, -1)" aria-label="Subir">↑</button>
                <button type="button" class="btn" [disabled]="ocupado() || $last" (click)="mover(m, 1)" aria-label="Bajar">↓</button>
                <button type="button" class="btn" [disabled]="ocupado()" (click)="renombrar(m)">Renombrar</button>
                <button type="button" class="btn" [disabled]="ocupado()" (click)="guardarMateria(m, { activa: !m.activa })">{{ m.activa ? 'Desactivar' : 'Activar' }}</button>
              </span>
            </li>
          } @empty {
            <li class="ayuda">Este grado no tiene materias todavía.</li>
          }
        </ol>
        <form class="formulario" (submit)="$event.preventDefault(); agregarMateria()">
          <label class="ancho">Nueva materia de {{ nombreNivel() }} {{ grado() }}.º
            <input maxlength="60" [value]="nueva()" (input)="nueva.set($any($event.target).value)" placeholder="Matemáticas" />
          </label>
          <div class="acciones"><button type="submit" class="btn primario" [disabled]="ocupado() || !nueva().trim()">Agregar materia</button></div>
        </form>
      } @else {
        <p class="ayuda">Activa primero los niveles de la escuela en «Niveles, ciclos y grupos».</p>
      }
    </section>

    <section class="ficha" aria-labelledby="t-periodos">
      <h3 id="t-periodos">Periodos de evaluación del ciclo actual</h3>
      <p class="ayuda">Al cerrar un periodo ya no se pueden cambiar sus calificaciones (se puede reabrir).</p>
      <ul class="lista">
        @for (p of periodos.value() ?? []; track p.id) {
          <li [class.apagado]="p.cerrado">
            <div><strong>{{ p.nombre }}</strong> @if (p.cerrado) { <span class="chip-escolar">Cerrado</span> }
              <small>Del {{ p.inicio }} al {{ p.fin }}</small></div>
            <button type="button" class="btn" [disabled]="ocupado()" (click)="cerrar(p)">{{ p.cerrado ? 'Reabrir' : 'Cerrar' }}</button>
          </li>
        } @empty {
          <li>
            <span class="ayuda">El ciclo actual no tiene periodos.</span>
            <button type="button" class="btn primario" [disabled]="ocupado()" (click)="trimestres()">Crear 3 trimestres</button>
          </li>
        }
      </ul>
      <details>
        <summary>Agregar otro periodo (bimestre, semestre, parcial…)</summary>
        <form class="formulario" (submit)="$event.preventDefault(); agregarPeriodo()">
          <label>Nombre <input maxlength="40" [value]="pNombre()" (input)="pNombre.set($any($event.target).value)" placeholder="1er parcial" /></label>
          <label>Inicia <input type="date" [value]="pInicio()" (input)="pInicio.set($any($event.target).value)" /></label>
          <label>Termina <input type="date" [value]="pFin()" (input)="pFin.set($any($event.target).value)" /></label>
          <div class="acciones"><button type="submit" class="btn" [disabled]="ocupado()">Agregar periodo</button></div>
        </form>
      </details>
    </section>
  `,
  styles: [ESTILOS_ESCOLAR, `
    .materias { counter-reset: none; }
    .acciones-fila { display: flex; flex-wrap: wrap; gap: .35rem; }
    details { margin-top: .8rem; }
    details summary { cursor: pointer; font-weight: 600; }
    details .formulario { margin-top: .6rem; }
  `],
})
export class MateriasPage {
  readonly slug = input.required<string>();

  private readonly dialogo = inject(Dialogo);
  private readonly admin = inject(AdminApi);
  private readonly api = inject(EscolarApi);

  protected readonly negocio = rxResource({ params: () => this.slug(), stream: ({ params }) => this.admin.negocio(params) });
  private readonly niveles = rxResource({ params: () => this.slug(), stream: ({ params }) => this.api.niveles(params) });
  protected readonly nivelesActivos = computed(() => (this.niveles.value() ?? []).filter((n) => n.activo));
  protected readonly nivel = linkedSignal<ClaveNivel>(() => this.nivelesActivos()[0]?.nivel ?? 'PRIMARIA');
  protected readonly grado = signal(1);
  protected readonly grados = computed(() => gradosDe(this.nivel()));
  protected readonly nombreNivel = computed(() => this.nivelesActivos().find((n) => n.nivel === this.nivel())?.nombre ?? '');
  protected readonly materias = rxResource({
    params: () => ({ slug: this.slug(), nivel: this.nivel(), grado: this.grado() }),
    stream: ({ params }) => this.api.materias(params.slug, params),
  });
  protected readonly periodos = rxResource({ params: () => this.slug(), stream: ({ params }) => this.api.periodos(params) });

  protected readonly nueva = signal('');
  protected readonly pNombre = signal('');
  protected readonly pInicio = signal('');
  protected readonly pFin = signal('');
  protected readonly ocupado = signal(false);
  protected readonly error = signal<string | null>(null);

  protected agregarMateria(): void {
    const orden = Math.max(0, ...(this.materias.value() ?? []).map((m) => m.orden)) + 1;
    this.hacer(this.api.crearMateria(this.slug(), { nivel: this.nivel(), grado: this.grado(), nombre: this.nueva().trim(), orden, activa: true }), () => {
      this.nueva.set('');
      this.materias.reload();
    });
  }

  protected guardarMateria(m: Materia, cambios: Partial<Materia>): void {
    const { id, ...datos } = { ...m, ...cambios };
    this.hacer(this.api.editarMateria(this.slug(), id, datos), () => this.materias.reload());
  }

  protected async renombrar(m: Materia): Promise<void> {
    const nombre = await this.dialogo.pedirTexto('Escribe el nuevo nombre.', {
      titulo: 'Renombrar materia', etiqueta: 'Nombre de la materia', valor: m.nombre, obligatorio: true, maximo: 80, aceptar: 'Guardar' });
    if (nombre && nombre !== m.nombre) this.guardarMateria(m, { nombre });
  }

  /** Cambia el orden con la vecina de arriba o de abajo (renumera 1, 2, 3… para que no haya empates). */
  protected mover(m: Materia, paso: -1 | 1): void {
    const lista = [...(this.materias.value() ?? [])];
    const i = lista.findIndex((x) => x.id === m.id);
    const j = i + paso;
    if (j < 0 || j >= lista.length) return;
    [lista[i], lista[j]] = [lista[j], lista[i]];
    const cambios = lista.map((x, k) => ({ x, orden: k + 1 })).filter(({ x, orden }) => x.orden !== orden);
    this.error.set(null);
    this.ocupado.set(true);
    let pendientes = cambios.length;
    for (const { x, orden } of cambios) {
      const { id, ...datos } = { ...x, orden };
      this.api.editarMateria(this.slug(), id, datos).subscribe({
        next: () => { if (--pendientes === 0) { this.ocupado.set(false); this.materias.reload(); } },
        error: (e) => { this.error.set(mensajeDeError(e)); this.ocupado.set(false); this.materias.reload(); },
      });
    }
  }

  protected trimestres(): void {
    this.hacer(this.api.crearTrimestres(this.slug()), () => this.periodos.reload());
  }

  protected agregarPeriodo(): void {
    if (!this.pNombre().trim() || !this.pInicio() || !this.pFin()) {
      this.error.set('Escribe el nombre y las fechas del periodo.');
      return;
    }
    const orden = (this.periodos.value() ?? []).length + 1;
    const datos: EdicionPeriodo = { nombre: this.pNombre().trim(), orden, inicio: this.pInicio(), fin: this.pFin(), cerrado: false };
    this.hacer(this.api.crearPeriodo(this.slug(), datos), () => {
      this.pNombre.set('');
      this.periodos.reload();
    });
  }

  protected async cerrar(p: Periodo): Promise<void> {
    if (!p.cerrado && !(await this.dialogo.confirmar('Ya no se podrán cambiar sus calificaciones.',
      { titulo: `¿Cerrar ${p.nombre}?`, aceptar: 'Cerrar periodo' }))) return;
    const { id, cicloId, ...datos } = { ...p, cerrado: !p.cerrado };
    void cicloId;
    this.hacer(this.api.editarPeriodo(this.slug(), id, datos), () => this.periodos.reload());
  }

  private hacer<T>(op: Observable<T>, despues: () => void): void {
    this.error.set(null);
    this.ocupado.set(true);
    op.subscribe({
      next: () => { this.ocupado.set(false); despues(); },
      error: (e) => { this.error.set(mensajeDeError(e)); this.ocupado.set(false); },
    });
  }
}
