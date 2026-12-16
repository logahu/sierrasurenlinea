import { HttpClient } from '@angular/common/http';
import { Component, DestroyRef, OnInit, computed, inject, input, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { environment } from '../../environments/environment';
import { mensajeDeError } from '../admin/autorizacion';
import { enlaceWhatsapp } from '../catalogo/contacto';
import { PagoPublico, restante } from './pago.model';

const pesos = new Intl.NumberFormat('es-MX', { style: 'currency', currency: 'MXN', maximumFractionDigits: 2, minimumFractionDigits: 0 });

/**
 * Página de un cobro: el anticipo de una cita o un tratamiento. El cliente elige cómo pagar y se va a
 * Mercado Pago; al regresar (?payment_id=…) se consulta el pago y se muestra el resultado.
 */
@Component({
  selector: 'app-pago-page',
  imports: [RouterLink],
  template: `
    <main class="contenedor pago" [style.--acento]="pago()?.negocio?.colorPrimario">
      @if (cargando()) {
        <p class="pago-ayuda" role="status">Cargando…</p>
      } @else if (falla(); as f) {
        <section class="pago-caja pago-centro">
          <h1>No encontramos este cobro</h1>
          <p class="pago-ayuda">{{ f }}</p>
          <a class="btn secundario" routerLink="/">Ir a Sierra Sur en Línea</a>
        </section>
      } @else if (pago(); as p) {
        @switch (p.estado) {
          @case ('APROBADO') {
            <section class="pago-centro">
              <span class="pago-palomita" aria-hidden="true">✓</span>
              <h1>¡Pago recibido!</h1>
              <p class="pago-ayuda">Mercado Pago confirmó tu pago a {{ p.negocio.nombre }}.
                @if (p.tipo === 'ANTICIPO' && !p.tarde) { Tu cita quedó confirmada. }</p>
              @if (p.tarde) {
                <p class="pago-alerta" role="alert">Tu pago llegó después de que venció el horario. Escríbele al negocio para reprogramar tu cita o pedir tu reembolso.</p>
              }
              <dl class="pago-caja pago-datos">
                <dt>Concepto</dt><dd>{{ p.concepto }}</dd>
                @if (p.cita) { <dt>Cita</dt><dd>{{ p.cita }}</dd> }
                <dt>Total</dt><dd>{{ dinero(p.monto) }}</dd>
                @if (p.forma) { <dt>Forma</dt><dd>{{ p.forma }}</dd> }
                @if (p.folio) { <dt>Folio</dt><dd>{{ p.folio }}</dd> }
              </dl>
              <p class="pago-ayuda">Si necesitas factura, pídela al negocio.</p>
              <div class="pago-botones">
                <a class="btn whatsapp grande" [href]="whatsapp(p)" target="_blank" rel="noopener">Escribir a {{ p.negocio.nombre }} por WhatsApp</a>
                @if (p.tipo === 'ANTICIPO') { <a class="btn secundario grande" routerLink="/cuenta">Ver mis citas</a> }
                @if (p.regreso) { <a class="btn secundario grande" [routerLink]="p.regreso">Regresar</a> }
              </div>
            </section>
          }
          @case ('PENDIENTE') {
            <header class="pago-cabeza">
              @if (p.regreso) { <a class="pago-regreso" [routerLink]="p.regreso">← Regresar</a> }
              <p class="pago-negocio">{{ p.negocio.nombre }}</p>
              <h1>{{ p.tipo === 'ANTICIPO' ? 'Confirma tu cita' : 'Tu pago' }}</h1>
            </header>

            <section class="pago-caja">
              @if (p.tipo === 'ANTICIPO') {
                <p class="pago-ayuda">Hola, {{ p.cliente }}. Para confirmar tu cita paga un anticipo; se descuenta de lo que pagues en tu consulta.</p>
                @if (p.cita) { <p class="pago-cita">{{ p.cita }}</p> }
              } @else {
                <p class="pago-ayuda">Hola, {{ p.cliente }}. {{ p.tipo === 'COBRO' ? 'Vas a pagar a ' + p.negocio.nombre : p.negocio.nombre + ' te envió este cobro' }}:</p>
                <p class="pago-concepto">{{ p.concepto }}</p>
              }
              <p class="pago-monto">{{ dinero(p.monto) }}</p>
            </section>

            @if (falta(); as f) {
              <p class="pago-reloj" role="status">
                {{ p.tipo === 'ANTICIPO' ? 'Te guardamos este horario' : 'Este enlace vence en' }} <strong>{{ f }}</strong>.
                @if (p.tipo === 'ANTICIPO') { Si no pagas, se libera. }
              </p>
            }

            @if (p.mpEstado === 'pending' || p.mpEstado === 'in_process') {
              <p class="pago-alerta" role="status">Mercado Pago todavía está procesando tu pago (por ejemplo, en OXXO o transferencia). Te avisamos aquí en cuanto se confirme.
                <button type="button" class="pago-enlace" (click)="recargar()">Revisar de nuevo</button></p>
            } @else if (p.mpEstado === 'rejected' || p.mpEstado === 'cancelled') {
              <p class="pago-alerta" role="alert">Tu pago no se completó. Puedes intentarlo otra vez, con otra tarjeta o forma de pago.</p>
            }

            <fieldset class="pago-formas">
              <legend>¿Cómo quieres pagar?</legend>
              @for (o of p.opciones; track o.cuotas) {
                <label class="pago-forma" [class.elegida]="cuotas() === o.cuotas">
                  <input type="radio" name="forma" [checked]="cuotas() === o.cuotas" (change)="cuotas.set(o.cuotas)" />
                  <span><strong>{{ o.titulo }}</strong><small>{{ o.detalle }}</small></span>
                </label>
              }
            </fieldset>
            @if (p.opciones.length > 1) {
              <p class="pago-ayuda">Los meses sin intereses aplican con tarjetas de crédito participantes; lo confirmas en Mercado Pago.</p>
            }

            @if (p.politica) {
              <details class="pago-caja">
                <summary>Cancelaciones y reembolsos</summary>
                <p>{{ p.politica }}</p>
              </details>
            }

            @if (error(); as e) { <p class="pago-alerta" role="alert">{{ e }}</p> }

            @if (p.simulado && simulado()) {
              <section class="pago-caja pago-simulado" aria-label="Pago simulado">
                <strong>Modo de prueba</strong>
                <p class="pago-ayuda">Aquí estaría Mercado Pago. Simula el resultado del pago:</p>
                <div class="pago-botones">
                  <button type="button" class="btn whatsapp" (click)="simular('approved')" [disabled]="ocupado()">Aprobar pago</button>
                  <button type="button" class="btn secundario" (click)="simular('rejected')" [disabled]="ocupado()">Rechazar</button>
                </div>
              </section>
            } @else {
              <div class="pago-botones">
                <button type="button" class="btn pago-principal grande" (click)="pagar()" [disabled]="ocupado() || !cuotas()">
                  {{ ocupado() ? 'Abriendo Mercado Pago…' : botonPagar() }}
                </button>
              </div>
              <p class="pago-ayuda pago-centro-texto">Pago seguro en Mercado Pago. El dinero llega directo a {{ p.negocio.nombre }}.</p>
            }
          }
          @case ('REEMBOLSADO') {
            <section class="pago-caja pago-centro">
              <h1>Pago reembolsado</h1>
              <p class="pago-ayuda">{{ p.negocio.nombre }} te devolvió {{ dinero(p.monto) }} de «{{ p.concepto }}». Mercado Pago lo regresa a tu forma de pago.</p>
            </section>
          }
          @default {
            <section class="pago-caja pago-centro">
              <h1>{{ p.estado === 'CANCELADO' ? 'Este cobro se canceló' : 'Este enlace de pago venció' }}</h1>
              <p class="pago-ayuda">
                @if (p.tipo === 'ANTICIPO') { El horario se liberó porque no se pagó a tiempo. Puedes apartar otra cita. }
                @else if (p.regreso) { Puedes generar un pago nuevo desde donde lo iniciaste. }
                @else { Pide a {{ p.negocio.nombre }} un enlace nuevo. }
              </p>
              <div class="pago-botones">
                @if (p.tipo === 'ANTICIPO') {
                  <a class="btn pago-principal grande" [routerLink]="['/', p.negocio.slug]">Apartar otra cita</a>
                } @else if (p.regreso) {
                  <a class="btn pago-principal grande" [routerLink]="p.regreso">Regresar</a>
                } @else {
                  <a class="btn whatsapp grande" [href]="whatsapp(p)" target="_blank" rel="noopener">Escribir por WhatsApp</a>
                }
              </div>
            </section>
          }
        }
      }
    </main>
  `,
  styles: `
    .pago { max-width: 30rem; padding-top: 1.25rem; padding-bottom: 2.5rem; display: grid; gap: 1rem; }
    .pago h1 { margin: 0; font-family: var(--font-display); font-size: 1.6rem; line-height: 1.2; }
    .pago-cabeza { display: grid; gap: .25rem; }
    .pago-regreso { font-size: .9rem; justify-self: start; }
    .pago-negocio { margin: 0; font-size: .78rem; font-weight: 700; letter-spacing: .08em; text-transform: uppercase; color: var(--tinta-suave); }
    .pago-caja { padding: 1rem; background: var(--superficie); border: 1px solid var(--linea); border-radius: 1rem; }
    .pago-caja p { margin: 0; }
    .pago-ayuda { margin: 0; color: var(--tinta-suave); font-size: .92rem; }
    .pago-cita, .pago-concepto { margin: .5rem 0 0 !important; font-family: var(--font-display); font-size: 1.15rem; font-weight: 700; }
    .pago-monto { margin-top: .25rem !important; font-size: 1.9rem; font-weight: 800; font-variant-numeric: tabular-nums; }
    .pago-reloj, .pago-alerta { margin: 0; padding: .75rem 1rem; border-radius: .75rem; font-size: .92rem; background: color-mix(in srgb, var(--cempasuchil) 20%, var(--superficie)); color: var(--tinta); }
    .pago-formas { border: 0; margin: 0; padding: 0; display: grid; gap: .6rem; }
    .pago-formas legend { padding: 0; margin-bottom: .6rem; font-weight: 700; }
    .pago-forma { display: flex; align-items: center; gap: .75rem; min-height: 3.5rem; padding: .6rem .9rem; border: 1px solid var(--linea); border-radius: .9rem; background: var(--superficie); cursor: pointer; }
    .pago-forma.elegida { border: 2px solid var(--follaje); }
    .pago-forma input { width: 1.25rem; height: 1.25rem; accent-color: var(--follaje); }
    .pago-forma span { display: grid; }
    .pago-forma small { color: var(--tinta-suave); font-size: .82rem; }
    .pago-botones { display: flex; flex-wrap: wrap; gap: .6rem; }
    .pago-principal { background: var(--follaje); color: var(--superficie); }
    .pago-principal:disabled { opacity: .6; cursor: default; }
    .pago-centro { display: grid; justify-items: center; gap: .9rem; text-align: center; }
    .pago-centro-texto { text-align: center; }
    .pago-palomita { display: grid; place-items: center; width: 4.5rem; height: 4.5rem; border-radius: 50%; background: var(--follaje); color: #fff; font-size: 2rem; font-weight: 800; }
    .pago-datos { width: 100%; box-sizing: border-box; margin: 0; display: grid; grid-template-columns: auto 1fr; gap: .5rem 1rem; text-align: left; font-size: .92rem; }
    .pago-datos dt { color: var(--tinta-suave); }
    .pago-datos dd { margin: 0; text-align: right; }
    .pago-simulado { display: grid; gap: .5rem; border-style: dashed; }
    .pago-enlace { background: none; border: 0; padding: 0; font: inherit; font-weight: 600; color: var(--acento-texto); text-decoration: underline; cursor: pointer; }
    details summary { cursor: pointer; font-weight: 600; }
    details p { margin-top: .5rem !important; color: var(--tinta-suave); }
  `,
})
export class PagoPage implements OnInit {
  readonly token = input.required<string>();
  /** Regreso de Mercado Pago. */
  readonly payment_id = input<string>();
  /** Desarrollo: ?simulado=N viene del «checkout» simulado. */
  readonly simulado = input<string>();

  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);
  private readonly base = `${environment.apiUrl}/pagos`;

  protected readonly pago = signal<PagoPublico | null>(null);
  protected readonly cargando = signal(true);
  protected readonly falla = signal<string | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly ocupado = signal(false);
  protected readonly cuotas = signal<number | null>(null);
  private readonly ahora = signal(Date.now());

  protected readonly falta = computed(() => {
    const p = this.pago();
    return p ? restante(p.vence, this.ahora()) : null;
  });
  protected readonly botonPagar = computed(() => {
    const p = this.pago();
    const c = this.cuotas();
    if (!p || !c) return 'Pagar con Mercado Pago';
    return c > 1 ? `Pagar a ${c} meses con Mercado Pago` : `Pagar ${pesos.format(p.monto)} con Mercado Pago`;
  });

  constructor() {
    const reloj = setInterval(() => {
      this.ahora.set(Date.now());
      const p = this.pago();
      // Al vencer el anticipo se vuelve a pedir: el servidor ya lo da por vencido.
      if (p?.estado === 'PENDIENTE' && Date.parse(p.vence) < Date.now()) void this.recargar();
    }, 1000);
    inject(DestroyRef).onDestroy(() => clearInterval(reloj));
  }

  ngOnInit(): void {
    void this.cargar();
  }

  protected dinero(n: number): string {
    return pesos.format(n);
  }

  protected whatsapp(p: PagoPublico): string {
    const texto = p.estado === 'APROBADO'
      ? `Hola, ya pagué ${p.concepto} (${pesos.format(p.monto)})${p.folio ? ' · folio ' + p.folio : ''}.`
      : `Hola, quiero pagar ${p.concepto}. ¿Me mandas un enlace nuevo?`;
    return enlaceWhatsapp(p.negocio.whatsapp, texto);
  }

  private async cargar(): Promise<void> {
    try {
      const id = this.payment_id();
      const p = id && /^\d+$/.test(id)
        ? await firstValueFrom(this.http.post<PagoPublico>(`${this.base}/${encodeURIComponent(this.token())}/verificacion`, { pagoId: id }))
        : await firstValueFrom(this.http.get<PagoPublico>(`${this.base}/${encodeURIComponent(this.token())}`));
      this.mostrar(p);
      if (id) {
        // Quita ?payment_id… de la dirección para que recargar no repita la consulta.
        void this.router.navigate([], { queryParams: {}, replaceUrl: true });
      }
    } catch (e) {
      this.falla.set(mensajeDeError(e));
    } finally {
      this.cargando.set(false);
    }
  }

  protected async recargar(): Promise<void> {
    try {
      this.mostrar(await firstValueFrom(this.http.get<PagoPublico>(`${this.base}/${encodeURIComponent(this.token())}`)));
    } catch {
      // se queda lo que había
    }
  }

  private mostrar(p: PagoPublico): void {
    this.pago.set(p);
    const elegida = this.cuotas();
    const simulado = Number(this.simulado());
    const pedida = p.opciones.find((o) => o.cuotas === simulado)?.cuotas;
    this.cuotas.set(pedida ?? (p.opciones.some((o) => o.cuotas === elegida) ? elegida : (p.opciones[0]?.cuotas ?? null)));
  }

  protected async pagar(): Promise<void> {
    const c = this.cuotas();
    if (!c) return;
    this.error.set(null);
    this.ocupado.set(true);
    try {
      const r = await firstValueFrom(this.http.post<{ url: string }>(`${this.base}/${encodeURIComponent(this.token())}/checkout`, { cuotas: c }));
      window.location.href = r.url;
    } catch (e) {
      this.error.set(mensajeDeError(e));
      this.ocupado.set(false);
      void this.recargar();
    }
  }

  protected async simular(estado: 'approved' | 'rejected'): Promise<void> {
    this.ocupado.set(true);
    try {
      const p = await firstValueFrom(this.http.post<PagoPublico>(`${this.base}/${encodeURIComponent(this.token())}/simulacion`,
        { cuotas: this.cuotas() ?? 1, estado }));
      this.mostrar(p);
      void this.router.navigate([], { queryParams: {}, replaceUrl: true });
    } catch (e) {
      this.error.set(mensajeDeError(e));
    } finally {
      this.ocupado.set(false);
    }
  }
}
