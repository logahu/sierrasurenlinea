import { RouterLink } from '@angular/router';
import { Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { MapaUbicacion } from '../../mapa/mapa-ubicacion';
import { enlaceComoLlegar, puntoDe } from '../../mapa/ubicacion';
import { toSignal } from '@angular/core/rxjs-interop';
import { Pedido } from '../admin.model';
import { mensajeDeError } from '../autorizacion';
import { OpcionRepartidor, PedidosService, hace, llevaRepartidor, nombreEstado, siguientePaso, sonar } from '../pedidos';
import { SesionService } from '../sesion';
import { Dialogo } from '../../compartido/dialogo';

const CADA_MS = 15000;

/**
 * Pedidos en tiempo real: se actualiza solo cada 15 segundos (y al volver a la app),
 * suena cuando llega uno nuevo y, con las notificaciones activadas, avisa aunque el
 * celular esté bloqueado.
 */
@Component({
  selector: 'app-pedidos-page',
  imports: [MapaUbicacion, RouterLink],
  styles: `
    .campo-asignar { display: grid; gap: .35rem; max-width: 24rem; margin: .6rem 0; font-weight: 600; }
    .campo-asignar select { font: inherit; padding: .55rem .7rem; border: 1px solid var(--linea); border-radius: .7rem; background: var(--fondo); color: inherit; }
    .campo-asignar p { margin: 0; font-weight: 400; }
  `,
  template: `
    <header class="panel-titulo">
      <h1>Pedidos</h1>
      <p class="ayuda">
        @if (cargando() && !pedidos().length) { Cargando… }
        @else { {{ activos() ? 'En curso' : 'Terminados' }} · se actualiza solo · {{ actualizado() }} }
      </p>
    </header>

    @if (avisoPush(); as a) {
      <div class="aviso-push" role="note">
        <span>{{ a }}</span>
        @if (bloqueadas()) {
          <ol class="pasos-permiso">
            <li>Toca el ícono a la izquierda de la dirección (candado o ajustes) y entra a <strong>Permisos</strong>.
              Si usas la app instalada: Ajustes del teléfono → Apps → <strong>Sierra Sur Pedidos</strong>.</li>
            <li>En <strong>Notificaciones</strong>, elige <strong>Permitir</strong>.</li>
            <li>Regresa aquí y toca el botón de abajo.</li>
          </ol>
          <button type="button" class="btn primario" (click)="reintentar()" [disabled]="activando()">
            Ya las permití, activar
          </button>
        } @else if (puedeActivar()) {
          <button type="button" class="btn primario" (click)="activar()" [disabled]="activando()">
            {{ activando() ? 'Activando…' : '🔔 Activar notificaciones' }}
          </button>
        }
      </div>
    }
    @if (error(); as e) { <p class="error" role="alert">{{ e }}</p> }

    <div class="chips" role="group" aria-label="Ver">
      <button type="button" [class.activo]="activos()" (click)="ver(true)">En curso</button>
      <button type="button" [class.activo]="!activos()" (click)="ver(false)">Terminados</button>
    </div>

    <ul class="lista pedidos">
      @for (p of pedidos(); track p.id) {
        <li class="pedido" [attr.data-estado]="p.estado">
          <div class="pedido-cabeza">
            @if (p.prueba) { <span class="etiqueta-prueba" title="Pedido de un probador: no cuenta en el tablero">🧪 PRUEBA</span> }
            <span class="estado-pedido">{{ nombreEstado(p) }}</span>
            <strong>{{ p.tipo }}</strong>
            <span class="ayuda">{{ p.folio }} · {{ hace(p.creado) }}</span>
          </div>
          <p class="pedido-cliente">
            <strong>{{ p.clienteNombre }}</strong> · {{ p.entregar }}
            @if (p.colonia) {
              <span> · {{ p.colonia }}</span>
              @if (p.coloniaOtra) { <a class="colonia-nueva" routerLink="/admin/colonias" title="El cliente la escribió; revísala en Colonias">📍 nueva</a> }
            }
            @if (p.zona) { <span class="ayuda"> · {{ p.zona }}</span> }
            @if (p.totalEstimado !== null) { <span class="ayuda"> · aprox. {{ pesos(p.totalEstimado) }}</span> }
          </p>
          @if (p.cuando) { <p class="pedido-cuando">🗓️ {{ p.cuando }}@if (p.entrega === 'RECOGER' && p.modo !== 'CITA') { · pasa a recogerlo } </p> }
          @if (p.lineas.length) {
            <ul class="pedido-lineas">
              @for (l of p.lineas; track $index) {
                @if (l.persona && l.persona !== p.lineas[$index - 1]?.persona && hayPersonas(p)) {
                  <li class="linea-persona">Para {{ l.persona }} · {{ pesos(subtotalDe(p, l.persona)) }}</li>
                }
                <li>
                  <span>
                    {{ l.cantidad }} × {{ l.nombre }}
                    @if (l.detalle) { <small class="linea-detalle">{{ l.detalle }}</small> }
                    @if (l.nota) { <small class="linea-detalle">📝 {{ l.nota }}</small> }
                  </span>
                  <span>{{ pesos(l.subtotal) }}</span>
                </li>
              }
            </ul>
          }
          @if (p.notas) { <p class="pedido-notas">📝 {{ p.notas }}</p> }
          @if (puntoDe(p.lat, p.lng); as punto) {
            <p class="pedido-mapa">
              📍 <a [href]="comoLlegar(punto)" target="_blank" rel="noopener"><strong>Cómo llegar</strong></a>
              · <button type="button" class="enlace" (click)="alternarMapa(p.id)">{{ mapaAbierto() === p.id ? 'Ocultar mapa' : 'Ver mapa' }}</button>
            </p>
            @if (mapaAbierto() === p.id) { <app-mapa-ubicacion [punto]="punto" [soloLectura]="true" /> }
          }
          @if (!esDeUnNegocio()) { <p class="ayuda">{{ p.negocioNombre }}</p> }
          @if (p.repartidorNombre) { <p class="ayuda">🛵 {{ p.repartidorNombre }}</p> }
          @if (asignando() === p.id) {
            <div class="campo-asignar">
              @if (opciones(); as lista) {
                <label [attr.for]="'rep-' + p.id">¿Quién lo lleva?</label>
                <select [id]="'rep-' + p.id" (change)="asignar(p, $any($event.target).value)" [disabled]="ocupado() === p.id">
                  <option value="" disabled selected>Elige un repartidor</option>
                  @for (r of lista; track r.id) {
                    @if (r.id !== p.repartidorId) { <option [value]="r.id">{{ r.nombre }}{{ r.general ? ' (general)' : '' }}</option> }
                  }
                  @if (p.repartidorId && p.estado === 'ACEPTADO') { <option value="libre">Dejarlo libre para otro</option> }
                </select>
                @if (!lista.length) { <p class="ayuda">Este negocio no tiene repartidores activos. Dalos de alta en Usuarios.</p> }
                @else if (p.estado === 'NUEVO') { <p class="ayuda">Al asignarlo, el pedido queda aceptado.</p> }
              } @else { <p class="ayuda">Cargando repartidores…</p> }
            </div>
          }

          <!-- En los encargos WhatsApp es opcional: qué piden, dónde se recoge y quién paga solo está aquí. -->
          <details [open]="activos() && ['MANDADO', 'VIAJE', 'COMIDA'].includes(p.modo)">
            <summary>Ver el pedido completo</summary>
            <pre class="mensaje-pedido">{{ p.mensaje }}</pre>
          </details>

          <div class="acciones-fila">
            @if (siguiente(p); as s) {
              <button type="button" class="btn primario" (click)="mover(p, s.estado)" [disabled]="ocupado() === p.id">{{ s.texto }}</button>
            }
            @if (!sesion.esRepartidor() && llevaRepartidor(p)) {
              <button type="button" class="btn secundario" (click)="elegirRepartidor(p)" [attr.aria-expanded]="asignando() === p.id">
                {{ asignando() === p.id ? 'Cerrar' : p.repartidorId ? 'Cambiar repartidor' : 'Asignar repartidor' }}</button>
            }
            <a class="btn secundario" [href]="'tel:' + p.clienteTelefono">📞 Llamar</a>
            <a class="btn secundario" [href]="whatsapp(p)" target="_blank" rel="noopener">💬 WhatsApp</a>
            @if (!sesion.esRepartidor() && (p.estado === 'NUEVO' || p.estado === 'ACEPTADO' || p.estado === 'EN_CAMINO')) {
              <button type="button" class="btn secundario peligro" (click)="cancelar(p)" [disabled]="ocupado() === p.id">Cancelar</button>
            }
          </div>
        </li>
      } @empty {
        @if (!cargando()) {
          <li class="ayuda vacio">{{ activos() ? 'No hay pedidos en curso. Te avisamos cuando llegue uno.' : 'Todavía no hay pedidos terminados.' }}</li>
        }
      }
    </ul>
  `,
})
export class PedidosPage {
  private readonly dialogo = inject(Dialogo);
  protected readonly sesion = inject(SesionService);
  private readonly servicio = inject(PedidosService);
  protected readonly nombreEstado = nombreEstado;
  protected readonly hace = hace;
  protected readonly siguiente = siguientePaso;
  protected readonly puntoDe = puntoDe;
  protected readonly comoLlegar = enlaceComoLlegar;
  /** Pedido cuyo mapa está abierto (uno a la vez). */
  protected readonly mapaAbierto = signal<number | null>(null);

  /** Más de una persona en el pedido de comida. */
  protected hayPersonas(p: Pedido): boolean {
    return new Set(p.lineas.map((l) => l.persona ?? '')).size > 1;
  }

  protected subtotalDe(p: Pedido, persona: string): number {
    return p.lineas.filter((l) => l.persona === persona).reduce((s, l) => s + l.subtotal, 0);
  }

  protected alternarMapa(id: number): void {
    this.mapaAbierto.set(this.mapaAbierto() === id ? null : id);
  }
  /** Encargados y repartidores de un solo negocio no necesitan ver de qué negocio es cada pedido. */
  protected readonly esDeUnNegocio = computed(() => !!this.sesion.usuario()?.negocioSlug);

  protected readonly pedidos = signal<Pedido[]>([]);
  protected readonly activos = signal(true);
  protected readonly cargando = signal(true);
  protected readonly ocupado = signal<number | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly activando = signal(false);
  protected readonly actualizado = signal('');
  private conocidos: Set<number> | null = null;

  private readonly suscripcion = toSignal(this.servicio.suscrito(), { initialValue: null });
  /** Permiso del navegador; se vuelve a leer al regresar de los ajustes. */
  protected readonly permiso = signal(this.servicio.permiso);
  protected readonly bloqueadas = computed(() => this.permiso() === 'denied');
  protected readonly puedeActivar = computed(() => this.servicio.pushDisponible && !this.bloqueadas());
  protected readonly avisoPush = computed(() => {
    if (this.suscripcion()) return null;
    if (!this.servicio.pushDisponible) {
      return 'Para recibir avisos con el celular bloqueado, instala la app del panel (menú del navegador → "Instalar app" o "Agregar a pantalla de inicio").';
    }
    if (this.bloqueadas()) {
      return 'Las notificaciones están bloqueadas para este sitio. Sigue estos pasos para permitirlas:';
    }
    return 'Activa las notificaciones para enterarte de cada pedido aunque tengas el celular bloqueado.';
  });

  constructor() {
    this.cargar();
    const intervalo = setInterval(() => document.visibilityState === 'visible' && this.cargar(), CADA_MS);
    // Al volver (p. ej. de los ajustes del navegador) se recargan los pedidos y se revisa el permiso.
    const alVolver = () => {
      this.permiso.set(this.servicio.permiso);
      if (document.visibilityState === 'visible') this.cargar();
    };
    document.addEventListener('visibilitychange', alVolver);
    inject(DestroyRef).onDestroy(() => {
      clearInterval(intervalo);
      document.removeEventListener('visibilitychange', alVolver);
    });
  }

  protected ver(activos: boolean): void {
    this.activos.set(activos);
    this.cargando.set(true);
    this.pedidos.set([]);
    this.cargar();
  }

  private cargar(): void {
    const activos = this.activos();
    this.servicio.listar(activos).subscribe({
      next: (lista) => {
        if (activos !== this.activos()) return;
        if (activos) {
          const nuevos = lista.filter((p) => p.estado === 'NUEVO');
          if (this.conocidos && nuevos.some((p) => !this.conocidos!.has(p.id))) sonar();
          this.conocidos = new Set(lista.map((p) => p.id));
          this.servicio.nuevos.set(nuevos.length);
        }
        this.pedidos.set(lista);
        this.cargando.set(false);
        this.error.set(null);
        this.actualizado.set(new Date().toLocaleTimeString('es-MX', { hour: '2-digit', minute: '2-digit' }));
      },
      error: (e) => {
        this.cargando.set(false);
        this.error.set(mensajeDeError(e));
      },
    });
  }

  protected mover(p: Pedido, estado: Pedido['estado']): void {
    this.ocupado.set(p.id);
    this.servicio.cambiarEstado(p.id, estado).subscribe({
      next: () => {
        this.ocupado.set(null);
        this.cargar();
      },
      error: (e) => {
        this.ocupado.set(null);
        this.error.set(mensajeDeError(e));
        this.cargar();
      },
    });
  }

  protected readonly llevaRepartidor = llevaRepartidor;
  /** Pedido al que se le está eligiendo repartidor (uno a la vez) y sus opciones. */
  protected readonly asignando = signal<number | null>(null);
  protected readonly opciones = signal<OpcionRepartidor[] | null>(null);

  protected elegirRepartidor(p: Pedido): void {
    if (this.asignando() === p.id) {
      this.asignando.set(null);
      return;
    }
    this.asignando.set(p.id);
    this.opciones.set(null);
    this.servicio.repartidores(p.id).subscribe({
      next: (r) => this.asignando() === p.id && this.opciones.set(r),
      error: (e) => {
        this.asignando.set(null);
        this.error.set(mensajeDeError(e));
      },
    });
  }

  protected asignar(p: Pedido, valor: string): void {
    this.ocupado.set(p.id);
    const fin = (error: string | null) => {
      this.ocupado.set(null);
      this.asignando.set(null);
      this.error.set(error);
    };
    this.servicio.asignar(p.id, valor === 'libre' ? null : Number(valor)).subscribe({
      next: () => {
        fin(null);
        this.cargar();
      },
      error: (e) => fin(mensajeDeError(e)),
    });
  }

  protected async cancelar(p: Pedido): Promise<void> {
    if (await this.dialogo.confirmar(`Pedido ${p.folio} de ${p.clienteNombre}.`,
      { titulo: '¿Cancelar el pedido?', aceptar: 'Cancelar pedido', cancelar: 'No, regresar', peligro: true })) this.mover(p, 'CANCELADO');
  }

  protected async activar(): Promise<void> {
    this.activando.set(true);
    this.error.set(null);
    try {
      await this.servicio.activarNotificaciones();
    } catch (e) {
      this.permiso.set(this.servicio.permiso);
      // Si las bloqueó, se muestran los pasos en lugar del error del navegador (en inglés).
      if (!this.bloqueadas()) {
        this.error.set(
          e instanceof Error
            ? 'No se pudieron activar las notificaciones. Revisa tu conexión e inténtalo de nuevo.'
            : mensajeDeError(e),
        );
      }
    } finally {
      this.permiso.set(this.servicio.permiso);
      this.activando.set(false);
    }
  }

  /** Después de cambiar el permiso en los ajustes. */
  protected reintentar(): void {
    this.permiso.set(this.servicio.permiso);
    if (this.bloqueadas()) {
      this.error.set('Todavía aparecen bloqueadas. Revisa el paso 2 y recarga la página.');
      return;
    }
    void this.activar();
  }

  protected whatsapp(p: Pedido): string {
    return `https://wa.me/52${p.clienteTelefono}?text=${encodeURIComponent(`Hola ${p.clienteNombre}, te escribimos de ${p.negocioNombre} por tu pedido ${p.folio}.`)}`;
  }

  protected pesos(n: number): string {
    return new Intl.NumberFormat('es-MX', { style: 'currency', currency: 'MXN', maximumFractionDigits: 0 }).format(n);
  }
}
