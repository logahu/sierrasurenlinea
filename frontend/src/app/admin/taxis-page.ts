import { DatePipe } from '@angular/common';
import { Component, computed, inject, input, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { of } from 'rxjs';
import { AdminApi } from './admin.api';
import { mensajeDeError } from './autorizacion';
import { NegocioTabs } from './negocio-tabs';
import { SesionService } from './sesion';
import { ChoferTaxi, EdicionChofer, EdicionUnidad, TaxisApi, UnidadTaxi } from './taxis.api';

type Vista = 'hoy' | 'unidades' | 'choferes' | 'turno';

const UNIDAD_VACIA: EdicionUnidad = { numero: '', placas: null, modelo: null, color: null, titularId: null, activa: true };
const CHOFER_VACIO: EdicionChofer = { nombre: '', telefono: '', licencia: null, licenciaVence: null, notas: null, activo: true };

/** «Unidad 7 · ABC-123-A · Tsuru». */
export function etiquetaUnidad(u: Pick<UnidadTaxi, 'numero' | 'placas' | 'modelo'>): string {
  return ['Unidad ' + u.numero, u.placas, u.modelo].filter(Boolean).join(' · ');
}

/** Días que faltan para que venza la licencia (negativo si ya venció); null si no se capturó. */
export function diasParaVencer(vence: string | null, hoy: string): number | null {
  if (!vence) return null;
  return Math.round((Date.parse(vence + 'T00:00:00') - Date.parse(hoy + 'T00:00:00')) / 86_400_000);
}

/**
 * Panel del sitio de taxis: quién maneja cada unidad hoy (rotación de choferes), las unidades, los
 * choferes y el turno. Lo usan la base, el presidente del sitio y el administrador. Todo cambio queda
 * en el historial con el antes y el después.
 */
@Component({
  selector: 'app-taxis-page',
  imports: [NegocioTabs, DatePipe],
  template: `
    @if (!sesion.esBase()) { <app-negocio-tabs [slug]="slug()" [negocio]="negocio.value()" seccion="taxis" /> }

    @if (resumen.error(); as e) {
      <p class="error" role="alert">{{ mensaje(e) }}</p>
    } @else if (resumen.value(); as r) {
      <header class="sitio" [style.--sitio]="r.color">
        <div>
          <h1>{{ r.nombre }}</h1>
          <p>Turno {{ r.turnoInicio }} a {{ r.turnoFin }} ·
            <span class="estado" [class.on]="r.enTurno">{{ r.enTurno ? 'En turno' : 'Fuera de turno' }}</span>
            · {{ r.hoy | date: "EEEE d 'de' MMMM" }}</p>
        </div>
        <div class="kpis">
          <span><b>{{ r.conChoferHoy }}/{{ r.unidades }}</b> con chofer hoy</span>
          <span><b>{{ r.choferes }}</b> choferes</span>
        </div>
      </header>

      <nav class="vistas" aria-label="Secciones del sitio">
        @for (v of vistas(); track v[0]) {
          <button type="button" [class.on]="vista() === v[0]" (click)="vista.set(v[0])">{{ v[1] }}</button>
        }
      </nav>
      @if (aviso(); as a) { <p class="exito" role="status">{{ a }}</p> }
      @if (error(); as e) { <p class="error" role="alert">{{ e }}</p> }

      @switch (vista()) {
        @case ('hoy') {
          <section class="ficha">
            <h2>Chofer del día</h2>
            <p class="ayuda">Elige quién maneja cada unidad hoy. Es lo que verá el pasajero en la app. Si no se confirma, se sugiere al titular.</p>
            <ul class="lista">
              @for (h of r.unidadesHoy; track h.unidad.id) {
                <li [class.sin-confirmar]="!h.confirmado">
                  <div>
                    <strong>{{ etiqueta(h.unidad) }}</strong>
                    <small>
                      @if (h.confirmado) { Confirmado por {{ h.asignadoPor }} · {{ h.actualizado | date: 'HH:mm' }} }
                      @else if (h.chofer) { Sin confirmar · titular sugerido }
                      @else { Sin chofer hoy }
                    </small>
                  </div>
                  <div class="fila">
                    <select (change)="asignar(h.unidad.id, $any($event.target).value)" [disabled]="ocupado()"
                            [attr.aria-label]="'Chofer de hoy de la unidad ' + h.unidad.numero">
                      <option value="" [selected]="!h.chofer">— Sin chofer —</option>
                      @for (c of choferesActivos(); track c.id) {
                        <option [value]="c.id" [selected]="c.id === h.chofer?.id">{{ c.nombre }}{{ c.unidadHoy && c.unidadHoy !== h.unidad.numero ? ' (ya en la ' + c.unidadHoy + ')' : '' }}</option>
                      }
                    </select>
                    @if (!h.confirmado && h.chofer) {
                      <button type="button" class="btn primario" (click)="asignar(h.unidad.id, h.chofer.id)" [disabled]="ocupado()">Confirmar</button>
                    }
                  </div>
                </li>
              } @empty {
                <li class="ayuda">Aún no hay unidades. Agrégalas en «Unidades».</li>
              }
            </ul>
          </section>
        }

        @case ('unidades') {
          <section class="ficha">
            <h2>Unidades</h2>
            <ul class="lista">
              @for (u of unidades.value() ?? []; track u.id) {
                <li [class.apagada]="!u.activa">
                  <div><strong>{{ etiqueta(u) }}</strong>
                    <small>{{ u.color ?? '' }}{{ u.color ? ' · ' : '' }}Titular: {{ u.titular?.nombre ?? 'sin asignar' }}{{ u.activa ? '' : ' · fuera de servicio' }}</small></div>
                  <button type="button" class="btn" (click)="editarUnidad(u)">Editar</button>
                </li>
              } @empty { <li class="ayuda">Sin unidades todavía.</li> }
            </ul>
            <form class="form" (submit)="$event.preventDefault(); guardarUnidad()" novalidate>
              <p class="titulo">{{ unidadId() ? 'Editar unidad ' + unidad().numero : 'Nueva unidad' }}</p>
              <label>Número económico <input maxlength="10" [value]="unidad().numero" (input)="campoU('numero', $any($event.target).value)" placeholder="12" /></label>
              <label>Placas <input maxlength="12" [value]="unidad().placas ?? ''" (input)="campoU('placas', $any($event.target).value || null)" placeholder="ABC-123-A" /></label>
              <label>Modelo <input maxlength="60" [value]="unidad().modelo ?? ''" (input)="campoU('modelo', $any($event.target).value || null)" placeholder="Nissan Tsuru 2015" /></label>
              <label>Color <input maxlength="30" [value]="unidad().color ?? ''" (input)="campoU('color', $any($event.target).value || null)" placeholder="Naranja" /></label>
              <label class="ancho">Chofer titular
                <select (change)="campoU('titularId', $any($event.target).value ? +$any($event.target).value : null)">
                  <option value="" [selected]="!unidad().titularId">Sin asignar</option>
                  @for (c of choferesActivos(); track c.id) {
                    @let otra = titularDeOtra(c.id);
                    <option [value]="c.id" [selected]="c.id === unidad().titularId" [disabled]="!!otra">{{ c.nombre }}{{ otra ? ' · ya es titular de la ' + otra : '' }}</option>
                  }
                </select>
              </label>
              <label class="en-linea"><input type="checkbox" [checked]="unidad().activa" (change)="campoU('activa', $any($event.target).checked)" /> En servicio</label>
              <div class="acciones ancho">
                @if (unidadId()) { <button type="button" class="btn" (click)="nuevaUnidad()">Cancelar</button> }
                <button type="submit" class="btn primario" [disabled]="ocupado()">{{ unidadId() ? 'Guardar unidad' : 'Agregar unidad' }}</button>
              </div>
            </form>
          </section>
        }

        @case ('choferes') {
          <section class="ficha">
            <h2>Choferes</h2>
            @if (contrasena(); as k) {
              <p class="alerta"><strong>Contraseña de {{ k.nombre }}: <code>{{ k.contrasena }}</code></strong><br />
                Entra con su teléfono {{ k.telefono }} en sierrasurenlinea.com.mx/admin. Anótala ahora: no se vuelve a mostrar.</p>
            }
            <ul class="lista">
              @for (c of choferes.value() ?? []; track c.id) {
                <li [class.apagada]="!c.activo">
                  <div><strong>{{ c.nombre }}</strong>@if (c.dePrueba) { <span class="tag">prueba</span> }
                    <small>{{ c.telefono }} · Licencia {{ c.licencia ?? 'sin capturar' }}
                      @if (c.licenciaVence) {
                        @let d = dias(c.licenciaVence, r.hoy);
                        <span [class.vencida]="c.licenciaVencida" [class.por-vencer]="!c.licenciaVencida && d !== null && d <= 30">
                          · {{ c.licenciaVencida ? 'vencida' : 'vence' }} {{ c.licenciaVence | date: 'd MMM yyyy' }}</span>
                      }
                      @if (c.unidadTitular) { · titular de la {{ c.unidadTitular }} }
                      @if (c.unidadHoy) { · hoy en la {{ c.unidadHoy }} }
                      @if (!c.activo) { · sin acceso }
                    </small></div>
                  <div class="fila">
                    <button type="button" class="btn" (click)="editarChofer(c)">Editar</button>
                    <button type="button" class="btn" (click)="nuevaContrasena(c)" [disabled]="ocupado()">Contraseña nueva</button>
                  </div>
                </li>
              } @empty { <li class="ayuda">Sin choferes todavía.</li> }
            </ul>
            <form class="form" (submit)="$event.preventDefault(); guardarChofer()" novalidate>
              <p class="titulo">{{ choferId() ? 'Editar chofer' : 'Nuevo chofer' }}</p>
              <label>Nombre <input maxlength="80" [value]="chofer().nombre" (input)="campoC('nombre', $any($event.target).value)" /></label>
              <label>Teléfono (para entrar) <input type="tel" inputmode="tel" maxlength="15" [value]="chofer().telefono" (input)="campoC('telefono', $any($event.target).value)" placeholder="951 123 4567" /></label>
              <label>Licencia <input maxlength="30" [value]="chofer().licencia ?? ''" (input)="campoC('licencia', $any($event.target).value || null)" /></label>
              <label>Vence <input type="date" [value]="chofer().licenciaVence ?? ''" (input)="campoC('licenciaVence', $any($event.target).value || null)" /></label>
              <label class="ancho">Notas <input maxlength="300" [value]="chofer().notas ?? ''" (input)="campoC('notas', $any($event.target).value || null)" placeholder="Turno preferido, contacto de emergencia…" /></label>
              @if (choferId()) {
                <label class="en-linea"><input type="checkbox" [checked]="chofer().activo !== false" (change)="campoC('activo', $any($event.target).checked)" /> Con acceso</label>
              }
              <div class="acciones ancho">
                @if (choferId()) { <button type="button" class="btn" (click)="nuevoChofer()">Cancelar</button> }
                <button type="submit" class="btn primario" [disabled]="ocupado()">{{ choferId() ? 'Guardar chofer' : 'Dar de alta' }}</button>
              </div>
              @if (!choferId()) { <p class="ayuda ancho">Al darlo de alta se genera su contraseña para entrar al panel con su teléfono.</p> }
            </form>
          </section>
        }

        @case ('turno') {
          <section class="ficha">
            <h2>Turno del sitio</h2>
            <form class="form" (submit)="$event.preventDefault(); guardarTurno()">
              <label>Empieza <input type="time" [value]="inicio() ?? r.turnoInicio" (input)="inicio.set($any($event.target).value)" /></label>
              <label>Termina <input type="time" [value]="fin() ?? r.turnoFin" (input)="fin.set($any($event.target).value)" /></label>
              <div class="acciones ancho"><button type="submit" class="btn primario" [disabled]="ocupado()">Guardar turno</button></div>
            </form>
          </section>
        }
      }
    } @else {
      <p class="ayuda" role="status">Cargando…</p>
    }
  `,
  styles: `
    .sitio { --sitio: #e8590c; display: flex; flex-wrap: wrap; justify-content: space-between; gap: .75rem; align-items: center;
      padding: 1rem 1.1rem; margin-bottom: .9rem; border-radius: var(--panel-radio); background: var(--superficie);
      border: 1px solid var(--linea); border-left: 8px solid var(--sitio); }
    .sitio h1 { margin: 0; font-size: 1.35rem; }
    .sitio p { margin: .2rem 0 0; color: var(--tinta-suave); }
    .estado { font-weight: 700; color: #868e96; } .estado.on { color: var(--follaje); }
    .kpis { display: flex; gap: 1rem; flex-wrap: wrap; } .kpis b { font-size: 1.2rem; }
    .vistas { display: flex; gap: .35rem; flex-wrap: wrap; margin-bottom: .8rem; }
    .vistas button { font: inherit; padding: .45rem .9rem; border-radius: 999px; border: 1px solid var(--linea); background: var(--superficie); cursor: pointer; }
    .vistas button.on { background: var(--tinta); color: var(--fondo); border-color: var(--tinta); }
    .ficha h2 { margin: 0 0 .4rem; font-size: 1.1rem; }
    .lista { list-style: none; margin: 0 0 1rem; padding: 0; display: grid; gap: .5rem; }
    .lista li { display: flex; flex-wrap: wrap; justify-content: space-between; align-items: center; gap: .6rem; padding: .6rem .8rem; border: 1px solid var(--linea); border-radius: var(--panel-radio); }
    .lista li.sin-confirmar { border-style: dashed; }
    .lista li.apagada { opacity: .6; }
    .lista small { display: block; color: var(--tinta-suave); }
    .fila { display: flex; gap: .4rem; align-items: center; flex-wrap: wrap; }
    .fila select { min-width: 12rem; }
    .form { display: grid; grid-template-columns: repeat(auto-fit, minmax(11rem, 1fr)); gap: .6rem; align-items: end; border-top: 1px dashed var(--linea); padding-top: .8rem; }
    .form .ancho, .form .titulo { grid-column: 1 / -1; }
    .form .titulo { margin: 0; font-weight: 700; }
    .alerta { background: #fff7ed; border: 1px solid #fdba74; border-radius: .5rem; padding: .6rem .8rem; }
    .vencida { color: #c92a2a; font-weight: 700; } .por-vencer { color: #e8590c; font-weight: 700; }
    .tag { font-size: .7rem; padding: .05rem .4rem; border-radius: 999px; background: #fff3bf; margin-left: .35rem; }
  `,
})
export class TaxisPage {
  readonly slug = input.required<string>();
  protected readonly sesion = inject(SesionService);
  private readonly api = inject(TaxisApi);
  private readonly admin = inject(AdminApi);
  protected readonly mensaje = mensajeDeError;
  protected readonly etiqueta = etiquetaUnidad;
  protected readonly dias = diasParaVencer;

  protected readonly vista = signal<Vista>('hoy');
  protected readonly resumen = rxResource({ params: () => this.slug(), stream: ({ params }) => this.api.resumen(params) });
  protected readonly unidades = rxResource({ params: () => this.slug(), stream: ({ params }) => this.api.unidades(params) });
  protected readonly choferes = rxResource({ params: () => this.slug(), stream: ({ params }) => this.api.choferes(params) });
  protected readonly negocio = rxResource({
    params: () => (this.sesion.esBase() ? undefined : this.slug()),
    stream: ({ params }) => (params ? this.admin.negocio(params) : of(undefined)),
  });

  protected readonly vistas = computed<[Vista, string][]>(() => [
    ['hoy', 'Chofer del día'], ['unidades', 'Unidades'], ['choferes', 'Choferes'],
    ...(this.resumen.value()?.esPresidente ? [['turno', 'Turno'] as [Vista, string]] : []),
  ]);
  protected readonly choferesActivos = computed(() => (this.choferes.value() ?? []).filter((c) => c.activo));

  protected readonly ocupado = signal(false);
  protected readonly aviso = signal<string | null>(null);
  protected readonly error = signal<string | null>(null);

  protected readonly unidad = signal<EdicionUnidad>({ ...UNIDAD_VACIA });
  protected readonly unidadId = signal<number | null>(null);
  protected readonly chofer = signal<EdicionChofer>({ ...CHOFER_VACIO });
  protected readonly choferId = signal<number | null>(null);
  protected readonly contrasena = signal<{ nombre: string; telefono: string; contrasena: string } | null>(null);
  protected readonly inicio = signal<string | null>(null);
  protected readonly fin = signal<string | null>(null);

  private empezar(): void {
    this.ocupado.set(true);
    this.aviso.set(null);
    this.error.set(null);
  }
  private fallo = (e: unknown) => {
    this.error.set(mensajeDeError(e));
    this.ocupado.set(false);
  };
  private recargar(): void {
    this.resumen.reload();
    this.unidades.reload();
    this.choferes.reload();
  }

  protected asignar(unidadId: number, valor: string | number): void {
    this.empezar();
    this.api.asignar(this.slug(), unidadId, valor === '' ? null : +valor).subscribe({
      next: () => {
        this.ocupado.set(false);
        this.aviso.set('Guardado. Queda en el historial.');
        this.recargar();
      },
      error: (e) => {
        this.fallo(e);
        this.resumen.reload();
      },
    });
  }

  /** Número de la otra unidad de la que el chofer ya es titular (un chofer, una unidad). */
  protected titularDeOtra(choferId: number): string | null {
    const otra = (this.unidades.value() ?? []).find((u) => u.titular?.id === choferId && u.id !== this.unidadId());
    return otra ? otra.numero : null;
  }

  protected campoU<K extends keyof EdicionUnidad>(k: K, v: EdicionUnidad[K]): void {
    this.unidad.update((u) => ({ ...u, [k]: v }));
  }
  protected editarUnidad(u: UnidadTaxi): void {
    this.unidadId.set(u.id);
    this.unidad.set({ numero: u.numero, placas: u.placas, modelo: u.modelo, color: u.color, titularId: u.titular?.id ?? null, activa: u.activa });
  }
  protected nuevaUnidad(): void {
    this.unidadId.set(null);
    this.unidad.set({ ...UNIDAD_VACIA });
  }
  protected guardarUnidad(): void {
    if (!this.unidad().numero.trim()) {
      this.error.set('Escribe el número económico.');
      return;
    }
    this.empezar();
    const id = this.unidadId();
    (id ? this.api.editarUnidad(this.slug(), id, this.unidad()) : this.api.crearUnidad(this.slug(), this.unidad())).subscribe({
      next: (u) => {
        this.ocupado.set(false);
        this.aviso.set(`${etiquetaUnidad(u)} guardada.`);
        this.nuevaUnidad();
        this.recargar();
      },
      error: this.fallo,
    });
  }

  protected campoC<K extends keyof EdicionChofer>(k: K, v: EdicionChofer[K]): void {
    this.chofer.update((c) => ({ ...c, [k]: v }));
  }
  protected editarChofer(c: ChoferTaxi): void {
    this.choferId.set(c.id);
    this.chofer.set({ nombre: c.nombre, telefono: c.telefono, licencia: c.licencia, licenciaVence: c.licenciaVence, notas: c.notas, activo: c.activo });
  }
  protected nuevoChofer(): void {
    this.choferId.set(null);
    this.chofer.set({ ...CHOFER_VACIO });
  }
  protected guardarChofer(): void {
    const c = this.chofer();
    if (!c.nombre.trim() || !c.telefono.trim()) {
      this.error.set('Escribe el nombre y el teléfono.');
      return;
    }
    this.empezar();
    const id = this.choferId();
    if (id) {
      this.api.editarChofer(this.slug(), id, c).subscribe({
        next: (x) => {
          this.ocupado.set(false);
          this.aviso.set(`${x.nombre} guardado. El cambio queda en el historial.`);
          this.nuevoChofer();
          this.recargar();
        },
        error: this.fallo,
      });
    } else {
      this.api.crearChofer(this.slug(), c).subscribe({
        next: (r) => {
          this.ocupado.set(false);
          this.contrasena.set({ nombre: r.chofer.nombre, telefono: r.chofer.telefono, contrasena: r.contrasena });
          this.nuevoChofer();
          this.recargar();
        },
        error: this.fallo,
      });
    }
  }
  protected nuevaContrasena(c: ChoferTaxi): void {
    if (!confirm(`¿Generar una contraseña nueva para ${c.nombre}? La anterior deja de servir.`)) return;
    this.empezar();
    this.api.contrasenaChofer(this.slug(), c.id).subscribe({
      next: (r) => {
        this.ocupado.set(false);
        this.contrasena.set({ nombre: r.chofer.nombre, telefono: r.chofer.telefono, contrasena: r.contrasena });
      },
      error: this.fallo,
    });
  }

  protected guardarTurno(): void {
    const r = this.resumen.value();
    if (!r) return;
    this.empezar();
    this.api.turno(this.slug(), this.inicio() ?? r.turnoInicio, this.fin() ?? r.turnoFin).subscribe({
      next: (n) => {
        this.ocupado.set(false);
        this.resumen.set(n);
        this.aviso.set(`Turno guardado: ${n.turnoInicio} a ${n.turnoFin}.`);
      },
      error: this.fallo,
    });
  }
}
