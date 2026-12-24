import { Component, ElementRef, computed, effect, inject, input, linkedSignal, signal, untracked, viewChild } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { BotonAvisos } from '../cuenta/boton-avisos';
import { ClienteSesionService } from '../cuenta/cliente-sesion';
import { CitaPendiente } from './apartado-en-pagina';
import { CarritoService, LineaCarrito, TEXTOS_AGENDA, bloquesDeCita, totalDe } from './carrito';
import { Negocio, Producto } from './catalogo.model';
import { precioConUnidad } from './contacto';
import { CitaElegida, ElegirHorario } from './elegir-horario';
import { ElegirServicios } from './elegir-servicios';
import { EnviarPedido } from './enviar-pedido';
import { MAXIMO_SIN_AGRUPAR } from './servicios';

/**
 * Apartar una cita en una sola pantalla: a la izquierda los servicios y a la derecha con quién,
 * qué día y a qué hora. Los servicios se guardan en el carrito del negocio, igual que siempre.
 */
@Component({
  selector: 'app-apartar-cita',
  imports: [RouterLink, ElegirHorario, ElegirServicios, BotonAvisos],
  template: `
    @let n = negocio();
    @if (listo(); as l) {
      <section class="hoja listo" role="status">
        <h2>Tu cita quedó apartada</h2>
        @if (l.cita) { <p class="cuando">{{ l.cita }}</p> }
        @if (l.folio) { <p>Folio <strong>{{ l.folio }}</strong></p> }
        <p class="nota">Se abrió WhatsApp con tu cita ya escrita para enviársela a {{ n.nombre }}. {{ nota }}</p>
        <app-boton-avisos />
        <div class="botones">
          <a class="btn-principal" routerLink="/cuenta">Ver mi cita</a>
          <button type="button" class="btn-claro" (click)="otra()">Apartar otra</button>
        </div>
      </section>
    } @else {
      <div class="columnas">
        <section aria-labelledby="t-servicio">
          <h2 id="t-servicio">1. Elige tu servicio</h2>
          @if (agrupa()) {
            <app-elegir-servicios [slug]="n.slug" [servicios]="catalogo()" [categorias]="n.categorias" [categoria]="categoria()"
                                  [elegidos]="elegidos()" (alternar)="alternar($event)" />
          } @else {
            <ng-content />
            <ul class="servicios">
              @for (p of productos(); track p.id) {
                <li [class.elegido]="elegidos().has(p.id)">
                  <button type="button" (click)="alternar(p)" [attr.aria-pressed]="elegidos().has(p.id)">
                    <img [src]="p.imagenUrl" alt="" width="72" height="72" loading="lazy" />
                    <span class="texto">
                      <strong>{{ p.nombre }}</strong>
                      @if (p.descripcion) { <span>{{ p.descripcion }}</span> }
                    </span>
                    <span class="precio">{{ precio(p) }}</span>
                    <span class="marca" aria-hidden="true">{{ elegidos().has(p.id) ? '✓' : '+' }}</span>
                  </button>
                  <a [routerLink]="['/', n.slug, 'producto', p.id]" [attr.aria-label]="'Ver fotos y detalles de ' + p.nombre">Ver detalles</a>
                </li>
              } @empty {
                <li class="vacio">Por ahora no hay servicios en esta categoría.</li>
              }
            </ul>
          }
        </section>

        <section class="hoja horario" aria-labelledby="t-horario" id="apartar" #hoja>
          <h2 id="t-horario">2. Elige tu horario</h2>
          <app-elegir-horario [slug]="n.slug" [servicios]="bloques()" [(seleccion)]="cita" />

          <label class="notas">Notas para el negocio (opcional)
            <textarea rows="2" maxlength="500" [value]="notas()" (input)="notas.set($any($event.target).value)"
                      [placeholder]="negocio().giro?.slug === 'belleza' ? 'Ej. traigo foto del corte que quiero…' : 'Ej. es mi primera visita…'"></textarea>
          </label>

          @if (quitados().length) {
            <p class="aviso" role="status">Quitamos de tu cita lo que ya no se ofrece: {{ quitados().join(', ') }}.</p>
          }

          <div class="resumen">
            @for (l of lineas(); track l.productoId) {
              <p><span>{{ l.nombre }}</span><strong>{{ precio(l) }}</strong>
                <button type="button" class="quitar" (click)="quitar(l)" [attr.aria-label]="'Quitar ' + l.nombre">✕</button></p>
            } @empty {
              <p class="nota">Aún no eliges un servicio.</p>
            }
            @if (lineas().length > 1) { <p class="total"><span>Total aproximado</span><strong>{{ total() }}</strong></p> }
          </div>

          @if (intentado() && faltan().length) { <p class="faltan" role="alert">Para apartar falta: {{ faltan().join(' y ') }}.</p> }
          @if (error(); as e) { <p class="faltan" role="alert">{{ e }}</p> }

          <button type="button" class="btn-principal enviar" [disabled]="enviando()" (click)="apartar()">
            {{ enviando() ? 'Apartando…' : cliente.cliente() ? 'Apartar mi cita' : 'Iniciar sesión y apartar' }}
          </button>
          @if (cliente.cliente(); as c) {
            <p class="nota">A nombre de <strong>{{ c.nombre }}</strong> · {{ c.telefono }}</p>
          } @else {
            <p class="nota">Necesitas una cuenta para que la cita quede a tu nombre. Lo que elegiste se conserva.
              <a routerLink="/cuenta/registro" [queryParams]="{ volver: '/' + n.slug }" (click)="recordar()">Crear cuenta</a></p>
          }
          <p class="nota">{{ nota }}</p>
        </section>
      </div>
      @if (lineas().length && faltaBajar()) {
        <div class="barra" role="region" aria-label="Resumen de tu cita">
          <span><strong>{{ lineas().length }} {{ lineas().length === 1 ? 'servicio' : 'servicios' }}</strong> {{ total() }}</span>
          <button type="button" class="btn-principal" (click)="irAlHorario()">{{ cita() ? 'Revisar mi cita' : 'Elegir horario' }}</button>
        </div>
      }
    }
  `,
  styleUrl: './apartar-cita.scss',
})
export class ApartarCita {
  readonly negocio = input.required<Negocio>();
  /** Los que se ven (según la categoría elegida). */
  readonly productos = input.required<Producto[]>();
  /** Todo lo que ofrece el negocio, para quitar de la cita lo que ya no existe. */
  readonly catalogo = input.required<Producto[]>();
  /** La categoría de la dirección, para abrirla en la lista agrupada. */
  readonly categoria = input<string | undefined>();

