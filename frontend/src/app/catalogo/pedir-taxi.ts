import { CurrencyPipe } from '@angular/common';
import { Component, DestroyRef, ElementRef, afterNextRender, Injector, computed, inject, input, signal, viewChild } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { catchError, of } from 'rxjs';
import { MapaUbicacion } from '../mapa/mapa-ubicacion';
import { MapaViaje } from '../mapa/mapa-viaje';
import { Router, RouterLink } from '@angular/router';
import { mensajeDeError } from '../admin/autorizacion';
import { ClienteSesionService } from '../cuenta/cliente-sesion';
import { CalificarViaje } from './calificar-viaje';
import { MiViaje } from './mi-viaje';
import { MisViajes } from './mis-viajes';
import { QuejasTaxi } from './quejas-taxi';
import { ViajePasado, ViajeTaxi, ViajesApi, cuandoTexto, faltaInvitado, fechaLocal, guardarClaveInvitado, leerClaveInvitado, horaLocal, marcasLibres, problemaHora, programadoIso, recargoA } from './viaje';
import { ColoniasService, clave } from '../colonias/colonias';
import { Negocio, Producto } from './catalogo.model';
import { enlaceTelefono, enlaceWhatsapp } from './contacto';
import { mensajeTaxi } from './taxi';
import { Dialogo } from '../compartido/dialogo';

/**
 * Página de un sitio de taxis (giro Transporte). Con cuenta, el pasajero pide el taxi desde la app y
 * sigue su viaje (chofer, unidad, mensajes). Si el sitio lo activa, también puede pedir sin cuenta, solo para
 * ahora. Si no, sin cuenta, o para una hora programada, lo pide por
 * WhatsApp o llama a la base. Ve las tarifas por zona y el precio aproximado según la colonia de destino.
 */
