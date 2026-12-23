import { HttpClient } from '@angular/common/http';
import { Component, ElementRef, afterNextRender, computed, inject, input, linkedSignal, output, signal, viewChild } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { environment } from '../../../environments/environment';
import { HorarioLibre, duracion, fechaLarga, porFranja, sumarMinutos } from '../../catalogo/elegir-horario';
import { CitaAgenda, Profesional } from '../admin.model';
import { mensajeDeError } from '../autorizacion';

/** Un servicio que se puede agendar. */
export interface ServicioCita {
  id: number;
  nombre: string;
  categoria: string;
  precio: number | null;
  unidadPrecio: string | null;
  minutos: number;
}

/** Horas libres de un día para los servicios elegidos. */
export interface HorariosCita {
  duracionMinutos: number;
  abierto: boolean;
  aviso: string | null;
  horarios: HorarioLibre[];
}

/** Servicios en grupos por categoría, en el orden en que llegan. */
export function porCategoria(servicios: ServicioCita[]): { nombre: string; servicios: ServicioCita[] }[] {
  const r: { nombre: string; servicios: ServicioCita[] }[] = [];
  for (const s of servicios) {
    const g = r.find((x) => x.nombre === s.categoria);
    if (g) g.servicios.push(s);
    else r.push({ nombre: s.categoria, servicios: [s] });
  }
  return r;
}

/** «951 123 45 67» o «+52 1 951…» → los 10 dígitos; null si no son 10. */
export function diezDigitos(telefono: string): string | null {
  const d = telefono.replace(/\D/g, '').replace(/^521?(?=\d{10}$)/, '');
  return d.length === 10 ? d : null;
}

/** Suma días a una fecha AAAA-MM-DD. */
export function masDias(fecha: string, dias: number): string {
  const [a, m, d] = fecha.split('-').map(Number);
  return new Date(Date.UTC(a, m - 1, d + dias)).toISOString().slice(0, 10);
}

/** Los días que se puede apartar hacia adelante (igual que en línea). */
const DIAS_ADELANTE = 30;

/**
 * «＋ Nueva cita»: el encargado captura la cita de quien llamó o llegó al local. Solo ofrece horas
 * libres y la cita queda confirmada; el cliente no necesita cuenta.
 */
