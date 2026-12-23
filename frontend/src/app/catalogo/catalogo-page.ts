import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, computed, effect, inject, input, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { Title } from '@angular/platform-browser';
import { DatosEstructurados } from './datos-estructurados';
import { NgTemplateOutlet } from '@angular/common';
import { RouterLink } from '@angular/router';
import { PAGINAS_CON_APARTADO, apartaEnPagina } from './apartado-en-pagina';
import { ApartarCita } from './apartar-cita';
import { PortadaNegocio } from './portada-negocio';
import { CatalogoService } from './catalogo.service';
import { soloEnWeb } from '../modo-app';
import { ContactoNegocio } from './contacto-negocio';
import { EncargoForm } from './encargo-form';
import { BarraCarrito } from './barra-carrito';
import { CarritoService, modoDe, textosDe } from './carrito';
import { Producto } from './catalogo.model';
import { esCotizacion, precioCotizacion, precioConUnidad } from './contacto';
import { direccionCorta, horarioCorto } from './ubicacion-negocio';
import { acentoLegible } from '../color';
import { AvisoLealtad } from '../lealtad/aviso-lealtad';
import { PedirTaxi } from './pedir-taxi';
import { esTaxi } from './taxi';
import { AppsTaxi } from './apps-taxi';
import { CotizarWhatsapp } from './cotizar-whatsapp';
import { VideoPresentacion } from './video-presentacion';
import { VideosProceso } from './videos-proceso';
import { VideosInstagram } from './videos-instagram';
import { CarruselFotos } from './carrusel-fotos';

/** Catálogo de un negocio: /turamohoy, /inflables?categoria=brincolines, etc. */
@Component({
  selector: 'app-catalogo-page',
  providers: [DatosEstructurados],
  imports: [NgTemplateOutlet, RouterLink, ApartarCita, PortadaNegocio, ContactoNegocio, EncargoForm, BarraCarrito, AvisoLealtad, PedirTaxi, CotizarWhatsapp, VideoPresentacion, VideosProceso, VideosInstagram, CarruselFotos, AppsTaxi],
  templateUrl: './catalogo-page.html',
  styleUrl: './catalogo-page.scss',
  host: {
    '[style.--acento]': 'acento()',
    // Cada negocio tiene su propio tema visual (src/temas/).
    '[attr.data-tema]': 'negocio.value()?.slug',
  },
})
export class CatalogoPage {
  protected readonly esTaxi = esTaxi;
  /** Portada nueva y apartado de cita en la misma página. */
  protected readonly aparta = computed(() => apartaEnPagina(this.negocio.value()));
  /** Color del negocio, oscurecido si es muy claro para botones con texto blanco. */
  protected readonly acento = computed(() => acentoLegible(this.negocio.value()?.colorPrimario));

  protected readonly direccionCorta = direccionCorta;
  protected readonly horarioCorto = horarioCorto;

  /** «Ver ubicación ↓»: baja a «Datos del negocio» sin cambiar la dirección de la página. */
  protected irADatos(e: Event): void {
    e.preventDefault();
    document.getElementById('datos-negocio')?.scrollIntoView({ behavior: 'smooth', block: 'start' });
  }

  private readonly api = inject(CatalogoService);
  private readonly title = inject(Title);
  private readonly datosEstructurados = inject(DatosEstructurados);

  /** Parámetro de ruta :negocio (withComponentInputBinding). */
  readonly slug = input.required<string>({ alias: 'negocio' });
  /** Query param ?categoria=... */
  readonly categoria = input<string | undefined>();

  readonly negocio = rxResource({
    params: () => this.slug(),
    stream: ({ params }) => this.api.negocio(params),
  });

  /** Dentro de la app, los negocios "solo web" muestran un aviso en lugar del catálogo. */
  protected readonly soloWeb = computed(() => soloEnWeb(this.negocio.value()));

  readonly productos = rxResource({
    // Con apartado en la página se pide todo y la categoría se filtra aquí: hace falta el catálogo completo.
    params: () => ({ negocio: this.slug(), categoria: this.slug() in PAGINAS_CON_APARTADO ? null : (this.categoria() ?? null) }),
    stream: ({ params }) => this.api.productos(params.negocio, params.categoria),
  });

  /** Los productos que se ven, según la categoría elegida. */
  protected readonly visibles = computed(() => {
    const todos = this.productos.hasValue() ? (this.productos.value() ?? []) : [];
    const c = this.categoria();
    return c ? todos.filter((p) => p.categoriaSlug === c) : todos;
  });

  readonly noExiste = computed(() => {
    const err = this.negocio.error();
    return err instanceof HttpErrorResponse && err.status === 404;
  });

  readonly titulo = computed(() => {
    const slug = this.categoria();
    if (!slug) return this.cotiza() ? 'Nuestros trabajos' : this.negocio.value()?.modoPedido === 'INFORMES' ? 'Lo que ofrecemos' : 'Todo el catálogo';
    return this.negocio.value()?.categorias.find((c) => c.slug === slug)?.nombre ?? 'Catálogo';
  });

  protected readonly precio = precioConUnidad;
  protected readonly precioCotizacion = precioCotizacion;
  /** Negocio de cotización (tapicería): trabajos con fotos y precio por WhatsApp, sin carrito. */
  protected readonly cotiza = computed(() => esCotizacion(this.negocio.value()));

  // --- Carrito ---------------------------------------------------------------------
  private readonly carrito = inject(CarritoService);
  protected readonly modo = computed(() => modoDe(this.negocio.value()));
  protected readonly textos = computed(() => (this.modo() ? textosDe(this.negocio.value()) : null));
  /** Último producto agregado desde la tarjeta (muestra la palomita un momento). */
  protected readonly recien = signal<number | null>(null);
  private temporizador?: ReturnType<typeof setTimeout>;

  protected agregar(p: Producto): void {
    const m = this.modo();
    if (!m) return;
    this.carrito.agregar(p.negocioSlug, p, 1, m);
    this.recien.set(p.id);
    clearTimeout(this.temporizador);
    this.temporizador = setTimeout(() => this.recien.set(null), 1500);
  }

  constructor() {
    inject(DestroyRef).onDestroy(() => clearTimeout(this.temporizador));
    effect(() => {
      const n = this.negocio.value();
      this.title.setTitle(n ? `${n.nombre} | Sierra Sur en Línea` : 'Sierra Sur en Línea');
    });
    effect(() => this.datosEstructurados.poner(this.negocio.hasValue() ? this.negocio.value() : null));
  }

  reintentar(): void {
    this.negocio.reload();
    this.productos.reload();
  }
}
