package mx.sierrasurenlinea.modulos.pedidos;

import mx.sierrasurenlinea.plataforma.catalogo.model.Modulo;
import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.modulos.pedidos.PedidoDtos.ComidaPedida;
import mx.sierrasurenlinea.modulos.pedidos.PedidoDtos.LineaPedida;
import mx.sierrasurenlinea.modulos.pedidos.PedidoDtos.NuevoPedido;
import mx.sierrasurenlinea.modulos.pedidos.PedidoDtos.OrdenPersona;
import mx.sierrasurenlinea.modulos.pedidos.PedidoDtos.PedidoCarrito;
import mx.sierrasurenlinea.modulos.pedidos.PedidoDtos.PedidoRegistrado;
import mx.sierrasurenlinea.modulos.pedidos.PedidoDtos.RenglonComida;
import mx.sierrasurenlinea.plataforma.avisos.Notificador;
import mx.sierrasurenlinea.plataforma.catalogo.model.ModoPedido;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.catalogo.model.OpcionesPlatillo;
import mx.sierrasurenlinea.plataforma.catalogo.model.Platillo;
import mx.sierrasurenlinea.plataforma.catalogo.model.Producto;
import mx.sierrasurenlinea.plataforma.catalogo.model.Restaurante;
import mx.sierrasurenlinea.plataforma.catalogo.model.TipoEncargo;
import mx.sierrasurenlinea.plataforma.catalogo.model.TipoNegocio;
import mx.sierrasurenlinea.plataforma.clientes.Cliente;
import mx.sierrasurenlinea.plataforma.colonias.Colonia;
import mx.sierrasurenlinea.plataforma.comun.Errores;
import mx.sierrasurenlinea.plataforma.comun.Ubicacion;
import mx.sierrasurenlinea.plataforma.historial.Bitacora;
import mx.sierrasurenlinea.plataforma.historial.Cambios;
import mx.sierrasurenlinea.plataforma.ordenes.Anticipos;
import mx.sierrasurenlinea.plataforma.ordenes.Pedido;
import mx.sierrasurenlinea.plataforma.ordenes.PedidoLinea;
import mx.sierrasurenlinea.plataforma.ordenes.ReservaDeCita;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * Registro de los pedidos que hace el cliente en el sitio: encargos (mandados, viajes y comida) y
 * pedidos con carrito (compra, renta y citas). Los precios y nombres se toman del catálogo, no del
 * navegador. Cada registro corre en su propia transacción y, al terminar, avisa al negocio.
 */
@ApplicationScoped
public class RegistroDePedidos {

    @Inject
    Notificador notificador;

    @Inject
    Anticipos anticipos;

    @Inject
    ReservaDeCita reservas;

    /** Quién pide: los datos de la cuenta, salvo que mande otro nombre o teléfono. */
    public record Solicitante(Long clienteId, String nombre, String telefono, boolean probador) {

        public static Solicitante de(Cliente cliente, String nombre, String telefono) {
            String tel = telefono == null || telefono.isBlank() ? cliente.telefono : Cliente.normalizarTelefono(telefono);
            if (tel == null) {
                throw Errores.de(Status.BAD_REQUEST, "El teléfono debe tener 10 dígitos.");
            }
            return new Solicitante(cliente.id, nombre == null || nombre.isBlank() ? cliente.nombre : nombre.trim(), tel,
                    cliente.probador);
        }
    }

    // ------------------------------------------------------------------ Encargos

