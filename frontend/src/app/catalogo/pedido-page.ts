import { ControlColonia, OTRA } from '../colonias/elegir-colonia';
import { CitaElegida, ElegirHorario } from './elegir-horario';
import { Component, computed, effect, inject, input, signal, untracked, viewChild } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { Title } from '@angular/platform-browser';
import { Router, RouterLink } from '@angular/router';
import { ClienteSesionService } from '../cuenta/cliente-sesion';
import { BotonAvisos } from '../cuenta/boton-avisos';
import { MapaUbicacion } from '../mapa/mapa-ubicacion';
import { Punto, puntoDe } from '../mapa/ubicacion';
import { soloEnWeb } from '../modo-app';
import { EnviarPedido } from './enviar-pedido';
import { valorDe } from '../compartido/valor-de';
import { CatalogoService } from './catalogo.service';
import { ModoPedido } from './catalogo.model';
import {
  CarritoService, DatosPedido, Entrega, LineaCarrito, TEXTOS_PEDIDO, bloquesDeCita, textosDe, faltantesPedido, modoDe,
  piezasDe, textoCuando, textoPiezas, totalDe,
} from './carrito';
import { precioConUnidad } from './contacto';
import { acentoLegible } from '../color';

interface Enviado {
  folio: string | null;
  modo: ModoPedido;
  /** Texto de la cita apartada (agenda). */
  cita?: string | null;
}

/**
 * Confirmar el pedido de un negocio: /turamohoy/pedido. Igual para todos los negocios que
 * venden o rentan; cambian los textos y lo que se pregunta (domicilio, fecha del evento,
 * día de la visita). Se registra en el sistema y se abre WhatsApp con el folio.
 */
@Component({
  selector: 'app-pedido-page',
  imports: [RouterLink, BotonAvisos, MapaUbicacion, ElegirHorario],
  templateUrl: './pedido-page.html',
  styleUrl: './pedido-page.scss',
  host: {
    '[style.--acento]': 'acento()',
    '[attr.data-tema]': 'ficha()?.slug',
  },
})
export class PedidoPage {
  /** Color del negocio, oscurecido si es muy claro para botones con texto blanco. */
  protected readonly acento = computed(() => acentoLegible(this.ficha()?.colorPrimario));

  readonly slug = input.required<string>({ alias: 'negocio' });

  private readonly api = inject(CatalogoService);
  private readonly carrito = inject(CarritoService);
  private readonly envio = inject(EnviarPedido);
  private readonly router = inject(Router);
  protected readonly cliente = inject(ClienteSesionService);

  protected readonly negocio = rxResource({ params: () => this.slug(), stream: ({ params }) => this.api.negocio(params) });
  /** Los datos del negocio, o nada si aún no llegan o fallaron. */
  protected readonly ficha = computed(() => valorDe(this.negocio));
  protected readonly noExiste = computed(() => (this.negocio.error() as { status?: number } | undefined)?.status === 404);
  protected readonly soloWeb = computed(() => soloEnWeb(this.ficha()));
  protected readonly modo = computed(() => modoDe(this.ficha()));
  protected readonly textos = computed(() => textosDe(this.ficha()) ?? TEXTOS_PEDIDO.COMPRA);

  protected readonly lineas = this.carrito.de(() => this.slug());
  protected readonly total = computed(() => totalDe(this.lineas()));
  /** Bloques de la agenda que ocupa la cita (cada servicio dice cuántos). */
  protected readonly bloquesCita = computed(() => bloquesDeCita(this.lineas()));
  protected readonly cuantos = computed(() => {
    const m = this.modo() ?? 'COMPRA';
    return textoPiezas(this.textos(), m === 'CITA' ? this.lineas().length : piezasDe(this.lineas()));
  });
  protected readonly precio = precioConUnidad;
  protected readonly pesos = (n: number) => precioConUnidad({ precio: n, unidadPrecio: null });
  protected readonly hoy = new Date().toISOString().slice(0, 10);

  // --- Datos de entrega ---------------------------------------------------------------
  protected readonly entrega = signal<Entrega>('DOMICILIO');
  protected readonly entregar = signal('');
  protected readonly programado = signal(false);
  protected readonly fecha = signal('');
  protected readonly hora = signal('');
  protected readonly notas = signal('');
  /** Punto de entrega en el mapa (se llena con la ubicación habitual de la cuenta). */
  protected readonly punto = signal<Punto | null>(null);
  protected readonly mayorDeEdad = signal(false);
  /** Colonia o comunidad (combo con «Otra»). */
  protected readonly col = new ControlColonia();
  protected readonly otra = OTRA;

