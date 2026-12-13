import { Component, DestroyRef, effect, inject, input, signal, untracked } from '@angular/core';
import { km } from '../../mapa/ubicacion';
import { TaxisApi } from './taxis.api';

const CLAVE = 'ssl:compartir-ubicacion';
/** Cada cuánto se manda aunque no se mueva, y cuánto debe moverse para mandarla antes. */
const CADA_MS = 10_000;
const METROS = 40;

type Estado = 'apagado' | 'buscando' | 'ok' | 'sin-permiso' | 'error';

/** Lo que puede pedir el navegador para que la pantalla no se apague (no todos lo tienen). */
interface Candado { release(): Promise<void> }

/**
 * El celular del chofer comparte su ubicación mientras está en servicio: la base lo ve en el mapa y
 * el pasajero ve su taxi acercarse. Se manda cada ~10 s (o antes si avanzó 40 m). En la web, el
 * celular deja de mandarla si se apaga la pantalla o se cambia de app; por eso, mientras comparte,
 * se pide que la pantalla no se apague.
 */
@Component({
  selector: 'app-compartir-ubicacion',
  template: `
    @if (enServicio()) {
      <section class="compartir" [attr.data-estado]="estado()">
        <p>
          @switch (estado()) {
            @case ('ok') { 📡 <b>Compartiendo tu ubicación</b> con la base y tu pasajero@if (hace() !== null) { · hace {{ hace() }} s } }
            @case ('buscando') { 📡 Buscando tu ubicación… }
            @case ('sin-permiso') { ⚠️ <b>Activa el permiso de ubicación</b> del navegador para este sitio y vuelve a intentar. }
            @case ('error') { ⚠️ No se pudo enviar tu ubicación. Revisa tu señal. }
            @default { 📍 Tu ubicación no se está compartiendo: el pasajero no verá tu taxi en el mapa. }
          }
        </p>
        @if (quiere() && estado() !== 'sin-permiso') {
          <small>Deja esta pantalla abierta: si apagas la pantalla o cambias de app, deja de mandarse.</small>
        }
        <button type="button" class="btn" [class.primario]="!quiere() || estado() === 'sin-permiso'" (click)="alternar()">
          {{ quiere() && estado() !== 'sin-permiso' ? 'Dejar de compartir' : 'Compartir mi ubicación' }}</button>
      </section>
    }
  `,
  styles: `
    .compartir { padding: .8rem 1rem; border-radius: var(--panel-radio); border: 1px solid var(--linea); background: var(--superficie);
      display: grid; gap: .4rem; margin-bottom: 1rem; }
    .compartir[data-estado='ok'] { border-color: #8ce99a; background: color-mix(in srgb, #d3f9d8 45%, var(--superficie)); }
    .compartir[data-estado='sin-permiso'], .compartir[data-estado='error'] { border-color: #ffa8a8; }
    p { margin: 0; } small { color: var(--tinta-suave); }
    .btn { justify-self: start; }
  `,
})
export class CompartirUbicacion {
  /** En servicio (con o sin viaje): solo entonces se comparte. */
  readonly enServicio = input(false);

  private readonly api = inject(TaxisApi);
  protected readonly quiere = signal(leer());
  protected readonly estado = signal<Estado>('apagado');
  protected readonly hace = signal<number | null>(null);

  private vigilancia: number | null = null;
  private ultimoEnvio = 0;
  private ultimoPunto: { lat: number; lng: number } | null = null;
  private pendiente: GeolocationPosition | null = null;
  private candado: Candado | null = null;
  private enviando = false;

