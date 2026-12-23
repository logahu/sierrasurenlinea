import { Component, computed, effect, inject, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { finalize } from 'rxjs';
import { AdminApi } from '../admin.api';
import { mensajeDeError } from '../autorizacion';
import { Paginacion, Paginador } from '../paginacion';
import { MESES, ModoTema, PanelTema, TemporadaAdmin, diasDelMes, hoyTexto, rangoTexto } from './tema';

interface OpcionModo {
  modo: ModoTema;
  titulo: string;
  texto: string;
}

/**
 * Tema del sitio: cómo se eligen los colores y adornos que ven los visitantes (por calendario, una
 * temporada fija, una paleta o los de siempre) y el calendario de las temporadas. Los diseños se
 * publican con el sitio; aquí solo se elige entre ellos, sin publicar. El panel nunca cambia de colores.
 */
@Component({
  selector: 'app-tema-page',
  imports: [Paginador],
  template: `
    <h1>Tema del sitio</h1>
    <p class="ayuda">Los colores y adornos que ven los visitantes. El panel siempre se queda con sus colores de siempre.</p>

    @if (aviso(); as a) { <p class="exito" role="status">{{ a }}</p> }
    @if (error(); as e) { <p class="error" role="alert">{{ e }}</p> }
    @if (panel.error(); as e) { <p class="error" role="alert">{{ mensaje(e) }}</p> }

    @if (panel.value(); as p) {
      <p class="hoy">
        {{ hoy(p) }}
        <a [href]="vistaPreviaHoy(p)" target="_blank" rel="noopener">Ver el sitio</a>
      </p>

      <section class="ficha" aria-labelledby="t-modo">
        <h2 id="t-modo" class="subtitulo">Cómo se elige</h2>
        <form (submit)="$event.preventDefault(); guardarModo()">
          <fieldset class="modos">
            <legend class="oculto">Cómo se elige el tema</legend>
            @for (o of opciones; track o.modo) {
              <label class="modo" [class.elegido]="modo() === o.modo">
                <input type="radio" name="modo" [value]="o.modo" [checked]="modo() === o.modo" (change)="elegirModo(o.modo, p)" />
                <span><strong>{{ o.titulo }}</strong><small>{{ o.texto }}</small></span>
              </label>
            }
          </fieldset>

          @if (modo() === 'FIJO') {
            <label class="campo">Temporada
              <select (change)="tema.set($any($event.target).value)">
                @for (t of p.temporadas; track t.slug) { <option [value]="t.slug" [selected]="t.slug === tema()">{{ t.nombre }}</option> }
              </select>
            </label>
          }

          @if (modo() === 'PALETA') {
            <fieldset class="paletas">
              <legend>Paleta</legend>
              @for (pa of p.paletas; track pa.slug) {
                <label class="paleta" [class.elegido]="tema() === pa.slug">
                  <input type="radio" name="paleta" [value]="pa.slug" [checked]="tema() === pa.slug" (change)="tema.set(pa.slug)" />
                  <span class="muestra" aria-hidden="true">
                    @for (c of pa.muestra; track $index) { <span [style.background]="c"></span> }
                  </span>
                  <strong>{{ pa.nombre }}</strong>
                  <small>{{ pa.descripcion }}</small>
                </label>
              }
            </fieldset>
          }

          <div class="acciones-fila pie">
            <a class="btn secundario" [href]="vistaPrevia()" target="_blank" rel="noopener">Ver cómo queda</a>
            <button type="submit" class="btn primario" [disabled]="ocupado()">Guardar</button>
          </div>
        </form>
      </section>

      <section aria-labelledby="t-calendario">
        <h2 id="t-calendario" class="subtitulo">Calendario de temporadas</h2>
        <p class="ayuda">En modo automático, cada temporada activa se pone sola en sus fechas (cada año). Las temporadas
          nuevas, como Día de Muertos o 14 de febrero, se diseñan y se publican con el sitio; después aparecen aquí.</p>

        <table class="tabla-panel">
          <thead>
            <tr><th>Temporada</th><th class="col-fechas">Fechas</th><th class="col-estado solo-pc">Estado</th>
              <th class="col-accion"><span class="oculto">Acciones</span></th></tr>
          </thead>
          <tbody>
            @for (t of pag.visibles(); track t.slug) {
              <tr [class.abierta]="abierta() === t.slug">
                <td>
                  <strong>{{ t.nombre }}</strong>
                  <small class="tenue">{{ t.saludo }}</small>
                  <small class="tenue solo-cel">{{ t.activa ? 'Activa' : 'Apagada' }}</small>
                </td>
                <td class="sin-corte">{{ rango(t) }}</td>
                <td class="solo-pc"><span class="estado" [class.apagada]="!t.activa">{{ t.activa ? 'Activa' : 'Apagada' }}</span></td>
                <td class="col-accion">
                  <button type="button" class="abre" (click)="abrir(t)" [attr.aria-expanded]="abierta() === t.slug"
                          [attr.aria-label]="(abierta() === t.slug ? 'Cerrar ' : 'Editar ') + t.nombre">{{ abierta() === t.slug ? '▴' : '✎' }}</button>
                </td>
              </tr>
              @if (abierta() === t.slug) {
                <tr class="abierta detalle"><td colspan="4">
                  <form class="edicion" (submit)="$event.preventDefault(); guardarTemporada(t)">
                    <fieldset class="fecha">
                      <legend>Desde</legend>
                      <select aria-label="Día de inicio" (change)="campo('inicioDia', $event)">
                        @for (d of dias(f().inicioMes); track d) { <option [value]="d" [selected]="d === f().inicioDia">{{ d }}</option> }
                      </select>
                      <select aria-label="Mes de inicio" (change)="campo('inicioMes', $event)">
                        @for (m of meses; track $index) { <option [value]="$index + 1" [selected]="$index + 1 === f().inicioMes">{{ m }}</option> }
                      </select>
                    </fieldset>
                    <fieldset class="fecha">
                      <legend>Hasta</legend>
                      <select aria-label="Día de fin" (change)="campo('finDia', $event)">
                        @for (d of dias(f().finMes); track d) { <option [value]="d" [selected]="d === f().finDia">{{ d }}</option> }
                      </select>
                      <select aria-label="Mes de fin" (change)="campo('finMes', $event)">
                        @for (m of meses; track $index) { <option [value]="$index + 1" [selected]="$index + 1 === f().finMes">{{ m }}</option> }
                      </select>
                    </fieldset>
                    <label class="ancho">Saludo en la portada
                      <input maxlength="160" [value]="f().saludo" (input)="f.set({ ...f(), saludo: $any($event.target).value })" />
                    </label>
                    <label class="activa">
                      <input type="checkbox" [checked]="f().activa" (change)="f.set({ ...f(), activa: $any($event.target).checked })" />
                      Activa (se pone sola en sus fechas)
                    </label>
                    <div class="pie ancho">
                      <a class="enlace" [href]="'/?temporada=' + t.slug" target="_blank" rel="noopener">Ver cómo queda</a>
                      <span class="botones">
                        <button type="button" class="btn secundario" (click)="abierta.set(null)">Cancelar</button>
                        <button type="submit" class="btn primario" [disabled]="ocupado()">Guardar</button>
                      </span>
                    </div>
                  </form>
                </td></tr>
              }
            } @empty {
              <tr><td colspan="4" class="ayuda vacio">No hay temporadas.</td></tr>
            }
          </tbody>
        </table>
        <app-paginador [p]="pag" nombre="temporadas" />
      </section>
    } @else if (panel.isLoading()) {
      <p class="ayuda">Cargando… (si el servidor estaba dormido, tarda hasta un minuto)</p>
    }
  `,
  styleUrl: '../tabla-panel.scss',
  styles: `
    .hoy { margin: 0 0 1rem; padding: .75rem 1rem; border-radius: .75rem; background: var(--fondo-alt); }
    .hoy a { margin-left: .35rem; color: var(--follaje); font-weight: 600; }
    .modos { display: grid; grid-template-columns: repeat(auto-fit, minmax(12rem, 1fr)); gap: .6rem; border: 0; padding: 0; margin: 0 0 1rem; }
    .modo, .paleta { display: flex; gap: .6rem; padding: .75rem .85rem; border: 1px solid var(--linea); border-radius: .75rem;
      cursor: pointer; background: var(--superficie); }
    .modo.elegido, .paleta.elegido { border-color: var(--follaje); box-shadow: 0 0 0 1px var(--follaje); }
    .modo input, .paleta input { flex: none; width: 1.05rem; height: 1.05rem; padding: 0; margin: .15rem 0 0; accent-color: var(--follaje); }
    .modo strong, .modo small { display: block; }
    .modo small, .paleta small { color: var(--tinta-suave); font-size: .82rem; }
    .campo { display: grid; gap: .3rem; max-width: 20rem; margin-bottom: 1rem; }
    .paletas { display: grid; grid-template-columns: repeat(auto-fit, minmax(11rem, 1fr)); gap: .6rem; border: 0; padding: 0; margin: 0 0 1rem; }
    .paletas legend { font-weight: 600; margin-bottom: .4rem; }
    .paleta { display: grid; grid-template-columns: auto 1fr; align-items: center; column-gap: .5rem; }
    .paleta .muestra { grid-column: 2; display: flex; height: 1.6rem; border-radius: .4rem; overflow: hidden; border: 1px solid var(--linea); }
    .paleta .muestra span { flex: 1; }
    .paleta input { grid-row: 1 / span 3; align-self: start; }
    .paleta strong, .paleta small { grid-column: 2; }
    .pie { justify-content: flex-end; }
    .col-fechas { width: 9.5rem; }
    .col-estado { width: 6.5rem; }
    .col-accion { width: 2.5rem; text-align: right; }
    .sin-corte { white-space: nowrap; }
    td strong, td small { display: block; }
    td small { font-size: .8rem; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; max-width: 30rem; }
    .estado { font-size: .8rem; font-weight: 600; padding: .1rem .55rem; border-radius: 999px;
      background: color-mix(in srgb, var(--follaje) 14%, transparent); color: var(--follaje); }
    .estado.apagada { background: var(--fondo-alt); color: var(--tinta-suave); }
    .abre { background: none; border: 0; color: var(--tinta-suave); font-size: 1rem; cursor: pointer; padding: .25rem .4rem; border-radius: .4rem; }
    .abre:hover { background: var(--fondo-alt); }
    .edicion { display: grid; grid-template-columns: 1fr 1fr; gap: .75rem; align-items: end; }
    .edicion .ancho { grid-column: 1 / -1; display: grid; gap: .3rem; }
    .fecha { display: flex; gap: .4rem; border: 0; padding: 0; margin: 0; }
    .fecha legend { font-size: .85rem; font-weight: 600; margin-bottom: .3rem; }
    .fecha select:first-of-type { width: 4.5rem; }
    .activa { grid-column: 1 / -1; display: flex; gap: .5rem; align-items: center; }
    .activa input { flex: none; width: 1.05rem; height: 1.05rem; padding: 0; margin: 0; }
    .pie.ancho { display: flex; flex-wrap: wrap; justify-content: space-between; align-items: center; gap: .5rem; }
    .enlace { color: var(--follaje); font-weight: 600; }
    .botones { display: flex; gap: .5rem; }
    .vacio { text-align: center; padding: 1.25rem !important; }
    .oculto { position: absolute; width: 1px; height: 1px; overflow: hidden; clip: rect(0 0 0 0); }
    .solo-cel { display: none !important; }
    @media (max-width: 640px) {
      .solo-pc { display: none; }
      .solo-cel { display: block !important; }
      .edicion { grid-template-columns: 1fr; }
    }
  `,
})
export class TemaPage {
  private readonly api = inject(AdminApi);
  protected readonly mensaje = mensajeDeError;
  protected readonly meses = MESES;
  protected readonly rango = rangoTexto;
  protected readonly hoy = (p: PanelTema) => hoyTexto(p.hoy);

  protected readonly opciones: OpcionModo[] = [
    { modo: 'AUTOMATICO', titulo: 'Automático', texto: 'Cada temporada se pone sola en sus fechas.' },
    { modo: 'FIJO', titulo: 'Una temporada fija', texto: 'Se queda puesta hasta que la cambies.' },
    { modo: 'PALETA', titulo: 'Una paleta de colores', texto: 'Colores sin época, sin adornos.' },
    { modo: 'NORMAL', titulo: 'Normal', texto: 'Los colores de siempre.' },
  ];

  protected readonly panel = rxResource({ stream: () => this.api.tema() });
  protected readonly pag = new Paginacion(() => this.panel.value()?.temporadas ?? []);

  /** Lo elegido en el formulario (aún sin guardar). */
  protected readonly modo = signal<ModoTema>('AUTOMATICO');
  protected readonly tema = signal<string | null>(null);

  protected readonly abierta = signal<string | null>(null);
  /** Campos de la temporada que se está editando. */
  protected readonly f = signal({ inicioMes: 1, inicioDia: 1, finMes: 1, finDia: 1, saludo: '', activa: true });
  protected readonly ocupado = signal(false);
  protected readonly aviso = signal<string | null>(null);
  protected readonly error = signal<string | null>(null);

  /** Enlace para ver lo elegido en el formulario antes de guardar. */
  protected readonly vistaPrevia = computed(() => {
    const t = this.tema();
    switch (this.modo()) {
      case 'FIJO': return t ? `/?temporada=${t}` : '/';
      case 'PALETA': return t ? `/?paleta=${t}` : '/';
      case 'NORMAL': return '/?temporada=ninguna';
      default: return '/';
    }
  });

  constructor() {
    // Al cargar (y después de guardar) el formulario muestra lo guardado.
    effect(() => {
      const p = this.panel.value();
      if (p) {
        this.modo.set(p.modo);
        this.tema.set(p.tema);
      }
    });
  }

  /** Lo que muestra el sitio ahora, sin lo que este navegador haya guardado. */
  protected vistaPreviaHoy(p: PanelTema): string {
    if (p.hoy.temporada) return `/?temporada=${p.hoy.temporada.slug}`;
    if (p.hoy.paleta) return `/?paleta=${p.hoy.paleta}`;
    return '/?temporada=ninguna';
  }

  protected elegirModo(modo: ModoTema, p: PanelTema): void {
    this.modo.set(modo);
    // Propone la primera opción para que «Ver cómo queda» ya muestre algo.
    if (modo === 'FIJO') this.tema.set(p.temporadas.some((t) => t.slug === this.tema()) ? this.tema() : (p.temporadas[0]?.slug ?? null));
    else if (modo === 'PALETA') this.tema.set(p.paletas.some((x) => x.slug === this.tema()) ? this.tema() : (p.paletas[0]?.slug ?? null));
    else this.tema.set(null);
  }

  protected guardarModo(): void {
    this.empezar();
    this.api
      .cambiarModoTema(this.modo(), this.tema())
      .pipe(finalize(() => this.ocupado.set(false)))
      .subscribe({
        next: (p) => {
          this.panel.set(p);
          this.aviso.set('Listo. ' + hoyTexto(p.hoy) + ' Los visitantes lo ven al abrir o recargar el sitio.');
        },
        error: (e) => this.error.set(mensajeDeError(e)),
      });
  }

  protected abrir(t: TemporadaAdmin): void {
    if (this.abierta() === t.slug) return this.abierta.set(null);
    this.f.set({ inicioMes: t.inicioMes, inicioDia: t.inicioDia, finMes: t.finMes, finDia: t.finDia, saludo: t.saludo, activa: t.activa });
    this.abierta.set(t.slug);
  }

  protected dias(mes: number): number[] {
    return Array.from({ length: diasDelMes(mes) }, (_, i) => i + 1);
  }

  /** Cambia un día o mes; si el día ya no cabe en el mes nuevo (31 de abril), se ajusta al último. */
  protected campo(cual: 'inicioMes' | 'inicioDia' | 'finMes' | 'finDia', ev: Event): void {
    const v = Number((ev.target as HTMLSelectElement).value);
    const n = { ...this.f(), [cual]: v };
    n.inicioDia = Math.min(n.inicioDia, diasDelMes(n.inicioMes));
    n.finDia = Math.min(n.finDia, diasDelMes(n.finMes));
    this.f.set(n);
  }

  protected guardarTemporada(t: TemporadaAdmin): void {
    const d = this.f();
    if (!d.saludo.trim()) return this.error.set('Escribe el saludo de la portada.');
    this.empezar();
    this.api
      .editarTemporada(t.slug, d)
      .pipe(finalize(() => this.ocupado.set(false)))
      .subscribe({
        next: () => {
          this.abierta.set(null);
          this.aviso.set(`Se guardó «${t.nombre}».`);
          this.panel.reload();
        },
        error: (e) => this.error.set(mensajeDeError(e)),
      });
  }

  private empezar(): void {
    this.ocupado.set(true);
    this.aviso.set(null);
    this.error.set(null);
  }
}
