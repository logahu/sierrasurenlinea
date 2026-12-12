package mx.sierrasurenlinea.modulos.lealtad;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.modulos.lealtad.LealtadDtos.Ajuste;
import mx.sierrasurenlinea.modulos.lealtad.LealtadDtos.Configuracion;
import mx.sierrasurenlinea.modulos.lealtad.LealtadDtos.EdicionConfiguracion;
import mx.sierrasurenlinea.modulos.lealtad.LealtadDtos.EdicionRecompensa;
import mx.sierrasurenlinea.modulos.lealtad.LealtadDtos.MovimientoDto;
import mx.sierrasurenlinea.modulos.lealtad.LealtadDtos.RecompensaDto;
import mx.sierrasurenlinea.modulos.lealtad.LealtadDtos.ServicioGratis;
import mx.sierrasurenlinea.modulos.lealtad.LealtadDtos.Tarjeta;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.clientes.Cliente;
import mx.sierrasurenlinea.plataforma.comun.Errores;
import mx.sierrasurenlinea.plataforma.historial.Bitacora;
import mx.sierrasurenlinea.plataforma.ordenes.Pedido;
import mx.sierrasurenlinea.plataforma.seguridad.Usuario;

import java.time.Instant;
import java.util.List;

/**
 * El programa de lealtad de un negocio desde el panel: reglas de sellos y puntos, premios, canjes
 * por entregar y la tarjeta de un cliente (servicio gratis y ajustes). Todo cambio queda en la
 * bitácora. Corre dentro de la transacción de quien llama.
 */
@ApplicationScoped
public class ProgramaLealtad {

    /** Entidad de la bitácora para todo lo del programa de lealtad. */
    public static final String ENTIDAD = "LEALTAD";

    // ---------------------------------------------------------------- Configuración

    public Configuracion configuracion(Negocio n) {
        return dto(n, NegocioLealtad.de(n));
    }

    public Configuracion guardar(Negocio n, EdicionConfiguracion e, Usuario quien) {
        validar(e);
        NegocioLealtad l = NegocioLealtad.deOCrear(n);
        boolean antes = l.activo;
        l.activo = e.activo();
        l.sellosActivo = e.sellosActivo();
        l.sellosMeta = e.sellosMeta();
        l.gratisTope = e.gratisTope() == null || e.gratisTope().signum() == 0 ? null : e.gratisTope();
        l.puntosActivo = e.puntosActivo();
        l.pesosPorPunto = e.pesosPorPunto();
        l.terminos = limpio(e.terminos());
        l.actualizado = Instant.now();
        Bitacora.anotar(quien, n, ENTIDAD, n.id, accion(antes, l.activo),
                "Sellos: " + (l.sellosActivo ? "cada " + l.sellosMeta : "no") + " · Puntos: "
                        + (l.puntosActivo ? "1 por cada $" + l.pesosPorPunto : "no"));
        return dto(n, l);
    }

    private static Configuracion dto(Negocio n, NegocioLealtad l) {
        long clientes = MovimientoLealtad.getEntityManager().createQuery(
                        "select count(distinct m.cliente) from MovimientoLealtad m where m.negocio = ?1", Long.class)
                .setParameter(1, n).getSingleResult();
        long pendientes = MovimientoLealtad.count("negocio = ?1 and tipo = ?2 and estado = ?3", n,
                MovimientoLealtad.CANJE, MovimientoLealtad.PENDIENTE);
        return new Configuracion(l.activo, l.sellosActivo, l.sellosMeta, l.gratisTope, l.puntosActivo,
                l.pesosPorPunto, l.terminos, clientes, pendientes);
    }

    // ---------------------------------------------------------------- Premios

    public List<RecompensaDto> recompensas(Negocio n) {
        return Recompensa.<Recompensa>list("negocio = ?1 order by activa desc, orden, puntos, id", n).stream()
                .map(RecompensaDto::de).toList();
    }

    public RecompensaDto crearRecompensa(Negocio n, EdicionRecompensa e, Usuario quien) {
        Recompensa r = new Recompensa();
        r.negocio = n;
        aplicar(r, e);
        r.persist();
        Bitacora.anotar(quien, n, ENTIDAD, r.id, "Agregó el premio " + r.nombre, r.puntos + " puntos");
        return RecompensaDto.de(r);
    }