@Component({
  selector: 'app-pedir-taxi',
  imports: [CurrencyPipe, RouterLink, CalificarViaje, QuejasTaxi, MiViaje, MisViajes, MapaUbicacion, MapaViaje],
  template: `
    <section class="taxi" [class.con-viaje]="!!viaje()" aria-labelledby="t-pedir">
      @if (viaje(); as v) {
        <div class="columna">
          <h2 id="t-pedir">Tu viaje</h2>
          @if (v.sitioSlug !== negocio().slug) { <p class="nota">Este viaje lo pediste a {{ v.sitio }}.</p> }
          <app-mi-viaje [inicial]="v" [clave]="clave()" (otro)="otro()" />
        </div>
      } @else {
      <form class="hoja" (submit)="$event.preventDefault(); enviar()" novalidate>
        <div class="cab"><h2 id="t-pedir" tabindex="-1">Pide tu taxi</h2>
          @if (conCuenta()) { <button type="button" class="mini" (click)="irA('t-mis-viajes')">Mis viajes</button> }</div>
        <div class="segmento" role="group" aria-label="¿Cuándo lo necesitas?">
          <button type="button" [class.on]="!programar()" [attr.aria-pressed]="!programar()" (click)="programar.set(false)">Ahora</button>
          <button type="button" [class.on]="programar()" [attr.aria-pressed]="programar()" (click)="programar.set(true)">A una hora</button>
        </div>
        @if (programar()) {
          @if (conCuenta()) {
            <div class="fecha-hora">
              <label>Día <input type="date" [min]="hoy" [max]="ultimoDia" [value]="fechaP()" (change)="fechaP.set($any($event.target).value)" /></label>
              <label>Hora <input type="time" min="06:00" max="21:59" step="300" [value]="horaP()" (change)="horaP.set($any($event.target).value)" /></label>
            </div>
            <p class="nota">De 30 minutos a 7 días antes, entre 6:00 y 22:00. Te recordamos 1 hora antes y la base puede
              apartarte un chofer. Cancela sin problema hasta 15 minutos antes.</p>
          } @else {
            <label class="campo">Día y hora
              <input maxlength="40" [value]="hora()" (input)="hora.set($any($event.target).value)" placeholder="Mañana a las 6:30" /></label>
          }
        }

        <div class="puntos">
          <div class="punto">
            <i class="a" aria-hidden="true">A</i>
            <div>
              <label>Te recogemos en
                <input list="taxi-colonias" maxlength="100" [value]="origen()" (input)="origen.set($any($event.target).value)"
                       placeholder="Tu colonia o dirección" autocomplete="off" /></label>
              <input class="ref" maxlength="120" [value]="referencia()" (input)="referencia.set($any($event.target).value)"
                     aria-label="Referencia de dónde te recogemos (opcional)" placeholder="Referencia: portón verde, frente a la tienda…" />
              <div class="ubicacion">
                @if (punto()) {
                  <span class="marcado">✓ Punto marcado: el chofer llega justo ahí</span>
                  <button type="button" class="mini" (click)="mapaOrigen.set(!mapaOrigen())">{{ mapaOrigen() ? 'Ocultar mapa' : 'Ver en el mapa' }}</button>
                  <button type="button" class="mini" (click)="punto.set(null)">Quitar</button>
                } @else {
                  <button type="button" class="mini" (click)="usarUbicacion()" [disabled]="buscando()">
                    {{ buscando() ? 'Buscando tu ubicación…' : '📍 Usar mi ubicación' }}</button>
                  <button type="button" class="mini" (click)="mapaOrigen.set(!mapaOrigen())">{{ mapaOrigen() ? 'Ocultar mapa' : '🗺️ Marcar en el mapa' }}</button>
                }
              </div>
            </div>
          </div>
          @if (mapaOrigen()) { <app-mapa-ubicacion class="mapa" para="recoger" [(punto)]="punto" /> }
          <div class="punto">
            <i class="b" aria-hidden="true">B</i>
            <div>
              <label>Vas a
                <input list="taxi-colonias" maxlength="100" [value]="destino()" (input)="destino.set($any($event.target).value)"
                       placeholder="Colonia o lugar de destino" autocomplete="off" /></label>
              <input class="ref" maxlength="120" [value]="refDestino()" (input)="refDestino.set($any($event.target).value)"
                     aria-label="Referencia del destino (opcional)" placeholder="Referencia: hospital, mercado, terminal…" />
              <div class="ubicacion">
                @if (puntoDestino()) {
                  <span class="marcado">✓ Destino marcado</span>
                  <button type="button" class="mini" (click)="puntoDestino.set(null)">Quitar</button>
                }
                <button type="button" class="mini" (click)="mapaDestino.set(!mapaDestino())">{{ mapaDestino() ? 'Ocultar mapa' : '🗺️ Marcar en el mapa' }}</button>
              </div>
            </div>
          </div>
          @if (mapaDestino()) { <app-mapa-ubicacion class="mapa" para="destino" [(punto)]="puntoDestino" /> }
        </div>
        <datalist id="taxi-colonias">
          @for (c of colonias(); track c.id) { <option [value]="c.nombre"></option> }
        </datalist>

        <div class="renglon">
          <span id="t-pasajeros">Pasajeros</span>
          <div class="segmento chico" role="group" aria-labelledby="t-pasajeros">
            @for (n of [1, 2, 3, 4]; track n) {
              <button type="button" [class.on]="n === pasajeros()" [attr.aria-pressed]="n === pasajeros()" (click)="pasajeros.set(n)">{{ n }}</button>
            }
          </div>
        </div>
        @if (!programar() && espera.value(); as e) {
          <p class="espera" [class.sin]="e.libres === 0" role="status">
            @if (e.libres === 0) { Ahora no hay taxis libres; la base te asigna uno en cuanto se desocupe. }
            @else {
              <b>{{ e.libres }} {{ e.libres === 1 ? 'taxi libre' : 'taxis libres' }}</b>
              @if (e.minutos != null) { · el más cercano llega en unos <b>{{ e.minutos }} min</b> }
              @else if (!punto()) { · marca dónde te recogemos para ver el tiempo de llegada }
            }
          </p>
        }
        @if (tarifaDestino(); as t) {
          <p class="precio"><span>Precio aproximado<small>Zona {{ t.nombre }}@if (recargo(); as r) { · incluye {{ r | currency: 'MXN' : 'symbol-narrow' : '1.0-0' }} de recargo nocturno }</small></span>
            <strong>{{ t.precio + recargo() | currency: 'MXN' : 'symbol-narrow' : '1.0-0' }}</strong></p>
        }
        @else if (recargo(); as r) {
          <p class="nota">A esa hora se suma un recargo nocturno de {{ r | currency: 'MXN' : 'symbol-narrow' : '1.0-0' }}.</p>
        }
        @if (puedeSinCuenta()) {
          <fieldset class="invitado">
            <legend>¿Sin cuenta? Pide como invitado</legend>
            <div class="fecha-hora">
              <label>Tu nombre <input maxlength="80" autocomplete="name" [value]="nombre()" (input)="nombre.set($any($event.target).value)" /></label>
              <label>Tu celular <input type="tel" inputmode="tel" maxlength="16" autocomplete="tel" placeholder="951 123 4567" [value]="celular()" (input)="celular.set($any($event.target).value)" /></label>
            </div>
            <p class="nota">Ves quién te recoge, su foto, su unidad y sus placas, igual que con cuenta. Pero no puedes programar viajes, no queda
              historial ni cuenta para el programa de lealtad. De noche o a más de 15 km se necesita una cuenta.</p>
            <label class="acepto"><input type="checkbox" [checked]="acepta()" (change)="acepta.set($any($event.target).checked)" />
              <span>Acepto el <a routerLink="/privacidad" target="_blank">aviso de privacidad</a> y los <a routerLink="/terminos" target="_blank">términos</a>.</span></label>
          </fieldset>
        }
        @if (falta(); as f) { <p class="falta" role="alert">{{ f }}</p> }
        <div class="acciones">
          @if (programar() && conCuenta()) {
            <button type="submit" class="btn-app" [disabled]="enviando()">{{ enviando() ? 'Programando…' : 'Programar taxi' }}</button>
            <button type="button" class="btn-wa sec" (click)="pedir()">Por WhatsApp</button>
          } @else if (programar()) {
            <button type="button" class="btn-wa" (click)="pedir()">Programar por WhatsApp</button>
          } @else if (conCuenta()) {
            <button type="submit" class="btn-app" [disabled]="enviando()">{{ enviando() ? 'Pidiendo…' : 'Pedir taxi' }}</button>
            <button type="button" class="btn-wa sec" (click)="pedir()">Por WhatsApp</button>
          } @else if (puedeSinCuenta()) {
            <button type="submit" class="btn-app" [disabled]="enviando()">{{ enviando() ? 'Pidiendo…' : 'Pedir como invitado' }}</button>
            <button type="button" class="btn-tel" (click)="entrar()">Entrar a mi cuenta</button>
            <button type="button" class="btn-wa sec" (click)="pedir()">Por WhatsApp</button>
          } @else {
            <button type="button" class="btn-app" (click)="entrar()">Entrar y pedir desde la app</button>
            <button type="button" class="btn-wa sec" (click)="pedir()">Por WhatsApp</button>
          }
          @if (negocio().telefono; as tel) { <a class="btn-tel" [href]="telefono(tel)">Llamar a la base</a> }
        </div>
        <p class="nota">
          @if (programar() && conCuenta()) { Verás aquí tus viajes programados; 20 minutos antes empieza a buscarse tu taxi. }
          @else if (programar()) { Los viajes a una hora se confirman con la base por WhatsApp. }
          @else if (conCuenta()) { Verás quién te recoge, su unidad y placas, y podrás escribirle. }
          @else if (!puedeSinCuenta()) { Con tu cuenta ves quién te recoge, su unidad y placas, y le escribes al chofer. }
        </p>
        @if (listo(); as l) { <p class="listo" role="status">✓ {{ l }}</p> }
      </form>
      }

      <div class="columna">
      @if (!viaje()) {
      @if (porCalificar.value(); as p) {
        <section class="hoja" aria-label="Califica tu último viaje">
          <app-calificar-viaje [viaje]="p" (hecho)="calificado($event)" />
          <p class="nota">Viaje {{ p.folio }} con {{ p.sitio }}, a {{ p.destino }}.</p>
        </section>
      }
      @if (programados.value()?.length) {
        <section class="hoja programados" aria-label="Tus viajes programados">
          <h3>Tus viajes programados</h3>
          <ul>
            @for (p of programados.value(); track p.id) {
              <li>
                <div>
                  <strong>{{ cuando(p.programadoPara!) }}</strong>
                  <span>{{ p.origen }} → {{ p.destino }} · {{ p.pasajeros }} pas.</span>
                  <small>{{ p.chofer ? 'Te recoge ' + p.chofer.nombre : 'La base te aparta un chofer' }} · {{ p.folio }}</small>
                </div>
                <button type="button" class="btn-cancelar" (click)="cancelarProgramado(p)" [disabled]="enviando()">Cancelar</button>
              </li>
            }
          </ul>
        </section>
      }

      @if (libres.value()?.sitios?.length) {
        <section class="hoja libres" aria-labelledby="t-libres">
          <div class="cab"><h3 id="t-libres">Taxis libres ahora</h3><span class="cuantos">{{ marcasLibres().length }} en el mapa</span></div>
          @if (libres.value()!.sitios.length > 1) {
            <div class="filtros" role="group" aria-label="Filtrar por sitio">
              <button type="button" [class.on]="filtroSitio() === ''" [attr.aria-pressed]="filtroSitio() === ''" (click)="filtroSitio.set('')">Todos</button>
              @for (s of libres.value()!.sitios; track s.slug) {
                <button type="button" [class.on]="filtroSitio() === s.slug" [attr.aria-pressed]="filtroSitio() === s.slug" (click)="filtroSitio.set(s.slug)">{{ s.nombre }} ({{ s.libres }})</button>
              }
            </div>
          }
          <app-mapa-viaje [marcas]="marcasLibres()" alto="20rem" descripcion="Mapa con los taxis libres, en ubicación aproximada" />
          <p class="nota">
            @if (marcasLibres().length === 0) { Ahora no hay taxis libres en el mapa. }
            Solo aparecen taxis en servicio y libres. La ubicación es aproximada (unos {{ libres.value()!.metros }} m) y se actualiza sola.
          </p>
        </section>
      }
      }

      @if (conCuenta() && !viaje()) {
        <app-mis-viajes [slug]="negocio().slug" [sitio]="negocio().nombre" (repetir)="repetir($event)" (queja)="quejarseDe($event)" (hecho)="porCalificar.reload()" />
        <app-quejas-taxi [slug]="negocio().slug" [folio]="quejaDe()?.folio ?? null"
          [viajeId]="quejaDe()?.id ?? (porCalificar.value()?.sitioSlug === negocio().slug ? porCalificar.value()!.id : null)" />
      }

      @if (zonas().length) {
        <section class="hoja tarifas" aria-labelledby="t-tarifas">
          <h3 id="t-tarifas">Tarifas por zona</h3>
          <ul>
            @for (t of zonas(); track t.id) {
              <li [class.elegida]="tarifaDestino()?.id === t.id"><span><strong>{{ t.nombre }}</strong>@if (t.descripcion) { <small>{{ t.descripcion }}</small> }</span>
                <b>{{ t.precio | currency: 'MXN' : 'symbol-narrow' : '1.0-0' }}</b></li>
            }
          </ul>
          @if (nocturno.value(); as n) {
            @if (n.monto > 0) {
              <p class="nota">Recargo nocturno: {{ n.monto | currency: 'MXN' : 'symbol-narrow' : '1.0-0' }} más por viaje, de {{ n.inicio }} a {{ n.fin }}.</p>
            }
          }
          @if (extras().length) {
            <p class="nota">Extras: @for (e of extras(); track e.id) { {{ e.nombre }} {{ e.precio | currency: 'MXN' : 'symbol-narrow' : '1.0-0' }}@if (!$last) {, } }</p>
          }
        </section>
      }
      </div>
    </section>
  `,
  styles: `
    :host { display: block; margin: 1.5rem 0; }
    .taxi { display: grid; gap: 1.25rem; align-items: start; grid-template-columns: minmax(0, 1fr); }
    @media (min-width: 56rem) { .taxi { grid-template-columns: minmax(0, 27rem) minmax(0, 1fr); } .taxi.con-viaje { grid-template-columns: minmax(0, 34rem) minmax(0, 1fr); } }
    .columna { display: grid; gap: 1.25rem; min-width: 0; }
    .hoja { min-width: 0; background: var(--superficie); border: 1px solid var(--linea); border-radius: 1.1rem; padding: 1.15rem; display: grid; gap: .85rem;
      box-shadow: 0 1px 2px rgb(42 31 26 / .06), 0 6px 20px rgb(42 31 26 / .07); }
    h2, h3 { margin: 0; font-family: var(--font-display); font-weight: 700; line-height: 1.15; }
    #t-pedir { outline: none; scroll-margin-top: 8.5rem; }
    h2 { font-size: 1.6rem; } h3 { font-size: 1.2rem; }
    p { margin: 0; }
    button { font: inherit; color: inherit; cursor: pointer; }
    button:focus-visible, input:focus-visible, a:focus-visible { outline: 3px solid var(--acento-texto); outline-offset: 1px; }

    .segmento { display: grid; grid-auto-flow: column; grid-auto-columns: 1fr; gap: .2rem; padding: .2rem; border-radius: .8rem; background: var(--fondo-alt); }
    .segmento button { border: 0; background: none; border-radius: .65rem; padding: .6rem .5rem; font-weight: 700; color: var(--tinta-suave); }
    .segmento button.on { background: var(--superficie); color: var(--tinta); box-shadow: 0 1px 3px rgb(0 0 0 / .14); }
    @media (prefers-color-scheme: dark) { .segmento button.on { background: color-mix(in srgb, var(--tinta) 20%, var(--superficie)); } }
    .segmento.chico button { min-width: 2.75rem; }
    .renglon { display: flex; justify-content: space-between; align-items: center; gap: 1rem; font-weight: 600; }
    .fecha-hora { display: grid; grid-template-columns: 1fr 1fr; gap: .6rem; }
    .fecha-hora label, .campo { display: grid; gap: .25rem; font-weight: 600; font-size: .9rem; min-width: 0; }
    .fecha-hora input, .campo input { font: inherit; font-size: 1rem; min-width: 0; padding: .6rem .7rem; border: 1px solid var(--linea); border-radius: .7rem; background: var(--fondo); color: inherit; }

    .invitado { display: grid; gap: .7rem; margin: 0; padding: .9rem; border: 1.5px solid var(--linea); border-radius: .9rem; min-width: 0; }
    .invitado legend { font-weight: 700; padding: 0 .35rem; }
    .acepto { display: flex; gap: .6rem; align-items: flex-start; font-size: .92rem; line-height: 1.4; }
    .acepto input { flex: none; width: 1.25rem; height: 1.25rem; margin: .05rem 0 0; }
    .puntos { display: grid; gap: .6rem; }
    .punto { display: grid; grid-template-columns: 1.9rem minmax(0, 1fr); gap: .7rem; padding: .75rem .8rem; border: 1.5px solid var(--linea); border-radius: .9rem; }
    .punto:focus-within { border-color: var(--acento-texto); box-shadow: 0 0 0 3px color-mix(in srgb, var(--acento) 18%, transparent); }
    .punto > i { display: grid; place-items: center; width: 1.9rem; height: 1.9rem; border-radius: 50%; color: #fff; font-style: normal; font-weight: 700; }
    .punto > i.a { background: #0e7c86; } .punto > i.b { background: #c92a60; }
    .punto > div { display: grid; gap: .3rem; min-width: 0; }
    .punto label { display: grid; font-size: .8rem; font-weight: 600; color: var(--tinta-suave); }
    .punto input { font: inherit; font-size: 1.05rem; font-weight: 700; color: var(--tinta); border: 0; background: none; padding: .15rem 0; min-width: 0; width: 100%; outline: none; }
    .punto input.ref { font-size: .92rem; font-weight: 400; border-top: 1px dashed var(--linea); padding-top: .45rem; }
    .punto input::placeholder { color: var(--tinta-suave); font-weight: 400; opacity: 1; }
    .ubicacion { display: flex; flex-wrap: wrap; gap: .4rem; align-items: center; padding-top: .2rem; }
    .mini { border: 1px solid var(--linea); background: var(--superficie); border-radius: 999px; padding: .4rem .75rem; font-size: .85rem; font-weight: 600; }
    .mini:hover { background: var(--fondo-alt); }
    .marcado { flex-basis: 100%; font-size: .88rem; font-weight: 700; color: var(--follaje); }

    .espera { padding: .65rem .85rem; border-radius: .8rem; background: color-mix(in srgb, var(--follaje) 13%, var(--superficie)); line-height: 1.4; }
    .espera.sin { background: color-mix(in srgb, #e08a00 16%, var(--superficie)); }
    .precio { display: flex; justify-content: space-between; align-items: center; gap: 1rem; padding-top: .8rem; border-top: 1px solid var(--linea); font-weight: 600; }
    .precio small { display: block; font-weight: 400; color: var(--tinta-suave); }
    .precio strong { font-family: var(--font-display); font-size: 1.9rem; line-height: 1; }
    .falta { padding: .65rem .85rem; border-radius: .7rem; background: #fff0f0; border: 1px solid #f3c4c4; color: #8f1d1d; }
    .listo { padding: .65rem .85rem; border-radius: .7rem; background: #e0f1e6; color: #1d5b35; font-weight: 600; }

    .acciones { display: grid; gap: .5rem; grid-template-columns: repeat(auto-fit, minmax(9rem, 1fr)); }
    .btn-app, .btn-wa, .btn-tel { text-align: center; font-weight: 700; padding: .8rem 1rem; border-radius: 999px; text-decoration: none; border: 1px solid var(--linea); background: var(--superficie); color: var(--tinta); }
    .btn-app { grid-column: 1 / -1; border-color: var(--acento); background: var(--acento); color: #fff; font-size: 1.08rem; padding: .95rem 1rem; }
    .btn-app:disabled { opacity: .6; cursor: default; }
    .btn-wa:not(.sec) { grid-column: 1 / -1; background: #0d7a3f; border-color: #0d7a3f; color: #fff; }
    .btn-wa.sec { color: var(--follaje); }
    .nota { font-size: .88rem; color: var(--tinta-suave); line-height: 1.45; }

    .cab { display: flex; flex-wrap: wrap; justify-content: space-between; align-items: baseline; gap: .3rem 1rem; }
    .cuantos { color: var(--tinta-suave); font-size: .9rem; font-weight: 600; }
    .filtros { display: flex; gap: .4rem; overflow-x: auto; scrollbar-width: none; }
    .filtros button { flex: none; border: 1px solid var(--linea); background: var(--superficie); border-radius: 999px; padding: .5rem .9rem; font-weight: 600; font-size: .9rem; }
    .filtros button.on { background: var(--tinta); border-color: var(--tinta); color: var(--fondo); }
    app-mapa-viaje { display: block; border-radius: .9rem; overflow: hidden; }

    ul { list-style: none; margin: 0; padding: 0; }
    .programados ul { display: grid; gap: .5rem; }
    .programados li { display: flex; justify-content: space-between; align-items: center; gap: .75rem; padding: .75rem .9rem; border: 1px solid var(--linea); border-radius: .8rem; }
    .programados li div { display: grid; gap: .1rem; }
    .programados small { color: var(--tinta-suave); }
    .btn-cancelar { font-weight: 700; padding: .5rem .9rem; border-radius: 999px; border: 1px solid #f3c4c4; color: #c92a2a; background: var(--superficie); }
    .tarifas li { display: flex; justify-content: space-between; align-items: center; gap: 1rem; padding: .7rem .6rem; border-bottom: 1px solid var(--linea); }
    .tarifas li:last-child { border-bottom: 0; }
    .tarifas li.elegida { background: color-mix(in srgb, var(--acento) 10%, var(--superficie)); border-radius: .7rem; }
    .tarifas li small { display: block; color: var(--tinta-suave); font-size: .86rem; }
    .tarifas li b { font-family: var(--font-display); font-size: 1.25rem; }
  `,
})
export class PedirTaxi {
  readonly negocio = input.required<Negocio>();
  readonly tarifas = input<Producto[]>([]);

