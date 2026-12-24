package mx.sierrasurenlinea.modulos.escolar;

import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.modulos.escolar.CobranzaDtos.Adeudo;
import mx.sierrasurenlinea.modulos.escolar.CobranzaDtos.Aplicacion;
import mx.sierrasurenlinea.modulos.escolar.CobranzaDtos.BecaDto;
import mx.sierrasurenlinea.modulos.escolar.CobranzaDtos.CargoDto;
import mx.sierrasurenlinea.modulos.escolar.CobranzaDtos.ConceptoDto;
import mx.sierrasurenlinea.modulos.escolar.CobranzaDtos.ConfigCobranza;
import mx.sierrasurenlinea.modulos.escolar.CobranzaDtos.EdicionBeca;
import mx.sierrasurenlinea.modulos.escolar.CobranzaDtos.EdicionConcepto;
import mx.sierrasurenlinea.modulos.escolar.CobranzaDtos.EstadoDeCuenta;
import mx.sierrasurenlinea.modulos.escolar.CobranzaDtos.GeneracionDeCargos;
import mx.sierrasurenlinea.modulos.escolar.CobranzaDtos.NuevoCargo;
import mx.sierrasurenlinea.modulos.escolar.CobranzaDtos.NuevoPago;
import mx.sierrasurenlinea.modulos.escolar.CobranzaDtos.PagoDto;
import mx.sierrasurenlinea.modulos.escolar.CobranzaDtos.PagoEnLineaDto;
import mx.sierrasurenlinea.modulos.escolar.CobranzaDtos.Recibo;
import mx.sierrasurenlinea.modulos.escolar.CobranzaDtos.ResultadoGeneracion;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.comun.Errores;
import mx.sierrasurenlinea.plataforma.comun.Hora;
import mx.sierrasurenlinea.plataforma.historial.Bitacora;
import mx.sierrasurenlinea.plataforma.seguridad.Usuario;
import org.jboss.logging.Logger;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static mx.sierrasurenlinea.modulos.escolar.ConfiguracionEscolar.ENTIDAD;

/**
 * Cobranza de una escuela: conceptos, becas, cargos (mensuales o sueltos), recargos por pagar tarde,
 * pagos en caja con folio, cancelaciones, estado de cuenta y adeudos. Todo cambio queda en la
 * bitácora. Corre en la transacción de quien llama, salvo el recargo diario.
 */
@ApplicationScoped
public class Cobranza {

    /** Los pagos en línea que se listan; los anteriores están en la cuenta de cada alumno. */
    static final int MAXIMO_EN_LINEA = 200;

    private static final Logger LOG = Logger.getLogger(Cobranza.class);

    // ---------------------------------------------------------------- Reglas y conceptos

    public ConfigCobranza configuracion(Negocio n) {
        CobranzaConfig c = CobranzaConfig.de(n);
        return new ConfigCobranza(c.diaLimite, c.recargoMonto, c.recargoPorcentaje);
    }

    public ConfigCobranza guardarConfiguracion(Negocio n, ConfigCobranza e, Usuario quien) {
        CobranzaConfig c = CobranzaConfig.deOCrear(n);
        c.diaLimite = e.diaLimite();
        c.recargoMonto = ReglasDeCobranza.pesos(e.recargoMonto());
        c.recargoPorcentaje = e.recargoPorcentaje().setScale(2, java.math.RoundingMode.HALF_UP);
        c.actualizado = Instant.now();
        Bitacora.anotar(quien, n, ENTIDAD, n.id, "Cambió las reglas de cobranza",
                "Vence el día " + c.diaLimite + " · recargo $" + c.recargoMonto + " + " + c.recargoPorcentaje + " %");
        return configuracion(n);
    }

    public List<ConceptoDto> conceptos(Negocio n) {
        return Concepto.<Concepto>list("negocio = ?1 order by activo desc, tipo, nombre", n).stream().map(ConceptoDto::de).toList();
    }

