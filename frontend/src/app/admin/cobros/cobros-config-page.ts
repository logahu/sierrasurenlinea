import { Component, computed, inject, input, linkedSignal, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { AdminApi } from '../admin.api';
import { ConfiguracionCobros } from '../admin.model';
import { mensajeDeError } from '../autorizacion';
import { NegocioTabs } from '../negocios/negocio-tabs';
import { Dialogo } from '../../compartido/dialogo';

const PLAZOS = [3, 6, 9, 12];

const AVISOS: Record<string, { texto: string; ok: boolean }> = {
  conectado: { texto: 'Listo: la cuenta de Mercado Pago quedó conectada.', ok: true },
  cancelado: { texto: 'No se conectó la cuenta: se canceló la autorización en Mercado Pago.', ok: false },
  error: { texto: 'Mercado Pago no respondió al conectar la cuenta. Intenta de nuevo.', ok: false },
  invalido: { texto: 'El enlace para conectar venció. Vuelve a intentarlo.', ok: false },
};

/**
 * Cobros en línea de un negocio: conectar su cuenta de Mercado Pago (el dinero llega directo a ella),
 * anticipo para apartar citas y meses sin intereses en el pago de tratamientos.
 */
@Component({
  selector: 'app-cobros-config-page',
  imports: [NegocioTabs, RouterLink],
  template: `
    <app-negocio-tabs [slug]="slug()" [negocio]="negocio.value()" seccion="cobros-config" />

    <header class="cobros-cabeza">
      <h2 class="subtitulo">Cobros en línea</h2>
      <p class="ayuda">El cliente paga directo a la cuenta de Mercado Pago del negocio. Sierra Sur en Línea no toca el dinero.</p>
    </header>

    @if (aviso(); as a) {
      <p [class.exito]="a.ok" [class.error]="!a.ok" role="status">{{ a.texto }}</p>
    }

    @if (config.error(); as e) {
      <p class="error" role="alert">{{ mensaje(e) }}</p>
    } @else if (config.value(); as c) {
      @if (!c.disponible) {
        <p class="aviso-cobros" role="status">
          Los cobros en línea todavía no están activos en el servidor: falta dar de alta la aplicación de Mercado Pago.
        </p>
      } @else {
        <section class="ficha cobros-cuenta" aria-labelledby="t-cuenta">
          <span class="cobros-marca" [class.ok]="c.conectado" aria-hidden="true">{{ c.conectado ? '✓' : '$' }}</span>
          <div class="cobros-cuenta-texto">
            <h3 id="t-cuenta">{{ c.conectado ? 'Mercado Pago conectado' : 'Conecta la cuenta de Mercado Pago' }}</h3>
            <p class="ayuda">
              @if (c.conectado) {
                Cuenta: {{ c.cuenta }} · Los pagos llegan ahí y Mercado Pago descuenta su comisión en cada uno.
              } @else {
                Entra con la cuenta del negocio y autoriza a Sierra Sur en Línea a crear cobros a su nombre.
              }
              @if (c.simulado) { <strong>(modo de prueba: los pagos se simulan)</strong> }
            </p>
          </div>
          @if (c.conectado) {
            <button type="button" class="btn" (click)="desconectar()" [disabled]="ocupado()">Desconectar</button>
          } @else {
            <button type="button" class="btn primario" (click)="conectar()" [disabled]="ocupado()">Conectar Mercado Pago</button>
          }
        </section>

        <form class="ficha" (submit)="$event.preventDefault(); guardar()" novalidate>
          <fieldset>
            <legend>Anticipo para apartar la cita</legend>
            <label class="en-linea">
              <input type="checkbox" role="switch" [checked]="anticipoActivo()" (change)="anticipoActivo.set($any($event.target).checked)"
                     [disabled]="!c.conectado" />
              Pedir anticipo al apartar
            </label>
            <p class="ayuda">El cliente paga al apartar y la cita queda confirmada. Se descuenta de lo que pague en la consulta.
              @if (!c.conectado) { Primero conecta la cuenta de Mercado Pago. }</p>
            @if (anticipoActivo()) {
              <div class="cobros-dos">
                <label>Monto del anticipo (pesos)
                  <input type="number" min="10" step="1" inputmode="numeric" [value]="anticipoMonto() ?? ''"
                         (input)="anticipoMonto.set(numero($any($event.target).value))" />
                </label>
                <label>Tiempo para pagar
                  <select [value]="anticipoMinutos()" (change)="anticipoMinutos.set(+$any($event.target).value)">
                    @for (m of minutos; track m) { <option [value]="m" [selected]="m === anticipoMinutos()">{{ m }} minutos</option> }
                  </select>
                  <small>Si no paga a tiempo, el horario se libera solo.</small>
                </label>
              </div>
              <p class="ayuda">El anticipo se paga con tarjeta o transferencia: OXXO no aparece porque tarda horas en confirmarse.</p>
            }
          </fieldset>

          <fieldset>
            <legend>Pago de tratamientos</legend>
            <p class="ayuda">Desde <a [routerLink]="['/admin/negocios', slug(), 'cobros']">Cobrar y pagos</a> generas un enlace con el monto y se lo mandas al cliente por WhatsApp.
              <strong>Un solo pago</strong> siempre está disponible.</p>
            <label class="en-linea">
              <input type="checkbox" role="switch" [checked]="msiActivo()" (change)="msiActivo.set($any($event.target).checked)" />
              Ofrecer meses sin intereses
            </label>
            <p class="ayuda">El cliente paga lo mismo en mensualidades con su tarjeta de crédito. Al negocio le llega el total de una vez, con una comisión más alta: la de cada plazo se ve en la cuenta de Mercado Pago.</p>
            @if (msiActivo()) {
              <div class="cobros-dos">
                <label>Desde qué monto (pesos)
                  <input type="number" min="0" step="1" inputmode="numeric" [value]="msiMinimo() ?? ''"
                         (input)="msiMinimo.set(numero($any($event.target).value))" />
                  <small>Abajo de este monto solo se ofrece un solo pago.</small>
                </label>
                <div class="cobros-plazos" role="group" aria-labelledby="t-plazos">
                  <span id="t-plazos" class="cobros-etiqueta">Plazos que aceptas</span>
                  <div>
                    @for (p of plazos; track p) {
                      <button type="button" class="chip-plazo" [attr.aria-pressed]="msiPlazos().includes(p)" (click)="alternarPlazo(p)">{{ p }} meses</button>
                    }
                  </div>
                </div>
              </div>
              @if (ejemplo(); as e) { <p class="ayuda">{{ e }}</p> }
            }
          </fieldset>

          <fieldset>
            <legend>Cancelaciones y reembolsos</legend>
            <label>Lo que ve el cliente antes de pagar <small>(opcional)</small>
              <textarea rows="3" maxlength="600" [value]="politica()" (input)="politica.set($any($event.target).value)"
                        placeholder="Ejemplo: si cancelas con al menos 24 horas de anticipación te devolvemos el anticipo."></textarea>
            </label>
          </fieldset>

          @if (error(); as e) { <p class="error" role="alert">{{ e }}</p> }
          @if (guardado()) { <p class="exito" role="status">Guardado. Aplica a los cobros nuevos.</p> }
          <div class="acciones">
            <button type="submit" class="btn primario" [disabled]="ocupado()">{{ ocupado() ? 'Guardando…' : 'Guardar' }}</button>
          </div>
        </form>
      }
    } @else {
      <p class="ayuda" role="status">Cargando…</p>
    }
  `,
  styles: `
    .cobros-cabeza .subtitulo { margin: 0 0 .25rem; }
    .cobros-cuenta { display: flex; flex-wrap: wrap; align-items: center; gap: 1rem; padding: 1rem; border: 1px solid var(--linea); border-radius: var(--panel-radio); background: var(--superficie); }
    .cobros-cuenta h3 { margin: 0; font-size: 1.05rem; }
    .cobros-cuenta p { margin: .2rem 0 0; }
    .cobros-cuenta-texto { flex: 1 1 16rem; min-width: 0; }
    .cobros-marca { display: grid; place-items: center; width: 2.75rem; height: 2.75rem; border-radius: 50%; background: var(--linea); font-weight: 800; }
    .cobros-marca.ok { background: var(--panel-acento); color: #fff; }
    .cobros-dos { display: grid; grid-template-columns: repeat(auto-fit, minmax(13rem, 1fr)); gap: .9rem; align-items: start; }
    .cobros-plazos { display: grid; gap: .35rem; }
    .cobros-plazos > div { display: flex; flex-wrap: wrap; gap: .5rem; }
    .cobros-etiqueta { font-weight: 600; font-size: .92rem; }
    .chip-plazo { min-height: 2.75rem; padding: 0 1rem; border-radius: 999px; border: 1px solid var(--linea); background: var(--superficie); color: var(--tinta); font: inherit; font-weight: 600; cursor: pointer; }
    .chip-plazo[aria-pressed='true'] { border: 2px solid var(--follaje); background: color-mix(in srgb, var(--follaje) 14%, var(--superficie)); }
    .aviso-cobros { padding: .75rem 1rem; border-radius: var(--panel-radio); background: color-mix(in srgb, var(--cempasuchil) 18%, var(--superficie)); }
    textarea { font: inherit; }
  `,
})
export class CobrosConfigPage {
  readonly slug = input.required<string>();
  /** Resultado de conectar la cuenta (?mp=conectado). */
  readonly mp = input<string>();

  private readonly dialogo = inject(Dialogo);
  private readonly api = inject(AdminApi);
  protected readonly mensaje = mensajeDeError;
  protected readonly plazos = PLAZOS;
  protected readonly minutos = [10, 20, 30, 60];

  protected readonly negocio = rxResource({ params: () => this.slug(), stream: ({ params }) => this.api.negocio(params) });
  protected readonly config = rxResource({ params: () => this.slug(), stream: ({ params }) => this.api.configuracionCobros(params) });

  private readonly c = computed(() => (this.config.hasValue() ? this.config.value() : undefined));
  protected readonly anticipoActivo = linkedSignal(() => this.c()?.anticipoActivo ?? false);
  protected readonly anticipoMonto = linkedSignal<number | null>(() => this.c()?.anticipoMonto ?? null);
  protected readonly anticipoMinutos = linkedSignal(() => this.c()?.anticipoMinutos ?? 20);
  protected readonly msiActivo = linkedSignal(() => this.c()?.msiActivo ?? false);
  protected readonly msiMinimo = linkedSignal<number | null>(() => this.c()?.msiMinimo ?? null);
  protected readonly msiPlazos = linkedSignal<number[]>(() => this.c()?.msiPlazos ?? [3, 6]);
  protected readonly politica = linkedSignal(() => this.c()?.politica ?? '');

  protected readonly ocupado = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly guardado = signal(false);
  private readonly cerrado = signal(false);

  protected readonly aviso = computed(() => (this.cerrado() ? null : AVISOS[this.mp() ?? ''] ?? null));

  protected readonly ejemplo = computed(() => {
    const p = [...this.msiPlazos()].sort((a, b) => a - b);
    if (!p.length) return null;
    const m = p[p.length - 1];
    const monto = Math.max(this.msiMinimo() ?? 0, 6000);
    return `Ejemplo: un tratamiento de $${monto.toLocaleString('es-MX')} a ${m} meses = el cliente paga $${Math.round(monto / m).toLocaleString('es-MX')} al mes.`;
  });

  protected numero(v: string): number | null {
    const n = Number(v);
    return v === '' || Number.isNaN(n) ? null : n;
  }

  protected alternarPlazo(p: number): void {
    this.msiPlazos.update((l) => (l.includes(p) ? l.filter((x) => x !== p) : [...l, p].sort((a, b) => a - b)));
  }

  protected conectar(): void {
    this.ocupado.set(true);
    this.api.conectarMercadoPago(this.slug()).subscribe({
      next: ({ url }) => (window.location.href = url),
      error: (e) => {
        this.error.set(mensajeDeError(e));
        this.ocupado.set(false);
      },
    });
  }

  protected async desconectar(): Promise<void> {
    if (!(await this.dialogo.confirmar('Los clientes ya no podrán pagar en línea y se apaga el anticipo.',
      { titulo: '¿Desconectar Mercado Pago?', aceptar: 'Desconectar', peligro: true }))) return;
    this.ocupado.set(true);
    this.api.desconectarMercadoPago(this.slug()).subscribe({
      next: (c) => this.listo(c),
      error: (e) => {
        this.error.set(mensajeDeError(e));
        this.ocupado.set(false);
      },
    });
  }

  protected guardar(): void {
    this.error.set(null);
    this.guardado.set(false);
    if (this.anticipoActivo() && !(this.anticipoMonto()! >= 10)) {
      this.error.set('Escribe un anticipo de al menos $10.');
      return;
    }
    if (this.msiActivo() && !this.msiPlazos().length) {
      this.error.set('Elige al menos un plazo de meses sin intereses.');
      return;
    }
    this.ocupado.set(true);
    this.api.guardarCobros(this.slug(), {
      anticipoActivo: this.anticipoActivo(),
      anticipoMonto: this.anticipoMonto(),
      anticipoMinutos: this.anticipoMinutos(),
      msiActivo: this.msiActivo(),
      msiMinimo: this.msiMinimo(),
      msiPlazos: this.msiPlazos(),
      politica: this.politica().trim() || null,
    }).subscribe({
      next: (c) => {
        this.listo(c);
        this.guardado.set(true);
      },
      error: (e) => {
        this.error.set(mensajeDeError(e));
        this.ocupado.set(false);
      },
    });
  }

  private listo(c: ConfiguracionCobros): void {
    this.config.set(c);
    this.cerrado.set(true);
    this.ocupado.set(false);
  }
}