  private readonly carrito = inject(CarritoService);
  private readonly pendiente = inject(CitaPendiente);
  private readonly envio = inject(EnviarPedido);
  private readonly router = inject(Router);
  protected readonly cliente = inject(ClienteSesionService);
  private readonly horario = viewChild(ElegirHorario);
  private readonly hoja = viewChild<ElementRef<HTMLElement>>('hoja');
  /** El horario queda más abajo de lo que se ve: sale la barra para llegar a él. */
  protected readonly faltaBajar = signal(false);
  protected readonly agrupa = computed(() => this.catalogo().length > MAXIMO_SIN_AGRUPAR);

  protected readonly nota = TEXTOS_AGENDA.nota;
  protected readonly precio = precioConUnidad;
  protected readonly lineas = this.carrito.de(() => this.negocio().slug);
  protected readonly elegidos = computed(() => new Set(this.lineas().map((l) => l.productoId)));
  protected readonly bloques = computed(() => bloquesDeCita(this.lineas()));
  protected readonly total = computed(() => precioConUnidad({ precio: totalDe(this.lineas()), unidadPrecio: null }));
  protected readonly cita = linkedSignal<string, CitaElegida | null>({
    source: () => this.negocio().slug,
    computation: (slug) => this.pendiente.de(slug),
  });
  /** Cambia solo si el cliente elige otro horario (no al volver a cargar los libres). */
  private readonly claveCita = computed(() => {
    const c = this.cita();
    return c ? `${c.fecha} ${c.hora} ${c.empleadoId}` : '';
  });
  protected readonly quitados = signal<string[]>([]);
  protected readonly notas = signal('');
  protected readonly faltan = computed(() => [
    ...(this.lineas().length ? [] : ['elegir un servicio']),
    ...(this.cita() ? [] : ['elegir el horario']),
  ]);
  protected readonly intentado = signal(false);
  protected readonly enviando = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly listo = signal<{ folio: string | null; cita: string | null } | null>(null);