    public RecompensaDto editarRecompensa(Negocio n, Long id, EdicionRecompensa e, Usuario quien) {
        Recompensa r = Recompensa.findById(id);
        if (r == null || !r.negocio.id.equals(n.id)) {
            throw Errores.de(Status.NOT_FOUND, "No existe ese premio.");
        }
        aplicar(r, e);
        Bitacora.anotar(quien, n, ENTIDAD, r.id, "Editó el premio " + r.nombre,
                r.puntos + " puntos" + (r.activa ? "" : " (oculto)"));
        return RecompensaDto.de(r);
    }

    // ---------------------------------------------------------------- Canjes

    public List<MovimientoDto> canjes(Negocio n, boolean pendientes) {
        String q = "select m from MovimientoLealtad m join fetch m.cliente left join fetch m.recompensa"
                + " where m.negocio = ?1 and m.tipo = ?2 and m.estado " + (pendientes ? "= 'PENDIENTE'" : "<> 'PENDIENTE'")
                + " order by m.creado " + (pendientes ? "asc" : "desc");
        return MovimientoLealtad.<MovimientoLealtad>find(q, n, MovimientoLealtad.CANJE).page(0, 100).list().stream()
                .map(MovimientoDto::de).toList();
    }

    /** El negocio entrega el premio o cancela el canje (los puntos regresan al cliente). */
    public MovimientoDto cambiarCanje(Negocio n, Long id, String estado, Usuario quien) {
        MovimientoLealtad m = MovimientoLealtad.findById(id);
        if (m == null || !m.negocio.id.equals(n.id) || !MovimientoLealtad.CANJE.equals(m.tipo)) {
            throw Errores.de(Status.NOT_FOUND, "No existe ese canje.");
        }
        if (!MovimientoLealtad.PENDIENTE.equals(m.estado)) {
            throw Errores.de(Status.CONFLICT, "Ese canje ya se había cerrado.");
        }
        switch (estado) {
            case MovimientoLealtad.ENTREGADO -> {
                m.estado = MovimientoLealtad.ENTREGADO;
                m.actualizado = Instant.now();
            }
            case MovimientoLealtad.CANCELADO -> Lealtad.cancelarCanje(m);
            default -> throw Errores.de(Status.BAD_REQUEST, "Estado no válido.");
        }
        m.usuario = quien;
        Bitacora.anotar(quien, n, ENTIDAD, m.id,
                (MovimientoLealtad.ENTREGADO.equals(m.estado) ? "Entregó " : "Canceló el canje de ")
                        + m.recompensa.nombre + " a " + m.cliente.nombre, -m.puntos + " puntos");
        return MovimientoDto.de(m);
    }

    // ---------------------------------------------------------------- Tarjeta de un cliente

    public Tarjeta tarjeta(Negocio n, String telefono) {
        return tarjeta(n, cliente(telefono));
    }

    /** Aplica el servicio gratis que el cliente ya ganó (descuenta los sellos de la meta). */
    public Tarjeta servicioGratis(Negocio n, String telefono, ServicioGratis g, Usuario quien) {
        NegocioLealtad cfg = NegocioLealtad.de(n);
        if (!cfg.daSellos()) {
            throw Errores.de(Status.CONFLICT, "Los sellos no están activos en este negocio.");
        }
        Cliente c = cliente(telefono);
        Lealtad.Saldo s = Lealtad.saldo(n, c);
        if (s.gratisDisponibles() < 1) {
            throw Errores.de(Status.CONFLICT, "Le faltan " + s.sellosParaElSiguiente() + " servicios para el gratis.");
        }
        Pedido p = null;
        if (g.folio() != null && !g.folio().isBlank()) {
            p = Pedido.<Pedido>find("folio", g.folio().trim().toUpperCase()).firstResultOptional()
                    .filter(x -> x.negocio.id.equals(n.id))
                    .orElseThrow(() -> Errores.de(Status.NOT_FOUND, "No existe el pedido " + g.folio() + "."));
            if (MovimientoLealtad.count("pedido = ?1 and tipo = ?2", p, MovimientoLealtad.GRATIS) > 0) {
                throw Errores.de(Status.CONFLICT, "Ese pedido ya se dio gratis.");
            }
        }
        MovimientoLealtad m = nuevo(n, c, MovimientoLealtad.GRATIS, quien);
        m.pedido = p;
        m.sellos = -cfg.sellosMeta;
        String d = g.detalle() == null || g.detalle().isBlank() ? "Servicio gratis" : g.detalle().trim();
        m.detalle = d + (p == null ? "" : " (" + p.folio + ")");
        m.persist();
        Bitacora.anotar(quien, n, ENTIDAD, m.id, "Dio un servicio gratis a " + c.nombre, m.detalle);
        return tarjeta(n, c);
    }

