import { Component, computed, inject, input, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { Observable } from 'rxjs';
import { AdminApi } from '../admin.api';
import { mensajeDeError } from '../autorizacion';
import { NegocioTabs } from '../negocios/negocio-tabs';
import { EscolarApi } from './escolar.api';
import { ESTILOS_ESCOLAR } from './escolar.estilos';
import { Ciclo, ClaveNivel, Grupo, NivelEscolar, gradosDe, hoyEnMexico, nombreNivel } from './escolar.model';
import { Dialogo } from '../../compartido/dialogo';

/** Ciclo que se propone al crear el primero: de agosto a julio del año que sigue. */
export function cicloSugerido(hoy: string): { nombre: string; inicio: string; fin: string } {
  const anio = Number(hoy.slice(0, 4));
  const mes = Number(hoy.slice(5, 7));
  const desde = mes >= 6 ? anio : anio - 1;
  return { nombre: `${desde}-${desde + 1}`, inicio: `${desde}-08-24`, fin: `${desde + 1}-07-15` };
}

/**
 * Configuración de la escuela: los niveles que imparte (con su RVOE, que pide la factura de
 * colegiatura), los ciclos escolares y los grupos de cada ciclo.
 */
@Component({
  selector: 'app-escuela-page',
  imports: [NegocioTabs],
  template: `
    <app-negocio-tabs [slug]="slug()" [negocio]="negocio.value()" seccion="escolar" />

    <header class="escolar-cabeza">
      <h2 class="subtitulo">Niveles, ciclos y grupos</h2>
      <p class="ayuda">Primero los niveles que imparte la escuela, luego el ciclo escolar y sus grupos. Después ya puedes dar de alta alumnos.</p>
    </header>
    @if (error(); as e) { <p class="error" role="alert">{{ e }}</p> }

    <section class="ficha" aria-labelledby="t-niveles">
      <h3 id="t-niveles">Niveles</h3>
      <p class="ayuda">El RVOE va en la factura de colegiatura: sin él, los padres no pueden deducirla.</p>
      @if (niveles.error(); as e) { <p class="error" role="alert">{{ mensaje(e) }}</p> }
      <ul class="lista">
        @for (n of niveles.value() ?? []; track n.nivel) {
          <li [class.apagado]="!n.activo">
            <label class="en-linea">
              <input type="checkbox" role="switch" [checked]="n.activo" [disabled]="ocupado()"
                     (change)="guardarNivel(n, $any($event.target).checked, n.rvoe, n.cct)" />
              <strong>{{ n.nombre }}</strong> <small>{{ n.grados }} grados</small>
            </label>
            @if (n.activo) {
              <form class="formulario nivel-datos" (submit)="$event.preventDefault(); guardarNivel(n, true, rvoe.value, cct.value)">
                <label>RVOE <input #rvoe maxlength="30" [value]="n.rvoe ?? ''" placeholder="Clave del acuerdo" /></label>
                <label>CCT <input #cct maxlength="10" [value]="n.cct ?? ''" placeholder="20PPR0000X" /></label>
                <button type="submit" class="btn" [disabled]="ocupado()">Guardar</button>
              </form>
              @if (!n.rvoe) { <span class="chip-escolar alerta">Falta RVOE</span> }
            }
          </li>
        }
      </ul>
    </section>

    <section class="ficha" aria-labelledby="t-ciclos">
      <h3 id="t-ciclos">Ciclos escolares</h3>
      <ul class="lista">
        @for (c of ciclos.value() ?? []; track c.id) {
          <li>
            <div><strong>{{ c.nombre }}</strong> @if (c.actual) { <span class="chip-escolar bien">Actual</span> }
              <small>Del {{ c.inicio }} al {{ c.fin }}</small></div>
            @if (!c.actual) {
              <button type="button" class="btn" [disabled]="ocupado()" (click)="hacerActual(c)">Hacer actual</button>
            }
          </li>
        } @empty {
          <li class="ayuda">Aún no hay ciclos. Crea el del año en curso.</li>
        }
      </ul>
      <form class="formulario" (submit)="$event.preventDefault(); crearCiclo()">
        <label>Nombre <input maxlength="20" [value]="cicloNombre()" (input)="cicloNombre.set($any($event.target).value)" placeholder="2026-2027" /></label>
        <label>Inicia <input type="date" [value]="cicloInicio()" (input)="cicloInicio.set($any($event.target).value)" /></label>
        <label>Termina <input type="date" [value]="cicloFin()" (input)="cicloFin.set($any($event.target).value)" /></label>
        <div class="acciones"><button type="submit" class="btn primario" [disabled]="ocupado()">Agregar ciclo</button></div>
      </form>
    </section>

    <section class="ficha" aria-labelledby="t-grupos">
      <h3 id="t-grupos">Grupos @if (cicloVisto(); as c) { <small class="ayuda">del ciclo {{ c.nombre }}</small> }</h3>
      @if ((ciclos.value() ?? []).length > 1) {
        <label>Ciclo
          <select [value]="cicloElegido() ?? ''" (change)="cicloElegido.set(+$any($event.target).value || null)">
            @for (c of ciclos.value() ?? []; track c.id) { <option [value]="c.id">{{ c.nombre }}{{ c.actual ? ' (actual)' : '' }}</option> }
          </select>
        </label>
      }
      <div class="desplazable">
        <table class="tabla-escolar">
          <thead><tr><th>Grupo</th><th class="num">Inscritos</th><th class="num">Cupo</th><th></th></tr></thead>
          <tbody>
            @for (g of grupos.value() ?? []; track g.id) {
              <tr [class.cerrado]="!g.activo">
                <td>{{ g.etiqueta }}@if (!g.activo) { <small> · desactivado</small> }</td>
                <td class="num">{{ g.inscritos }}</td>
                <td class="num">{{ g.cupo ?? 'Sin límite' }}</td>
                <td class="num"><button type="button" class="btn" [disabled]="ocupado()" (click)="cambiarGrupo(g)">{{ g.activo ? 'Desactivar' : 'Activar' }}</button></td>
              </tr>
            } @empty {
              <tr><td colspan="4" class="ayuda">Sin grupos en este ciclo.</td></tr>
            }
          </tbody>
        </table>
      </div>
      @if (nivelesActivos().length && cicloVisto()) {
        <form class="formulario" (submit)="$event.preventDefault(); crearGrupo()">
          <label>Nivel
            <select [value]="grupoNivel()" (change)="grupoNivelElegido.set($any($event.target).value); grupoGrado.set(1)">
              @for (n of nivelesActivos(); track n.nivel) { <option [value]="n.nivel">{{ n.nombre }}</option> }
            </select>
          </label>
          <label>Grado
            <select [value]="grupoGrado()" (change)="grupoGrado.set(+$any($event.target).value)">
              @for (g of grados(); track g) { <option [value]="g">{{ g }}.º</option> }
            </select>
          </label>
          <label>Grupo <input maxlength="10" [value]="grupoNombre()" (input)="grupoNombre.set($any($event.target).value)" placeholder="A" /></label>
          <label>Cupo <small>(opcional)</small>
            <input type="number" min="1" step="1" [value]="grupoCupo() ?? ''" (input)="grupoCupo.set(numero($any($event.target).value))" />
          </label>
          <div class="acciones"><button type="submit" class="btn primario" [disabled]="ocupado()">Agregar grupo</button></div>
        </form>
      } @else {
        <p class="ayuda">Para agregar grupos activa al menos un nivel y crea un ciclo.</p>
      }
    </section>
  `,
  styles: [ESTILOS_ESCOLAR, `.nivel-datos { flex: 1 1 22rem; grid-template-columns: 1fr 1fr auto; }`],
})
export class EscuelaPage {
  readonly slug = input.required<string>();

  private readonly dialogo = inject(Dialogo);
  private readonly admin = inject(AdminApi);
  private readonly api = inject(EscolarApi);
  protected readonly mensaje = mensajeDeError;

  protected readonly negocio = rxResource({ params: () => this.slug(), stream: ({ params }) => this.admin.negocio(params) });
  protected readonly niveles = rxResource({ params: () => this.slug(), stream: ({ params }) => this.api.niveles(params) });
  protected readonly ciclos = rxResource({ params: () => this.slug(), stream: ({ params }) => this.api.ciclos(params) });
  /** null = el ciclo actual. */
  protected readonly cicloElegido = signal<number | null>(null);
  protected readonly cicloVisto = computed<Ciclo | undefined>(() => {
    const lista = this.ciclos.value() ?? [];
    return lista.find((c) => c.id === this.cicloElegido()) ?? lista.find((c) => c.actual);
  });
  protected readonly grupos = rxResource({
    params: () => ({ slug: this.slug(), ciclo: this.cicloVisto()?.id ?? null }),
    stream: ({ params }) => this.api.grupos(params.slug, params.ciclo),
  });

  protected readonly nivelesActivos = computed<NivelEscolar[]>(() => (this.niveles.value() ?? []).filter((n) => n.activo));

  private readonly sugerido = cicloSugerido(hoyEnMexico());
  protected readonly cicloNombre = signal(this.sugerido.nombre);
  protected readonly cicloInicio = signal(this.sugerido.inicio);
  protected readonly cicloFin = signal(this.sugerido.fin);

  protected readonly grupoNivelElegido = signal<ClaveNivel | null>(null);
  protected readonly grupoNivel = computed<ClaveNivel>(() => this.grupoNivelElegido() ?? this.nivelesActivos()[0]?.nivel ?? 'PRIMARIA');
  protected readonly grados = computed(() => gradosDe(this.grupoNivel()));
  protected readonly grupoGrado = signal(1);
  protected readonly grupoNombre = signal('A');
  protected readonly grupoCupo = signal<number | null>(null);

  protected readonly ocupado = signal(false);
  protected readonly error = signal<string | null>(null);

  protected numero(v: string): number | null {
    const n = Number(v);
    return v === '' || Number.isNaN(n) ? null : n;
  }

  protected guardarNivel(n: NivelEscolar, activo: boolean, rvoe: string | null, cct: string | null): void {
    this.hacer(this.api.guardarNivel(this.slug(), n.nivel, { activo, rvoe: rvoe?.trim() || null, cct: cct?.trim() || null }),
      () => this.niveles.reload());
  }

  protected crearCiclo(): void {
    if (!this.cicloNombre().trim() || !this.cicloInicio() || !this.cicloFin()) {
      this.error.set('Escribe el nombre del ciclo y sus fechas.');
      return;
    }
    const primero = !(this.ciclos.value() ?? []).length;
    this.hacer(this.api.crearCiclo(this.slug(), {
      nombre: this.cicloNombre().trim(), inicio: this.cicloInicio(), fin: this.cicloFin(), actual: primero,
    }), () => this.ciclos.reload());
  }

  protected async hacerActual(c: Ciclo): Promise<void> {
    if (!(await this.dialogo.confirmar('Las inscripciones y colegiaturas nuevas serán de ese ciclo.',
      { titulo: `¿Hacer actual el ciclo ${c.nombre}?`, aceptar: 'Hacer actual' }))) return;
    this.hacer(this.api.editarCiclo(this.slug(), c.id, { nombre: c.nombre, inicio: c.inicio, fin: c.fin, actual: true }), () => {
      this.cicloElegido.set(null);
      this.ciclos.reload();
    });
  }

  protected crearGrupo(): void {
    const ciclo = this.cicloVisto();
    if (!ciclo) return;
    if (!this.grupoNombre().trim()) {
      this.error.set('Escribe el nombre del grupo, por ejemplo A.');
      return;
    }
    this.hacer(this.api.crearGrupo(this.slug(), {
      cicloId: ciclo.id, nivel: this.grupoNivel(), grado: Math.min(this.grupoGrado(), this.grados().length),
      nombre: this.grupoNombre().trim(), cupo: this.grupoCupo(),
    }), () => this.grupos.reload());
  }

  protected cambiarGrupo(g: Grupo): void {
    this.hacer(this.api.editarGrupo(this.slug(), g.id, { nombre: g.nombre, cupo: g.cupo, activo: !g.activo }),
      () => this.grupos.reload());
  }

  protected readonly nombreNivel = nombreNivel;

  private hacer<T>(op: Observable<T>, despues: () => void): void {
    this.error.set(null);
    this.ocupado.set(true);
    op.subscribe({
      next: () => {
        this.ocupado.set(false);
        despues();
      },
      error: (e) => {
        this.error.set(mensajeDeError(e));
        this.ocupado.set(false);
      },
    });
  }
}
