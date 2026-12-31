package mx.sierrasurenlinea.plataforma.avisos;

import mx.sierrasurenlinea.plataforma.comun.Ajuste;
import mx.sierrasurenlinea.plataforma.ordenes.EstadoCambiado;
import mx.sierrasurenlinea.plataforma.ordenes.Pedido;

import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.TransactionPhase;
import org.jboss.logging.Logger;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Notificaciones push a los celulares del panel (Web Push con VAPID). Las llaves VAPID
 * se generan solas la primera vez y se guardan en la base (tabla ajuste).
 */
@ApplicationScoped
public class Notificador {

    /** Módulos que dicen el aviso al cliente a su manera (p. ej. taxis). */
    @jakarta.inject.Inject
    @io.quarkus.arc.All
    List<AvisoAlCliente> avisosDeModulos;

    private static final Logger LOG = Logger.getLogger(Notificador.class);
    static final String CONTACTO = "https://sierrasurenlinea.com.mx";

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private volatile KeyPair vapid;

    /** Llave pública VAPID (base64url) que el navegador necesita para suscribirse. */
    public String clavePublica() {
        return WebPushCifrado.base64url(WebPushCifrado.crudo((java.security.interfaces.ECPublicKey) llaves().getPublic()));
    }

    synchronized KeyPair llaves() {
        if (vapid == null) {
            vapid = QuarkusTransaction.requiringNew().call(() -> {
                Ajuste a = Ajuste.findById("vapid");
                if (a == null) {
                    a = new Ajuste();
                    a.clave = "vapid";
                    a.valor = WebPushCifrado.aTexto(WebPushCifrado.nuevoPar());
                    a.persist();
                }
                return WebPushCifrado.deTexto(a.valor);
            });
        }
        return vapid;
    }

    public record Destino(String endpoint, String p256dh, String auth) {
    }

    /** Avisa de un pedido nuevo a quienes atienden ese negocio. No bloquea ni falla. */
    public void pedidoNuevo(Long pedidoId) {
        pedidoNuevo(pedidoId, true);
    }

    /** {@code aChoferes}: si también se avisa a los choferes del negocio (con rol de turnos se avisa solo al que le toca). */
    public void pedidoNuevo(Long pedidoId, boolean aChoferes) {
        try {
            record Datos(String titulo, String cuerpo, List<Destino> destinos, String url) {
            }
            Datos d = QuarkusTransaction.requiringNew().call(() -> {
                Pedido p = Pedido.findById(pedidoId);
                // Administradores, el encargado y los repartidores del negocio; si hay que
                // llevarlo, también los repartidores generales (sin negocio).
                // De los empleados, solo quien atiende la cita.
                List<Destino> destinos = quienesAtienden(p, aChoferes);
                String titulo = (p.prueba ? "🧪 PRUEBA · " : "") + p.negocio.nombre + ": " + p.tipo + " · " + p.folio;
                String cuerpo = p.citaInicio != null ? p.clienteNombre + " · " + p.cuando : p.clienteNombre + " · " + p.entregar
                        + (p.totalEstimado != null ? " · aprox. $" + p.totalEstimado.stripTrailingZeros().toPlainString() : "");
                String url = p.citaInicio != null ? "/admin/agenda"
                        : Pedido.MODO_TAXI.equals(p.modo) ? "/admin/inicio" : "/admin/pedidos";
                if (Pedido.MODO_TAXI.equals(p.modo)) {
                    titulo = (p.prueba ? "🧪 PRUEBA · " : "") + "🚕 " + p.negocio.nombre + ": viaje " + p.folio;
                    cuerpo = p.mensaje;
                }
                return new Datos(titulo, cuerpo, destinos, url);
            });
            enviar(d.titulo(), d.cuerpo(), "pedido-" + pedidoId, d.url(), d.destinos());
        } catch (RuntimeException e) {
            LOG.warnf(e, "No se pudo avisar del pedido %d", pedidoId);
        }
    }