    public ConceptoDto crearConcepto(Negocio n, EdicionConcepto e, Usuario quien) {
        Concepto c = new Concepto();
        c.negocio = n;
        aplicar(n, c, e);
        c.persist();
        Bitacora.anotar(quien, n, ENTIDAD, c.id, "Agregó el concepto " + c.nombre, c.tipo + " · $" + c.monto);
        return ConceptoDto.de(c);
    }

    public ConceptoDto editarConcepto(Negocio n, Long id, EdicionConcepto e, Usuario quien) {
        Concepto c = concepto(n, id);
        aplicar(n, c, e);
        Bitacora.anotar(quien, n, ENTIDAD, c.id, "Editó el concepto " + c.nombre,
                c.tipo + " · $" + c.monto + (c.activo ? "" : " · desactivado"));
        return ConceptoDto.de(c);
    }

    private static void aplicar(Negocio n, Concepto c, EdicionConcepto e) {
        String tipo = e.tipo().trim().toUpperCase(Locale.ROOT);
        if (!Concepto.TIPOS.contains(tipo)) {
            throw Errores.de(Status.BAD_REQUEST, "El tipo debe ser COLEGIATURA, INSCRIPCION, REINSCRIPCION u OTRO.");
        }
        String nombre = ControlDeAlumnos.texto(e.nombre());
        long repetidos = c.id == null ? Concepto.count("negocio = ?1 and nombre = ?2", n, nombre)
                : Concepto.count("negocio = ?1 and nombre = ?2 and id <> ?3", n, nombre, c.id);
        if (repetidos > 0) {
            throw Errores.de(Status.CONFLICT, "Ya existe el concepto " + nombre + ".");
        }
        c.nombre = nombre;
        c.tipo = tipo;
        c.nivel = e.nivel() == null || e.nivel().isBlank() ? null : Nivel.de(e.nivel());
        c.monto = ReglasDeCobranza.pesos(e.monto());
        c.activo = e.activo();
    }

    static Concepto concepto(Negocio n, Long id) {
        Concepto c = Concepto.findById(id);
        if (c == null || !c.negocio.id.equals(n.id)) {
            throw Errores.de(Status.NOT_FOUND, "No existe ese concepto.");
        }
        return c;
    }

    // ---------------------------------------------------------------- Becas

    /** Pone, cambia o quita (0 %) la beca del alumno en el ciclo actual. Aplica a las colegiaturas que se generen después. */
    public BecaDto guardarBeca(Negocio n, Long alumnoId, EdicionBeca e, Usuario quien) {
        Alumno a = ControlDeAlumnos.alumno(n, alumnoId);
        CicloEscolar c = CicloEscolar.actualDe(n)
                .orElseThrow(() -> Errores.de(Status.CONFLICT, "La escuela todavía no tiene ciclo actual."));
        Beca b = Beca.de(a, c).orElse(null);
        if (e.porcentaje().signum() == 0) {
            if (b != null) {
                b.delete();
                Bitacora.anotar(quien, n, ENTIDAD, a.id, "Quitó la beca de " + a.nombreCompleto(), "Ciclo " + c.nombre);
            }
            return new BecaDto(a.id, c.id, c.nombre, BigDecimal.ZERO, null);
        }
        if (b == null) {
            b = new Beca();
            b.alumno = a;
            b.ciclo = c;
        }
        b.porcentaje = e.porcentaje().setScale(2, java.math.RoundingMode.HALF_UP);
        b.motivo = e.motivo() == null || e.motivo().isBlank() ? null : e.motivo().trim();
        b.persist();
        Bitacora.anotar(quien, n, ENTIDAD, a.id, "Dio beca de " + b.porcentaje + " % a " + a.nombreCompleto(),
                "Ciclo " + c.nombre + (b.motivo == null ? "" : " · " + b.motivo));
        return new BecaDto(a.id, c.id, c.nombre, b.porcentaje, b.motivo);
    }

    // ---------------------------------------------------------------- Cargos

