import { HttpClient } from '@angular/common/http';
import { Component, OnInit, inject, input, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { environment } from '../../environments/environment';
import { mensajeDeError } from '../admin/autorizacion';
import { enlaceWhatsapp } from '../catalogo/contacto';
import { CitaElegida, ElegirHorario } from '../catalogo/elegir-horario';
import { CitaPublica, primerNombre, titulo } from './cita.model';

/**
 * Página de una cita (/cita/:token): el enlace del recordatorio de WhatsApp. Sin iniciar sesión, el
 * cliente confirma que va, elige otro horario o la cancela.
 */
@Component({
  selector: 'app-cita-page',
  imports: [RouterLink, ElegirHorario],
  template: `
    <main class="contenedor cita">
      @if (cargando()) {
        <p class="cita-ayuda" role="status">Cargando…</p>
      } @else if (falla(); as f) {
        <section class="cita-caja cita-centro">
          <h1>No encontramos esta cita</h1>
          <p class="cita-ayuda">{{ f }}</p>
          <a class="btn secundario" routerLink="/">Ir a Sierra Sur en Línea</a>
        </section>
      } @else if (cita(); as c) {
        <header class="cita-cabeza">
          <p class="cita-negocio">{{ c.negocioNombre }}</p>
          <h1>{{ titulo(c) }}</h1>
          @if (c.situacion === 'ACTIVA' && primerNombre(c.clienteNombre); as nombre) {
            <p class="cita-ayuda">Hola, {{ nombre }}. Estos son los datos de tu cita.</p>
          }
        </header>

        <dl class="cita-caja cita-datos" [class.tachada]="c.situacion === 'CANCELADA'">
          <dt>Cuándo</dt><dd>{{ c.cuando }}</dd>
          @if (c.servicios.length) { <dt>Servicio</dt><dd>{{ c.servicios.join(', ') }}</dd> }
          @if (c.negocioDireccion) { <dt>Dónde</dt><dd>{{ c.negocioDireccion }}</dd> }
          <dt>Folio</dt><dd>{{ c.folio }}</dd>
        </dl>

        @if (aviso(); as a) { <p class="cita-aviso" role="status">{{ a }}</p> }
        @if (error(); as e) { <p class="cita-alerta" role="alert">{{ e }}</p> }

        @if (c.puedeCambiar) {
          @if (cambiando()) {
            <section class="cita-caja cita-cambio" aria-label="Elegir otro horario">
              <h2>Elige tu nuevo horario</h2>
              <app-elegir-horario [slug]="c.negocioSlug" [servicios]="c.bloques" [(seleccion)]="nuevo" />
              <div class="cita-botones">
                <button type="button" class="btn cita-principal grande" (click)="cambiar()" [disabled]="ocupado() || !nuevo()">
                  {{ ocupado() ? 'Guardando…' : nuevo() ? 'Cambiar a ' + nuevo()!.texto : 'Elige día y hora' }}
                </button>
                <button type="button" class="btn secundario" (click)="cambiando.set(false)" [disabled]="ocupado()">Regresar</button>
              </div>
            </section>
          } @else if (cancelando()) {
            <section class="cita-caja cita-centro" aria-label="Cancelar la cita">
              <p>¿Seguro que quieres cancelar tu cita del <strong>{{ c.cuando }}</strong>? El horario quedará libre para alguien más.</p>
              <div class="cita-botones">
                <button type="button" class="btn cita-peligro grande" (click)="cancelar()" [disabled]="ocupado()">
                  {{ ocupado() ? 'Cancelando…' : 'Sí, cancelar mi cita' }}
                </button>
                <button type="button" class="btn secundario" (click)="cancelando.set(false)" [disabled]="ocupado()">No, la conservo</button>
              </div>
            </section>
          } @else {
            <div class="cita-botones cita-acciones">
              @if (c.respuesta !== 'CONFIRMADA' && c.respuesta !== 'CAMBIO') {
                <button type="button" class="btn cita-principal grande" (click)="confirmar()" [disabled]="ocupado()">Confirmo, ahí estaré</button>
              }
              <button type="button" class="btn secundario grande" (click)="cambiando.set(true)" [disabled]="ocupado()">Cambiar horario</button>
              <button type="button" class="cita-enlace" (click)="cancelando.set(true)" [disabled]="ocupado()">Cancelar mi cita</button>
            </div>
          }
        } @else if (c.situacion === 'CANCELADA') {
          <a class="btn cita-principal grande" [routerLink]="['/', c.negocioSlug]">Apartar otra cita</a>
        }

        @if (c.negocioWhatsapp) {
          <a class="btn whatsapp" [href]="whatsapp(c)" target="_blank" rel="noopener">Escribir a {{ c.negocioNombre }} por WhatsApp</a>
        }
      }
    </main>
  `,
  styles: `
    .cita { max-width: 30rem; padding-top: 1.25rem; padding-bottom: 2.5rem; display: grid; gap: 1rem; }
    .cita h1 { margin: 0; font-family: var(--font-display); font-size: 1.6rem; line-height: 1.2; }
    .cita h2 { margin: 0 0 .75rem; font-size: 1.1rem; }
    .cita-cabeza { display: grid; gap: .3rem; }
    .cita-negocio { margin: 0; font-size: .78rem; font-weight: 700; letter-spacing: .08em; text-transform: uppercase; color: var(--tinta-suave); }
    .cita-caja { padding: 1rem; background: var(--superficie); border: 1px solid var(--linea); border-radius: 1rem; }
    .cita-caja p { margin: 0; }
    .cita-ayuda { margin: 0; color: var(--tinta-suave); font-size: .92rem; }
    .cita-datos { margin: 0; display: grid; grid-template-columns: auto 1fr; gap: .55rem 1rem; font-size: .95rem; }
    .cita-datos dt { color: var(--tinta-suave); }
    .cita-datos dd { margin: 0; font-weight: 600; }
    .cita-datos.tachada dd:first-of-type { text-decoration: line-through; color: var(--tinta-suave); }
    .cita-aviso, .cita-alerta { margin: 0; padding: .75rem 1rem; border-radius: .75rem; font-size: .92rem; }
    .cita-aviso { background: color-mix(in srgb, var(--follaje) 14%, var(--superficie)); }
    .cita-alerta { background: color-mix(in srgb, var(--cempasuchil) 20%, var(--superficie)); }
    .cita-botones { display: flex; flex-wrap: wrap; gap: .6rem; margin-top: .75rem; }
    .cita-acciones { margin-top: 0; }
    .cita-principal { background: var(--follaje); color: var(--superficie); }
    .cita-peligro { background: var(--terracota); color: #fff; }
    .cita-principal:disabled, .cita-peligro:disabled { opacity: .6; cursor: default; }
    .cita-enlace { background: none; border: 0; padding: .5rem 0; font: inherit; font-weight: 600; color: var(--tinta-suave); text-decoration: underline; cursor: pointer; }
    .cita-centro { display: grid; gap: .75rem; text-align: center; justify-items: center; }
  `,
})
export class CitaPage implements OnInit {
  readonly token = input.required<string>();
  private readonly http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/citas`;

  protected readonly cita = signal<CitaPublica | null>(null);
  protected readonly cargando = signal(true);
  protected readonly falla = signal<string | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly aviso = signal<string | null>(null);
  protected readonly ocupado = signal(false);
  protected readonly cambiando = signal(false);
  protected readonly cancelando = signal(false);
  protected readonly nuevo = signal<CitaElegida | null>(null);

  protected readonly titulo = titulo;
  protected readonly primerNombre = primerNombre;

  ngOnInit(): void {
    void this.cargar();
  }

  private url(resto = ''): string {
    return `${this.base}/${encodeURIComponent(this.token())}${resto}`;
  }

  private async cargar(): Promise<void> {
    try {
      this.cita.set(await firstValueFrom(this.http.get<CitaPublica>(this.url())));
    } catch (e) {
      this.falla.set(mensajeDeError(e));
    } finally {
      this.cargando.set(false);
    }
  }

  protected confirmar(): Promise<void> {
    return this.hacer(() => this.http.post<CitaPublica>(this.url('/confirmacion'), {}), '¡Gracias! Te esperamos.');
  }

  protected cancelar(): Promise<void> {
    return this.hacer(() => this.http.post<CitaPublica>(this.url('/cancelacion'), {}), 'Listo, tu cita quedó cancelada.');
  }

  protected cambiar(): Promise<void> {
    const n = this.nuevo();
    if (!n) return Promise.resolve();
    return this.hacer(() => this.http.put<CitaPublica>(this.url('/horario'), { fecha: n.fecha, hora: n.hora, empleadoId: n.empleadoId }),
      'Listo, cambiamos tu cita.');
  }

  private async hacer(peticion: () => ReturnType<HttpClient['get']>, exito: string): Promise<void> {
    this.ocupado.set(true);
    this.error.set(null);
    this.aviso.set(null);
    try {
      this.cita.set((await firstValueFrom(peticion())) as CitaPublica);
      this.aviso.set(exito);
      this.cambiando.set(false);
      this.cancelando.set(false);
      this.nuevo.set(null);
    } catch (e) {
      this.error.set(mensajeDeError(e));
    } finally {
      this.ocupado.set(false);
    }
  }

  protected whatsapp(c: CitaPublica): string {
    return enlaceWhatsapp(c.negocioWhatsapp ?? '', `Hola, es sobre mi cita ${c.folio} (${c.cuando}).`);
  }
}
