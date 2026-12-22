import { CurrencyPipe } from '@angular/common';
import { Component, DestroyRef, computed, inject, input, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { of } from 'rxjs';
import { MapaUbicacion } from '../mapa/mapa-ubicacion';
import { MapaViaje } from '../mapa/mapa-viaje';
import { Router } from '@angular/router';
import { mensajeDeError } from '../admin/autorizacion';
import { ClienteSesionService } from '../cuenta/cliente-sesion';
import { MiViaje } from './mi-viaje';
import { ViajeTaxi, ViajesApi, cuandoTexto, fechaLocal, marcasLibres, problemaHora, programadoIso } from './viaje';
import { ColoniasService, clave } from '../colonias/colonias';
import { Negocio, Producto } from './catalogo.model';
import { enlaceTelefono, enlaceWhatsapp } from './contacto';
import { mensajeTaxi } from './taxi';
import { Dialogo } from '../compartido/dialogo';

/**
 * Página de un sitio de taxis (giro Transporte). Con cuenta, el pasajero pide el taxi desde la app y
 * sigue su viaje (chofer, unidad, mensajes); sin cuenta, o para una hora programada, lo pide por
 * WhatsApp o llama a la base. Ve las tarifas por zona y el precio aproximado según la colonia de destino.
 */
@Component({
  selector: 'app-pedir-taxi',
  imports: [CurrencyPipe, MiViaje, MapaUbicacion, MapaViaje],
  template: `
    <section class="taxi" [style.--sitio]="negocio().colorPrimario" aria-labelledby="t-pedir">
      <h2 id="t-pedir">{{ viaje() ? 'Tu viaje' : 'Pide tu taxi' }}</h2>
      @if (viaje(); as v) {
        @if (v.sitioSlug !== negocio().slug) { <p class="nota otro-sitio">Este viaje lo pediste a {{ v.sitio }}.</p> }
        <app-mi-viaje [inicial]="v" (otro)="viaje.set(null)" />
      } @else {
      <form (submit)="$event.preventDefault(); pedirEnApp()" novalidate>
        <label>Recógeme en
          <input list="taxi-colonias" maxlength="100" [value]="origen()" (input)="origen.set($any($event.target).value)"
                 placeholder="Tu colonia o dirección" autocomplete="off" />
        </label>
        <label>Referencia <small>(opcional)</small>
          <input maxlength="120" [value]="referencia()" (input)="referencia.set($any($event.target).value)"
                 placeholder="Casa de portón verde, frente a la tienda…" />
        </label>
        <div class="ubicacion">
          @if (punto()) {
            <span>📍 Punto marcado: el chofer llega justo ahí.</span>
            <button type="button" class="link" (click)="mapaOrigen.set(!mapaOrigen())">{{ mapaOrigen() ? 'Ocultar mapa' : 'Ver en el mapa' }}</button>
            <button type="button" class="link" (click)="punto.set(null)">Quitar</button>
          } @else {
            <button type="button" class="link" (click)="usarUbicacion()" [disabled]="buscando()">
              {{ buscando() ? 'Buscando tu ubicación…' : '📍 Usar mi ubicación actual' }}</button>
            <button type="button" class="link" (click)="mapaOrigen.set(!mapaOrigen())">{{ mapaOrigen() ? 'Ocultar mapa' : '🗺️ Marcar en el mapa' }}</button>
          }
        </div>
        @if (mapaOrigen()) { <app-mapa-ubicacion class="mapa" para="recoger" [(punto)]="punto" /> }
        <label>Voy a
          <input list="taxi-colonias" maxlength="100" [value]="destino()" (input)="destino.set($any($event.target).value)"
                 placeholder="Colonia o lugar de destino" autocomplete="off" />
        </label>
        <label>Referencia del destino <small>(opcional)</small>
          <input maxlength="120" [value]="refDestino()" (input)="refDestino.set($any($event.target).value)" placeholder="Hospital, mercado, terminal…" />
        </label>
        <div class="ubicacion">
          @if (puntoDestino()) { <span>🏁 Destino marcado en el mapa.</span> <button type="button" class="link" (click)="puntoDestino.set(null)">Quitar</button> }
          <button type="button" class="link" (click)="mapaDestino.set(!mapaDestino())">{{ mapaDestino() ? 'Ocultar mapa' : '🗺️ Marcar el destino en el mapa' }}</button>
        </div>
        @if (mapaDestino()) { <app-mapa-ubicacion class="mapa" para="destino" [(punto)]="puntoDestino" /> }
        <label>Pasajeros
          <select (change)="pasajeros.set(+$any($event.target).value)">
            @for (n of [1, 2, 3, 4]; track n) { <option [value]="n" [selected]="n === pasajeros()">{{ n }}</option> }
          </select>
        </label>
        @if (!programar() && espera.value(); as e) {
          <p class="espera" role="status">
            @if (e.libres === 0) { Ahora no hay taxis libres; la base te asigna uno en cuanto se desocupe. }
            @else {
              🚕 {{ e.libres }} {{ e.libres === 1 ? 'taxi libre' : 'taxis libres' }}
              @if (e.minutos != null) { · el más cercano llega en unos <b>{{ e.minutos }} min</b> }
              @else if (!punto()) { · marca dónde te recogemos para ver el tiempo de llegada }
            }
          </p>
        }
        <datalist id="taxi-colonias">
          @for (c of colonias(); track c.id) { <option [value]="c.nombre"></option> }
        </datalist>
        <fieldset class="cuando">
          <legend>¿Cuándo?</legend>
          <label class="op"><input type="radio" name="cuando" [checked]="!programar()" (change)="programar.set(false)" /> Ahora</label>
          <label class="op"><input type="radio" name="cuando" [checked]="programar()" (change)="programar.set(true)" /> A una hora</label>
          @if (programar()) {
            @if (conCuenta()) {
              <span class="fecha-hora">
                <input type="date" [min]="hoy" [max]="ultimoDia" [value]="fechaP()" (change)="fechaP.set($any($event.target).value)" aria-label="Día" />
                <input type="time" min="06:00" max="21:59" step="300" [value]="horaP()" (change)="horaP.set($any($event.target).value)" aria-label="Hora" />
              </span>
            } @else {
              <input class="hora" maxlength="40" [value]="hora()" (input)="hora.set($any($event.target).value)" placeholder="Mañana a las 6:30" aria-label="Día y hora" />
            }
          }
        </fieldset>
        @if (programar() && conCuenta()) {
          <p class="nota reglas">De 30 minutos a 7 días antes, entre 6:00 y 22:00. Te recordamos 1 hora antes y la base puede
            apartarte un chofer. Cancela sin problema hasta 15 minutos antes.</p>
        }
        @if (tarifaDestino(); as t) {
          <p class="precio">Precio aproximado: <strong>{{ t.precio | currency: 'MXN' : 'symbol-narrow' : '1.0-0' }}</strong> · zona {{ t.nombre }}</p>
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
          } @else {
            <button type="button" class="btn-app" (click)="entrar()">Entrar y pedir desde la app</button>
            <button type="button" class="btn-wa sec" (click)="pedir()">Por WhatsApp</button>
          }
          @if (negocio().telefono; as tel) { <a class="btn-tel" [href]="telefono(tel)">Llamar a la base</a> }
        </div>
        <p class="nota">
          @if (programar() && conCuenta()) { Verás aquí abajo tus viajes programados; 20 minutos antes empieza a buscarse tu taxi. }
          @else if (programar()) { Los viajes a una hora se confirman con la base por WhatsApp. }
          @else if (conCuenta()) { Verás quién te recoge, su unidad y placas, y podrás escribirle. }
          @else { Con tu cuenta ves quién te recoge, su unidad y placas, y le escribes al chofer. }
        </p>
      </form>
      @if (listo(); as l) { <p class="listo" role="status">✅ {{ l }}</p> }
      @if (programados.value()?.length) {
        <section class="programados" aria-label="Tus viajes programados">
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
        <section class="libres" aria-labelledby="t-libres">
          <div class="libres-cab">
            <h3 id="t-libres">Taxis libres ahora</h3>
            <label>Ver
              <select (change)="filtroSitio.set($any($event.target).value)" aria-label="Filtrar por sitio">
                <option value="" [selected]="filtroSitio() === ''">Todos los sitios</option>
                @for (s of libres.value()!.sitios; track s.slug) {
                  <option [value]="s.slug" [selected]="filtroSitio() === s.slug">{{ s.nombre }} ({{ s.libres }})</option>
                }
              </select>
            </label>
          </div>
          <app-mapa-viaje [marcas]="marcasLibres()" alto="18rem" descripcion="Mapa con los taxis libres, en ubicación aproximada" />
          <p class="nota">
            @if (marcasLibres().length === 0) { Ahora no hay taxis libres en el mapa. }
            Solo aparecen taxis en servicio y libres. La ubicación es aproximada (unos {{ libres.value()!.metros }} m) y se actualiza sola.
          </p>
        </section>
      }

      @if (zonas().length) {
        <div class="tarifas">
          <h3>Tarifas por zona</h3>
          <ul>
            @for (t of zonas(); track t.id) {
              <li><span><strong>{{ t.nombre }}</strong>@if (t.descripcion) { <small>{{ t.descripcion }}</small> }</span>
                <b>{{ t.precio | currency: 'MXN' : 'symbol-narrow' : '1.0-0' }}</b></li>
            }
          </ul>
          @if (extras().length) {
            <p class="nota">Extras: @for (e of extras(); track e.id) { {{ e.nombre }} {{ e.precio | currency: 'MXN' : 'symbol-narrow' : '1.0-0' }}@if (!$last) {, } }</p>
          }
        </div>
      }
      }
    </section>
  `,
  styles: `
    .taxi { --sitio: #e8590c; max-width: 60rem; margin: 1rem auto; padding: 0 1rem; display: grid; gap: 1rem; grid-template-columns: repeat(auto-fit, minmax(18rem, 1fr)); align-items: start; }
    h2 { grid-column: 1 / -1; margin: 0; font-size: 1.4rem; }
    form, .tarifas { background: var(--superficie, #fff); border: 1px solid var(--linea, #e5ddd2); border-top: 5px solid var(--sitio); border-radius: 1rem; padding: 1rem; display: grid; gap: .75rem; }
    label { display: grid; gap: .25rem; font-weight: 600; }
    label small { font-weight: 400; color: var(--tinta-suave, #6b6259); }
    input:not([type=radio]) { font: inherit; padding: .6rem .75rem; border: 1px solid var(--linea, #d8cfc4); border-radius: .6rem; }
    .cuando { border: 0; padding: 0; margin: 0; display: flex; flex-wrap: wrap; gap: .5rem 1rem; align-items: center; }
    .cuando legend { font-weight: 600; margin-bottom: .25rem; }
    .op { display: inline-flex; flex-direction: row; align-items: center; gap: .35rem; font-weight: 500; }
    .hora { flex: 1 1 12rem; }
    .precio { margin: 0; padding: .55rem .75rem; border-radius: .6rem; background: color-mix(in srgb, var(--sitio) 12%, #fff); }
    .falta { margin: 0; color: #c92a2a; }
    .acciones { display: flex; flex-wrap: wrap; gap: .5rem; }
    .btn-wa, .btn-tel, .btn-app { flex: 1 1 10rem; text-align: center; font: inherit; font-weight: 700; padding: .75rem 1rem; border-radius: 999px; cursor: pointer; text-decoration: none; }
    .btn-wa { border: 0; background: #25d366; color: #fff; }
    .btn-wa.sec { background: transparent; color: #128c4a; border: 2px solid #25d366; }
    .btn-app { flex: 2 1 12rem; border: 0; background: var(--sitio); color: #fff; font-size: 1.05rem; }
    .btn-app:disabled { opacity: .6; }
    select { font: inherit; padding: .55rem .75rem; border: 1px solid var(--linea, #d8cfc4); border-radius: .6rem; background: var(--superficie, #fff); color: inherit; }
    .mapa { grid-column: 1 / -1; }
    .fecha-hora { display: flex; gap: .5rem; flex-wrap: wrap; }
    .fecha-hora input { font: inherit; padding: .5rem .6rem; border: 1px solid var(--linea, #d8cfc4); border-radius: .6rem; background: var(--superficie, #fff); color: inherit; }
    .reglas { grid-column: 1 / -1; margin: -.2rem 0 0; font-size: .85rem; }
    .listo { grid-column: 1 / -1; margin: 0; padding: .6rem .8rem; border-radius: .6rem; background: #d3f9d8; color: #1b4d2b; font-weight: 600; }
    .programados { grid-column: 1 / -1; max-width: 36rem; }
    .programados h3 { margin: .4rem 0; font-size: 1.05rem; }
    .programados ul { list-style: none; margin: 0; padding: 0; display: grid; gap: .5rem; }
    .programados li { display: flex; justify-content: space-between; align-items: center; gap: .6rem; padding: .7rem .8rem;
      border: 1px solid var(--linea, #e5ddd2); border-left: 5px solid var(--sitio); border-radius: .7rem; background: var(--superficie, #fff); }
    .programados li div { display: grid; gap: .1rem; }
    .programados small { color: var(--tinta-suave, #6b6259); }
    .btn-cancelar { font: inherit; font-weight: 700; padding: .45rem .9rem; border-radius: 999px; border: 1px solid #e03131; color: #c92a2a; background: transparent; cursor: pointer; }
    .espera { grid-column: 1 / -1; margin: 0; padding: .55rem .8rem; border-radius: .6rem; background: color-mix(in srgb, var(--sitio) 10%, transparent); }
    .ubicacion { display: flex; flex-wrap: wrap; gap: .5rem; align-items: center; font-size: .9rem; margin-top: -.3rem; }
    .link { font: inherit; background: none; border: 0; padding: 0; color: var(--sitio); font-weight: 700; cursor: pointer; text-decoration: underline; }
    .otro-sitio { grid-column: 1 / -1; }
    .libres { grid-column: 1 / -1; background: var(--superficie, #fff); border: 1px solid var(--linea, #e5ddd2); border-top: 5px solid var(--sitio); border-radius: 1rem; padding: 1rem; display: grid; gap: .6rem; }
    .libres-cab { display: flex; flex-wrap: wrap; gap: .5rem 1rem; align-items: center; justify-content: space-between; }
    .libres h3 { margin: 0; }
    .libres label { display: flex; gap: .4rem; align-items: center; }
    app-mi-viaje { grid-column: 1 / -1; max-width: 36rem; width: 100%; }
    .btn-tel { border: 2px solid var(--sitio); color: var(--sitio); background: transparent; }
    .nota { margin: 0; font-size: .85rem; color: var(--tinta-suave, #6b6259); }
    .tarifas h3 { margin: 0; font-size: 1.05rem; }
    .tarifas ul { list-style: none; margin: 0; padding: 0; display: grid; gap: .5rem; }
    .tarifas li { display: flex; justify-content: space-between; gap: 1rem; padding: .5rem 0; border-bottom: 1px dashed var(--linea, #e5ddd2); }
    .tarifas li small { display: block; color: var(--tinta-suave, #6b6259); font-size: .82rem; }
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

  /** Viajes programados del pasajero (con cuenta). */
  protected readonly programados = rxResource({
    params: () => this.conCuenta(),
    stream: ({ params }) => (params ? this.viajes.programados() : of([] as ViajeTaxi[])),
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
    if (this.sesion.activa()) {
      this.viajes.activo().subscribe({ next: (v) => this.viaje.set(v), error: () => undefined });
    }
    const reloj = setInterval(() => {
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
    const p = this.punto();
    this.viajes.pedir(this.negocio().slug, {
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
      programadoPara: programado,
    }).subscribe({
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