    /**
     * Genera el cargo de un concepto y un mes para todos los inscritos del ciclo actual (del nivel del
     * concepto, si tiene). No repite: si el alumno ya tiene ese concepto en ese mes, lo deja igual. La
     * beca del alumno se descuenta de la colegiatura.
     */
    public ResultadoGeneracion generarCargos(Negocio n, GeneracionDeCargos e, Usuario quien) {
        Concepto c = concepto(n, e.conceptoId());
        if (!c.activo) {
            throw Errores.de(Status.CONFLICT, "El concepto " + c.nombre + " está desactivado.");
        }
        YearMonth periodo = ReglasDeCobranza.periodo(e.periodo());
        CicloEscolar ciclo = CicloEscolar.actualDe(n)
                .orElseThrow(() -> Errores.de(Status.CONFLICT, "La escuela todavía no tiene ciclo actual."));
        LocalDate vence = e.vence() != null ? e.vence()
                : ReglasDeCobranza.vencimiento(periodo, CobranzaConfig.de(n).diaLimite);
        List<Inscripcion> inscritos = Inscripcion.<Inscripcion>list(
                "select i from Inscripcion i join fetch i.alumno join fetch i.grupo where i.ciclo = ?1 and i.estado = ?2"
                        + " and i.alumno.estado = ?3", ciclo, Inscripcion.INSCRITO, Alumno.ACTIVO);
        int generados = 0;
        int yaExistian = 0;
        BigDecimal total = BigDecimal.ZERO;
        for (Inscripcion i : inscritos) {
            if (c.nivel != null && c.nivel != i.grupo.nivel) {
                continue;
            }
            if (Cargo.count("alumno = ?1 and concepto = ?2 and periodo = ?3", i.alumno, c, periodo.toString()) > 0) {
                yaExistian++;
                continue;
            }
            Cargo g = nuevoCargo(n, i.alumno, ciclo, c, c.monto, c.nombre + " " + ReglasDeCobranza.mes(periodo), vence);
            g.periodo = periodo.toString();
            if (c.esColegiatura()) {
                g.descuento = ReglasDeCobranza.descuento(g.monto, Beca.de(i.alumno, ciclo).map(b -> b.porcentaje).orElse(null));
            }
            cerrarSiPagado(g);
            g.persist();
            generados++;
            total = total.add(g.saldo());
        }
        Bitacora.anotar(quien, n, ENTIDAD, c.id, "Generó " + c.nombre + " de " + ReglasDeCobranza.mes(periodo),
                generados + " cargos por $" + ReglasDeCobranza.pesos(total) + " · " + yaExistian + " ya existían");
        return new ResultadoGeneracion(generados, yaExistian, ReglasDeCobranza.pesos(total));
    }

    /** Un cargo suelto a un alumno (uniforme, libro, excursión…). */
    public EstadoDeCuenta cargar(Negocio n, Long alumnoId, NuevoCargo e, Usuario quien) {
        Alumno a = ControlDeAlumnos.alumno(n, alumnoId);
        Concepto c = concepto(n, e.conceptoId());
        if (!c.activo) {
            throw Errores.de(Status.CONFLICT, "El concepto " + c.nombre + " está desactivado.");
        }
        BigDecimal monto = e.monto() == null ? c.monto : ReglasDeCobranza.pesos(e.monto());
        String descripcion = e.descripcion() == null || e.descripcion().isBlank() ? c.nombre : ControlDeAlumnos.texto(e.descripcion());
        Cargo g = nuevoCargo(n, a, CicloEscolar.actualDe(n).orElse(null), c, monto, descripcion,
                e.vence() == null ? Hora.hoy() : e.vence());
        g.persist();
        Bitacora.anotar(quien, n, ENTIDAD, a.id, "Cargó " + g.descripcion + " a " + a.nombreCompleto(), "$" + g.monto);
        return estadoDeCuenta(n, alumnoId);
    }

