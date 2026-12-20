package mx.sierrasurenlinea.plataforma.comun;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** La IP para los frenos no se puede falsificar con X-Forwarded-For. */
class IpClienteTest {

    @Test
    void usaLaIpQuePoneCloudflare() {
        assertEquals("200.1.1.1", IpCliente.de("200.1.1.1", "200.2.2.2", "6.6.6.6, 10.0.0.1", "10.0.0.2"));
        assertEquals("200.2.2.2", IpCliente.de(null, " 200.2.2.2 ", "6.6.6.6", "10.0.0.2"));
    }

    @Test
    void sinCloudflareTomaElUltimoValorNoElPrimero() {
        // El primero lo escribe el cliente (falsificable); el último lo agregó el proxy.
        assertEquals("189.5.5.5", IpCliente.de(null, "", "1.2.3.4, 189.5.5.5", "10.0.0.2"));
        assertEquals("189.5.5.5", IpCliente.de(null, null, "189.5.5.5", "10.0.0.2"));
        assertEquals("189.5.5.5", IpCliente.de(null, null, "1.2.3.4, 189.5.5.5, ", "10.0.0.2"));
    }

    @Test
    void sinCabecerasUsaLaConexion() {
        assertEquals("10.0.0.2", IpCliente.de(null, null, null, "10.0.0.2"));
        assertEquals("10.0.0.2", IpCliente.de(" ", " ", " ", "10.0.0.2"));
    }
}
