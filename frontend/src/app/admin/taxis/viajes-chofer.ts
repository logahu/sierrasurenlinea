import { CurrencyPipe } from '@angular/common';
import { Component, DestroyRef, ElementRef, Injector, afterNextRender, computed, effect, inject, output, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { Observable } from 'rxjs';
import { ChatViaje } from '../../catalogo/chat-viaje';
import { Marca, MapaViaje } from '../../mapa/mapa-viaje';
import { enlaceTelefono } from '../../catalogo/contacto';
import { ESTADOS_VIAJE, RAPIDOS_CHOFER, ViajeTaxi, cuandoTexto, enlacesNavegacion, minutosDesde, notaRecargo } from '../../catalogo/viaje';
import { mensajeDeError } from '../autorizacion';
import { MisViajes, TaxisApi } from './taxis.api';
import { Dialogo } from '../../compartido/dialogo';
import { BotonSos } from '../../catalogo/boton-sos';

/** Qué significa su lugar en el rol: «Te toca el siguiente viaje» o cuántos van antes. */
export function textoLugar(lugar: number): string {
  if (lugar === 1) return 'Te toca el siguiente viaje.';
  return lugar === 2 ? 'Falta 1 antes que tú.' : `Faltan ${lugar - 1} antes que tú.`;
}

/**
 * Los viajes del chofer: el que trae en curso (cómo llegar, llamar al pasajero, mensajes, llegué,
 * ya subió, terminar) y, si está en servicio y libre, los que esperan chofer para tomarlos.
 */
@Component({
  selector: 'app-viajes-chofer',
  imports: [CurrencyPipe, ChatViaje, MapaViaje, BotonSos],
  template: `
    @if (datos.value(); as d) {
      @if (d.enCurso; as v) {
        <section class="viaje en-curso" aria-live="polite">
          <header>
            <span class="chip" [class]="'chip ' + estados[v.estado].clase">{{ estadoChofer(v) }}</span>
            <small>Viaje {{ v.folio }}@if (v.prueba) { · <b class="prueba">prueba</b> }</small>
          </header>
          <h2>{{ v.estado === 'A_BORDO' ? 'Lleva a ' + v.pasajero.nombre + ' a ' + v.destino : 'Recoge a ' + v.pasajero.nombre }}</h2>
          <dl class="ruta">
            <div><dt><i class="a" aria-hidden="true">A</i>Recoger</dt><dd>{{ v.origen }}@if (v.origenReferencia) { · {{ v.origenReferencia }} }
              @if (v.origenLat != null) { <small>· punto exacto</small> }</dd></div>
            <div><dt><i class="b" aria-hidden="true">B</i>Destino</dt><dd>{{ v.destino }}@if (v.destinoReferencia) { · {{ v.destinoReferencia }} }</dd></div>
            <div><dt>Pasajeros</dt><dd>{{ v.pasajeros }}</dd></div>
            @if (v.estimado != null) { <div><dt>Aprox.</dt><dd>{{ v.estimado | currency: 'MXN' : 'symbol-narrow' : '1.0-0' }}@if (nota(v); as r) { <small>&ngsp;· {{ r }}</small> }</dd></div> }
            @else if (v.recargo) { <div><dt>Precio</dt><dd>Tarifa del sitio {{ nota(v) }}</dd></div> }
          </dl>
          @let pins = puntos(v);
          @if (pins.length) { <app-mapa-viaje [marcas]="pins" alto="12rem" descripcion="Punto de recogida y destino del viaje" /> }
          @let nav = navegar(v);
          <div class="botones">
            <a class="btn primario" [href]="nav.google" target="_blank" rel="noopener">Cómo llegar (Google Maps)</a>
            <a class="btn secundario" [href]="nav.waze" target="_blank" rel="noopener">Waze</a>
            <a class="btn secundario" [href]="telefono(v.pasajero.telefono)">Llamar al pasajero</a>
          </div>

          <div class="botones grandes">
            @switch (v.estado) {
              @case ('ASIGNADO') {
                <button type="button" class="btn primario" (click)="avanzar(v, 'LLEGO')" [disabled]="ocupado()">Ya llegué</button>
                <button type="button" class="btn" (click)="avanzar(v, 'A_BORDO')" [disabled]="ocupado()">Ya subió</button>
              }
              @case ('LLEGO') {
                <button type="button" class="btn primario" (click)="avanzar(v, 'A_BORDO')" [disabled]="ocupado()">Ya subió el pasajero</button>
              }
              @case ('A_BORDO') {
                <label class="cobro">Cobré
                  <input type="number" min="0" max="5000" step="1" inputmode="numeric" [value]="cobrado() ?? v.estimado ?? ''"
                         (input)="cobrado.set($any($event.target).value === '' ? null : +$any($event.target).value)" /></label>
                <button type="button" class="btn primario" (click)="terminar(v)" [disabled]="ocupado()">Terminar viaje</button>
              }
            }
          </div>

          <app-boton-sos quien="CHOFER" [alerta]="d.sos" [ocupado]="ocupado()" (activar)="pedirAyuda(v)" (cancelar)="estoyBien(v)" />

          <h3>Mensajes con el pasajero</h3>
          <app-chat-viaje [mensajes]="v.mensajes" yo="CHOFER" [rapidos]="rapidos" [ocupado]="ocupado()"
                          [nombres]="{ PASAJERO: v.pasajero.nombre, CHOFER: 'Tú', BASE: 'Base' }" (enviar)="escribir(v, $event)" />

          @if (v.estado === 'ASIGNADO' || v.estado === 'LLEGO') {
            <div class="otras">
              <button type="button" class="link" (click)="soltar(v)" [disabled]="ocupado()">No puedo ir: soltar el viaje</button>
              @if (v.estado === 'LLEGO') {
                <button type="button" class="link rojo" (click)="noSalio(v)" [disabled]="ocupado()">El pasajero no salió</button>
              }
            </div>
          }
        </section>
      } @else if (d.rol?.activo && d.puedeTomar) {
        @if (oferta(); as o) {
          <section class="viaje en-curso oferta" aria-live="assertive">
            <header><span class="chip ambar">Te toca este viaje</span>
              <strong class="cuenta" [class.urge]="o.restan <= 10" role="timer">{{ o.restan }} s</strong></header>
            <div class="barra" aria-hidden="true"><i [style.width.%]="o.avance"></i></div>
            <h2>{{ o.viaje.origen }} → {{ o.viaje.destino }}</h2>
            <p class="nota">{{ o.viaje.pasajero.nombre }} · {{ o.viaje.pasajeros }} pas.
              @if (o.viaje.estimado != null) { · aprox. {{ o.viaje.estimado | currency: 'MXN' : 'symbol-narrow' : '1.0-0' }} }
              @if (nota(o.viaje); as r) { ({{ r }}) }
              @if (o.viaje.origenReferencia) { <br />{{ o.viaje.origenReferencia }} }</p>
            <div class="botones grandes">
              <button type="button" class="btn primario" (click)="tomar(o.viaje)" [disabled]="ocupado()">Aceptar viaje</button>
              <button type="button" class="btn" (click)="rechazar(o.viaje)" [disabled]="ocupado()">Rechazar</button>
            </div>
            <p class="nota">Si lo rechazas o se acaba el tiempo, pasas al final del rol.</p>
          </section>
        } @else {
          <section class="viaje lugar" aria-live="polite">
            <h2>Tu lugar en el rol</h2>
            @if (d.rol?.lugar; as l) {
              <p class="numero">{{ l }}<small> de {{ d.rol?.total }}</small></p>
              <p class="nota">{{ textoLugar(l) }}</p>
            } @else {
              <p class="nota">Entrando al rol…</p>
            }
          </section>
        }
        @if (abiertos().length) {
          <section class="viaje">
            <h2>Viajes abiertos</h2>
            <p class="nota">Nadie del rol los tomó. Los puede tomar cualquiera.</p>
            <ul class="disponibles">
              @for (v of abiertos(); track v.id) {
                <li><div><strong>{{ v.origen }} → {{ v.destino }}</strong>
                  <small>{{ v.pasajero.nombre }} · {{ v.pasajeros }} pas. · hace {{ minutos(v.creado) }} min</small></div>
                  <button type="button" class="btn primario" (click)="tomar(v)" [disabled]="ocupado()">Tomar viaje</button></li>
              }
            </ul>
          </section>
        }
      } @else {
        <section class="viaje">
          <h2>Viajes por tomar</h2>
          @if (!d.puedeTomar) {
            <p class="nota">Para tomar viajes tienes que estar en servicio (la base te pasa lista) y con unidad asignada.</p>
          } @else {
            <ul class="disponibles">
              @for (v of d.disponibles; track v.id) {
                <li>
                  <div>
                    <strong>{{ v.origen }} → {{ v.destino }}</strong>
                    <small>{{ v.pasajero.nombre }} · {{ v.pasajeros }} pas. · hace {{ minutos(v.creado) }} min
                      @if (v.estimado != null) { · aprox. {{ v.estimado | currency: 'MXN' : 'symbol-narrow' : '1.0-0' }} }
                      @if (v.origenReferencia) { <br />{{ v.origenReferencia }} }</small>
                  </div>
                  <button type="button" class="btn primario" (click)="tomar(v)" [disabled]="ocupado()">Tomar viaje</button>
                </li>
              } @empty {
                <li class="nota">No hay viajes esperando. Esta lista se actualiza sola.</li>
              }
            </ul>
          }
        </section>
      }
      @if (d.programados.length) {
        <section class="viaje">
          <h2>Tus viajes programados</h2>
          <p class="nota">La base te los apartó. 20 minutos antes se te asignan solos si estás en servicio y libre.</p>
          <ul class="disponibles">
            @for (v of d.programados; track v.id) {
              <li><div><strong>{{ cuando(v.programadoPara!) }}</strong>
                <small>{{ v.origen }}@if (v.origenReferencia) { · {{ v.origenReferencia }} } → {{ v.destino }} · {{ v.pasajero.nombre }} · {{ v.pasajeros }} pas.</small></div></li>
            }
          </ul>
        </section>
      }
      @if (error(); as e) { <p class="error" role="alert">{{ e }}</p> }
    }
  `,
  styles: `
    .viaje { padding: 1.15rem; border-radius: 1.1rem; background: var(--superficie); border: 1px solid var(--linea); display: grid; gap: .8rem; margin-bottom: 1rem;
      box-shadow: 0 1px 2px rgb(42 31 26 / .06), 0 6px 20px rgb(42 31 26 / .07); }
    .en-curso { border: 2px solid var(--panel-acento); }
    header { display: flex; justify-content: space-between; align-items: center; }
    header small { color: var(--tinta-suave); } .prueba { color: #a35f00; }
    h2, h3 { margin: 0; font-family: var(--font-display); font-weight: 700; line-height: 1.2; } h2 { font-size: 1.4rem; } h3 { font-size: 1.1rem; margin-top: .3rem; }
    .chip { display: inline-block; font-size: .8rem; font-weight: 700; padding: .18rem .65rem; border-radius: 999px; }
    .chip.verde { background: #e0f1e6; color: #1d6b3c; } .chip.ambar { background: #fdefd2; color: #8a4b00; }
    .chip.azul { background: #dcebfa; color: #1a5a96; } .chip.rojo { background: #fde4e4; color: #b02525; }
    .chip.gris { background: #ece8e2; color: #5c5148; }
    .ruta { margin: 0; display: grid; gap: .5rem; }
    .ruta div { display: grid; grid-template-columns: 7rem minmax(0, 1fr); gap: .5rem; align-items: baseline; }
    .ruta i { display: inline-grid; place-items: center; width: 1.5rem; height: 1.5rem; margin-right: .45rem; border-radius: 50%; color: #fff; font-style: normal; font-weight: 700; font-size: .8rem; }
    .ruta i.a { background: #0e7c86; } .ruta i.b { background: #c92a60; }
    .ruta dt { color: var(--tinta-suave); } .ruta dd { margin: 0; font-weight: 600; } .ruta small { color: var(--follaje); }
    app-mapa-viaje { display: block; border-radius: .9rem; overflow: hidden; }
    .botones { display: grid; grid-template-columns: repeat(auto-fit, minmax(9rem, 1fr)); gap: .5rem; }
    .botones .btn { text-decoration: none; min-height: 2.9rem; }
    .grandes .btn { min-height: 3.4rem; font-size: 1.1rem; }
    .cobro { display: flex; align-items: center; justify-content: center; gap: .5rem; font-weight: 700; }
    .cobro input { width: 6.5rem; font: inherit; font-size: 1.2rem; padding: .6rem; border-radius: .7rem; border: 1px solid var(--linea); background: var(--fondo); color: inherit; }
    .otras { display: flex; flex-wrap: wrap; gap: .4rem 1.2rem; }
    .link { font: inherit; background: none; border: 0; padding: .5rem 0; color: var(--tinta-suave); text-decoration: underline; cursor: pointer; }
    .link.rojo { color: #c92a2a; }
    .lugar { justify-items: center; text-align: center; gap: .3rem; }
    .numero { margin: 0; font-family: var(--font-display); font-weight: 700; font-size: 3.4rem; line-height: 1.05; font-variant-numeric: tabular-nums; }
    .numero small { font-size: 1.1rem; color: var(--tinta-suave); }
    .cuenta { font-size: 1.5rem; font-variant-numeric: tabular-nums; } .cuenta.urge { color: #c92a2a; }
    .barra { height: .45rem; border-radius: 999px; background: var(--fondo-alt); overflow: hidden; }
    .barra i { display: block; height: 100%; background: var(--panel-acento); }
    @media (prefers-reduced-motion: no-preference) { .barra i { transition: width 1s linear; } }
    .nota { margin: 0; color: var(--tinta-suave); }
    .disponibles { list-style: none; margin: 0; padding: 0; display: grid; gap: .6rem; }
    .disponibles li { display: flex; flex-wrap: wrap; justify-content: space-between; align-items: center; gap: .7rem; padding: .85rem .95rem; border: 1px solid var(--linea); border-radius: .85rem; }
    .disponibles li.nota { justify-content: center; text-align: center; border-style: dashed; padding: 1.3rem; }
    .disponibles .btn { min-height: 2.9rem; }
    .disponibles small { display: block; color: var(--tinta-suave); }
  `,
})
export class ViajesChofer {
  /** Avisa a Mi turno que algo cambió (p. ej. para refrescar su estado). */
  readonly cambio = output<void>();

  private readonly dialogo = inject(Dialogo);
  private readonly api = inject(TaxisApi);
  private readonly injector = inject(Injector);
  private readonly elemento: HTMLElement = inject(ElementRef).nativeElement;
  protected readonly datos = rxResource({ stream: () => this.api.misViajes() });
  protected readonly ahora = signal(Date.now());
  protected readonly ocupado = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly cobrado = signal<number | null>(null);
  protected readonly estados = ESTADOS_VIAJE;
  protected readonly rapidos = RAPIDOS_CHOFER;
  protected readonly telefono = enlaceTelefono;
  protected readonly nota = notaRecargo;

  constructor() {
    let segundos = 0;
    const reloj = setInterval(() => {
      segundos++;
      const o = this.oferta();
      const cada = o && o.restan <= 1 ? 2 : this.datos.value()?.rol?.activo ? 4 : 8;
      if (o || segundos % cada === 0) this.ahora.set(Date.now());
      if (segundos % cada === 0 && !this.ocupado()) this.datos.reload();
    }, 1_000);
    // Un viaje nuevo que le toca: vibra (si el celular puede) y la pantalla va a él.
    let avisado: number | null = null;
    effect(() => {
      const id = this.plazo()?.id ?? null;
      if (id != null && id !== avisado) {
        navigator.vibrate?.([250, 120, 250]);
        afterNextRender(() => this.elemento.querySelector('.oferta')?.scrollIntoView?.({ block: 'center' }), { injector: this.injector });
      }
      avisado = id;
    });
    inject(DestroyRef).onDestroy(() => clearInterval(reloj));
  }

  /** Cuándo vence la oferta según el reloj del celular (el servidor manda los segundos que quedan). */
  private readonly plazo = computed(() => {
    const r = this.datos.value()?.rol;
    return r?.ofrecido != null && r.restan != null ? { id: r.ofrecido, vence: Date.now() + r.restan * 1000 } : null;
  });
  /** El viaje que le toca contestar, con los segundos que le quedan. */
  protected readonly oferta = computed(() => {
    const p = this.plazo();
    const viaje = this.datos.value()?.disponibles.find((v) => v.id === p?.id);
    if (!p || !viaje) return null;
    const restan = Math.max(0, Math.ceil((p.vence - Math.max(this.ahora(), Date.now())) / 1000));
    return { viaje, restan, avance: Math.min(100, (restan / (this.datos.value()?.rol?.segundos ?? 30)) * 100) };
  });
  protected readonly abiertos = computed(() => {
    const d = this.datos.value();
    return (d?.disponibles ?? []).filter((v) => v.id !== d?.rol?.ofrecido);
  });
  protected readonly textoLugar = textoLugar;
  protected readonly cuando = cuandoTexto;

  protected minutos(iso: string): number {
    return minutosDesde(iso, this.ahora());
  }
  protected navegar(v: ViajeTaxi): { google: string; waze: string } {
    return v.estado === 'A_BORDO'
      ? enlacesNavegacion(v.destino + (v.destinoReferencia ? ', ' + v.destinoReferencia : ''), v.destinoLat, v.destinoLng)
      : enlacesNavegacion(v.origen, v.origenLat, v.origenLng);
  }
  protected puntos(v: ViajeTaxi): Marca[] {
    const m: Marca[] = [];
    if (v.origenLat != null && v.origenLng != null) m.push({ id: 'o', tipo: 'origen', lat: +v.origenLat, lng: +v.origenLng, etiqueta: 'Recoger' });
    if (v.destinoLat != null && v.destinoLng != null) m.push({ id: 'd', tipo: 'destino', lat: +v.destinoLat, lng: +v.destinoLng, etiqueta: 'Destino' });
    return m;
  }
  protected estadoChofer(v: ViajeTaxi): string {
    return v.estado === 'ASIGNADO' ? 'Ve por el pasajero' : v.estado === 'LLEGO' ? 'Esperando al pasajero' : 'Pasajero a bordo';
  }

  protected tomar(v: ViajeTaxi): void {
    this.hacer(this.api.tomar(v.id));
  }
  protected rechazar(v: ViajeTaxi): void {
    this.hacer(this.api.rechazar(v.id));
  }
  protected avanzar(v: ViajeTaxi, estado: 'LLEGO' | 'A_BORDO'): void {
    this.hacer(this.api.avanzar(v.id, estado));
  }
  protected async terminar(v: ViajeTaxi): Promise<void> {
    const monto = this.cobrado() ?? v.estimado;
    if (!(await this.dialogo.confirmar(monto != null ? `Cobraste $${monto}.` : 'El viaje quedará como terminado.',
      { titulo: '¿Terminar el viaje?', aceptar: 'Terminar viaje' }))) return;
    this.hacer(this.api.avanzar(v.id, 'TERMINADO', monto), () => this.cobrado.set(null));
  }
  protected async soltar(v: ViajeTaxi): Promise<void> {
    const motivo = await this.dialogo.pedirTexto('La base y otros choferes verán el viaje libre.', {
      titulo: '¿Por qué no puedes ir?', etiqueta: 'Motivo', multilinea: true, obligatorio: true, aceptar: 'Soltar viaje', peligro: true });
    if (!motivo) return;
    this.hacer(this.api.soltar(v.id, motivo));
  }
  protected async noSalio(v: ViajeTaxi): Promise<void> {
    const motivo = await this.dialogo.pedirTexto('Cuéntale a la base qué pasó.', {
      titulo: 'El pasajero no salió', etiqueta: 'Qué pasó', valor: 'Esperé y el pasajero no salió', multilinea: true,
      obligatorio: true, aceptar: 'Avisar a la base' });
    if (!motivo) return;
    this.hacer(this.api.noSePresento(v.id, motivo));
  }
  protected pedirAyuda(v: ViajeTaxi): void {
    this.hacer(this.api.sosChofer(v.id));
  }
  protected estoyBien(v: ViajeTaxi): void {
    this.hacer(this.api.cancelarSosChofer(v.id));
  }
  protected escribir(v: ViajeTaxi, texto: string): void {
    this.hacer(this.api.escribirComoChofer(v.id, texto));
  }

  private hacer(peticion: Observable<MisViajes>, despues?: () => void): void {
    this.ocupado.set(true);
    this.error.set(null);
    peticion.subscribe({
      next: (d) => {
        this.ocupado.set(false);
        this.datos.set(d);
        despues?.();
        this.cambio.emit();
      },
      error: (e) => {
        this.ocupado.set(false);
        this.error.set(mensajeDeError(e));
        this.datos.reload();
      },
    });
  }
}