    public Tarjeta ajuste(Negocio n, String telefono, Ajuste a, Usuario quien) {
        if (a.puntos() == 0 && a.sellos() == 0) {
            throw Errores.de(Status.BAD_REQUEST, "Escribe los puntos o sellos del ajuste.");
        }
        Cliente c = cliente(telefono);
        validarAjuste(Lealtad.saldo(n, c), a.puntos(), a.sellos());
        MovimientoLealtad m = nuevo(n, c, MovimientoLealtad.AJUSTE, quien);
        m.puntos = a.puntos();
        m.sellos = a.sellos();
        m.detalle = a.motivo().trim();
        m.persist();
        Bitacora.anotar(quien, n, ENTIDAD, m.id, "Ajustó la tarjeta de " + c.nombre,
                a.puntos() + " puntos, " + a.sellos() + " sellos: " + m.detalle);
        return tarjeta(n, c);
    }

    /** Saldo y últimos 50 movimientos de un cliente en el negocio (también lo ve el cliente). */
    public static Tarjeta tarjeta(Negocio n, Cliente c) {
        List<MovimientoDto> movs = MovimientoLealtad.<MovimientoLealtad>find(
                        "select m from MovimientoLealtad m join fetch m.cliente left join fetch m.recompensa"
                                + " left join fetch m.pedido where m.negocio = ?1 and m.cliente = ?2 order by m.creado desc, m.id desc",
                        n, c).page(0, 50).list().stream().map(MovimientoDto::de).toList();
        return new Tarjeta(c.id, c.nombre, c.telefono, Lealtad.saldo(n, c), movs);
    }

    private static MovimientoLealtad nuevo(Negocio n, Cliente c, String tipo, Usuario u) {
        MovimientoLealtad m = new MovimientoLealtad();
        m.negocio = n;
        m.cliente = c;
        m.tipo = tipo;
        m.usuario = u;
        m.creado = Instant.now();
        m.actualizado = m.creado;
        return m;
    }

    private static Cliente cliente(String telefono) {
        String tel = Cliente.normalizarTelefono(telefono);
        if (tel == null) {
            throw Errores.de(Status.BAD_REQUEST, "Escribe un teléfono de 10 dígitos.");
        }
        return Cliente.porTelefono(tel)
                .orElseThrow(() -> Errores.de(Status.NOT_FOUND, "No hay un cliente con ese teléfono."));
    }

    // ---------------------------------------------------------------- Reglas (sin base de datos)

    /** Un programa activo necesita sellos, puntos o ambos. */
    static void validar(EdicionConfiguracion e) {
        if (e.activo() && !e.sellosActivo() && !e.puntosActivo()) {
            throw Errores.de(Status.BAD_REQUEST, "Activa los sellos, los puntos o ambos.");
        }
    }

    static String accion(boolean antes, boolean ahora) {
        return antes == ahora ? "Cambió el programa de lealtad"
                : ahora ? "Activó el programa de lealtad" : "Desactivó el programa de lealtad";
    }

    /** Un ajuste no puede dejar puntos ni sellos en negativo. */
    static void validarAjuste(Lealtad.Saldo s, int puntos, int sellos) {
        if (s.puntos() + puntos < 0 || s.sellos() + sellos < 0) {
            throw Errores.de(Status.CONFLICT, "El saldo no puede quedar negativo.");
        }
    }

    static void aplicar(Recompensa r, EdicionRecompensa e) {
        r.nombre = e.nombre().trim();
        r.descripcion = limpio(e.descripcion());
        r.puntos = e.puntos();
        r.existencias = e.existencias();
        r.fotoUrl = limpio(e.fotoUrl());
        r.activa = e.activa();
        r.orden = e.orden();
    }

    static String limpio(String s) {
        String t = s == null ? null : s.trim();
        return t == null || t.isEmpty() ? null : t;
    }
}