  constructor() {
    effect(() => {
      const activar = this.enServicio() && this.quiere();
      untracked(() => (activar ? this.empezar() : this.parar()));
    });
    const reloj = setInterval(() => {
      if (this.ultimoEnvio) this.hace.set(Math.round((Date.now() - this.ultimoEnvio) / 1000));
      // Si no se ha movido, igual se manda cada 10 s para que se sepa que sigue ahí.
      if (this.pendiente && Date.now() - this.ultimoEnvio >= CADA_MS) this.enviar(this.pendiente);
    }, 5_000);
    const alVolver = () => {
      if (document.visibilityState === 'visible' && this.vigilancia !== null) {
        // Al ocultarse la página el navegador suelta el candado: se pide otra vez.
        this.candado = null;
        void this.pedirPantalla();
      }
    };
    document.addEventListener('visibilitychange', alVolver);
    inject(DestroyRef).onDestroy(() => {
      clearInterval(reloj);
      document.removeEventListener('visibilitychange', alVolver);
      this.parar();
    });
  }

  protected alternar(): void {
    if (this.quiere() && this.estado() !== 'sin-permiso') {
      guardar(false);
      this.quiere.set(false);
      this.api.dejarDeCompartir().subscribe({ error: () => undefined });
      return;
    }
    guardar(true);
    if (this.quiere()) {
      // Reintento después de dar el permiso.
      this.parar();
      this.empezar();
    } else {
      this.quiere.set(true);
    }
  }

  private empezar(): void {
    if (this.vigilancia !== null) return;
    if (!('geolocation' in navigator)) {
      this.estado.set('error');
      return;
    }
    this.estado.set('buscando');
    this.vigilancia = navigator.geolocation.watchPosition(
      (pos) => this.alMoverse(pos),
      (e) => this.estado.set(e.code === e.PERMISSION_DENIED ? 'sin-permiso' : 'error'),
      { enableHighAccuracy: true, maximumAge: 5_000, timeout: 30_000 },
    );
    void this.pedirPantalla();
  }

  private parar(): void {
    if (this.vigilancia !== null) navigator.geolocation.clearWatch(this.vigilancia);
    this.vigilancia = null;
    this.pendiente = null;
    this.estado.set('apagado');
    void this.candado?.release().catch(() => undefined);
    this.candado = null;
  }

  private alMoverse(pos: GeolocationPosition): void {
    this.pendiente = pos;
    const p = { lat: pos.coords.latitude, lng: pos.coords.longitude };
    const lejos = !this.ultimoPunto || km(this.ultimoPunto, p) * 1000 >= METROS;
    if (lejos || Date.now() - this.ultimoEnvio >= CADA_MS) this.enviar(pos);
  }

  private enviar(pos: GeolocationPosition): void {
    if (this.enviando) return;
    this.enviando = true;
    const c = pos.coords;
    this.api.enviarUbicacion({
      lat: +c.latitude.toFixed(6), lng: +c.longitude.toFixed(6), precision: c.accuracy ?? null,
      rumbo: c.heading == null || Number.isNaN(c.heading) ? null : c.heading,
      velocidad: c.speed == null || Number.isNaN(c.speed) ? null : c.speed,
    }).subscribe({
      next: () => {
        this.enviando = false;
        this.ultimoEnvio = Date.now();
        this.ultimoPunto = { lat: c.latitude, lng: c.longitude };
        this.hace.set(0);
        this.estado.set('ok');
      },
      error: (e: { status?: number }) => {
        this.enviando = false;
        // 409: ya no está en servicio (comida, permiso, fin de turno).
        if (e.status === 409) this.parar();
        else this.estado.set('error');
      },
    });
  }

  /** Que la pantalla no se apague mientras comparte (si el navegador lo permite). */
  private async pedirPantalla(): Promise<void> {
    const wl = (navigator as Navigator & { wakeLock?: { request(t: 'screen'): Promise<Candado> } }).wakeLock;
    if (!wl || this.candado) return;
    try {
      this.candado = await wl.request('screen');
    } catch {
      this.candado = null;
    }
  }
}

function leer(): boolean {
  try {
    return localStorage.getItem(CLAVE) !== 'no';
  } catch {
    return true;
  }
}

function guardar(si: boolean): void {
  try {
    localStorage.setItem(CLAVE, si ? 'si' : 'no');
  } catch {
    /* sin almacenamiento: solo dura esta visita */
  }
}