@Component({
  selector: 'app-nueva-cita',
  template: `
    <form class="nueva-cita" aria-labelledby="titulo-nueva-cita" (submit)="$event.preventDefault(); guardar()" (keydown.escape)="cerrar.emit()">
      <header>
        <h2 id="titulo-nueva-cita" tabindex="-1" #titulo>Nueva cita</h2>
        <button type="button" class="cerrar" (click)="cerrar.emit()" aria-label="Cerrar">×</button>
      </header>

      <fieldset>
        <legend>Servicios</legend>
        @for (g of grupos(); track g.nombre) {
          <p class="grupo">{{ g.nombre }}</p>
          <div class="servicios">
            @for (s of g.servicios; track s.id) {
              <label [class.elegido]="elegidos().includes(s.id)">
                <input type="checkbox" [checked]="elegidos().includes(s.id)" (change)="alternar(s.id)" />
                <span>{{ s.nombre }}<small>{{ dura(s.minutos) }}</small></span>
              </label>
            }
          </div>
        } @empty {
          <p class="ayuda">{{ servicios.isLoading() ? 'Cargando servicios…' : errorServicios() ?? 'Este negocio aún no tiene servicios disponibles.' }}</p>
        }
      </fieldset>

      <div class="campos">
        <label>Con
          <select (change)="persona.set(+$any($event.target).value || null)">
            <option value="">Cualquiera disponible</option>
            @for (p of profesionales(); track p.id) { <option [value]="p.id" [selected]="p.id === persona()">{{ p.nombre }}</option> }
          </select>
        </label>
        <label>Día
          <input type="date" [min]="hoy()" [max]="hasta()" [value]="fecha()" (change)="fecha.set($any($event.target).value)" required />
        </label>
      </div>

      <fieldset aria-live="polite">
        <legend>Hora @if (horarios(); as h) { <small>· dura {{ dura(h.duracionMinutos) }}</small> }</legend>
        @if (!elegidos().length) {
          <p class="ayuda">Elige un servicio para ver las horas libres.</p>
        } @else if (disponibilidad.isLoading()) {
          <p class="ayuda">Buscando horas libres…</p>
        } @else if (errorHoras(); as e) {
          <p class="error">{{ e }}</p>
        } @else {
          @for (f of franjas(); track f.nombre) {
            <p class="grupo">{{ f.nombre }}</p>
            <div class="horas">
              @for (x of f.horarios; track x.hora) {
                <button type="button" [class.elegida]="x.hora === hora()" [attr.aria-pressed]="x.hora === hora()" (click)="hora.set(x.hora)">{{ x.hora }}</button>
              }
            </div>
          } @empty {
            <p class="ayuda">{{ sinHoras() }}</p>
          }
        }
      </fieldset>

      <div class="campos">
        <label>Nombre
          <input maxlength="80" autocomplete="off" [value]="nombre()" (input)="nombre.set($any($event.target).value)" required />
        </label>
        <label>Teléfono
          <input type="tel" inputmode="tel" maxlength="20" autocomplete="off" placeholder="951 123 4567" [value]="telefono()"
                 (input)="telefono.set($any($event.target).value)" required />
        </label>
        <label class="ancho"><span>Notas <small>(opcional)</small></span>
          <input maxlength="500" autocomplete="off" [value]="notas()" (input)="notas.set($any($event.target).value)" />
        </label>
      </div>

      @if (resumen(); as r) { <p class="resumen">{{ r }}</p> }
      @if (error(); as e) { <p class="error" role="alert">{{ e }}</p> }
      <div class="botones">
        <button type="submit" class="btn primario" [disabled]="guardando()">{{ guardando() ? 'Guardando…' : 'Guardar cita' }}</button>
        <button type="button" class="btn secundario" (click)="cerrar.emit()">Cancelar</button>
      </div>
    </form>
  `,
  styles: `
    .nueva-cita { display: grid; gap: 1rem; margin: 0 0 1rem; padding: 1rem; background: var(--superficie); border: 1px solid var(--linea); border-radius: .75rem; }
    header { display: flex; justify-content: space-between; align-items: center; }
    h2 { margin: 0; font-size: 1.15rem; outline: none; }
    .cerrar { border: 0; background: none; color: inherit; font-size: 1.6rem; line-height: 1; min-width: 2.75rem; min-height: 2.75rem; cursor: pointer; }
    fieldset { border: 0; margin: 0; padding: 0; min-width: 0; }
    legend { padding: 0; font-weight: 600; }
    small { font-weight: 400; color: var(--tinta-suave); }
    .grupo { margin: .6rem 0 .3rem; font-size: .85rem; color: var(--tinta-suave); }
    .servicios { display: grid; gap: .4rem; grid-template-columns: repeat(auto-fill, minmax(13rem, 1fr)); }
    .servicios label { display: flex; gap: .55rem; align-items: center; min-height: 2.75rem; padding: .4rem .65rem; border: 1px solid var(--linea); border-radius: .6rem; cursor: pointer; }
    .servicios label.elegido { border-color: var(--follaje); box-shadow: inset 0 0 0 1px var(--follaje); }
    .servicios small { display: block; }
    .horas { display: grid; gap: .4rem; grid-template-columns: repeat(auto-fill, minmax(4.6rem, 1fr)); }
    .horas button { font: inherit; color: inherit; min-height: 2.75rem; border: 1px solid var(--linea); border-radius: .6rem; background: var(--superficie); font-variant-numeric: tabular-nums; cursor: pointer; }
    .horas button.elegida { background: var(--follaje); border-color: var(--follaje); color: #fff; font-weight: 600; }
    .campos { display: grid; gap: .7rem; grid-template-columns: repeat(2, minmax(0, 1fr)); }
    @media (max-width: 34rem) { .campos { grid-template-columns: minmax(0, 1fr); } }
    .campos label { display: grid; gap: .25rem; font-weight: 600; font-size: .9rem; align-content: start; }
    .campos .ancho { grid-column: 1 / -1; }
    .resumen { margin: 0; font-weight: 600; }
    .botones { display: flex; gap: .5rem; flex-wrap: wrap; }
  `,
})
export class NuevaCita {
  readonly slug = input.required<string>();
  readonly profesionales = input<Profesional[]>([]);
  readonly hoy = input.required<string>();
  /** Día que se está viendo en la agenda. */
  readonly dia = input.required<string>();
  readonly creada = output<CitaAgenda>();
  readonly cerrar = output<void>();

  private readonly http = inject(HttpClient);
  private readonly titulo = viewChild.required<ElementRef<HTMLElement>>('titulo');
  protected readonly dura = duracion;