    /** Cancela un cargo que no tiene pagos (se capturó mal o la escuela lo perdona). */
    public EstadoDeCuenta cancelarCargo(Negocio n, Long alumnoId, Long cargoId, Usuario quien) {
        Alumno a = ControlDeAlumnos.alumno(n, alumnoId);
        Cargo g = Cargo.findById(cargoId);
        if (g == null || !g.alumno.id.equals(a.id)) {
            throw Errores.de(Status.NOT_FOUND, "No existe ese cargo.");
        }
        if (g.pagado.signum() > 0) {
            throw Errores.de(Status.CONFLICT, "El cargo ya tiene pagos; cancela primero esos pagos.");
        }
        if (!Cargo.CANCELADO.equals(g.estado)) {
            g.estado = Cargo.CANCELADO;
            g.actualizado = Instant.now();
            Bitacora.anotar(quien, n, ENTIDAD, a.id, "Canceló el cargo " + g.descripcion + " de " + a.nombreCompleto(),
                    "$" + g.monto);
        }
        return estadoDeCuenta(n, alumnoId);
    }

    private static Cargo nuevoCargo(Negocio n, Alumno a, CicloEscolar ciclo, Concepto c, BigDecimal monto,
                                    String descripcion, LocalDate vence) {
        Cargo g = new Cargo();
        g.negocio = n;
        g.alumno = a;
        g.ciclo = ciclo;
        g.concepto = c;
        g.monto = monto;
        g.descripcion = descripcion.length() > 120 ? descripcion.substring(0, 120) : descripcion;
        g.vence = vence;
        return g;
    }

    private static void cerrarSiPagado(Cargo g) {
        g.estado = g.saldo().signum() <= 0 ? Cargo.PAGADO : Cargo.PENDIENTE;
    }

    // ---------------------------------------------------------------- Recargos

    /**
     * Pone el recargo a las colegiaturas vencidas que todavía no lo tienen (una sola vez por cargo).
     * Corre cada mañana y también al consultar un estado de cuenta o los adeudos, por si el servidor
     * estuvo dormido. Con alumno = null revisa a toda la escuela.
     */
    public int aplicarRecargos(Negocio n, Alumno alumno, LocalDate hoy) {
        CobranzaConfig cfg = CobranzaConfig.de(n);
        if (cfg.recargoMonto.signum() == 0 && cfg.recargoPorcentaje.signum() == 0) {
            return 0;
        }
        String q = "select g from Cargo g join fetch g.concepto where g.negocio = ?1 and g.estado = ?2 and g.vence < ?3"
                + " and g.recargo = 0 and g.concepto.tipo = ?4" + (alumno == null ? "" : " and g.alumno = ?5");
        List<Cargo> vencidos = alumno == null
                ? Cargo.<Cargo>list(q, n, Cargo.PENDIENTE, hoy, Concepto.COLEGIATURA)
                : Cargo.<Cargo>list(q, n, Cargo.PENDIENTE, hoy, Concepto.COLEGIATURA, alumno);
        for (Cargo g : vencidos) {
            g.recargo = ReglasDeCobranza.recargo(cfg.recargoMonto, cfg.recargoPorcentaje, g.saldo());
            g.actualizado = Instant.now();
        }
        return vencidos.size();
    }