    /** Administradores, el encargado y los repartidores del negocio; de los empleados, solo quien atiende la cita. */
    private static List<Destino> quienesAtienden(Pedido p) {
        return quienesAtienden(p, true);
    }

    private static List<Destino> quienesAtienden(Pedido p, boolean aChoferes) {
        String quienes = "usuario.activo = true and (usuario.rol = 'DUENO'"
                + " or (usuario.negocio = ?1 and usuario.rol <> 'EMPLEADO')"
                + (p.empleado != null ? " or usuario.id = " + p.empleado.id : "")
                + (p.aDomicilio() ? " or (usuario.rol = 'REPARTIDOR' and usuario.negocio is null)" : "") + ")"
                + (aChoferes ? "" : " and usuario.rol <> 'CHOFER'");
        return PushSuscripcion.<PushSuscripcion>list(quienes, p.negocio)
                .stream().map(s -> new Destino(s.endpoint, s.p256dh, s.auth)).toList();
    }

    /** Aviso al negocio sobre una cita (p. ej. «Lucía confirmó su cita»). No bloquea ni falla. */
    public void citaDelCliente(Long pedidoId, String cuerpo) {
        try {
            record Datos(String titulo, List<Destino> destinos) {
            }
            Datos d = QuarkusTransaction.requiringNew().call(() -> {
                Pedido p = Pedido.findById(pedidoId);
                return p == null ? null : new Datos((p.prueba ? "🧪 PRUEBA · " : "") + p.negocio.nombre + ": cita " + p.folio,
                        quienesAtienden(p));
            });
            if (d != null) {
                enviar(d.titulo(), cuerpo, "cita-" + pedidoId, "/admin/agenda", d.destinos());
            }
        } catch (RuntimeException e) {
            LOG.warnf(e, "No se pudo avisar de la cita %d", pedidoId);
        }
    }

    /** Aviso a quienes atienden ese pedido (p. ej. «el cliente lo canceló»). No bloquea ni falla. */
    public void avisoAlNegocio(Long pedidoId, String titulo, String cuerpo) {
        try {
            record Datos(String titulo, List<Destino> destinos) {
            }
            Datos d = QuarkusTransaction.requiringNew().call(() -> {
                Pedido p = Pedido.findById(pedidoId);
                return p == null ? null : new Datos((p.prueba ? "🧪 PRUEBA · " : "") + titulo, quienesAtienden(p));
            });
            if (d != null) {
                enviar(d.titulo(), cuerpo, "pedido-" + pedidoId, "/admin/pedidos", d.destinos());
            }
        } catch (RuntimeException e) {
            LOG.warnf(e, "No se pudo avisar al negocio del pedido %d", pedidoId);
        }
    }

    /** Si el cliente escribió una colonia que no está en el catálogo, avisa a los administradores. */
    public void coloniaSolicitada(Long pedidoId) {
        try {
            record Datos(String titulo, String cuerpo, List<Destino> destinos) {
            }
            Datos d = QuarkusTransaction.requiringNew().call(() -> {
                Pedido p = Pedido.findById(pedidoId);
                if (p == null || !p.coloniaOtra) {
                    return null;
                }
                List<Destino> destinos = PushSuscripcion.<PushSuscripcion>list("usuario.activo = true and usuario.rol = 'DUENO'")
                        .stream().map(s -> new Destino(s.endpoint, s.p256dh, s.auth)).toList();
                return new Datos((p.prueba ? "🧪 PRUEBA · " : "") + "📍 Colonia nueva: " + p.colonia,
                        "La pidió " + p.clienteNombre + " en " + p.folio + ". ¿La agregas al catálogo?", destinos);
            });
            if (d != null) {
                enviar(d.titulo(), d.cuerpo(), "colonia-" + pedidoId, "/admin/colonias", d.destinos());
            }
        } catch (RuntimeException e) {
            LOG.warnf(e, "No se pudo avisar de la colonia del pedido %d", pedidoId);
        }
    }