  /** Citas con horarios libres: se elige con quién, día y hora. */
  protected readonly conAgenda = computed(() => this.modo() === 'CITA' && !!this.ficha()?.agendaActiva);
  protected readonly cita = signal<CitaElegida | null>(null);
  private readonly horario = viewChild(ElegirHorario);

  protected readonly datos = computed<DatosPedido>(() => ({
    entrega: this.modo() === 'COMPRA' ? this.entrega() : this.modo() === 'CITA' ? 'RECOGER' : 'DOMICILIO',
    entregar: this.entregar(),
    cuando: this.conAgenda()
      ? (this.cita()?.texto ?? '')
      : textoCuando(this.modo() ?? 'COMPRA', this.programado(), this.fecha(), this.hora()),
    notas: this.notas(),
    punto: this.punto(),
    colonia: this.col.seleccion()?.nombre ?? null,
  }));
  protected readonly faltan = computed(() => {
    let f = faltantesPedido(this.modo() ?? 'COMPRA', this.lineas(), this.datos(), !!this.ficha()?.soloMayoresEdad, this.mayorDeEdad(), this.textos());
    if (this.conAgenda()) f = [...f.filter((x) => x !== 'el día de tu visita'), ...(this.cita() ? [] : ['el horario de tu cita'])];
    return this.datos().entrega === 'DOMICILIO' && this.col.falta() ? ['la colonia', ...f] : f;
  });
  protected readonly intentado = signal(false);
  protected readonly enviando = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly enviado = signal<Enviado | null>(null);

  constructor() {
    const titulo = inject(Title);
    effect(() => {
      const n = this.ficha();
      titulo.setTitle(n ? `${(textosDe(n) ?? TEXTOS_PEDIDO.COMPRA).titulo} · ${n.nombre}` : 'Sierra Sur en Línea');
    });
    // La dirección de la cuenta se llena sola (sin pisar lo que ya escribió).
    effect(() => {
      const c = this.cliente.cliente();
      if (c?.direccion && !untracked(this.entregar).trim()) this.entregar.set(c.direccion);
      const habitual = puntoDe(c?.lat, c?.lng);
      if (habitual && !untracked(this.punto)) this.punto.set(habitual);
    });
    // Encarguitos tiene su propio formulario.
    effect(() => {
      const n = this.ficha();
      if (n && !modoDe(n)) void this.router.navigate(['/', n.slug]);
    });
  }

  protected texto(e: Event): string {
    return (e.target as HTMLInputElement).value;
  }

  protected cambiar(l: LineaCarrito, paso: number): void {
    this.carrito.cambiarCantidad(this.slug(), l.productoId, l.cantidad + paso);
  }

  protected quitar(l: LineaCarrito): void {
    this.carrito.quitar(this.slug(), l.productoId);
  }

  protected falta(...que: string[]): boolean {
    return this.intentado() && que.some((q) => this.faltan().includes(q));
  }

  /** Registra el pedido y abre WhatsApp (ver EnviarPedido). */
  protected async enviar(): Promise<void> {
    const n = this.ficha();
    const modo = this.modo();
    if (!n || !modo || this.enviando()) return;
    if (!this.cliente.activa()) {
      void this.router.navigate(['/cuenta/entrar'], { queryParams: { volver: `/${n.slug}/pedido`, pedido: 1 } });
      return;
    }
    this.intentado.set(true);
    this.error.set(null);
    if (this.faltan().length) return;

    const c = this.cliente.cliente()!;
    this.enviando.set(true);
    const r = await this.envio.enviar({
      negocio: n,
      modo,
      lineas: this.lineas(),
      datos: this.datos(),
      cliente: { nombre: c.nombre, telefono: c.telefono },
      colonia: this.col.datos(),
      mayorDeEdad: this.mayorDeEdad(),
      conAgenda: this.conAgenda(),
      cita: this.cita(),
    });
    this.enviando.set(false);
    if (r.tipo === 'rechazado') {
      this.error.set(r.error);
      if (this.conAgenda()) this.horario()?.recargar();
    } else if (r.tipo === 'listo') {
      this.enviado.set({ folio: r.folio, modo, cita: r.cita });
    }
  }
}
