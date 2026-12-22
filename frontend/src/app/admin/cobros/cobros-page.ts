import { Component, computed, inject, input, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { AdminApi } from '../admin.api';
import { EstadoPago, PagoAdmin } from '../admin.model';
import { mensajeDeError } from '../autorizacion';
import { NegocioTabs } from '../negocios/negocio-tabs';
import { enlaceWhatsapp } from '../../catalogo/contacto';
import { Dialogo } from '../../compartido/dialogo';

const pesos = new Intl.NumberFormat('es-MX', { style: 'currency', currency: 'MXN', maximumFractionDigits: 2, minimumFractionDigits: 0 });
const fecha = new Intl.DateTimeFormat('es-MX', { day: 'numeric', month: 'short', hour: 'numeric', minute: '2-digit', hour12: false });

export const NOMBRE_ESTADO_PAGO: Record<EstadoPago, string> = {
  PENDIENTE: 'Esperando pago',
  APROBADO: 'Pagado',
  VENCIDO: 'Venció',
  CANCELADO: 'Cancelado',
  REEMBOLSADO: 'Reembolsado',
};

type Filtro = '' | 'PENDIENTE' | 'APROBADO';

/** Mensaje de WhatsApp con el enlace de pago para el cliente. */
export function mensajeCobro(p: Pick<PagoAdmin, 'clienteNombre' | 'concepto' | 'monto' | 'enlace'>, negocio: string): string {
  const nombre = p.clienteNombre.trim().split(/\s+/)[0];
  return `Hola, ${nombre}. Te comparto el enlace para pagar ${p.concepto} (${pesos.format(p.monto)}) a ${negocio}: ${p.enlace}`;
}

/** Cobrar un tratamiento con un enlace de pago y ver los pagos del negocio. */
@Component({
  selector: 'app-cobros-page',
  imports: [NegocioTabs, RouterLink],
  template: `
    <app-negocio-tabs [slug]="slug()" [negocio]="negocio.value()" seccion="cobros" />

    @if (config.value(); as c) {
      @if (!c.conectado) {
        <p class="aviso-cobros" role="status">
          Para cobrar en línea primero
          <a [routerLink]="['/admin/negocios', slug(), 'cobros', 'configuracion']">conecta la cuenta de Mercado Pago</a>.
        </p>
      }
    }

    <div class="cobros-rejilla">
      <form class="ficha cobro-nuevo" (submit)="$event.preventDefault(); cobrar()" novalidate aria-labelledby="t-nuevo">
        <h2 id="t-nuevo" class="subtitulo">Cobrar un tratamiento</h2>
        <label>Cliente
          <input type="text" maxlength="80" autocomplete="off" [value]="nombre()" (input)="nombre.set($any($event.target).value)" />
        </label>
        <label>WhatsApp del cliente <small>(opcional)</small>
          <input type="tel" inputmode="tel" maxlength="20" [value]="telefono()" (input)="telefono.set($any($event.target).value)" />
        </label>
        <label>Concepto
          <input type="text" maxlength="160" placeholder="Ejemplo: Ortodoncia · colocación de brackets" [value]="concepto()"
                 (input)="concepto.set($any($event.target).value)" />
        </label>
        <label>Monto (pesos)
          <input type="number" min="10" step="1" inputmode="numeric" [value]="monto() ?? ''"
                 (input)="monto.set($any($event.target).value === '' ? null : +$any($event.target).value)" />
        </label>
        @if (formas(); as f) { <p class="ayuda cobro-formas">{{ f }}</p> }
        @if (aMeses()) {
          <label class="en-linea">
            <input type="checkbox" [checked]="soloUnPago()" (change)="soloUnPago.set($any($event.target).checked)" />
            Solo en un solo pago (sin meses)
          </label>
        }
        @if (error(); as e) { <p class="error" role="alert">{{ e }}</p> }
        <button type="submit" class="btn primario" [disabled]="ocupado() || !config.value()?.conectado">
          {{ ocupado() ? 'Creando…' : 'Crear enlace de pago' }}
        </button>
        <small>El enlace vence en 3 días.</small>

        @if (creado(); as p) {
          <div class="cobro-listo" role="status">
            <strong>Enlace listo</strong>
            <input type="text" readonly [value]="p.enlace" aria-label="Enlace de pago" (focus)="$any($event.target).select()" />
            <div class="acciones">
              @if (p.clienteTelefono) {
                <a class="btn primario" [href]="whatsapp(p)" target="_blank" rel="noopener">Mandar por WhatsApp</a>
              }
              <button type="button" class="btn" (click)="copiar(p)">{{ copiado() ? 'Copiado' : 'Copiar enlace' }}</button>
            </div>
          </div>
        }
      </form>

      <section class="cobros-lista" aria-labelledby="t-pagos">
        <div class="cobros-lista-cabeza">
          <h2 id="t-pagos" class="subtitulo">Pagos</h2>
          <div role="group" aria-label="Filtrar pagos" class="cobros-filtros">
            @for (f of filtros; track f.valor) {
              <button type="button" class="chip-plazo" [attr.aria-pressed]="filtro() === f.valor" (click)="filtro.set(f.valor)">{{ f.texto }}</button>
            }
          </div>
        </div>
        @if (pagos.error(); as e) {
          <p class="error" role="alert">{{ mensaje(e) }}</p>
        } @else if (pagos.value(); as lista) {
          @if (!lista.length) {
            <p class="ayuda">Todavía no hay pagos{{ filtro() ? ' con este estado' : '' }}.</p>
          } @else {
            <div class="tabla-pagos-caja">
              <table class="tabla-pagos">
                <thead>
                  <tr><th scope="col">Cliente</th><th scope="col">Concepto</th><th scope="col" class="num">Monto</th><th scope="col">Forma</th><th scope="col">Estado</th><th scope="col"><span class="sr-only">Acciones</span></th></tr>
                </thead>
                <tbody>
                  @for (p of lista; track p.id) {
                    <tr>
                      <td><strong>{{ p.clienteNombre }}</strong><small>{{ cuando(p.creado) }}@if (p.prueba) { · PRUEBA }</small></td>
                      <td>{{ p.concepto }}@if (p.folio) { <small>Cita {{ p.folio }}</small> }</td>
                      <td class="num">{{ dinero(p.monto) }}</td>
                      <td>{{ p.forma ?? '—' }}</td>
                      <td>
                        <span class="estado-pago" [attr.data-estado]="p.estado">{{ nombreEstado(p) }}</span>
                        @if (p.tarde) { <small class="tarde">Pagó después de vencer: reprograma o reembolsa.</small> }
                      </td>
                      <td class="acciones-pago">
                        @if (p.estado === 'PENDIENTE') {
                          @if (p.clienteTelefono) { <a class="enlace" [href]="whatsapp(p)" target="_blank" rel="noopener">Reenviar</a> }
                          @if (p.tipo === 'TRATAMIENTO') { <button type="button" class="enlace" (click)="cancelar(p)" [disabled]="ocupado()">Cancelar</button> }
                        } @else if (p.estado === 'APROBADO') {
                          <button type="button" class="enlace" (click)="reembolsar(p)" [disabled]="ocupado()">Reembolsar</button>
                        }
                      </td>
                    </tr>
                  }
                </tbody>
              </table>
            </div>
          }
        } @else {
          <p class="ayuda" role="status">Cargando…</p>
        }
      </section>
    </div>
  `,
  styles: `
    .cobros-rejilla { display: flex; flex-wrap: wrap; gap: 1.25rem; align-items: flex-start; }
    .cobro-nuevo { flex: 1 1 18rem; max-width: 24rem; padding: 1rem; border: 1px solid var(--linea); border-radius: var(--panel-radio); background: var(--superficie); }
    .cobro-nuevo .subtitulo, .cobros-lista .subtitulo { margin: 0; }
    .cobro-listo { display: grid; gap: .5rem; padding: .75rem; border-radius: var(--panel-radio); background: color-mix(in srgb, var(--follaje) 12%, var(--superficie)); }
    .cobro-listo input { font: inherit; font-size: .85rem; padding: .5rem; border: 1px solid var(--linea); border-radius: .5rem; background: var(--superficie); color: var(--tinta); }
    .cobros-lista { flex: 999 1 30rem; min-width: 0; display: grid; gap: .75rem; }
    .cobros-lista-cabeza { display: flex; flex-wrap: wrap; align-items: center; gap: .75rem; }
    .cobros-lista-cabeza .subtitulo { margin-right: auto; }
    .cobros-filtros { display: flex; flex-wrap: wrap; gap: .4rem; }
    .chip-plazo { min-height: 2.5rem; padding: 0 .9rem; border-radius: 999px; border: 1px solid var(--linea); background: var(--superficie); color: var(--tinta); font: inherit; font-size: .88rem; font-weight: 600; cursor: pointer; }
    .chip-plazo[aria-pressed='true'] { border: 2px solid var(--follaje); background: color-mix(in srgb, var(--follaje) 14%, var(--superficie)); }
    .tabla-pagos-caja { overflow-x: auto; border: 1px solid var(--linea); border-radius: var(--panel-radio); background: var(--superficie); }
    .tabla-pagos { width: 100%; min-width: 40rem; border-collapse: collapse; font-size: .9rem; }
    .tabla-pagos th { text-align: left; padding: .7rem .75rem; font-size: .72rem; letter-spacing: .06em; text-transform: uppercase; color: var(--tinta-suave); }
    .tabla-pagos td { padding: .7rem .75rem; border-top: 1px solid var(--linea); vertical-align: top; }
    .tabla-pagos td small { display: block; color: var(--tinta-suave); font-size: .78rem; }
    .tabla-pagos .num { text-align: right; font-variant-numeric: tabular-nums; }
    .estado-pago { display: inline-block; padding: .15rem .6rem; border-radius: 999px; font-weight: 700; font-size: .8rem; background: var(--linea); color: var(--tinta); }
    .estado-pago[data-estado='PENDIENTE'] { background: #fbefd5; color: #6b4700; }
    .estado-pago[data-estado='APROBADO'] { background: #dcefe3; color: #1e4d33; }
    .estado-pago[data-estado='REEMBOLSADO'] { background: #e4ebf8; color: #23407a; }
    .tarde { color: #9a3412 !important; }
    .acciones-pago { display: flex; flex-wrap: wrap; gap: .3rem .7rem; }
        .enlace { background: none; border: 0; padding: 0; font: inherit; color: var(--acento-texto); text-decoration: underline; cursor: pointer; }
    .aviso-cobros { padding: .75rem 1rem; border-radius: var(--panel-radio); background: color-mix(in srgb, var(--cempasuchil) 18%, var(--superficie)); }
  `,
})
export class CobrosPage {
  readonly slug = input.required<string>();
  private readonly dialogo = inject(Dialogo);
  private readonly api = inject(AdminApi);
  protected readonly mensaje = mensajeDeError;
  protected readonly dinero = (n: number) => pesos.format(n);
  protected readonly filtros: { valor: Filtro; texto: string }[] = [
    { valor: '', texto: 'Todos' },
    { valor: 'PENDIENTE', texto: 'Esperando pago' },
    { valor: 'APROBADO', texto: 'Pagados' },
  ];

  protected readonly negocio = rxResource({ params: () => this.slug(), stream: ({ params }) => this.api.negocio(params) });
  protected readonly config = rxResource({ params: () => this.slug(), stream: ({ params }) => this.api.configuracionCobros(params) });
  protected readonly filtro = signal<Filtro>('');
  protected readonly pagos = rxResource({
    params: () => ({ slug: this.slug(), estado: this.filtro() }),
    stream: ({ params }) => this.api.pagos(params.slug, params.estado || undefined),
  });

  protected readonly nombre = signal('');
  protected readonly telefono = signal('');
  protected readonly concepto = signal('');
  protected readonly monto = signal<number | null>(null);
  protected readonly soloUnPago = signal(false);
  protected readonly ocupado = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly creado = signal<PagoAdmin | null>(null);
  protected readonly copiado = signal(false);

  /** Plazos que tocarían a este monto (según la configuración). */
  private readonly plazosDelMonto = computed(() => {
    const c = this.config.value();
    const m = this.monto();
    if (!c?.msiActivo || m == null || (c.msiMinimo != null && m < c.msiMinimo)) return [];
    return c.msiPlazos;
  });
  protected readonly aMeses = computed(() => this.plazosDelMonto().length > 0);
  protected readonly formas = computed(() => {
    if (this.monto() == null) return null;
    const p = this.plazosDelMonto();
    if (!p.length || this.soloUnPago()) return 'Podrá pagar en un solo pago.';
    return `Podrá pagar en un solo pago o a ${p.join(', ').replace(/, (\d+)$/, ' o $1')} meses sin intereses.`;
  });

  protected nombreEstado(p: PagoAdmin): string {
    return p.estado === 'VENCIDO' && p.tipo === 'ANTICIPO' ? 'Venció · horario liberado' : NOMBRE_ESTADO_PAGO[p.estado];
  }

  protected cuando(iso: string): string {
    return fecha.format(new Date(iso));
  }

  protected whatsapp(p: PagoAdmin): string {
    return enlaceWhatsapp(`52${p.clienteTelefono}`, mensajeCobro(p, this.negocio.value()?.nombre ?? 'el negocio'));
  }

  protected copiar(p: PagoAdmin): void {
    void navigator.clipboard?.writeText(p.enlace).then(() => this.copiado.set(true));
  }

  protected cobrar(): void {
    this.error.set(null);
    const monto = this.monto();
    if (!this.nombre().trim() || !this.concepto().trim() || monto == null || monto < 10) {
      this.error.set('Escribe el cliente, el concepto y un monto de al menos $10.');
      return;
    }
    this.ocupado.set(true);
    this.api.cobrar(this.slug(), {
      clienteNombre: this.nombre().trim(),
      clienteTelefono: this.telefono().trim() || null,
      concepto: this.concepto().trim(),
      monto,
      soloUnPago: this.soloUnPago(),
    }).subscribe({
      next: (p) => {
        this.creado.set(p);
        this.copiado.set(false);
        this.nombre.set('');
        this.telefono.set('');
        this.concepto.set('');
        this.monto.set(null);
        this.soloUnPago.set(false);
        this.ocupado.set(false);
        this.pagos.reload();
      },
      error: (e) => {
        this.error.set(mensajeDeError(e));
        this.ocupado.set(false);
      },
    });
  }

  protected async cancelar(p: PagoAdmin): Promise<void> {
    if (!(await this.dialogo.confirmar(`${p.clienteNombre} ya no podrá pagarlo.`,
      { titulo: '¿Cancelar el enlace de pago?', aceptar: 'Cancelar enlace', cancelar: 'No, regresar', peligro: true }))) return;
    this.accion(this.api.cancelarCobro(this.slug(), p.id));
  }

  protected async reembolsar(p: PagoAdmin): Promise<void> {
    if (!(await this.dialogo.confirmar(`Mercado Pago le devuelve ${pesos.format(p.monto)} a ${p.clienteNombre}. No se puede deshacer.`,
      { titulo: '¿Reembolsar el pago?', aceptar: 'Reembolsar', peligro: true }))) return;
    this.accion(this.api.reembolsar(this.slug(), p.id));
  }

  private accion(op: ReturnType<AdminApi['reembolsar']>): void {
    this.ocupado.set(true);
    op.subscribe({
      next: () => {
        this.ocupado.set(false);
        this.pagos.reload();
      },
      error: (e) => {
        void this.dialogo.avisar(mensajeDeError(e), { titulo: 'No se pudo completar' });
        this.ocupado.set(false);
      },
    });
  }
}