    /** Encargos de Encarguitos (mandados, viajes y comida). */
    public PedidoRegistrado encargo(NuevoPedido req, Solicitante s) {
        if (!TipoEncargo.MODOS.contains(req.modo())) {
            throw Errores.de(Status.BAD_REQUEST, "Tipo de encargo no válido.");
        }
        Ubicacion punto = Ubicacion.de(req.lat(), req.lng());
        PedidoRegistrado r = QuarkusTransaction.requiringNew().call(() -> {
            Negocio n = Negocio.visiblePorSlug(req.negocio(), s.probador())
                    .filter(x -> x.tipo == TipoNegocio.SERVICIO)
                    .orElseThrow(() -> Errores.de(Status.BAD_REQUEST, "Ese negocio no recibe pedidos en línea."));
            Pedido p = new Pedido();
            p.negocio = n;
            p.tipo = req.tipo().trim();
            p.modo = req.modo();
            p.clienteNombre = s.nombre();
            p.cliente = Cliente.findById(s.clienteId());
            p.prueba = s.probador();
            p.clienteTelefono = s.telefono();
            p.entregar = req.entregar().trim();
            p.zona = req.zona() == null || req.zona().isBlank() ? null : req.zona().trim();
            colonia(p, req.colonia(), req.coloniaOtra());
            if (punto != null) {
                p.lat = punto.lat();
                p.lng = punto.lng();
            }
            p.cuando = limpio(req.cuando());
            p.totalEstimado = req.total();
            List<PedidoLinea> lineas = List.of();
            if (TipoEncargo.COMIDA.equals(req.modo()) && req.comida() != null) {
                lineas = lineasDeComida(n, req.comida(), s.nombre());
                BigDecimal comida = lineas.stream().map(PedidoLinea::subtotal).reduce(BigDecimal.ZERO, BigDecimal::add);
                p.totalEstimado = comida.add(tarifa(n, p.zona));
            }
            p.mensaje = req.mensaje().trim();
            guardar(p, n, lineas);
            Bitacora.anotar(p.cliente, n, Bitacora.PEDIDO, p.id, "Hizo el pedido " + p.folio + " · " + p.tipo, null);
            return new PedidoRegistrado(p.id, p.folio, p.totalEstimado, null, null);
        });
        CompletableFuture.runAsync(() -> {
            notificador.pedidoNuevo(r.id());
            notificador.coloniaSolicitada(r.id());
        });
        return r;
    }

    // ------------------------------------------------------------------ Carrito

    /**
     * Pedido con carrito de cualquier negocio que vende o renta (o agenda citas). Si otro cliente
     * apartó la misma hora al mismo tiempo, responde 409.
     */
    public PedidoRegistrado carrito(PedidoCarrito req, Solicitante s) {
        try {
            return registrarCarrito(req, s);
        } catch (RuntimeException e) {
            if (reservas.esChoque(e)) {
                throw Errores.de(Status.CONFLICT, "Ese horario se acaba de ocupar. Elige otro.");
            }
            throw e;
        }
    }

    private PedidoRegistrado registrarCarrito(PedidoCarrito req, Solicitante s) {
        Ubicacion punto = Ubicacion.de(req.lat(), req.lng());
        PedidoRegistrado r = QuarkusTransaction.requiringNew().call(() -> {
            Negocio n = Negocio.visiblePorSlug(req.negocio(), s.probador())
                    .filter(x -> ModoPedido.conCarrito(x.modoPedido()))
                    .orElseThrow(() -> Errores.de(Status.BAD_REQUEST, "Ese negocio no recibe pedidos con carrito."));
            String modo = n.modoPedido();
            if (n.soloMayoresEdad && !req.mayorDeEdad()) {
                throw Errores.de(Status.BAD_REQUEST, "Confirma que eres mayor de 18 años.");
            }
            List<PedidoLinea> lineas = lineasDelCarrito(n, modo, req.lineas());
            BigDecimal total = lineas.stream().map(PedidoLinea::subtotal).reduce(BigDecimal.ZERO, BigDecimal::add);

            String entrega = entrega(modo, req.entrega());
            String entregar = limpio(req.entregar());
            boolean conAgenda = ModoPedido.CITA.equals(modo) && n.tieneModulo(Modulo.AGENDA);
            String cuando = limpio(req.cuando());
            validarDatos(modo, entrega, entregar, cuando, conAgenda, req.cita() != null);

            Pedido p = new Pedido();
            p.negocio = n;
            p.modo = modo;
            p.tipo = Pedido.tipoDe(modo, lineas);
            p.cliente = Cliente.findById(s.clienteId());
            p.prueba = s.probador();
            p.clienteNombre = s.nombre();
            p.clienteTelefono = s.telefono();
            p.entrega = entrega;
            p.entregar = entregar != null ? entregar
                    : ModoPedido.CITA.equals(modo) ? "Visita al negocio" : "Recoge en el negocio";
            p.cuando = cuando != null ? cuando : "Lo antes posible";
            p.notas = limpio(req.notas());
            if (Pedido.DOMICILIO.equals(entrega)) {
                colonia(p, req.colonia(), req.coloniaOtra());
            }
            // El punto en el mapa solo tiene sentido si se lleva a domicilio.
            if (punto != null && Pedido.DOMICILIO.equals(entrega)) {
                p.lat = punto.lat();
                p.lng = punto.lng();
            }
            p.totalEstimado = total;
            p.mensaje = req.mensaje().trim();
            guardar(p, n, lineas);
            if (conAgenda) {
                LocalDate fecha;
                LocalTime hora;
                try {
                    fecha = LocalDate.parse(req.cita().fecha());
                    hora = LocalTime.parse(req.cita().hora());
                } catch (DateTimeParseException e) {
                    throw Errores.de(Status.BAD_REQUEST, "Fecha u hora no válida.");
                }
                // Cada servicio ocupa sus bloques de la agenda (1 por defecto).
                reservas.apartar(p, fecha, hora, req.cita().empleadoId(), lineas);
            }
            // Anticipo en línea: la cita queda por pagar y el negocio recibe el aviso hasta que se paga.
            String pago = conAgenda ? anticipos.crear(p) : null;
            Bitacora.anotar(p.cliente, n, Bitacora.PEDIDO, p.id, "Hizo el pedido " + p.folio + " · " + p.tipo,
                    "Total aprox.: " + Cambios.texto(total) + (p.citaInicio == null ? "" : " · " + p.cuando));
            return new PedidoRegistrado(p.id, p.folio, total, p.citaInicio == null ? null : p.cuando, pago);
        });
        CompletableFuture.runAsync(() -> {
            if (r.pago() == null) {
                notificador.pedidoNuevo(r.id());
            }
            notificador.coloniaSolicitada(r.id());
        });
        return r;
    }

