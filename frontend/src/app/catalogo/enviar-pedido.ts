import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Router } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { environment } from '../../environments/environment';
import { mensajeDeError } from '../admin/autorizacion';
import { UltimoPedido } from '../cuenta/ultimo-pedido';
import { CarritoService, DatosPedido, LineaCarrito, armarMensajeCarrito } from './carrito';
import { ModoPedido, Negocio } from './catalogo.model';
import { enlaceWhatsapp } from './contacto';
import { CitaElegida } from './elegir-horario';

export interface SolicitudPedido {
  negocio: Negocio;
  modo: ModoPedido;
  lineas: LineaCarrito[];
  datos: DatosPedido;
  cliente: { nombre: string; telefono: string };
  /** Colonia de entrega como la pide el servidor (solo a domicilio). */
  colonia?: object;
  mayorDeEdad?: boolean;
  /** El negocio aparta horario en línea. */
  conAgenda: boolean;
  cita: CitaElegida | null;
}

export type ResultadoPedido =
  | { tipo: 'rechazado'; error: string }
  /** Pide anticipo: ya se abrió la página de pago. */
  | { tipo: 'por-pagar' }
  | { tipo: 'listo'; folio: string | null; cita: string | null };

/**
 * Registra un pedido o una cita (panel y avisos) y abre WhatsApp con el folio. Lo usan la página
 * del pedido y la de apartar cita.
 */
@Injectable({ providedIn: 'root' })
export class EnviarPedido {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);
  private readonly carrito = inject(CarritoService);
  private readonly ultimoPedido = inject(UltimoPedido);

  /**
   * Hay que llamarlo desde el clic. Si el servidor tarda (Render dormido), WhatsApp se abre sin
   * folio y el registro termina después; con agenda se espera la respuesta.
   */
  async enviar(s: SolicitudPedido): Promise<ResultadoPedido> {
    const { negocio: n, modo, lineas, datos, cliente, conAgenda, cita } = s;
    const aDomicilio = datos.entrega === 'DOMICILIO';
    const cuerpo = {
      negocio: n.slug,
      lineas: lineas.map((l) => ({ productoId: l.productoId, cantidad: l.cantidad })),
      entrega: datos.entrega,
      entregar: aDomicilio ? datos.entregar.trim() : null,
      ...(aDomicilio && s.colonia ? s.colonia : { colonia: null, coloniaOtra: false }),
      cuando: datos.cuando,
      notas: datos.notas.trim() || null,
      mayorDeEdad: !!s.mayorDeEdad,
      lat: aDomicilio ? (datos.punto?.lat ?? null) : null,
      lng: aDomicilio ? (datos.punto?.lng ?? null) : null,
      mensaje: armarMensajeCarrito(n, modo, lineas, datos, cliente, undefined, conAgenda),
      cita: conAgenda && cita ? { fecha: cita.fecha, hora: cita.hora, empleadoId: cita.empleadoId } : null,
    };

    // La ventana se abre ya (con el clic) para que el navegador no la bloquee.
    const ventana = window.open('', '_blank');
    const registro = firstValueFrom(
      this.http.post<{ folio: string; cuando: string | null; pago: string | null }>(`${environment.apiUrl}/pedidos/carrito`, cuerpo),
    );
    let rechazo: unknown = null;
    let apartado: string | null = null;
    let pago: string | null = null;
    const folio = await Promise.race([
      registro.then((r) => {
        apartado = r.cuando;
        pago = r.pago ?? null;
        return r.folio;
      }).catch((e: unknown) => {
        rechazo = e;
        return undefined;
      }),
      // Con agenda se espera la respuesta: el horario se aparta en el servidor.
      ...(conAgenda ? [] : [new Promise<undefined>((ok) => setTimeout(() => ok(undefined), 6000))]),
    ]);

    // Si el sistema lo rechazó (p. ej. un producto ya no está u otro ganó el horario), no se manda nada.
    if (rechazo) {
      ventana?.close();
      return { tipo: 'rechazado', error: mensajeDeError(rechazo) };
    }
    this.carrito.vaciar(n.slug);
    this.ultimoPedido.registrar(folio, n.nombre);
    // El negocio pide anticipo: primero se paga (en /pago); el negocio recibe la cita al confirmarse el pago.
    if (pago) {
      ventana?.close();
      void this.router.navigate(['/pago', pago]);
      return { tipo: 'por-pagar' };
    }
    const final = apartado ? { ...datos, cuando: apartado } : datos;
    const url = enlaceWhatsapp(n.whatsapp, armarMensajeCarrito(n, modo, lineas, final, cliente, folio, conAgenda));
    if (ventana) {
      ventana.location.href = url;
    } else {
      window.location.href = url;
    }
    return { tipo: 'listo', folio: folio ?? null, cita: apartado };
  }
}