  private readonly dialogo = inject(Dialogo);
  private readonly coloniasSrv = inject(ColoniasService);
  protected readonly colonias = computed(() => this.coloniasSrv.lista.value() ?? []);
  protected readonly telefono = enlaceTelefono;

  protected readonly origen = signal('');
  protected readonly referencia = signal('');
  protected readonly destino = signal('');
  protected readonly programar = signal(false);
  protected readonly hora = signal('');
  protected readonly falta = signal<string | null>(null);
  protected readonly refDestino = signal('');
  protected readonly pasajeros = signal(1);
  protected readonly punto = signal<{ lat: number; lng: number } | null>(null);
  protected readonly buscando = signal(false);
  protected readonly enviando = signal(false);
  protected readonly viaje = signal<ViajeTaxi | null>(null);
  protected readonly puntoDestino = signal<{ lat: number; lng: number } | null>(null);
  protected readonly mapaOrigen = signal(false);
  protected readonly mapaDestino = signal(false);
  protected readonly hoy = fechaLocal();
  protected readonly ultimoDia = fechaLocal(new Date(Date.now() + 7 * 86_400_000));
  protected readonly fechaP = signal(fechaLocal(new Date(Date.now() + 86_400_000)));
  protected readonly horaP = signal('07:00');
  protected readonly listo = signal<string | null>(null);
  protected readonly cuando = cuandoTexto;