    /** Renglones del carrito: mismos productos se suman; todos deben ser de este negocio y estar disponibles. */
    private static List<PedidoLinea> lineasDelCarrito(Negocio n, String modo, List<LineaPedida> pedidas) {
        Map<Long, Integer> cantidades = new LinkedHashMap<>();
        for (LineaPedida l : pedidas) {
            cantidades.merge(l.productoId(), l.cantidad(), Integer::sum);
        }
        List<PedidoLinea> lineas = new ArrayList<>();
        for (Map.Entry<Long, Integer> e : cantidades.entrySet()) {
            Producto prod = Producto.buscarCompleto(e.getKey());
            if (prod == null || !prod.disponible || !prod.categoria.negocio.id.equals(n.id)) {
                throw Errores.de(Status.CONFLICT, "Uno de los productos ya no está disponible. Revisa tu pedido.");
            }
            PedidoLinea l = new PedidoLinea();
            l.producto = prod;
            l.nombre = prod.nombre;
            l.cantidad = ModoPedido.CITA.equals(modo) ? 1 : Math.min(e.getValue(), 99);
            l.precioUnitario = prod.precio;
            l.unidad = prod.unidadPrecio;
            l.orden = lineas.size();
            lineas.add(l);
        }
        return lineas;
    }

    /** Guarda el pedido con su folio y sus renglones. */
    private static void guardar(Pedido p, Negocio n, List<PedidoLinea> lineas) {
        p.creado = Instant.now();
        p.actualizado = p.creado;
        p.persistAndFlush();
        p.folio = Pedido.folioDe(n, p.id);
        for (PedidoLinea l : lineas) {
            l.pedido = p;
            l.persist();
        }
    }

    // ------------------------------------------------------------------ Reglas (sin base de datos)

    /** Cómo se entrega según el modo: la renta va a domicilio, la cita es en el negocio y la compra la elige el cliente. */
    static String entrega(String modo, String pedida) {
        return switch (modo) {
            case ModoPedido.RENTA -> Pedido.DOMICILIO;
            case ModoPedido.CITA -> Pedido.RECOGER;
            default -> Pedido.RECOGER.equals(pedida) ? Pedido.RECOGER : Pedido.DOMICILIO;
        };
    }

    /** Lo mínimo que debe traer el pedido según su modo (dirección, horario de la cita o fecha). */
    static void validarDatos(String modo, String entrega, String entregar, String cuando, boolean conAgenda,
                             boolean hayCita) {
        if (Pedido.DOMICILIO.equals(entrega) && entregar == null) {
            throw Errores.de(Status.BAD_REQUEST, ModoPedido.RENTA.equals(modo)
                    ? "Falta la dirección del evento." : "Falta a dónde lo llevamos.");
        }
        if (conAgenda && !hayCita) {
            throw Errores.de(Status.BAD_REQUEST, "Elige el día y la hora de tu cita.");
        }
        if (cuando == null && !ModoPedido.COMPRA.equals(modo) && !conAgenda) {
            throw Errores.de(Status.BAD_REQUEST, ModoPedido.RENTA.equals(modo)
                    ? "Falta la fecha del evento." : "Falta el día que quieres venir.");
        }
    }