  /** Al cambiar de negocio (administrador) se empieza de cero. */
  protected readonly elegidos = linkedSignal<string, number[]>({ source: this.slug, computation: () => [] });
  protected readonly persona = linkedSignal<string, number | null>({ source: this.slug, computation: () => null });
  protected readonly hasta = computed(() => masDias(this.hoy(), DIAS_ADELANTE));
  protected readonly fecha = linkedSignal(() => {
    const d = this.dia();
    return d < this.hoy() || d > this.hasta() ? this.hoy() : d;
  });
  protected readonly nombre = signal('');
  protected readonly telefono = signal('');
  protected readonly notas = signal('');
  protected readonly guardando = signal(false);
  protected readonly error = signal<string | null>(null);

  protected readonly servicios = rxResource({
    params: () => this.slug(),
    stream: ({ params }) => this.http.get<ServicioCita[]>(`${this.url(params)}/servicios`),
  });
  protected readonly grupos = computed(() => porCategoria(this.servicios.hasValue() ? (this.servicios.value() ?? []) : []));
  protected readonly errorServicios = computed(() => (this.servicios.error() ? mensajeDeError(this.servicios.error()) : null));

  protected readonly disponibilidad = rxResource({
    params: () =>
      this.elegidos().length && this.fecha()
        ? { slug: this.slug(), servicios: this.elegidos(), fecha: this.fecha(), empleado: this.persona() }
        : undefined,
    stream: ({ params }) => {
      const q: Record<string, string | number | number[]> = { servicios: params.servicios, fecha: params.fecha };
      if (params.empleado !== null) q['empleado'] = params.empleado;
      return this.http.get<HorariosCita>(`${this.url(params.slug)}/horarios`, { params: q });
    },
  });
  protected readonly horarios = computed(() => (this.disponibilidad.hasValue() ? this.disponibilidad.value() : undefined));
  protected readonly errorHoras = computed(() => (this.disponibilidad.error() ? mensajeDeError(this.disponibilidad.error()) : null));
  protected readonly franjas = computed(() => porFranja(this.horarios()?.horarios ?? []));
  /** Se conserva al cambiar de servicio, persona o día solo si sigue libre. */
  protected readonly hora = linkedSignal<HorariosCita | undefined, string | null>({
    source: this.horarios,
    computation: (h, previo) => (h?.horarios.some((x) => x.hora === previo?.value) ? (previo?.value ?? null) : null),
  });
  protected readonly sinHoras = computed(() => {
    const h = this.horarios();
    if (!h) return '';
    if (h.aviso) return `Ese día está cerrado: ${h.aviso}.`;
    return h.abierto ? 'Ya no hay horas libres ese día. Prueba con otro día o con otra persona.' : 'Ese día no hay horario de citas.';
  });
  protected readonly resumen = computed(() => {
    const h = this.hora();
    const d = this.horarios();
    if (!h || !d) return null;
    const con = this.profesionales().find((p) => p.id === this.persona())?.nombre;
    return `${fechaLarga(this.fecha())}, ${h} a ${sumarMinutos(h, d.duracionMinutos)}${con ? ' con ' + con : ''}`;
  });

  constructor() {
    afterNextRender(() => this.titulo().nativeElement.focus());
  }

  protected alternar(id: number): void {
    this.elegidos.update((l) => (l.includes(id) ? l.filter((x) => x !== id) : [...l, id]));
  }

  protected guardar(): void {
    if (this.guardando()) return;
    const telefono = diezDigitos(this.telefono());
    const falta = !this.elegidos().length ? 'Elige al menos un servicio.'
      : !this.hora() ? 'Elige la hora.'
      : !this.nombre().trim() ? 'Escribe el nombre.'
      : !telefono ? 'El teléfono debe tener 10 dígitos.'
      : null;
    this.error.set(falta);
    if (falta) return;
    this.guardando.set(true);
    this.http
      .post<CitaAgenda>(this.url(this.slug()), {
        servicios: this.elegidos(), fecha: this.fecha(), hora: this.hora(), empleadoId: this.persona(),
        nombre: this.nombre().trim(), telefono, notas: this.notas().trim() || null,
      })
      .subscribe({
        next: (c) => {
          this.guardando.set(false);
          this.creada.emit(c);
        },
        error: (e) => {
          this.guardando.set(false);
          this.error.set(mensajeDeError(e));
          // Si alguien ganó la hora, se vuelven a pedir las libres.
          if (e?.status === 409) this.disponibilidad.reload();
        },
      });
  }

  private url(slug: string): string {
    return `${environment.apiUrl}/admin/nueva-cita/${slug}`;
  }
}