  private readonly sesion = inject(ClienteSesionService);
  private readonly viajes = inject(ViajesApi);
  private readonly router = inject(Router);
  protected readonly conCuenta = computed(() => this.sesion.cliente() !== null);

  /** Clave del viaje pedido sin cuenta en este navegador. */
  protected readonly clave = signal<string | null>(null);
  protected readonly nombre = signal('');
  protected readonly celular = signal('');
  protected readonly acepta = signal(false);
  private readonly invitados = rxResource({
    params: () => (this.conCuenta() ? undefined : this.negocio().slug),
    stream: ({ params }) => this.viajes.aceptaInvitados(params).pipe(catchError(() => of({ activo: false }))),
  });
  /** Sin cuenta, para ahora, y el sitio lo permite. */
  protected readonly puedeSinCuenta = computed(() => !this.conCuenta() && !this.programar() && this.invitados.value()?.activo === true);

  /** Recargo nocturno del sitio; si no se puede consultar, las tarifas se muestran sin él. */
  protected readonly nocturno = rxResource({
    params: () => this.negocio().slug,
    stream: ({ params }) => this.viajes.nocturno(params).pipe(catchError(() => of(null))),
  });
  private readonly ahora = signal(Date.now());
  /** Lo que se suma al viaje a la hora pedida (o ahora). Con hora escrita a mano (sin cuenta) no se sabe. */
  protected readonly recargo = computed(() =>
    this.programar() && !this.conCuenta() ? 0 : recargoA(this.nocturno.value(), this.programar() ? this.horaP() : horaLocal(this.ahora())));