    /** Cuando el cambio de estado ya se guardó, avisa al cliente sin hacer esperar al panel. */
    void alCambiarEstado(@Observes(during = TransactionPhase.AFTER_SUCCESS) EstadoCambiado e) {
        CompletableFuture.runAsync(() -> estadoParaCliente(e.pedidoId()));
    }

    /** Avisa al cliente en qué va su pedido (si activó los avisos en su celular). */
    public void estadoParaCliente(Long pedidoId) {
        try {
            record Datos(String titulo, String cuerpo, List<Destino> destinos, String url) {
            }
            Datos d = QuarkusTransaction.requiringNew().call(() -> {
                Pedido p = Pedido.findById(pedidoId);
                if (p == null || p.cliente == null) {
                    return new Datos("", "", List.of(), "/cuenta");
                }
                List<Destino> destinos = PushCliente.<PushCliente>list("cliente", p.cliente).stream()
                        .map(s -> new Destino(s.endpoint, s.p256dh, s.auth)).toList();
                for (AvisoAlCliente modulo : avisosDeModulos) {
                    var aviso = modulo.para(p);
                    if (aviso.isPresent()) {
                        var a = aviso.get();
                        return new Datos(a.titulo(), a.cuerpo() == null ? mensajeParaCliente(p) : a.cuerpo(), destinos, a.url());
                    }
                }
                return new Datos("Tu pedido " + p.folio + " · " + p.negocio.nombre, mensajeParaCliente(p), destinos, "/cuenta");
            });
            enviar(d.titulo(), d.cuerpo(), "mi-pedido-" + pedidoId, d.url(), d.destinos());
        } catch (RuntimeException e) {
            LOG.warnf(e, "No se pudo avisar al cliente del pedido %d", pedidoId);
        }
    }

    /** Aviso suelto a un usuario del panel o a un cliente (p. ej. al chofer: «te asignaron un viaje»). */
    public void aviso(Long usuarioId, Long clienteId, String titulo, String cuerpo, String etiqueta, String url) {
        try {
            List<Destino> destinos = QuarkusTransaction.requiringNew().call(() -> usuarioId != null
                    ? PushSuscripcion.<PushSuscripcion>list("usuario.id = ?1 and usuario.activo = true", usuarioId).stream()
                            .map(s -> new Destino(s.endpoint, s.p256dh, s.auth)).toList()
                    : PushCliente.<PushCliente>list("cliente.id", clienteId).stream()
                            .map(s -> new Destino(s.endpoint, s.p256dh, s.auth)).toList());
            enviar(titulo, cuerpo, etiqueta, url, destinos);
        } catch (RuntimeException e) {
            LOG.warnf(e, "No se pudo enviar el aviso %s", etiqueta);
        }
    }

    /** Aviso a los administradores y a los encargados de un negocio (p. ej. «te esperan en WhatsApp»). No falla. */
    public void avisoAlEquipo(Long negocioId, String titulo, String cuerpo, String etiqueta, String url) {
        try {
            List<Destino> destinos = QuarkusTransaction.requiringNew().call(() -> PushSuscripcion.<PushSuscripcion>list(
                            "usuario.activo = true and (usuario.rol = 'DUENO'"
                                    + " or (usuario.negocio.id = ?1 and usuario.rol = 'ENCARGADO'))", negocioId)
                    .stream().map(s -> new Destino(s.endpoint, s.p256dh, s.auth)).toList());
            enviar(titulo, cuerpo, etiqueta, url, destinos);
        } catch (RuntimeException e) {
            LOG.warnf(e, "No se pudo enviar el aviso %s", etiqueta);
        }
    }