    /** La colonia como se guarda: sin espacios de más y de máximo 100 letras; null si viene vacía. */
    static String nombreColonia(String colonia) {
        String nombre = limpio(colonia);
        if (nombre == null) {
            return null;
        }
        nombre = nombre.replaceAll("\\s+", " ");
        return nombre.length() > 100 ? nombre.substring(0, 100) : nombre;
    }

    static String limpio(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    // ------------------------------------------------------------------ Comida, tarifas y colonias

    /**
     * Renglones de comida con los precios del menú (no los del navegador). Cada renglón lleva
     * para quién es; si no se dice, es para quien pide.
     */
    static List<PedidoLinea> lineasDeComida(Negocio n, ComidaPedida c, String quienPide) {
        Restaurante r = Restaurante.findById(c.restauranteId());
        if (r == null || !r.negocio.id.equals(n.id) || !r.visible) {
            throw Errores.de(Status.BAD_REQUEST, "Ese lugar de comida ya no está disponible.");
        }
        List<PedidoLinea> lineas = new ArrayList<>();
        Set<String> personas = new HashSet<>();
        for (OrdenPersona o : c.ordenes()) {
            String persona = limpio(o.persona());
            persona = persona == null ? quienPide : persona;
            if (!personas.add(persona.toLowerCase())) {
                throw Errores.de(Status.BAD_REQUEST, "Hay dos órdenes para «" + persona + "».");
            }
            for (RenglonComida rc : o.renglones()) {
                Platillo pl = Platillo.findById(rc.platilloId());
                if (pl == null || !pl.restaurante.id.equals(r.id) || !pl.disponible) {
                    throw Errores.de(Status.CONFLICT, "Uno de los platillos ya no está disponible. Revisa tu pedido.");
                }
                OpcionesPlatillo.Cuenta cuenta;
                try {
                    cuenta = OpcionesPlatillo.cuenta(pl, rc.opciones());
                } catch (IllegalArgumentException e) {
                    throw Errores.de(Status.CONFLICT, e.getMessage());
                }
                PedidoLinea l = new PedidoLinea();
                l.platillo = pl;
                l.nombre = pl.nombre.length() > 120 ? pl.nombre.substring(0, 120) : pl.nombre;
                l.cantidad = rc.cantidad();
                l.precioUnitario = cuenta.precioUnitario();
                l.persona = persona.length() > 60 ? persona.substring(0, 60) : persona;
                l.detalle = cuenta.detalle();
                l.nota = limpio(rc.nota());
                l.orden = lineas.size();
                lineas.add(l);
            }
        }
        if (lineas.size() > 60) {
            throw Errores.de(Status.BAD_REQUEST, "Son demasiados platillos para un solo pedido.");
        }
        return lineas;
    }

    /** Precio de la tarifa de envío por su nombre (0 si no se encuentra o es un cargo extra). */
    static BigDecimal tarifa(Negocio n, String zona) {
        if (zona == null) {
            return BigDecimal.ZERO;
        }
        return Producto.<Producto>list("categoria.negocio = ?1 and nombre = ?2", n, zona).stream()
                .filter(t -> t.unidadPrecio == null || !t.unidadPrecio.startsWith("extra"))
                .map(t -> t.precio).findFirst().orElse(BigDecimal.ZERO);
    }

    /**
     * Guarda la colonia en el pedido. Si el cliente la escribió en «Otra» y no está en el catálogo,
     * queda como solicitud para que el administrador la revise (sin repetir: se suma a la que ya exista).
     */
    static void colonia(Pedido p, String colonia, boolean otra) {
        String nombre = nombreColonia(colonia);
        if (nombre == null) {
            return;
        }
        p.colonia = nombre;
        if (!otra) {
            return;
        }
        Optional<Colonia> existente = Colonia.porNombre(p.colonia);
        if (existente.isPresent() && Colonia.ACTIVA.equals(existente.get().estado)) {
            p.colonia = existente.get().nombre;   // ya estaba en la lista con otra escritura
            return;
        }
        p.coloniaOtra = true;
        Colonia c = existente.orElseGet(() -> {
            Colonia nueva = new Colonia();
            nueva.nombre = p.colonia;
            nueva.estado = Colonia.SOLICITADA;
            nueva.origen = "CLIENTE";
            nueva.persist();
            return nueva;
        });
        c.solicitudes++;
    }
}