  /** Viajes programados del pasajero (con cuenta). */
  protected readonly programados = rxResource({
    params: () => this.conCuenta(),
    stream: ({ params }) => (params ? this.viajes.programados() : of([] as ViajeTaxi[])),
  });

  /** Mi último viaje terminado, si no lo he calificado. */
  protected readonly porCalificar = rxResource({
    params: () => this.conCuenta() && !this.viaje(),
    stream: ({ params }) => (params ? this.viajes.porCalificar().pipe(catchError(() => of(null))) : of(null)),
  });

  /** Taxis libres y tiempo de llegada del más cercano (con cuenta, mientras no hay viaje). */
  protected readonly espera = rxResource({
    params: () => ({ slug: this.negocio().slug, punto: this.punto(), activo: this.conCuenta() && !this.viaje() }),
    stream: ({ params }) => (params.activo ? this.viajes.espera(params.slug, params.punto) : of(null)),
  });

  /** Mapa de taxis libres de los sitios que lo tienen activo (con cuenta, mientras no hay viaje). */
  protected readonly libres = rxResource({
    params: () => this.conCuenta() && !this.viaje(),
    stream: ({ params }) => (params ? this.viajes.disponibles() : of(null)),
  });
  /** '' = todos los sitios. */
  protected readonly filtroSitio = signal('');
  protected readonly marcasLibres = computed(() => marcasLibres(this.libres.value(), this.filtroSitio()));

