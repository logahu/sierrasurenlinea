import { DatePipe } from '@angular/common';
import { Component, computed, inject, input, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { Observable } from 'rxjs';
import { AdminApi } from '../admin.api';
import { mensajeDeError } from '../autorizacion';
import { NegocioTabs } from '../negocios/negocio-tabs';
import { enlaceWhatsApp } from './cobranza-page';
import { EscolarApi } from './escolar.api';
import { ESTILOS_ESCOLAR } from './escolar.estilos';
import { ClaveNivel, telefonoLegible } from './escolar.model';
import {
  ALCANCES, AlcanceCircular, Circular, LecturaCircular, circularPorWhatsApp, resumenLecturas, revisarCircular,
} from './portal.model';
import { Dialogo } from '../../compartido/dialogo';

/**
 * Circulares: avisos a toda la escuela, a un nivel, a un grupo o a un alumno. Los padres con portal
 * las leen ahí; a los demás (o a quien no la ha leído) se les manda por WhatsApp desde las lecturas.
 * El maestro solo escribe a sus grupos y ve solo lo suyo.
 */
@Component({
  selector: 'app-circulares-page',
  imports: [NegocioTabs, DatePipe],
  template: `
    @if (!personal()) { <app-negocio-tabs [slug]="slug()" [negocio]="negocio.value()" seccion="escolar-circulares" /> }
    <header class="escolar-cabeza">
      <h2 class="subtitulo">Circulares</h2>
      <p class="guia">Los padres que ya entran al portal las leen en «Mi cuenta» del sitio y queda el acuse de lectura.
        @if (!personal()) { Invítalos desde el expediente de cada alumno (Tutores → Invitar al portal). }</p>
    </header>

    <section class="ficha" aria-labelledby="t-nueva">
      <h3 id="t-nueva">Nuevo aviso</h3>
      <form class="formulario" (submit)="$event.preventDefault(); publicar()" novalidate>
        <label class="ancho">Título <input maxlength="120" [value]="titulo()" (input)="titulo.set($any($event.target).value)"
                                           placeholder="Suspensión de clases el viernes" /></label>
        <label class="ancho">Aviso
          <textarea rows="4" maxlength="4000" [value]="cuerpo()" (input)="cuerpo.set($any($event.target).value)"></textarea>
        </label>
        <label>Para
          <select [value]="alcance()" (change)="alcanceElegido.set($any($event.target).value)" [disabled]="personal()">
            @for (a of alcances(); track a.clave) { <option [value]="a.clave">{{ a.nombre }}</option> }
          </select>
        </label>
        @switch (alcance()) {
          @case ('NIVEL') {
            <label>Nivel
              <select [value]="nivel() ?? ''" (change)="nivel.set($any($event.target).value || null)">
                <option value="">Elige…</option>
                @for (n of nivelesActivos(); track n.nivel) { <option [value]="n.nivel">{{ n.nombre }}</option> }
              </select>
            </label>
          }
          @case ('GRUPO') {
            <label>Grupo
              <select [value]="grupo() ?? ''" (change)="grupo.set(+$any($event.target).value || null)">
                <option value="">Elige…</option>
                @for (g of grupos.value() ?? []; track g.grupoId) { <option [value]="g.grupoId">{{ g.grupo }}</option> }
              </select>
            </label>
          }
          @case ('ALUMNO') {
            <label>Busca al alumno <input [value]="buscar()" (input)="buscar.set($any($event.target).value)" placeholder="Nombre o CURP" /></label>
            <label>Alumno
              <select [value]="alumno() ?? ''" (change)="alumno.set(+$any($event.target).value || null)">
                <option value="">Elige…</option>
                @for (a of alumnos.value() ?? []; track a.id) { <option [value]="a.id">{{ a.nombreCompleto }}@if (a.grupo) { · {{ a.grupo }} }</option> }
              </select>
            </label>
          }
        }
        @if (error(); as e) { <p class="error ancho" role="alert">{{ e }}</p> }
        @if (aviso(); as a) { <p class="exito ancho" role="status">{{ a }}</p> }
        <div class="acciones"><button type="submit" class="btn primario" [disabled]="ocupado()">Publicar</button></div>
      </form>
      @if (personal() && !(grupos.value() ?? []).length && !grupos.isLoading()) {
        <p class="ayuda">Todavía no tienes grupos asignados. Pídele al encargado de la escuela que te asigne los tuyos.</p>
      }
    </section>

    <section class="publicadas" aria-labelledby="t-publicadas">
      <h3 id="t-publicadas" class="subtitulo">{{ personal() ? 'Mis circulares' : 'Publicadas' }}</h3>
      <ul class="lista circulares">
        @for (c of lista.value() ?? []; track c.id) {
          <li [class.apagado]="c.retirada">
            <div class="cuerpo-circular">
              <button type="button" class="enlace" [attr.aria-expanded]="abierta() === c.id" (click)="abrir(c.id)">{{ c.titulo }}</button>
              @if (c.retirada) { <span class="chip-escolar">Retirada</span> }
              <small>{{ c.destino }} · {{ c.publicada | date: 'd MMM y, h:mm a' }}@if (c.autor && !personal()) { · {{ c.autor }} }</small>
            </div>
            <span class="lecturas">{{ resumen(c) }}</span>
            @if (!c.retirada) {
              <button type="button" class="btn" [disabled]="ocupado()" (click)="retirar(c)">Retirar</button>
            }
            @if (abierta() === c.id) {
              <div class="detalle">
                <p class="texto">{{ c.cuerpo }}</p>
                @if (detalle.value(); as d) {
                  <table class="tabla-escolar apila">
                    <thead><tr><th>Familia</th><th>Estado</th><th></th></tr></thead>
                    <tbody>
                      @for (l of d.lecturas; track l.tutorId) {
                        <tr>
                          <td><strong>{{ l.tutor }}</strong><small>{{ l.alumnos }} · {{ telefono(l.telefono) }}</small></td>
                          <td data-l="Estado">
                            @if (l.leida) { <span class="chip-escolar bien">Leída {{ l.leida | date: 'd MMM, h:mm a' }}</span> }
                            @else if (l.conAcceso) { <span class="chip-escolar oro">Sin leer</span> }
                            @else { <span class="chip-escolar">Sin portal</span> }</td>
                          <td class="num">@if (!l.leida && whatsapp(c, l); as url) {
                            <a class="btn wa" [href]="url" target="_blank" rel="noopener">Mandar por WhatsApp</a>
                          }</td>
                        </tr>
                      } @empty {
                        <tr><td colspan="3" class="ayuda">No hay familias a quienes les toque (alumnos activos con tutor).</td></tr>
                      }
                    </tbody>
                  </table>
                } @else if (detalle.error(); as e) {
                  <p class="error" role="alert">{{ mensaje(e) }}</p>
                } @else {
                  <p class="ayuda">Cargando…</p>
                }
              </div>
            }
          </li>
        } @empty {
          <li class="ayuda">Todavía no hay circulares.</li>
        }
      </ul>
      @if (lista.error(); as e) { <p class="error" role="alert">{{ mensaje(e) }}</p> }
    </section>
  `,
  styles: [ESTILOS_ESCOLAR, `
    textarea { width: 100%; resize: vertical; font: inherit; }
    .acciones { display: flex; justify-content: flex-end; }
    .publicadas .subtitulo { margin: 1.4rem 0 .7rem; }
    .circulares { gap: .8rem; }
    .circulares > li { padding: 1rem 1.15rem; border-radius: 1rem; background: var(--superficie); box-shadow: 0 1px 2px rgb(42 31 26 / .06); }
    .lecturas { font-size: .92rem; }
    .cuerpo-circular { flex: 1 1 16rem; }
    .enlace { background: none; border: 0; padding: 0; font: inherit; font-weight: 700; color: var(--acento-texto);
              cursor: pointer; text-align: left; text-decoration: underline; }
    .detalle { flex: 1 1 100%; border-top: 1px solid var(--linea); padding-top: .6rem; }
    .texto { white-space: pre-line; margin: 0 0 .6rem; }
  `],
})
export class CircularesPage {
  readonly slug = input.required<string>();
  /** Pantalla del maestro (/admin/escuela/…): solo sus grupos y sus circulares. */
  readonly personal = input(false);

  private readonly dialogo = inject(Dialogo);
  private readonly admin = inject(AdminApi);
  private readonly api = inject(EscolarApi);
  protected readonly mensaje = mensajeDeError;
  protected readonly telefono = telefonoLegible;
  protected readonly resumen = resumenLecturas;

  protected readonly negocio = rxResource({
    params: () => (this.personal() ? undefined : this.slug()),
    stream: ({ params }) => this.admin.negocio(params),
  });
  protected readonly niveles = rxResource({
    params: () => (this.personal() ? undefined : this.slug()),
    stream: ({ params }) => this.api.niveles(params),
  });
  protected readonly nivelesActivos = computed(() => (this.niveles.value() ?? []).filter((n) => n.activo));
  protected readonly grupos = rxResource({ params: () => this.slug(), stream: ({ params }) => this.api.misGrupos(params) });
  protected readonly lista = rxResource({ params: () => this.slug(), stream: ({ params }) => this.api.circulares(params) });

  protected readonly titulo = signal('');
  protected readonly cuerpo = signal('');
  protected readonly alcanceElegido = signal<AlcanceCircular>('ESCUELA');
  /** El maestro siempre escribe a un grupo. */
  protected readonly alcance = computed<AlcanceCircular>(() => (this.personal() ? 'GRUPO' : this.alcanceElegido()));
  protected readonly alcances = computed(() => (this.personal() ? ALCANCES.filter((a) => a.clave === 'GRUPO') : ALCANCES));
  protected readonly nivel = signal<ClaveNivel | null>(null);
  protected readonly grupo = signal<number | null>(null);
  protected readonly alumno = signal<number | null>(null);
  protected readonly buscar = signal('');
  protected readonly alumnos = rxResource({
    params: () => (this.alcance() === 'ALUMNO' ? { slug: this.slug(), q: this.buscar() } : undefined),
    stream: ({ params }) => this.api.alumnos(params.slug, { q: params.q }),
  });

  protected readonly abierta = signal<number | null>(null);
  protected readonly detalle = rxResource({
    params: () => (this.abierta() ? { slug: this.slug(), id: this.abierta()! } : undefined),
    stream: ({ params }) => this.api.circular(params.slug, params.id),
  });

  protected readonly ocupado = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly aviso = signal<string | null>(null);

  protected abrir(id: number): void {
    this.abierta.set(this.abierta() === id ? null : id);
  }

  protected whatsapp(c: Circular, l: LecturaCircular): string | null {
    const escuela = this.negocio.value()?.nombre ?? 'La escuela';
    return enlaceWhatsApp(l.telefono, circularPorWhatsApp(c, escuela));
  }

  protected publicar(): void {
    const datos = {
      titulo: this.titulo().trim(), cuerpo: this.cuerpo().trim(), alcance: this.alcance(),
      nivel: this.alcance() === 'NIVEL' ? this.nivel() : null,
      grupoId: this.alcance() === 'GRUPO' ? this.grupo() : null,
      alumnoId: this.alcance() === 'ALUMNO' ? this.alumno() : null,
    };
    const problema = revisarCircular(datos);
    this.aviso.set(null);
    if (problema) {
      this.error.set(problema);
      return;
    }
    this.hacer(this.api.publicarCircular(this.slug(), datos), (c) => {
      this.titulo.set('');
      this.cuerpo.set('');
      this.aviso.set(`Publicada para ${c.destino}. ${resumenLecturas(c)}.`);
      this.lista.reload();
    });
  }

  protected async retirar(c: Circular): Promise<void> {
    if (!(await this.dialogo.confirmar(`Los padres ya no verán «${c.titulo}» en el portal.`,
      { titulo: 'Retirar circular', aceptar: 'Retirar', peligro: true }))) return;
    this.hacer(this.api.retirarCircular(this.slug(), c.id), () => this.lista.reload());
  }

  private hacer<T>(op: Observable<T>, listo: (r: T) => void): void {
    this.ocupado.set(true);
    this.error.set(null);
    op.subscribe({
      next: (r) => {
        this.ocupado.set(false);
        listo(r);
      },
      error: (e: unknown) => {
        this.ocupado.set(false);
        this.error.set(mensajeDeError(e));
      },
    });
  }
}
