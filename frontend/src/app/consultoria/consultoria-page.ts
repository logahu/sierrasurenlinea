import { Component, computed, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { enlaceWhatsapp } from '../catalogo/contacto';

/** WhatsApp de contacto de SSL Tech (por ahora el mismo de Sierra Sur en Línea). */
const WHATSAPP_SSL = '525540485363';

/** Plan mensual de servicio. El precio anual equivale a 10 meses (2 meses gratis). */
interface Plan {
  id: string;
  nombre: string;
  resumen: string;
  mensual: number;
  incluye: string[];
  proximamente?: string[];
  idealPara: string;
  destacado?: boolean;
}

/** Proyecto a la medida con precio de referencia ("desde"). */
interface Proyecto {
  icono: string;
  nombre: string;
  texto: string;
  desde: string;
  unidad: string;
}

/**
 * SSL Tech: consultoría digital de Sierra Sur en Línea.
 * Planes mensuales + proyectos a la medida. Los precios son de referencia y se editan aquí mismo.
 */
@Component({
  selector: 'app-consultoria-page',
  imports: [RouterLink],
  templateUrl: './consultoria-page.html',
  styleUrl: './consultoria-page.scss',
})
export class ConsultoriaPage {
  protected readonly anual = signal(false);

  /**
   * Los botones de la portada bajan a su sección. Van con routerLink + fragment (un href="#x" suelto
   * se resuelve contra <base href="/"> y lleva a la portada del sitio); el scroll a mano cubre el
   * segundo clic, que el router ignora porque la URL ya es la misma.
   */
  protected irA(id: string): void {
    document.getElementById(id)?.scrollIntoView({ behavior: 'smooth', block: 'start' });
  }

  protected readonly planes: Plan[] = [
    {
      id: 'presencia',
      nombre: 'Presencia',
      resumen: 'Tu negocio en internet, listo para que te encuentren',
      mensual: 299,
      incluye: [
        'Página de tu negocio en Sierra Sur en Línea',
        'Catálogo de hasta 30 productos o servicios',
        'Logo, portada y color de tu marca',
        'Botón de WhatsApp y redes sociales',
        'Alta y orientación en Google Maps',
        'Cambios de precios ilimitados',
        'Soporte por WhatsApp',
      ],
      idealPara: 'Tiendas · Cafeterías · Servicios',
    },
    {
      id: 'negocio',
      nombre: 'Negocio',
      resumen: 'Recibe pedidos y citas en línea, con orden',
      mensual: 599,
      destacado: true,
      incluye: [
        'Todo lo del plan Presencia, y además:',
        'Productos y categorías ilimitados',
        'Pedidos en línea con folio: recoger o a domicilio',
        'Agenda de citas con vista para tu equipo',
        'Panel de administración hasta 3 usuarios',
        'Avisos de pedidos en tiempo real',
        'Reporte mensual de visitas y pedidos',
      ],
      idealPara: 'Restaurantes · Estéticas · Consultorios',
    },
    {
      id: 'premium',
      nombre: 'Premium',
      resumen: 'Automatiza la atención y vende con tu propia marca',
      mensual: 1199,
      incluye: [
        'Todo lo del plan Negocio, y además:',
        'Asistente con IA que responde en tu WhatsApp Business',
        'Cobros en línea directo a tu cuenta (Mercado Pago)',
        'Usuarios ilimitados con roles',
        'Soporte prioritario',
      ],
      proximamente: ['Dominio propio (tunegocio.com.mx)', 'Varias sucursales'],
      idealPara: 'Negocios con varias sucursales · Franquicias',
    },
  ];

  /** Demos navegables con datos ficticios (archivos estáticos en public/demo, fuera de la app). */
  protected readonly demos: { nombre: string; para: string; texto: string; url: string }[] = [
    {
      nombre: 'Control escolar',
      para: 'Escuelas particulares',
      texto: 'Alumnos, cobranza con recibos, calificaciones, asistencia, circulares y el portal de padres con pago en línea.',
      url: '/demo/control-escolar/',
    },
    {
      nombre: 'Agenda para consultorios',
      para: 'Dentistas y consultorios',
      texto: 'Citas en línea, agenda del equipo, recordatorios por WhatsApp y anticipos.',
      url: '/demo/consultorio-pro/',
    },
    {
      nombre: 'Taxis',
      para: 'Sitios de taxi',
      texto: 'El pasajero pide su viaje, la base lo asigna y el chofer lo atiende desde su celular.',
      url: '/demo/taxis/',
    },
  ];

  protected readonly proyectos: Proyecto[] = [
    {
      icono: '🌐',
      nombre: 'Sitio web a la medida',
      texto: 'Página profesional con tu dominio, rápida, adaptable a celular y lista para Google.',
      desde: '$6,000',
      unidad: 'pago único',
    },
    {
      icono: '📱',
      nombre: 'App web y móvil',
      texto: 'Sistemas de pedidos, citas, inventario o lo que tu negocio necesite, con panel de administración.',
      desde: '$25,000',
      unidad: 'por proyecto',
    },
    {
      icono: '🤖',
      nombre: 'Automatización e IA',
      texto: 'Bots de WhatsApp, recordatorios automáticos y conexión entre tus herramientas.',
      desde: '$4,500',
      unidad: 'por proyecto',
    },
    {
      icono: '🧭',
      nombre: 'Consultoría tecnológica',
      texto: 'Te ayudamos a elegir herramientas, ordenar procesos y planear la digitalización de tu negocio.',
      desde: '$350',
      unidad: 'por hora',
    },
  ];

  protected readonly pasos = [
    { titulo: 'Platicamos', texto: 'Nos cuentas cómo funciona tu negocio y qué quieres mejorar. Sin costo.' },
    { titulo: 'Te proponemos', texto: 'Recibes una propuesta por escrito con alcance, tiempos y precio.' },
    { titulo: 'Construimos', texto: 'Avances que puedes revisar desde tu celular, con ajustes incluidos.' },
    { titulo: 'Te acompañamos', texto: 'Capacitación para tu equipo y soporte cuando lo necesites.' },
  ];

  protected readonly contacto = enlaceWhatsapp(
    WHATSAPP_SSL,
    'Hola, me interesa una asesoría con SSL Tech para mi negocio.',
  );

  protected readonly etiquetaPeriodo = computed(() => (this.anual() ? 'MXN / año' : 'MXN / mes'));

  protected precio(p: Plan): string {
    return this.formato(this.anual() ? p.mensual * 10 : p.mensual);
  }

  protected notaPrecio(p: Plan): string {
    return this.anual()
      ? `equivale a $${this.formato(Math.round((p.mensual * 10) / 12))} MXN al mes`
      : `o $${this.formato(p.mensual * 10)} MXN al año — 2 meses gratis (-17%)`;
  }

  protected contratar(p: Plan): string {
    const periodo = this.anual() ? 'anual' : 'mensual';
    return enlaceWhatsapp(WHATSAPP_SSL, `Hola, me interesa el plan ${p.nombre} (${periodo}) de SSL Tech.`);
  }

  protected cotizar(p: Proyecto): string {
    return enlaceWhatsapp(WHATSAPP_SSL, `Hola, quiero cotizar: ${p.nombre} con SSL Tech.`);
  }

  private formato(n: number): string {
    return n.toLocaleString('es-MX');
  }
}