  constructor() {
    // Si ya tiene un viaje en curso, se muestra en lugar del formulario.
    const clave = leerClaveInvitado();
    if (this.sesion.activa()) {
      const activo = () => this.viajes.activo().subscribe({ next: (v) => this.viaje.set(v), error: () => undefined });
      if (clave) {
        // Pidió sin cuenta y luego entró: el viaje pasa a su cuenta (si es el mismo celular).
        this.viajes.sumarInvitado(clave).subscribe({
          next: (v) => { guardarClaveInvitado(null); this.viaje.set(v); },
          error: (e) => { if (e?.status === 404 || e?.status === 409) guardarClaveInvitado(null); activo(); },
        });
      } else activo();
    } else if (clave) {
      this.viajes.verSinCuenta(clave).subscribe({
        next: (v) => { this.clave.set(clave); this.viaje.set(v); },
        error: (e) => { if (e?.status === 404) guardarClaveInvitado(null); },
      });
    }
    const reloj = setInterval(() => {
      this.ahora.set(Date.now());
      if (!this.conCuenta() || this.viaje()) return;
      this.espera.reload();
      this.libres.reload();
      // Un programado se activa 20 min antes: entonces aparece como viaje en curso.
      if (this.programados.value()?.length) {
        this.programados.reload();
        this.viajes.activo().subscribe({ next: (v) => v && this.viaje.set(v), error: () => undefined });
      }
    }, 30_000);
    inject(DestroyRef).onDestroy(() => clearInterval(reloj));
  }

