package mx.sierrasurenlinea.modulos.taxis;

import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.annotation.security.PermitAll;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import mx.sierrasurenlinea.modulos.taxis.TaxiDtos.FilaLista;
import mx.sierrasurenlinea.modulos.taxis.TaxiDtos.ViajesSitio;
import mx.sierrasurenlinea.plataforma.catalogo.model.Modulo;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.comun.Hora;
import mx.sierrasurenlinea.plataforma.pantallas.Pantallas;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;

/**
 * El tablero de la base para la TV del sitio: viajes en curso, programados, unidades y rol de turnos,
 * con el enlace de {@link Pantallas} (sin sesión y de solo lectura). La puede ver quien pase por la base:
 * van solo colonias, sin nombre ni teléfono del pasajero, y del chofer solo el nombre corto.
 */
@Path("/api/pantalla/taxis/{token}")
@Produces(MediaType.APPLICATION_JSON)
public class BaseEnTv {

    private static final int PROGRAMADOS = 6;

    @Inject
    Pantallas pantallas;

    @Inject
    TurnoDelDia turno;

    @Inject
    RolDeTurnos rol;

    @Inject
    Viajes viajes;

    /** {@code rol}: la fila en orden, o null si el sitio no lo usa. */
    public record BaseTv(String sitio, String color, LocalDateTime ahora, String turnoInicio, String turnoFin,
                         List<ViajeTv> viajes, List<ProgramadoTv> programados, List<UnidadTv> unidades, List<LugarTv> rol) {
    }

    /** {@code segundos}: cuánto lleva en ese estado; {@code ofrecidoA}: quién lo está contestando en el rol. */
    public record ViajeTv(String folio, String estado, long segundos, String origen, String destino, String unidad,
                          String chofer, String ofrecidoA) {
    }

    public record ProgramadoTv(String folio, LocalDateTime hora, String origen, String destino, String chofer) {
    }

    /** {@code estado}: el del pase de lista; {@code enViaje}: folio del viaje que trae. */
    public record UnidadTv(String numero, String chofer, String estado, String enViaje) {
    }

    public record LugarTv(int lugar, String unidad, String chofer, String ofrecido) {
    }

    @GET
    @PermitAll
    public BaseTv base(@PathParam("token") String token) {
        Long id = QuarkusTransaction.requiringNew().call(() -> pantallas.abrir(token, Modulo.TAXIS).id);
        Instant ahora = Instant.now();
        rol.alDia(id, ahora);
        return QuarkusTransaction.requiringNew().call(() -> {
            viajes.procesarProgramados(ahora);
            return base(Negocio.findById(id), ahora);
        });
    }

    private BaseTv base(Negocio n, Instant ahora) {
        TaxiSitio t = TaxiSitio.de(n);
        ViajesSitio v = Viajes.deSitio(n);
        return new BaseTv(n.nombre, n.colorPrimario, Hora.ahora(), t.turnoInicio.toString(), t.turnoFin.toString(),
                v.activos().stream().filter(x -> Pantallas.seMuestra(n, x.prueba())).map(x -> viaje(x, ahora)).toList(),
                v.programados().stream().filter(x -> Pantallas.seMuestra(n, x.prueba())).limit(PROGRAMADOS).map(x -> new ProgramadoTv(x.folio(),
                        LocalDateTime.ofInstant(x.programadoPara(), Hora.ZONA), x.origen(), x.destino(), corto(x.chofer()))).toList(),
                turno.lista(n).stream().filter(f -> f.unidad() != null).map(BaseEnTv::unidad).toList(),
                v.rol().activo() ? v.rol().fila().stream()
                        .map(l -> new LugarTv(l.lugar(), l.unidad(), corto(l.chofer()), l.ofrecido())).toList() : null);
    }

    private static ViajeTv viaje(Viajes.ViajeDto v, Instant ahora) {
        Instant desde = switch (v.estado()) {
            case Viaje.ASIGNADO -> v.asignado();
            case Viaje.LLEGO -> v.llego();
            case Viaje.A_BORDO -> v.aBordo();
            default -> v.creado();
        };
        return new ViajeTv(v.folio(), v.estado(), desde == null ? 0 : Math.max(0, ahora.getEpochSecond() - desde.getEpochSecond()),
                v.origen(), v.destino(), v.unidad() == null ? null : v.unidad().numero(), corto(v.chofer()),
                v.oferta() == null ? null : corto(v.oferta().chofer()));
    }

    private static UnidadTv unidad(FilaLista f) {
        return new UnidadTv(f.unidad().numero(), corto(f.chofer()), f.dia() == null ? Asistencia.SIN_LISTA : f.dia().estado(), f.enViaje());
    }

    private static String corto(TaxiDtos.ChoferBreve c) {
        return c == null ? null : Pantallas.nombreCorto(c.nombre());
    }
}
