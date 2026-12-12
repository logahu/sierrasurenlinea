package mx.sierrasurenlinea.modulos.pedidos;

import jakarta.ws.rs.WebApplicationException;
import mx.sierrasurenlinea.modulos.pedidos.RegistroDePedidos.Solicitante;
import mx.sierrasurenlinea.plataforma.catalogo.model.ModoPedido;
import mx.sierrasurenlinea.plataforma.clientes.Cliente;
import mx.sierrasurenlinea.plataforma.ordenes.Pedido;
import mx.sierrasurenlinea.plataforma.ordenes.PedidoLinea;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pruebas unitarias (sin Quarkus ni base de datos) de las reglas de {@link RegistroDePedidos}. */
class RegistroDePedidosTest {

    private static Cliente cuenta() {
        Cliente c = new Cliente();
        c.id = 7L;
        c.nombre = "Marta";
        c.telefono = "9511234567";
        c.probador = true;
        return c;
    }

    /** El mensaje que verá el cliente (el error trae el texto en el cuerpo de la respuesta). */
    private static void falla(int estado, String mensaje, Executable accion) {
        WebApplicationException e = assertThrows(WebApplicationException.class, accion);
        assertEquals(estado, e.getResponse().getStatus());
        assertTrue(String.valueOf(e.getResponse().getEntity()).contains(mensaje), () -> e.getResponse().getEntity() + "");
    }

    @Test
    void sinNombreNiTelefonoSeUsanLosDeLaCuenta() {
        Solicitante s = Solicitante.de(cuenta(), " ", null);
        assertEquals(new Solicitante(7L, "Marta", "9511234567", true), s);
    }

    @Test
    void otroNombreYTelefonoSeNormalizan() {
        Solicitante s = Solicitante.de(cuenta(), "  Luis ", "+52 1 951 765 4321");
        assertEquals("Luis", s.nombre());
        assertEquals("9517654321", s.telefono());
    }

    @Test
    void unTelefonoQueNoTiene10DigitosSeRechaza() {
        falla(400, "10 dígitos", () -> Solicitante.de(cuenta(), null, "123"));
    }

    @Test
    void laEntregaDependeDelModo() {
        assertEquals(Pedido.DOMICILIO, RegistroDePedidos.entrega(ModoPedido.RENTA, Pedido.RECOGER));
        assertEquals(Pedido.RECOGER, RegistroDePedidos.entrega(ModoPedido.CITA, Pedido.DOMICILIO));
        assertEquals(Pedido.RECOGER, RegistroDePedidos.entrega(ModoPedido.COMPRA, Pedido.RECOGER));
        assertEquals(Pedido.DOMICILIO, RegistroDePedidos.entrega(ModoPedido.COMPRA, null));
    }

    @Test
    void cadaModoPideSusDatos() {
        falla(400, "Falta a dónde lo llevamos.", () -> RegistroDePedidos.validarDatos(
                ModoPedido.COMPRA, Pedido.DOMICILIO, null, null, false, false));
        falla(400, "Falta la dirección del evento.", () -> RegistroDePedidos.validarDatos(
                ModoPedido.RENTA, Pedido.DOMICILIO, null, "Sábado", false, false));
        falla(400, "Falta la fecha del evento.", () -> RegistroDePedidos.validarDatos(
                ModoPedido.RENTA, Pedido.DOMICILIO, "Salón Juárez", null, false, false));
        falla(400, "Elige el día y la hora de tu cita.", () -> RegistroDePedidos.validarDatos(
                ModoPedido.CITA, Pedido.RECOGER, null, null, true, false));
        falla(400, "Falta el día que quieres venir.", () -> RegistroDePedidos.validarDatos(
                ModoPedido.CITA, Pedido.RECOGER, null, null, false, false));
        // Compra para recoger: no pide dirección ni fecha. Cita con agenda: basta el horario elegido.
        assertDoesNotThrow(() -> RegistroDePedidos.validarDatos(
                ModoPedido.COMPRA, Pedido.RECOGER, null, null, false, false));
        assertDoesNotThrow(() -> RegistroDePedidos.validarDatos(
                ModoPedido.CITA, Pedido.RECOGER, null, null, true, true));
    }

    @Test
    void laColoniaSeGuardaSinEspaciosDeMasYCorta() {
        assertNull(RegistroDePedidos.nombreColonia("   "));
        assertEquals("Centro Norte", RegistroDePedidos.nombreColonia("  Centro    Norte "));
        assertEquals(100, RegistroDePedidos.nombreColonia("x".repeat(150)).length());
    }

    @Test
    void elTipoDelPedidoSeDiceCorto() {
        PedidoLinea corte = linea("Corte", 1);
        PedidoLinea pan = linea("Pan", 2);
        assertEquals("Cita · Corte", Pedido.tipoDe(ModoPedido.CITA, List.of(corte)));
        assertEquals("Renta · 3 artículos", Pedido.tipoDe(ModoPedido.RENTA, List.of(corte, pan)));
        assertEquals("Pedido · Corte", Pedido.tipoDe(ModoPedido.COMPRA, List.of(corte)));
        assertEquals("Pedido · 2 productos", Pedido.tipoDe(ModoPedido.COMPRA, List.of(pan)));
        assertEquals(60, Pedido.tipoDe(ModoPedido.CITA, List.of(linea("x".repeat(80), 1))).length());
    }

    private static PedidoLinea linea(String nombre, int cantidad) {
        PedidoLinea l = new PedidoLinea();
        l.nombre = nombre;
        l.cantidad = cantidad;
        return l;
    }
}