  private readonly pagina = inject<ElementRef<HTMLElement>>(ElementRef).nativeElement;
  private readonly inyector = inject(Injector);
  private readonly misViajes = viewChild(MisViajes);
  private readonly quejas = viewChild(QuejasTaxi);
  /** El viaje de «Mis viajes» del que se está quejando. */
  protected readonly quejaDe = signal<ViajePasado | null>(null);

  /** Lleva a un título de la página (y el foco, para el lector de pantalla). */
  protected irA(titulo: string): void {
    afterNextRender(() => {
      const t = this.pagina.querySelector<HTMLElement>('#' + titulo);
      t?.focus({ preventScroll: true });
      t?.scrollIntoView({ block: 'start' });
    }, { injector: this.inyector });
  }

  /** «Pedir otra vez»: llena el formulario con la misma ruta; falta revisar y enviar. */
  protected repetir(v: ViajePasado): void {
    const punto = (lat: number | null, lng: number | null) => (lat != null && lng != null ? { lat, lng } : null);
    this.programar.set(false);
    this.origen.set(v.origen);
    this.referencia.set(v.origenReferencia ?? '');
    this.punto.set(punto(v.origenLat, v.origenLng));
    this.destino.set(v.destino);
    this.refDestino.set(v.destinoReferencia ?? '');
    this.puntoDestino.set(punto(v.destinoLat, v.destinoLng));
    this.pasajeros.set(v.pasajeros);
    this.falta.set(null);
    this.listo.set('Ruta copiada de tu viaje anterior. Revisa los datos y pide tu taxi.');
    this.irA('t-pedir');
  }

  protected quejarseDe(v: ViajePasado): void {
    this.quejaDe.set(v);
    this.quejas()?.abrir();
    this.irA('t-quejas');
  }

  protected calificado(v: ViajeTaxi): void {
    this.porCalificar.set(v);
    this.misViajes()?.marcar(v.id, v.calificacion ?? null);
  }

  protected usarUbicacion(): void {
    if (!('geolocation' in navigator)) {
      this.falta.set('Tu navegador no comparte la ubicación. Escribe una referencia.');
      return;
    }
    this.buscando.set(true);
    navigator.geolocation.getCurrentPosition(
      (p) => {
        this.buscando.set(false);
        this.punto.set({ lat: +p.coords.latitude.toFixed(6), lng: +p.coords.longitude.toFixed(6) });
      },
      () => {
        this.buscando.set(false);
        this.falta.set('No pudimos obtener tu ubicación. Revisa el permiso o escribe una referencia.');
      },
      { enableHighAccuracy: true, timeout: 15_000, maximumAge: 60_000 },
    );
  }

  protected entrar(): void {
    void this.router.navigate(['/cuenta/entrar'], { queryParams: { volver: '/' + this.negocio().slug } });
  }

  protected enviar(): void {
    if (this.puedeSinCuenta()) this.pedirSinCuenta();
    else this.pedirEnApp();
  }

  /** «Pedir otro taxi» al terminar: el viaje sin cuenta deja de verse en este navegador. */
  protected otro(): void {
    if (this.clave()) guardarClaveInvitado(null);
    this.clave.set(null);
    this.viaje.set(null);
  }

