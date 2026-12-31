import { Component, computed, inject, input, linkedSignal, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { Observable, switchMap } from 'rxjs';
import { Dialogo } from '../../compartido/dialogo';
import { AdminApi } from '../admin.api';
import { ConfiguracionRecepcionista } from '../admin.model';
import { mensajeDeError } from '../autorizacion';
import { NegocioTabs } from '../negocios/negocio-tabs';
import { SesionService } from '../sesion';
import { EJEMPLOS, MAX_REGLAS, conEjemplo, pendientes, puntosExplicados } from './recepcionista.model';

type Zona = 'estado' | 'reglas' | 'numero';

/**
 * Recepcionista de WhatsApp de un negocio: qué le falta para trabajar, cómo habla, sus reglas y el número
 * conectado. El trato y las reglas se pueden preparar antes de tener el número.
 */
@Component({
  selector: 'app-recepcionista-page',
  imports: [NegocioTabs, RouterLink],
  template: `
    <app-negocio-tabs [slug]="slug()" [negocio]="negocio.value()" seccion="recepcionista" />

    <header>
      <h2 class="subtitulo">Recepcionista de WhatsApp</h2>
      <p class="ayuda">Una inteligencia artificial contesta el WhatsApp del negocio: da precios y horarios, y aparta, consulta y cancela citas en tu agenda.</p>
    </header>

    @if (config.error(); as e) {
      <p class="error" role="alert">{{ mensaje(e) }}</p>
    } @else if (c(); as c) {
      <section class="ficha caja" aria-labelledby="t-estado">
        <div class="estado">
          <div>
            <h3 id="t-estado">{{ c.prendida ? 'Está prendida' : 'Está apagada' }}</h3>
            <p class="ayuda" role="status">
              @if (faltan() === 0) { {{ c.prendida ? 'Todo listo: contesta los mensajes que llegan.' : 'Todo listo para prenderla.' }} }
              @else if (c.prendida) { Le {{ faltan() === 1 ? 'falta 1 punto' : 'faltan ' + faltan() + ' puntos' }} para trabajar bien. }
              @else { {{ faltan() === 1 ? 'Falta 1 punto' : 'Faltan ' + faltan() + ' puntos' }} para poder prenderla. }
              @if (!sesion.esDueno()) { La prende el administrador del sitio. }
            </p>
          </div>
          @if (sesion.esDueno()) {
            <button type="button" class="btn" [class.primario]="!c.prendida" (click)="alternar(c)"
                    [disabled]="ocupado() || (!c.prendida && faltan() > 0)">{{ c.prendida ? 'Apagar' : 'Prender' }}</button>
          }
        </div>
        <ul class="puntos">
          @for (p of puntos(); track p.clave) {
            <li [class.listo]="p.listo">
              <span class="marca" aria-hidden="true">{{ p.listo ? '✓' : '' }}</span>
              <div>
                <strong>{{ p.titulo }}</strong>
                <span class="solo-lectores">{{ p.listo ? ' (listo)' : ' (falta)' }}</span>
                @if (!p.obligatorio) { <small class="opcional">Recomendado</small> }
                @if (!p.listo) { <small>{{ p.ayuda }}</small> }
              </div>
              @if (!p.listo && p.ruta) { <a [routerLink]="['/admin/negocios', slug()].concat(p.ruta)">{{ p.enlace }}</a> }
            </li>
          }
        </ul>
        <button type="button" class="btn secundario" (click)="revisar()" [disabled]="config.isLoading()">{{ config.isLoading() ? 'Revisando…' : 'Revisar de nuevo' }}</button>
        @if (zona() === 'estado' && error(); as e) { <p class="error" role="alert">{{ e }}</p> }
      </section>

      <form class="ficha" (submit)="$event.preventDefault(); guardar()" novalidate>
        <fieldset>
          <legend>Cómo le habla a tus clientes</legend>
          <label class="en-linea"><input type="radio" name="trato" [checked]="trato() === 'TU'" (change)="trato.set('TU')" /> De tú, cálida y cercana</label>
          <label class="en-linea"><input type="radio" name="trato" [checked]="trato() === 'USTED'" (change)="trato.set('USTED')" /> De usted, amable y respetuosa</label>
        </fieldset>
        <fieldset>
          <legend>Reglas de tu negocio</legend>
          <p class="ayuda" id="a-reglas">Escríbelas como se las explicarías a una recepcionista nueva. No hace falta repetir servicios, precios ni horarios: los toma del sitio.</p>
          <div class="ejemplos" role="group" aria-label="Agregar un ejemplo">
            <span>Empezar con un ejemplo:</span>
            @for (e of ejemplos; track e.nombre) { <button type="button" class="btn secundario" (click)="agregar(e.reglas)">{{ e.nombre }}</button> }
          </div>
          <label>Reglas <small>(opcional)</small>
            <textarea rows="9" [attr.maxlength]="maximo" [value]="reglas()" (input)="reglas.set($any($event.target).value)" aria-describedby="a-reglas"></textarea>
            <small>{{ reglas().length }} de {{ maximo }} letras. Ella nunca inventa precios ni da consejos médicos, aunque aquí no lo digas.</small>
          </label>
        </fieldset>
        @if (zona() === 'reglas') {
          @if (error(); as e) { <p class="error" role="alert">{{ e }}</p> }
          @if (exito(); as a) { <p class="exito" role="status">{{ a }}</p> }
        }
        <div class="acciones"><button type="submit" class="btn primario" [disabled]="ocupado()">Guardar</button></div>
      </form>

      @if (sesion.esDueno()) {
        <form class="ficha caja" (submit)="$event.preventDefault(); conectar(c)" novalidate>
          <h3>Número de WhatsApp</h3>
          <details [open]="!c.phoneNumberId">
            <summary>Cómo conseguir el Phone number ID</summary>
            <ol>
              <li>En Meta Business Suite, agrega el número del negocio a WhatsApp Manager. Hazlo con el dueño del número: le llega un código.</li>
              <li>En developers.facebook.com abre la app del sitio y entra a WhatsApp › API Setup.</li>
              <li>Elige el número en «From» y copia el <strong>Phone number ID</strong>. No es el teléfono: son unos 15 dígitos.</li>
              <li>Pégalo aquí, guarda y toca «Probar con Meta».</li>
            </ol>
          </details>
          <label>Phone number ID
            <input inputmode="numeric" autocomplete="off" maxlength="30" [value]="numero()" (input)="numero.set($any($event.target).value)" placeholder="Solo dígitos" />
          </label>
          @if (zona() === 'numero') {
            @if (error(); as e) { <p class="error" role="alert">{{ e }}</p> }
            @if (exito(); as a) { <p class="exito" role="status">{{ a }}</p> }
          }
          <div class="acciones">
            <button type="submit" class="btn primario" [disabled]="ocupado() || numeroLimpio() === (c.phoneNumberId ?? '')">Guardar número</button>
            @if (c.phoneNumberId) {
              <button type="button" class="btn secundario" (click)="probar()" [disabled]="ocupado()">Probar con Meta</button>
            }
          </div>
        </form>
      }
    } @else {
      <p class="ayuda" role="status">Cargando…</p>
    }
  `,
  styles: `
    .subtitulo { margin: 0 0 .25rem; }
    .caja { padding: 1rem; border: 1px solid var(--linea); border-radius: var(--panel-radio); background: var(--superficie); display: grid; gap: .9rem; }
    .caja h3 { margin: 0; font-size: 1.05rem; }
    .caja > .btn { justify-self: start; }
    .estado { display: flex; flex-wrap: wrap; align-items: center; gap: .75rem 1rem; }
    .estado > div { flex: 1 1 14rem; min-width: 0; }
    .estado p { margin: .2rem 0 0; }
    .puntos { list-style: none; margin: 0; padding: 0; }
    .puntos li { display: grid; grid-template-columns: auto 1fr auto; gap: .7rem; align-items: start; padding: .6rem 0; border-top: 1px solid var(--linea); }
    .puntos strong { font-weight: 600; }
    .puntos small { display: block; color: var(--tinta-suave); font-size: .85rem; }
    .puntos small.opcional { display: inline; margin-left: .4rem; }
    .marca { display: grid; place-items: center; width: 1.4rem; height: 1.4rem; border-radius: 50%; border: 2px solid var(--tinta-suave); font-size: .8rem; font-weight: 800; }
    .listo .marca { background: var(--panel-acento); border-color: var(--panel-acento); color: #fff; }
    .ejemplos { display: flex; flex-wrap: wrap; gap: .5rem; align-items: center; margin: .5rem 0; }
    .solo-lectores { position: absolute; width: 1px; height: 1px; overflow: hidden; clip-path: inset(50%); }
    details summary { cursor: pointer; font-weight: 600; }
    details ol { margin: .5rem 0 0; padding-left: 1.2rem; display: grid; gap: .35rem; }
    textarea { font: inherit; font-weight: 400; }
    .caja, form.ficha { margin-top: 1.25rem; }
    .puntos a { color: var(--follaje); }
    .en-linea input[type='radio'] { width: auto; flex: none; min-height: 0; accent-color: var(--panel-acento); }
    .en-linea { justify-content: flex-start; }
  `,
})
export class RecepcionistaPage {
  readonly slug = input.required<string>();

  private readonly api = inject(AdminApi);
  private readonly dialogo = inject(Dialogo);
  protected readonly sesion = inject(SesionService);
  protected readonly mensaje = mensajeDeError;
  protected readonly ejemplos = EJEMPLOS;
  protected readonly maximo = MAX_REGLAS;

  protected readonly negocio = rxResource({ params: () => this.slug(), stream: ({ params }) => this.api.negocio(params) });
  protected readonly config = rxResource({ params: () => this.slug(), stream: ({ params }) => this.api.recepcionista(params) });
  protected readonly c = computed(() => (this.config.hasValue() ? this.config.value() : undefined));
  protected readonly puntos = computed(() => { const c = this.c(); return c ? puntosExplicados(c, this.sesion.esDueno()) : []; });
  protected readonly faltan = computed(() => { const c = this.c(); return c ? pendientes(c) : 0; });

  // Dependen solo del valor guardado: «Revisar de nuevo» no borra lo que se está escribiendo.
  private readonly tratoGuardado = computed(() => this.c()?.trato ?? 'TU');
  private readonly reglasGuardadas = computed(() => this.c()?.reglas ?? '');
  private readonly numeroGuardado = computed(() => this.c()?.phoneNumberId ?? '');
  protected readonly trato = linkedSignal(() => this.tratoGuardado());
  protected readonly reglas = linkedSignal(() => this.reglasGuardadas());
  protected readonly numero = linkedSignal(() => this.numeroGuardado());
  protected readonly numeroLimpio = computed(() => this.numero().replace(/\s/g, ''));

  protected readonly ocupado = signal(false);
  protected readonly zona = signal<Zona | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly exito = signal<string | null>(null);

  protected revisar(): void {
    this.config.reload();
  }

  protected agregar(ejemplo: string): void {
    const r = conEjemplo(this.reglas(), ejemplo);
    this.avisar('reglas', r === null ? 'No cabe: borra algunas reglas para agregar el ejemplo.' : null,
      r === null ? null : 'Ejemplo agregado. Revísalo, cámbialo a tu gusto y guarda.');
    if (r !== null) this.reglas.set(r);
  }

  protected guardar(): void {
    this.enviar('reglas', this.api.guardarRecepcionista(this.slug(), { trato: this.trato(), reglas: this.reglas().trim() || null }),
      'Guardado. Aplica desde el próximo mensaje.');
  }

  protected async conectar(c: ConfiguracionRecepcionista): Promise<void> {
    const n = this.numeroLimpio();
    if (n && !/^\d{5,30}$/.test(n)) {
      this.avisar('numero', 'El Phone number ID son solo dígitos.', null);
      return;
    }
    if (!n && !(await this.dialogo.confirmar('La recepcionista se apaga y dejan de salir los recordatorios de citas por WhatsApp.',
      { titulo: '¿Desconectar el número?', aceptar: 'Desconectar', peligro: true }))) return;
    this.enviar('numero', this.conexion(n || null, c.prendida && !!n), n ? 'Número guardado. Toca «Probar con Meta».' : 'Número desconectado.');
  }

  protected probar(): void {
    this.avisar('numero', null, null);
    this.ocupado.set(true);
    this.api.probarNumeroWhatsApp(this.slug()).subscribe({
      next: (r) => {
        this.ocupado.set(false);
        this.avisar('numero', null, `Meta respondió bien: ${[r.nombre, r.telefono].filter(Boolean).join(' · ') || 'número válido'}.`);
      },
      error: (e) => {
        this.ocupado.set(false);
        this.avisar('numero', mensajeDeError(e), null);
      },
    });
  }

  protected async alternar(c: ConfiguracionRecepcionista): Promise<void> {
    const prender = !c.prendida;
    if (prender && !(await this.dialogo.confirmar('Desde ese momento contestará a los clientes que escriban al WhatsApp del negocio.',
      { titulo: '¿Prender la recepcionista?', aceptar: 'Prender' }))) return;
    this.enviar('estado', this.conexion(c.phoneNumberId, prender), null);
  }

  private conexion(numero: string | null, prendida: boolean): Observable<ConfiguracionRecepcionista> {
    return this.api.conectarWhatsApp(this.slug(), numero, prendida).pipe(switchMap(() => this.api.recepcionista(this.slug())));
  }

  private enviar(zona: Zona, op: Observable<ConfiguracionRecepcionista>, exito: string | null): void {
    this.avisar(zona, null, null);
    this.ocupado.set(true);
    op.subscribe({
      next: (c) => {
        this.config.set(c);
        this.ocupado.set(false);
        this.avisar(zona, null, exito);
      },
      error: (e) => {
        this.ocupado.set(false);
        this.avisar(zona, mensajeDeError(e), null);
      },
    });
  }

  private avisar(zona: Zona, error: string | null, exito: string | null): void {
    this.zona.set(zona);
    this.error.set(error);
    this.exito.set(exito);
  }
}