    static String mensajeParaCliente(Pedido p) {
        boolean cita = "CITA".equals(p.modo);
        return switch (p.estado) {
            case Pedido.ACEPTADO -> cita ? "Tu cita está confirmada. Te esperamos."
                    : p.negocio.nombre + " aceptó tu pedido y ya lo está preparando.";
            case Pedido.EN_CAMINO -> cita ? "Ya te están atendiendo."
                    : Pedido.RECOGER.equals(p.entrega) ? "Tu pedido está listo. Ya puedes pasar a recogerlo."
                    : "¡Tu pedido va en camino!";
            case Pedido.ENTREGADO -> cita ? "Gracias por tu visita." : "Tu pedido fue entregado. ¡Gracias por tu compra!";
            case Pedido.CANCELADO -> "Tu pedido fue cancelado. Si tienes dudas, escríbele al negocio por WhatsApp.";
            default -> "Recibimos tu pedido.";
        };
    }

    void enviar(String titulo, String cuerpo, String etiqueta, String url, List<Destino> destinos) {
        if (destinos.isEmpty()) {
            return;
        }
        byte[] contenido = carga(titulo, cuerpo, etiqueta, url).getBytes(StandardCharsets.UTF_8);
        long expira = Instant.now().plus(Duration.ofHours(12)).getEpochSecond();
        for (Destino s : destinos) {
            try {
                HttpRequest req = HttpRequest.newBuilder(URI.create(s.endpoint()))
                        .timeout(Duration.ofSeconds(15))
                        .header("TTL", "86400")
                        .header("Urgency", "high")
                        .header("Content-Encoding", "aes128gcm")
                        .header("Content-Type", "application/octet-stream")
                        .header("Authorization", WebPushCifrado.autorizacionVapid(s.endpoint(), llaves(), CONTACTO, expira))
                        .POST(HttpRequest.BodyPublishers.ofByteArray(WebPushCifrado.cifrar(contenido, s.p256dh(), s.auth())))
                        .build();
                http.sendAsync(req, HttpResponse.BodyHandlers.discarding()).thenAccept(r -> {
                    if (r.statusCode() == 404 || r.statusCode() == 410) {
                        // El celular ya no acepta notificaciones: se borra la suscripción.
                        QuarkusTransaction.requiringNew().run(() -> {
                            PushSuscripcion.delete("endpoint", s.endpoint());
                            PushCliente.delete("endpoint", s.endpoint());
                        });
                    } else if (r.statusCode() >= 300) {
                        LOG.warnf("Push rechazado (%d) por %s", r.statusCode(), URI.create(s.endpoint()).getHost());
                    }
                });
            } catch (RuntimeException e) {
                LOG.warnf(e, "No se pudo enviar push a %s", s.endpoint());
            }
        }
    }

    /** Formato que entiende el service worker de Angular (ngsw). */
    public static String carga(String titulo, String cuerpo, String etiqueta, String url) {
        return "{\"notification\":{"
                + "\"title\":" + json(titulo) + ","
                + "\"body\":" + json(cuerpo) + ","
                + "\"icon\":\"icons/icon-192x192.png\","
                + "\"badge\":\"icons/icon-96x96.png\","
                + "\"tag\":" + json(etiqueta) + ","
                + "\"renotify\":true,\"requireInteraction\":true,\"vibrate\":[300,100,300,100,300],"
                + "\"data\":{\"onActionClick\":{\"default\":{\"operation\":\"navigateLastFocusedOrOpen\",\"url\":" + json(url) + "}}}"
                + "}}";
    }

    static String json(String s) {
        StringBuilder b = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> b.append("\\\"");
                case '\\' -> b.append("\\\\");
                case '\n' -> b.append("\\n");
                case '\r' -> b.append("\\r");
                case '\t' -> b.append("\\t");
                default -> {
                    if (c < 0x20) {
                        b.append(String.format("\\u%04x", (int) c));
                    } else {
                        b.append(c);
                    }
                }
            }
        }
        return b.append('"').toString();
    }
}