  private pedirSinCuenta(): void {
    if (!this.origen().trim()) return this.falta.set('Escribe dónde te recogemos.');
    if (!this.destino().trim()) return this.falta.set('Escribe a dónde vas.');
    const f = faltaInvitado(this.nombre(), this.celular(), this.acepta());
    if (f) return this.falta.set(f);
    this.falta.set(null);
    this.enviando.set(true);
    this.viajes.pedirSinCuenta(this.negocio().slug, { nombre: this.nombre().trim(), telefono: this.celular(), acepta: true }, this.solicitud(null)).subscribe({
      next: (r) => {
        this.enviando.set(false);
        guardarClaveInvitado(r.clave);
        this.clave.set(r.clave);
        this.viaje.set(r.viaje);
      },
      error: (e) => {
        this.enviando.set(false);
        this.falta.set(mensajeDeError(e));
      },
    });
  }

  private solicitud(programadoPara: string | null) {
    const p = this.punto();
    return {
      origen: this.origen().trim(),
      origenReferencia: this.referencia().trim() || null,
      lat: p?.lat ?? null,
      lng: p?.lng ?? null,
      destino: this.destino().trim(),
      destinoReferencia: this.refDestino().trim() || null,
      destinoLat: this.puntoDestino()?.lat ?? null,
      destinoLng: this.puntoDestino()?.lng ?? null,
      pasajeros: this.pasajeros(),
      notas: null,
      programadoPara,
    };
  }

  /** Pide el taxi desde la app (con cuenta). */
  protected pedirEnApp(): void {
    if (!this.conCuenta()) return this.pedir();
    if (!this.origen().trim()) return this.falta.set('Escribe dónde te recogemos.');
    if (!this.destino().trim()) return this.falta.set('Escribe a dónde vas.');
    const programado = this.programar() ? programadoIso(this.fechaP(), this.horaP()) : null;
    if (this.programar()) {
      const problema = problemaHora(programado, this.horaP(), Date.now());
      if (problema) return this.falta.set(problema);
    }
    this.falta.set(null);
    this.listo.set(null);
    this.enviando.set(true);
    this.viajes.pedir(this.negocio().slug, this.solicitud(programado)).subscribe({
      next: (v) => {
        this.enviando.set(false);
        if (v.estado === 'PROGRAMADO') {
          this.listo.set(`Tu taxi quedó programado para ${cuandoTexto(v.programadoPara!)}. Te avisamos 1 hora antes.`);
          this.programados.reload();
        } else {
          this.viaje.set(v);
        }
      },
      error: (e) => {
        this.enviando.set(false);
        this.falta.set(mensajeDeError(e));
      },
    });
  }

  protected readonly zonas = computed(() => this.tarifas().filter((t) => t.unidadPrecio !== 'extra').sort((a, b) => a.precio - b.precio));
  protected readonly extras = computed(() => this.tarifas().filter((t) => t.unidadPrecio === 'extra'));
  /** Tarifa de la zona de la colonia de destino, si está en el catálogo y tiene zona asignada. */
  protected readonly tarifaDestino = computed(() => {
    const d = clave(this.destino());
    const c = d ? this.colonias().find((x) => clave(x.nombre) === d) : undefined;
    const z = clave(c?.zona);
    return z ? this.zonas().find((t) => clave(t.nombre) === z) : undefined;
  });

  protected async cancelarProgramado(p: ViajeTaxi): Promise<void> {
    const tarde = Date.parse(p.programadoPara!) - Date.now() < 15 * 60_000;
    if (!(await this.dialogo.confirmar(`Taxi de ${cuandoTexto(p.programadoPara!)}.` + (tarde ? ' Faltan menos de 15 minutos: quedará como cancelación tardía.' : ''),
      { titulo: '¿Cancelar el taxi programado?', aceptar: 'Cancelar taxi', cancelar: 'No, regresar', peligro: true }))) return;
    this.enviando.set(true);
    this.viajes.cancelar(p.id, null).subscribe({
      next: () => {
        this.enviando.set(false);
        this.listo.set('Viaje programado cancelado.');
        this.programados.reload();
      },
      error: (e) => {
        this.enviando.set(false);
        this.falta.set(mensajeDeError(e));
      },
    });
  }

  /** Texto «Cuándo» del mensaje de WhatsApp. */
  private cuandoWhatsapp(): string {
    if (!this.programar()) return 'Ahora';
    if (this.conCuenta()) {
      const iso = programadoIso(this.fechaP(), this.horaP());
      return iso ? cuandoTexto(iso) : '';
    }
    return this.hora();
  }

  protected pedir(): void {
    if (!this.origen().trim()) return this.falta.set('Escribe dónde te recogemos.');
    if (!this.destino().trim()) return this.falta.set('Escribe a dónde vas.');
    if (this.programar() && !this.cuandoWhatsapp().trim()) return this.falta.set('Escribe el día y la hora.');
    this.falta.set(null);
    const n = this.negocio();
    const msg = mensajeTaxi(n.nombre, this.origen(), this.destino(), this.referencia(), this.cuandoWhatsapp());
    window.open(enlaceWhatsapp(n.whatsapp, msg), '_blank', 'noopener');
  }
}
