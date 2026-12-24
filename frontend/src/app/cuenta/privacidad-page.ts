import { Component, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { cambiarNoContar, noContar } from '../visitantes';

/**
 * Aviso de privacidad integral. Responsable: SSL Tech. Correo para datos personales:
 * protecciondedatos@sierrasurenlinea.com.mx. Pendiente: [DOMICILIO] del responsable.
 * Si cambias el contenido, sube también VERSION_PRIVACIDAD en ClienteResource (backend)
 * y la fecha de abajo: así queda registro de qué versión aceptó cada cliente.
 */
@Component({
  selector: 'app-privacidad-page',
  imports: [RouterLink],
  styleUrl: './cuenta.scss',
  styles: `
    article { max-width: 46rem; margin: 2rem auto 0; line-height: 1.65; }
    h1 { margin-bottom: .25rem; }
    h2 { margin-top: 1.75rem; }
    p, li { color: var(--tinta); }
    ul { padding-left: 1.3rem; }
    .vigencia { color: var(--tinta-suave); font-size: .9rem; margin: 0 0 1.5rem; }
    .interruptor { display: flex; gap: .7rem; align-items: flex-start; margin: 1rem 0; padding: .9rem 1rem; border: 1px solid var(--linea); border-radius: .85rem; cursor: pointer; }
    .interruptor input { width: 1.25rem; height: 1.25rem; margin-top: .15rem; flex: none; }
    .interruptor small { display: block; }
    mark { background: color-mix(in srgb, var(--cempasuchil) 35%, transparent); color: inherit; padding: 0 .2rem; border-radius: .2rem; }
  `,
  template: `
    <article>
      <h1>Aviso de privacidad</h1>
      <p class="vigencia">Versión 2026-12-24 · Última actualización: 24 de diciembre de 2026</p>

      <h2>1. Responsable de tus datos personales</h2>
      <p>
        <strong>SSL Tech</strong>, propietario y encargado de Sierra Sur en Línea, con domicilio en
        <mark>[DOMICILIO]</mark> (en adelante, “Sierra Sur en Línea”), es responsable del uso y protección de tus
        datos personales, conforme a la Ley Federal de Protección de Datos
        Personales en Posesión de los Particulares y demás normativa aplicable.
      </p>
      <p>
        Para cualquier asunto sobre tus datos personales escribe a
        <a href="mailto:protecciondedatos@sierrasurenlinea.com.mx">protecciondedatos&#64;sierrasurenlinea.com.mx</a>.
      </p>

      <h2>2. Datos personales que recabamos</h2>
      <p>Al crear tu cuenta y realizar pedidos en sierrasurenlinea.com.mx recabamos:</p>
      <ul>
        <li>Datos de identificación: nombre completo.</li>
        <li>Datos de contacto: número de teléfono celular y, de forma opcional, correo electrónico.</li>
        <li>Datos de entrega: dirección, referencias y, si decides marcarlo, el punto de entrega en el mapa (tu ubicación).</li>
        <li>Datos de tus pedidos: productos o servicios solicitados, fechas, montos estimados y su estado.</li>
        <li>En los taxis: las calificaciones, los comentarios y las quejas o sugerencias que mandes. El presidente del sitio las recibe;
          en una queja o sugerencia ve tu nombre y tu teléfono para darte respuesta.</li>
        <li>De forma opcional: tu foto de perfil.</li>
        <li>Tus permisos: cuándo aceptaste este aviso y los términos (y qué versión), y si aceptaste recibir promociones.</li>
      </ul>
      <p>
        Solo pedimos los datos necesarios para atenderte. No recabamos datos personales sensibles ni datos de tarjetas:
        si un negocio acepta pago en línea, pagas en la página de Mercado Pago y nosotros solo recibimos el estado del
        pago, la forma de pago y, en su caso, el número de meses. Tu contraseña se guarda cifrada y nadie, ni siquiera nuestro personal, puede leerla.
      </p>

      <p>
        Si pides un taxi <strong>sin crear cuenta</strong> recabamos tu nombre, tu celular, dónde te recogen, a dónde vas y,
        si los marcas, esos puntos en el mapa. La base del sitio y el chofer que te atiende ven esos datos para darte el servicio.
      </p>

      <h2>3. Finalidades del tratamiento</h2>
      <p>Usamos tus datos para las siguientes finalidades, necesarias para darte el servicio:</p>
      <ul>
        <li>Crear y administrar tu cuenta e identificarte al iniciar sesión.</li>
        <li>Recibir, registrar y dar seguimiento a tus pedidos.</li>
        <li>Compartir con el negocio que atiende tu pedido y con la persona repartidora los datos indispensables para preparar y entregar tu pedido.</li>
        <li>Contactarte por teléfono o WhatsApp para confirmar, aclarar o dar seguimiento a tus pedidos.</li>
        <li>Atender tus dudas, quejas y aclaraciones.</li>
      </ul>
      <p>De manera adicional, <strong>solo si nos das tu permiso</strong> con la casilla de promociones (que nunca
        viene marcada), usaremos tu teléfono o correo para:</p>
      <ul>
        <li>Enviarte promociones, novedades y avisos de los negocios de Sierra Sur en Línea.</li>
        <li>Invitarte a encuestas de satisfacción para mejorar nuestro servicio.</li>
      </ul>
      <p>
        Puedes quitar ese permiso cuando quieras en <a routerLink="/cuenta">Mi cuenta</a>, y cada promoción que te
        enviemos dirá cómo darte de baja. Negarte o darte de baja no afecta tus pedidos ni sus avisos.
      </p>

      <h2>4. ¿Con quién compartimos tus datos?</h2>
      <p>
        Tus datos se comparten únicamente con los negocios afiliados a Sierra Sur en Línea que atienden tus pedidos y
        con su personal de reparto, para cumplir con las finalidades necesarias descritas. También los resguardan
        proveedores de tecnología (alojamiento web y base de datos) que actúan por nuestra cuenta y bajo obligaciones
        de confidencialidad. No vendemos ni rentamos tus datos personales a terceros.
      </p>
      <p>
        Si pagas en línea, Mercado Pago trata tus datos de pago conforme a su propio aviso de privacidad. Si un negocio
        usa nuestra recepcionista automática de WhatsApp, tus mensajes se procesan con un proveedor de inteligencia
        artificial solo para contestarte y agendar tu cita.
      </p>
      <p>
        Cuando eliges enviar tu pedido por WhatsApp, la conversación se rige además por las políticas de privacidad de
        ese servicio.
      </p>

      <h2>5. Derechos ARCO y revocación del consentimiento</h2>
      <p>
        Tienes derecho a conocer qué datos tenemos de ti y para qué los usamos (Acceso); a pedir que los corrijamos si
        están desactualizados o son inexactos (Rectificación); a que los eliminemos de nuestros registros cuando
        consideres que no se usan adecuadamente (Cancelación); y a oponerte a su uso para fines específicos
        (Oposición). También puedes revocar el consentimiento que nos diste.
      </p>
      <p>
        Desde <a routerLink="/cuenta">Mi cuenta</a> puedes hacerlo tú mismo en cualquier momento: corregir tu nombre,
        correo y dirección; <strong>descargar una copia de tus datos</strong>; quitar el permiso para promociones; y
        <strong>borrar tu cuenta</strong>. Para cualquier otra solicitud escribe a
        <a href="mailto:protecciondedatos@sierrasurenlinea.com.mx">protecciondedatos&#64;sierrasurenlinea.com.mx</a> con tu nombre,
        el teléfono de tu cuenta, una descripción clara de lo que solicitas y, en su caso, el documento que acredite tu
        identidad. Te responderemos en un plazo máximo de 20 días hábiles.
      </p>

      <h2>6. Conservación de la información</h2>
      <p>
        Conservamos tus datos mientras tu cuenta esté activa y, después, solo durante el tiempo necesario para cumplir
        obligaciones legales y atender aclaraciones sobre pedidos realizados. Si borras tu cuenta, en ese momento
        eliminamos tu nombre, teléfono, correo, dirección, ubicación, foto y permisos; tus pedidos pasados se conservan
        como registro de las operaciones de cada negocio, pero sin tus datos personales.
      </p>

      <p>
        Los datos de los viajes pedidos sin cuenta se eliminan a los 90 días de haberlos pedido; el viaje se conserva solo
        como registro del sitio, sin tu nombre, celular ni ubicación.
      </p>

      <h2>7. Uso de almacenamiento en tu navegador</h2>
      <p>
        Guardamos en tu navegador lo que el sitio necesita para funcionar: tu sesión (para que no tengas que
        iniciarla en cada visita), tu carrito, tus preferencias y, si pediste un taxi sin cuenta, la clave para ver ese viaje. Al cerrar sesión se elimina la información de tu
        sesión de este dispositivo.
      </p>
      <p>
        También guardamos la fecha de tu última visita al sitio y a cada negocio, para saber cuántas personas nos
        visitan. A nuestro propio servidor solo le enviamos hace cuántos días viniste y de dónde llegaste (por ejemplo,
        Facebook, Google o un enlace directo); en este conteo guardamos únicamente totales por día, sin tu nombre, tu
        dirección IP ni ningún dato que te identifique. Los negocios ven esos totales, no quién los visitó.
      </p>
      <label class="interruptor">
        <input type="checkbox" [checked]="sinContar()" (change)="cambiar($event)" />
        <span>
          <strong>No contar mis visitas en este navegador</strong>
          <small>Al activarlo también se borran las fechas guardadas. El sitio funciona igual.</small>
        </span>
      </label>
      <p>
        No usamos cookies de publicidad ni herramientas de analítica o rastreo de terceros; si algún día las usamos, te
        pediremos permiso antes de activarlas.
      </p>

      <h2>8. Cambios a este aviso</h2>
      <p>
        Cualquier cambio a este aviso de privacidad se publicará en esta misma página
        (sierrasurenlinea.com.mx/privacidad), indicando la fecha de su última actualización.
      </p>
    </article>
  `,
})
export class PrivacidadPage {
  protected readonly sinContar = signal(noContar());

  protected cambiar(e: Event): void {
    const casilla = e.target as HTMLInputElement;
    this.sinContar.set(cambiarNoContar(casilla.checked));
    // Si el navegador no deja guardar, la casilla no debe quedar marcada.
    casilla.checked = this.sinContar();
  }
}