  constructor() {
    effect((alLimpiar) => {
      const hoja = this.hoja()?.nativeElement;
      if (!hoja || typeof IntersectionObserver === 'undefined') {
        this.faltaBajar.set(false);
        return;
      }
      const o = new IntersectionObserver(([e]) => this.faltaBajar.set(!e.isIntersecting && e.boundingClientRect.top > 0),
        // No basta con que asome: cuenta como a la vista cuando pasa del tercio de abajo.
        { rootMargin: '0px 0px -33% 0px' });
      o.observe(hoja);
      alLimpiar(() => o.disconnect());
    });
    // En cuanto cambia algo, el aviso de error anterior ya no aplica.
    effect(() => {
      if (this.claveCita()) this.error.set(null);
    });
    effect(() => {
      const catalogo = this.catalogo();
      const quitados = untracked(() => this.carrito.ponerAlDia(this.negocio().slug, catalogo));
      if (quitados.length) this.quitados.set(quitados);
    });
  }

  protected alternar(p: Producto): void {
    const slug = this.negocio().slug;
    if (this.elegidos().has(p.id)) this.carrito.quitar(slug, p.id);
    else this.carrito.agregar(slug, p, 1, 'CITA');
  }

  protected irAlHorario(): void {
    const suave = !matchMedia('(prefers-reduced-motion: reduce)').matches;
    this.hoja()?.nativeElement.scrollIntoView({ behavior: suave ? 'smooth' : 'auto', block: 'start' });
  }

  protected quitar(l: LineaCarrito): void {
    this.carrito.quitar(this.negocio().slug, l.productoId);
  }

  /** Guarda el horario para cuando regrese de iniciar sesión o crear su cuenta. */
  protected recordar(): void {
    this.pendiente.guardar(this.negocio().slug, this.cita());
  }

  protected otra(): void {
    this.listo.set(null);
    this.cita.set(null);
    this.notas.set('');
    this.intentado.set(false);
  }

  protected async apartar(): Promise<void> {
    if (this.enviando()) return;
    this.intentado.set(true);
    this.error.set(null);
    if (this.faltan().length) return;
    const n = this.negocio();
    const cita = this.cita()!;
    if (!this.cliente.activa()) {
      this.recordar();
      void this.router.navigate(['/cuenta/entrar'], { queryParams: { volver: `/${n.slug}`, pedido: 1 } });
      return;
    }
    const c = this.cliente.cliente()!;
    this.enviando.set(true);
    const r = await this.envio.enviar({
      negocio: n,
      modo: 'CITA',
      lineas: this.lineas(),
      datos: { entrega: 'RECOGER', entregar: '', cuando: cita.texto, notas: this.notas() },
      cliente: { nombre: c.nombre, telefono: c.telefono },
      conAgenda: true,
      cita,
    });
    this.enviando.set(false);
    this.pendiente.guardar(n.slug, null);
    if (r.tipo === 'rechazado') {
      // Alguien más ganó el horario: se vuelven a pedir los libres y se conserva el aviso.
      this.horario()?.recargar();
      this.intentado.set(false);
      this.error.set(r.error);
    } else if (r.tipo === 'listo') {
      this.listo.set({ folio: r.folio, cita: r.cita });
    }
  }
}
