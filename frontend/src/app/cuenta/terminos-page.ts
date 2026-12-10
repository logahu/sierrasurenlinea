import { Component } from '@angular/core';
import { RouterLink } from '@angular/router';

/**
 * Términos y condiciones de uso. Responsable: SSL Tech (el mismo del Aviso de privacidad).
 * Contacto: ventas@sierrasurenlinea.com.mx; datos personales: protecciondedatos@sierrasurenlinea.com.mx.
 * Si cambias el contenido, sube también VERSION_TERMINOS en ClienteResource (backend) y la
 * fecha de abajo: así queda registro de qué versión aceptó cada cliente.
 */
@Component({
  selector: 'app-terminos-page',
  imports: [RouterLink],
  styleUrl: './cuenta.scss',
  styles: `
    article { max-width: 46rem; margin: 2rem auto 0; line-height: 1.65; }
    h1 { margin-bottom: .25rem; }
    h2 { margin-top: 1.75rem; }
    p, li { color: var(--tinta); }
    ul { padding-left: 1.3rem; }
    .vigencia { color: var(--tinta-suave); font-size: .9rem; margin: 0 0 1.5rem; }
    mark { background: color-mix(in srgb, var(--cempasuchil) 35%, transparent); color: inherit; padding: 0 .2rem; border-radius: .2rem; }
  `,
  template: `
    <article>
      <h1>Términos y condiciones</h1>
      <p class="vigencia">Versión 2026-12-10 · Última actualización: 10 de diciembre de 2026</p>

      <h2>1. Qué es Sierra Sur en Línea</h2>
      <p>
        Sierra Sur en Línea (sierrasurenlinea.com.mx y su app), propiedad de <strong>SSL Tech</strong>, que lo opera y administra, es un directorio
        en línea donde los negocios de la región muestran sus productos y servicios y reciben pedidos, citas y
        solicitudes. Al crear una cuenta o usar el sitio aceptas estos términos y el
        <a routerLink="/privacidad">Aviso de privacidad</a>.
      </p>

      <h2>2. Quién te vende</h2>
      <ul>
        <li>Cada negocio es responsable de sus productos y servicios, de su calidad, de sus precios y de cumplir lo que
          ofrece. Sierra Sur en Línea solo facilita el contacto y el registro de tus pedidos.</li>
        <li>Los precios y totales que ves son de referencia. El negocio te confirma el total final, con el costo de
          envío, antes de preparar o entregar tu pedido. No hay cargos adicionales que no te hayan confirmado.</li>
      </ul>

      <h2>3. Pagos</h2>
      <ul>
        <li>Pagas directamente al negocio: en efectivo, por transferencia u otra forma que el negocio acepte.</li>
        <li>Algunos negocios aceptan pago en línea con Mercado Pago. Pagas en la página de Mercado Pago, el dinero va
          a la cuenta del negocio y Sierra Sur en Línea nunca ve ni guarda los datos de tu tarjeta.</li>
        <li>Crear tu cuenta y hacer pedidos no tiene costo. No hay suscripciones ni cobros automáticos para clientes.</li>
      </ul>

      <h2>4. Cancelaciones, cambios y aclaraciones</h2>
      <p>
        Para cancelar o cambiar un pedido o una cita, escríbele al negocio con tu folio lo antes posible. Los
        reembolsos de pagos en línea los hace el negocio por el mismo medio. Si no llegas a un acuerdo con el negocio,
        escríbenos a
        <a href="mailto:ventas@sierrasurenlinea.com.mx">ventas&#64;sierrasurenlinea.com.mx</a> y te ayudamos. Conservas tus derechos como consumidor ante la Procuraduría
        Federal del Consumidor (Profeco).
      </p>

      <h2>5. Tu cuenta</h2>
      <ul>
        <li>Una cuenta por número de celular. Cuida tu contraseña: lo que se haga con tu cuenta se considera hecho
          por ti.</li>
        <li>Puedes descargar tus datos, quitar el permiso para promociones o borrar tu cuenta cuando quieras desde
          <a routerLink="/cuenta">Mi cuenta</a>.</li>
        <li>Podemos suspender cuentas que hagan pedidos falsos, molesten a los negocios o a los repartidores, o usen
          el sitio para algo ilegal.</li>
      </ul>

      <h2>6. Tianguis Sierra Sur</h2>
      <p>
        Los anuncios del Tianguis los publican otras personas. La compraventa se acuerda entre comprador y vendedor;
        revisa las <a routerLink="/tianguis/reglas">reglas del Tianguis</a> antes de publicar o comprar.
      </p>

      <h2>7. Lo que no hacemos</h2>
      <ul>
        <li>No publicamos reseñas inventadas ni contadores de urgencia falsos («quedan 2 horas»).</li>
        <li>No mostramos sellos, certificaciones ni logos de clientes que no tengamos.</li>
        <li>No vendemos ni rentamos tus datos personales.</li>
      </ul>

      <h2>8. Cambios a estos términos</h2>
      <p>
        Si cambiamos estos términos publicaremos la nueva versión en esta página (sierrasurenlinea.com.mx/terminos) con
        su fecha. La versión que aceptaste queda registrada en tu cuenta.
      </p>

      <h2>9. Contacto y leyes aplicables</h2>
      <p>
        Para cualquier duda escríbenos a
        <a href="mailto:ventas@sierrasurenlinea.com.mx">ventas&#64;sierrasurenlinea.com.mx</a>. Para asuntos de tus
        datos personales escribe a
        <a href="mailto:protecciondedatos@sierrasurenlinea.com.mx">protecciondedatos&#64;sierrasurenlinea.com.mx</a>.
        Estos términos se rigen por las leyes de los Estados
        Unidos Mexicanos.
      </p>
    </article>
  `,
})
export class TerminosPage {}