    /** Cada mañana a las 6:15 (hora del centro), los recargos de todas las escuelas. */
    @Scheduled(cron = "0 15 6 * * ?", timeZone = "America/Mexico_City", identity = "escolar-recargos",
            concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void recargosDelDia() {
        try {
            int total = recargosDeTodas(Hora.hoy());
            if (total > 0) {
                LOG.infof("Escolar: %d recargos aplicados", total);
            }
        } catch (RuntimeException e) {
            LOG.warn("Escolar: no se pudieron aplicar los recargos", e);
        }
    }

    @Transactional
    int recargosDeTodas(LocalDate hoy) {
        List<Negocio> escuelas = CobranzaConfig.<CobranzaConfig>list("recargoMonto > 0 or recargoPorcentaje > 0")
                .stream().map(c -> c.negocio).toList();
        return escuelas.stream().mapToInt(n -> aplicarRecargos(n, null, hoy)).sum();
    }

    // ---------------------------------------------------------------- Pagos

    /**
     * Registra un pago en caja y lo aplica a los cargos elegidos o, si no se eligen, a los más antiguos.
     * No se acepta pagar más de lo que se debe. Le da el siguiente folio de recibo de la escuela.
     */
    public PagoDto registrarPago(Negocio n, Long alumnoId, NuevoPago e, Usuario quien) {
        Alumno a = ControlDeAlumnos.alumno(n, alumnoId);
        String forma = e.forma().trim().toUpperCase(Locale.ROOT);
        if (!PagoEscolar.FORMAS.contains(forma)) {
            throw Errores.de(Status.BAD_REQUEST, "La forma de pago debe ser EFECTIVO, TRANSFERENCIA, TARJETA o CHEQUE.");
        }
        LocalDate hoy = Hora.hoy();
        LocalDate fecha = e.fecha() == null ? hoy : e.fecha();
        if (fecha.isAfter(hoy)) {
            throw Errores.de(Status.BAD_REQUEST, "La fecha del pago no puede ser futura.");
        }
        aplicarRecargos(n, a, hoy);
        List<Cargo> cargos = cargosAPagar(a, e.cargos());
        BigDecimal monto = ReglasDeCobranza.pesos(e.monto());
        List<BigDecimal> partes = ReglasDeCobranza.repartir(monto, cargos.stream().map(Cargo::saldo).toList());
        String referencia = e.referencia() == null || e.referencia().isBlank() ? null : e.referencia().trim();
        PagoEscolar p = guardarPago(n, a, monto, forma, referencia, fecha, cargos, partes, quien);
        Bitacora.anotar(quien, n, ENTIDAD, a.id, "Recibió $" + p.monto + " de " + a.nombreCompleto() + " (folio " + p.folio + ")",
                forma + (p.referencia == null ? "" : " · " + p.referencia));
        return pagoDto(p);
    }

    /** Lo que se registró de un pago en línea: el recibo y lo que no tuvo a qué aplicarse. */
    public record PagoAplicado(PagoEscolar pago, BigDecimal diferencia) {
    }

    /**
     * Registra un pago que ya se cobró en línea: va primero a los cargos que eligió el tutor (los que
     * sigan pendientes) y luego a los demás pendientes, del más antiguo al más nuevo. Como el dinero ya
     * se recibió, nunca se rechaza: lo que sobre queda como diferencia para que la escuela lo resuelva.
     */
    public PagoAplicado registrarPagoEnLinea(Negocio n, Alumno a, BigDecimal monto, String referencia, List<Long> elegidos) {
        aplicarRecargos(n, a, Hora.hoy());
        List<Cargo> cargos = new ArrayList<>();
        for (Long id : elegidos) {
            Cargo g = Cargo.findById(id);
            if (g != null && g.alumno.id.equals(a.id) && Cargo.PENDIENTE.equals(g.estado)) {
                cargos.add(g);
            }
        }
        for (Cargo g : Cargo.<Cargo>list("alumno = ?1 and estado = ?2 order by vence, id", a, Cargo.PENDIENTE)) {
            if (!cargos.contains(g)) {
                cargos.add(g);
            }
        }
        BigDecimal total = ReglasDeCobranza.pesos(monto);
        List<BigDecimal> partes = ReglasDeCobranza.repartirHasta(total, cargos.stream().map(Cargo::saldo).toList());
        BigDecimal aplicado = partes.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal diferencia = total.subtract(aplicado);
        String ref = referencia + (diferencia.signum() > 0 ? " · $" + ReglasDeCobranza.pesos(diferencia) + " sin aplicar" : "");
        PagoEscolar p = guardarPago(n, a, total, PagoEscolar.EN_LINEA, ref.length() > 60 ? ref.substring(0, 60) : ref,
                Hora.hoy(), cargos, partes, null);
        Bitacora.delSistema(n, ENTIDAD, a.id, "Pago en línea de $" + p.monto + " de " + a.nombreCompleto() + " (folio " + p.folio + ")",
                diferencia.signum() > 0 ? "$" + diferencia + " no tuvo cargo pendiente a qué aplicarse: devuélvelo o acredítalo." : referencia);
        return new PagoAplicado(p, diferencia);
    }

    private PagoEscolar guardarPago(Negocio n, Alumno a, BigDecimal monto, String forma, String referencia, LocalDate fecha,
                                    List<Cargo> cargos, List<BigDecimal> partes, Usuario quien) {
        // Bloquea las reglas de la escuela mientras se saca el folio: dos cajas a la vez no repiten número.
        CobranzaConfig.deOCrear(n);
        CobranzaConfig.findById(n.id, jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
        PagoEscolar p = new PagoEscolar();
        p.negocio = n;
        p.alumno = a;
        Integer ultimo = PagoEscolar.getEntityManager()
                .createQuery("select max(p.folio) from PagoEscolar p where p.negocio = ?1", Integer.class)
                .setParameter(1, n).getSingleResult();
        p.folio = ultimo == null ? 1 : ultimo + 1;
        p.monto = monto;
        p.forma = forma;
        p.referencia = referencia;
        p.fecha = fecha;
        p.usuario = quien;
        p.persist();
        for (int i = 0; i < cargos.size(); i++) {
            BigDecimal parte = partes.get(i);
            if (parte.signum() == 0) {
                continue;
            }
            Cargo g = cargos.get(i);
            PagoCargo pc = new PagoCargo();
            pc.pago = p;
            pc.cargo = g;
            pc.monto = parte;
            pc.persist();
            g.pagado = g.pagado.add(parte);
            g.actualizado = Instant.now();
            cerrarSiPagado(g);
        }
        return p;
    }

    private static List<Cargo> cargosAPagar(Alumno a, List<Long> elegidos) {
        if (elegidos == null || elegidos.isEmpty()) {
            return Cargo.list("alumno = ?1 and estado = ?2 order by vence, id", a, Cargo.PENDIENTE);
        }
        List<Cargo> cargos = new ArrayList<>();
        for (Long id : new java.util.LinkedHashSet<>(elegidos)) {
            Cargo g = Cargo.findById(id);
            if (g == null || !g.alumno.id.equals(a.id)) {
                throw Errores.de(Status.NOT_FOUND, "El cargo " + id + " no es de este alumno.");
            }
            if (!Cargo.PENDIENTE.equals(g.estado)) {
                throw Errores.de(Status.CONFLICT, "El cargo " + g.descripcion + " no está pendiente.");
            }
            cargos.add(g);
        }
        return cargos;
    }

    /** Cancela un pago: lo aplicado regresa a los cargos, que vuelven a quedar pendientes. El folio no se reusa. */
    public PagoDto cancelarPago(Negocio n, Long pagoId, String motivo, Usuario quien) {
        PagoEscolar p = PagoEscolar.findById(pagoId);
        if (p == null || !p.negocio.id.equals(n.id)) {
            throw Errores.de(Status.NOT_FOUND, "No existe ese pago.");
        }
        if (PagoEscolar.CANCELADO.equals(p.estado)) {
            throw Errores.de(Status.CONFLICT, "El pago con folio " + p.folio + " ya estaba cancelado.");
        }
        if (quien != null && PagoEscolar.EN_LINEA.equals(p.forma)) {
            throw Errores.de(Status.CONFLICT, "El pago con folio " + p.folio + " se hizo en línea: para cancelarlo, "
                    + "reembólsalo en Cobros en línea y el recibo se cancela solo.");
        }
        for (PagoCargo pc : PagoCargo.<PagoCargo>list("pago = ?1", p)) {
            Cargo g = pc.cargo;
            g.pagado = g.pagado.subtract(pc.monto);
            g.actualizado = Instant.now();
            if (!Cargo.CANCELADO.equals(g.estado)) {
                cerrarSiPagado(g);
            }
        }
        p.estado = PagoEscolar.CANCELADO;
        p.motivoCancelacion = motivo.trim();
        String accion = "Canceló el pago con folio " + p.folio + " de " + p.alumno.nombreCompleto();
        String detalle = "$" + p.monto + " · " + p.motivoCancelacion;
        if (quien == null) {
            Bitacora.delSistema(n, ENTIDAD, p.alumno.id, accion, detalle);
        } else {
            Bitacora.anotar(quien, n, ENTIDAD, p.alumno.id, accion, detalle);
        }
        return pagoDto(p);
    }

    // ---------------------------------------------------------------- Consultas

    public EstadoDeCuenta estadoDeCuenta(Negocio n, Long alumnoId) {
        Alumno a = ControlDeAlumnos.alumno(n, alumnoId);
        LocalDate hoy = Hora.hoy();
        aplicarRecargos(n, a, hoy);
        List<CargoDto> cargos = Cargo.<Cargo>list("select g from Cargo g join fetch g.concepto where g.alumno = ?1"
                + " order by g.vence desc, g.id desc", a).stream().map(g -> cargoDto(g, hoy)).toList();
        List<PagoDto> pagos = PagoEscolar.<PagoEscolar>list("alumno = ?1 order by fecha desc, folio desc", a).stream()
                .map(Cobranza::pagoDto).toList();
        BigDecimal saldo = cargos.stream().map(CargoDto::saldo).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal vencido = cargos.stream().filter(CargoDto::vencido).map(CargoDto::saldo).reduce(BigDecimal.ZERO, BigDecimal::add);
        BecaDto beca = CicloEscolar.actualDe(n).flatMap(c -> Beca.de(a, c))
                .map(b -> new BecaDto(a.id, b.ciclo.id, b.ciclo.nombre, b.porcentaje, b.motivo)).orElse(null);
        return new EstadoDeCuenta(a.id, a.nombreCompleto(), ReglasDeCobranza.pesos(saldo), ReglasDeCobranza.pesos(vencido),
                beca, cargos, pagos);
    }

    /** Lo que debe un alumno: todo lo pendiente y, de eso, lo ya vencido. */
    record Saldo(BigDecimal total, BigDecimal vencido) {
        static final Saldo CERO = new Saldo(BigDecimal.ZERO, BigDecimal.ZERO);
    }

    /** Saldo por alumno (id) de los que tienen cargos pendientes, con los recargos al día. */
    Map<Long, Saldo> saldos(Negocio n) {
        LocalDate hoy = Hora.hoy();
        aplicarRecargos(n, null, hoy);
        Map<Long, Saldo> saldos = new LinkedHashMap<>();
        for (Cargo g : Cargo.<Cargo>list("negocio = ?1 and estado = ?2", n, Cargo.PENDIENTE)) {
            BigDecimal vencido = g.vence.isBefore(hoy) ? g.saldo() : BigDecimal.ZERO;
            saldos.merge(g.alumno.id, new Saldo(ReglasDeCobranza.pesos(g.saldo()), ReglasDeCobranza.pesos(vencido)),
                    (a, b) -> new Saldo(a.total().add(b.total()), a.vencido().add(b.vencido())));
        }
        return saldos;
    }

    /** Recibos aplicados (en caja y en línea) del mes en curso. */
    BigDecimal cobradoEnElMes(Negocio n) {
        return ReglasDeCobranza.pesos(PagoEscolar.<PagoEscolar>list("negocio = ?1 and estado = ?2 and fecha >= ?3",
                        n, PagoEscolar.APLICADO, Hora.hoy().withDayOfMonth(1)).stream()
                .map(p -> p.monto).reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    /** Alumnos con algo vencido, del que más debe al que menos, con el tutor que paga para cobrarle. */
    public List<Adeudo> adeudos(Negocio n) {
        LocalDate hoy = Hora.hoy();
        aplicarRecargos(n, null, hoy);
        List<Cargo> pendientes = Cargo.list("select g from Cargo g join fetch g.alumno where g.negocio = ?1 and g.estado = ?2",
                n, Cargo.PENDIENTE);
        Map<Alumno, List<Cargo>> porAlumno = new LinkedHashMap<>();
        pendientes.forEach(g -> porAlumno.computeIfAbsent(g.alumno, x -> new ArrayList<>()).add(g));
        CicloEscolar actual = CicloEscolar.actualDe(n).orElse(null);
        List<Adeudo> adeudos = new ArrayList<>();
        porAlumno.forEach((a, cargos) -> {
            List<Cargo> vencidos = cargos.stream().filter(g -> g.vence.isBefore(hoy)).toList();
            if (vencidos.isEmpty()) {
                return;
            }
            BigDecimal saldoVencido = vencidos.stream().map(Cargo::saldo).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal saldo = cargos.stream().map(Cargo::saldo).reduce(BigDecimal.ZERO, BigDecimal::add);
            String grupo = actual == null ? null : Inscripcion.de(a, actual)
                    .filter(i -> Inscripcion.INSCRITO.equals(i.estado)).map(i -> i.grupo.etiqueta()).orElse(null);
            AlumnoTutor paga = AlumnoTutor.<AlumnoTutor>find("alumno = ?1 and paga = true", a).firstResult();
            adeudos.add(new Adeudo(a.id, a.nombreCompleto(), grupo, vencidos.size(), ReglasDeCobranza.pesos(saldoVencido),
                    ReglasDeCobranza.pesos(saldo), paga == null ? null : paga.tutor.nombre,
                    paga == null ? null : paga.tutor.telefono));
        });
        adeudos.sort(Comparator.comparing(Adeudo::saldoVencido).reversed().thenComparing(Adeudo::alumno));
        return adeudos;
    }

    /** El recibo de un pago, también si se canceló (lo dice). */
    public Recibo recibo(Negocio n, Long pagoId) {
        PagoEscolar p = PagoEscolar.findById(pagoId);
        if (p == null || !p.negocio.id.equals(n.id)) {
            throw Errores.de(Status.NOT_FOUND, "No existe ese recibo.");
        }
        Alumno a = p.alumno;
        Grupo g = CicloEscolar.actualDe(n).flatMap(c -> Inscripcion.de(a, c))
                .filter(i -> Inscripcion.INSCRITO.equals(i.estado)).map(i -> i.grupo).orElse(null);
        NivelEscolar nivel = g == null ? null : NivelEscolar.de(n, g.nivel).orElse(null);
        AlumnoTutor paga = AlumnoTutor.<AlumnoTutor>find("alumno = ?1 and paga = true", a).firstResult();
        return new Recibo(n.nombre, nivel == null ? null : nivel.rvoe, nivel == null ? null : nivel.cct, n.direccion,
                n.telefono == null ? n.whatsapp : n.telefono, a.id, a.nombreCompleto(), g == null ? null : g.etiqueta(),
                paga == null ? null : paga.tutor.nombre, paga == null ? null : paga.tutor.telefono,
                p.usuario == null ? null : p.usuario.nombre, pagoDto(p));
    }

    /** Lo que pagaron las familias en línea, lo más reciente primero. Los intentos sin pagar no salen. */
    public List<PagoEnLineaDto> pagosEnLinea(Negocio n) {
        return PagoEnLineaEscolar.<PagoEnLineaEscolar>find("select p from PagoEnLineaEscolar p join fetch p.alumno join fetch p.pago"
                        + " left join fetch p.tutor where p.negocio = ?1 order by p.aplicado desc, p.id desc", n)
                .page(0, MAXIMO_EN_LINEA).stream()
                .map(p -> new PagoEnLineaDto(p.pago.id, p.pago.folio, p.alumno.id, p.alumno.nombreCompleto(),
                        p.tutor == null ? null : p.tutor.nombre, p.pago.monto, p.diferencia, p.aplicado,
                        PagoEnLineaEscolar.REEMBOLSADO.equals(p.estado)))
                .toList();
    }

    private static CargoDto cargoDto(Cargo g, LocalDate hoy) {
        BigDecimal saldo = ReglasDeCobranza.pesos(g.saldo());
        return new CargoDto(g.id, g.descripcion, g.concepto.nombre, g.concepto.tipo, g.periodo, g.monto, g.descuento,
                g.recargo, g.pagado, saldo, g.vence, g.estado, Cargo.PENDIENTE.equals(g.estado) && g.vence.isBefore(hoy));
    }

    private static PagoDto pagoDto(PagoEscolar p) {
        List<Aplicacion> aplicado = PagoCargo.<PagoCargo>list("pago = ?1 order by id", p).stream()
                .map(pc -> new Aplicacion(pc.cargo.id, pc.cargo.descripcion, pc.monto)).toList();
        return new PagoDto(p.id, p.folio, p.monto, p.forma, p.referencia, p.fecha, p.estado, p.motivoCancelacion, aplicado);
    }
}
