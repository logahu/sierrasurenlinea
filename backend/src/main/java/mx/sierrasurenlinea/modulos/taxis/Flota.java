package mx.sierrasurenlinea.modulos.taxis;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.modulos.taxis.TaxiDtos.ChoferDto;
import mx.sierrasurenlinea.modulos.taxis.TaxiDtos.ChoferNuevo;
import mx.sierrasurenlinea.modulos.taxis.TaxiDtos.EdicionChofer;
import mx.sierrasurenlinea.modulos.taxis.TaxiDtos.EdicionUnidad;
import mx.sierrasurenlinea.modulos.taxis.TaxiDtos.UnidadDto;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.clientes.Cliente;
import mx.sierrasurenlinea.plataforma.comun.Errores;
import mx.sierrasurenlinea.plataforma.comun.Hora;
import mx.sierrasurenlinea.plataforma.fotos.Avatares;
import mx.sierrasurenlinea.plataforma.historial.Bitacora;
import mx.sierrasurenlinea.plataforma.seguridad.Contrasenas;
import mx.sierrasurenlinea.plataforma.seguridad.Rol;
import mx.sierrasurenlinea.plataforma.seguridad.Usuario;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * La flota de un sitio de taxis: unidades (número económico, placas, titular) y choferes (cuenta,
 * licencia, foto). Todo cambio queda en la bitácora con el antes y el después. Corre dentro de la
 * transacción de quien llama.
 */
@ApplicationScoped
public class Flota {

    static final String UNIDAD = "UNIDAD";
    static final String CHOFER = "CHOFER";

    private static final SecureRandom AZAR = new SecureRandom();
    private static final String LETRAS = "abcdefghjkmnpqrstuvwxyz23456789";

    @Inject
    Avatares avatares;

    // ------------------------------------------------------------------ Unidades

    public List<UnidadDto> unidades(Negocio n) {
        return TaxiUnidad.<TaxiUnidad>list("negocio = ?1", n).stream()
                .sorted(Flota::porNumero).map(UnidadDto::de).toList();
    }

    public UnidadDto crearUnidad(Negocio n, EdicionUnidad e, Usuario quien) {
        TaxiUnidad u = new TaxiUnidad();
        u.negocio = n;
        aplicar(n, u, e);
        u.persist();
        Bitacora.anotar(quien, n, UNIDAD, u.id, "Dio de alta la " + u.etiqueta(), describir(u));
        return UnidadDto.de(u);
    }

    public UnidadDto editarUnidad(Negocio n, Long id, EdicionUnidad e, Usuario quien) {
        TaxiUnidad u = unidad(n, id);
        String antes = describir(u);
        aplicar(n, u, e);
        String despues = describir(u);
        if (!antes.equals(despues)) {
            Bitacora.anotar(quien, n, UNIDAD, u.id, "Editó la " + u.etiqueta(), antes + " → " + despues);
        }
        return UnidadDto.de(u);
    }

    private void aplicar(Negocio n, TaxiUnidad u, EdicionUnidad e) {
        String numero = e.numero().trim().toUpperCase();
        TaxiUnidad.<TaxiUnidad>find("negocio = ?1 and numero = ?2", n, numero).firstResultOptional()
                .filter(otra -> !otra.id.equals(u.id))
                .ifPresent(otra -> {
                    throw Errores.de(Status.CONFLICT, "Ya existe la unidad " + numero + ".");
                });
        u.numero = numero;
        u.placas = limpio(e.placas() == null ? null : e.placas().toUpperCase());
        u.modelo = limpio(e.modelo());
        u.color = limpio(e.color());
        u.titular = e.titularId() == null ? null : chofer(n, e.titularId());
        if (u.titular != null) {
            TaxiUnidad.<TaxiUnidad>find("negocio = ?1 and titular = ?2", n, u.titular).list().stream()
                    .filter(otra -> !otra.id.equals(u.id))
                    .findFirst()
                    .ifPresent(otra -> {
                        throw Errores.de(Status.CONFLICT, u.titular.nombre + " ya es titular de la unidad "
                                + otra.numero + ". Un chofer solo puede ser titular de una unidad.");
                    });
        }
        u.activa = e.activa();
    }

    /** La unidad del sitio, o 404. */
    public TaxiUnidad unidad(Negocio n, Long id) {
        TaxiUnidad u = TaxiUnidad.findById(id);
        if (u == null || !u.negocio.id.equals(n.id)) {
            throw Errores.de(Status.NOT_FOUND, "No existe esa unidad.");
        }
        return u;
    }

    static String describir(TaxiUnidad u) {
        List<String> p = new ArrayList<>();
        p.add("número " + u.numero);
        if (u.placas != null) p.add("placas " + u.placas);
        if (u.modelo != null) p.add(u.modelo);
        if (u.color != null) p.add(u.color);
        p.add("titular " + (u.titular == null ? "sin asignar" : u.titular.nombre));
        if (!u.activa) p.add("fuera de servicio");
        return String.join(", ", p);
    }

    /** Orden de las unidades: por número si son números («2» antes que «10»), si no, alfabético. */
    static int porNumero(TaxiUnidad a, TaxiUnidad b) {
        try {
            return Integer.compare(Integer.parseInt(a.numero), Integer.parseInt(b.numero));
        } catch (NumberFormatException e) {
            return a.numero.compareTo(b.numero);
        }
    }

    // ------------------------------------------------------------------ Choferes

    public List<ChoferDto> choferes(Negocio n) {
        return Usuario.<Usuario>list("negocio = ?1 and rol = ?2 order by activo desc, nombre", n, Rol.CHOFER)
                .stream().map(u -> choferDto(n, u)).toList();
    }

    /** Alta de chofer: crea su cuenta (entra con su teléfono) y su ficha. */
    public ChoferNuevo crearChofer(Negocio n, EdicionChofer e, Usuario quien) {
        Usuario u = new Usuario();
        u.telefono = telefonoLibre(e.telefono(), null);
        u.nombre = e.nombre().trim();
        u.rol = Rol.CHOFER;
        u.negocio = n;
        String contrasena = contrasenaNueva();
        u.contrasenaHash = Contrasenas.cifrar(contrasena);
        u.persist();
        TaxiChofer f = TaxiChofer.de(u);
        aplicar(f, e);
        Bitacora.anotar(quien, n, CHOFER, u.id, "Dio de alta al chofer " + u.nombre, describir(u, f));
        return new ChoferNuevo(choferDto(n, u), contrasena);
    }

    public ChoferDto editarChofer(Negocio n, Long id, EdicionChofer e, Usuario quien) {
        Usuario u = chofer(n, id);
        TaxiChofer f = TaxiChofer.de(u);
        String antes = describir(u, f);
        u.nombre = e.nombre().trim();
        u.telefono = telefonoLibre(e.telefono(), u);
        if (e.activo() != null) {
            u.activo = e.activo();
        }
        aplicar(f, e);
        String despues = describir(u, f);
        if (!antes.equals(despues)) {
            Bitacora.anotar(quien, n, CHOFER, u.id, "Editó al chofer " + u.nombre, antes + " → " + despues);
        }
        return choferDto(n, u);
    }

    /** Contraseña nueva para el chofer (la olvidó): solo se ve en esta respuesta. */
    public ChoferNuevo nuevaContrasena(Negocio n, Long id, Usuario quien) {
        Usuario u = chofer(n, id);
        String contrasena = contrasenaNueva();
        u.contrasenaHash = Contrasenas.cifrar(contrasena);
        u.intentosFallidos = 0;
        u.bloqueadoHasta = null;
        u.cerrarSesiones(); // cierra la app y el navegador donde estaba (pudo ser un celular perdido)
        Bitacora.anotar(quien, n, CHOFER, u.id, "Le dio contraseña nueva al chofer " + u.nombre, null);
        return new ChoferNuevo(choferDto(n, u), contrasena);
    }

    /** Permiso para subir la foto del chofer (la que verá el pasajero); luego se guarda con {@link #guardarFoto}. */
    public Avatares.PermisoFoto pedirFoto(Negocio n, Long id, String tipo, Long bytes) {
        Usuario u = chofer(n, id);
        return avatares.permiso(Avatares.carpetaDeUsuario(u.id), tipo, bytes);
    }

    public ChoferDto guardarFoto(Negocio n, Long id, String avatar, Usuario quien) {
        Usuario u = chofer(n, id);
        String carpeta = Avatares.carpetaDeUsuario(u.id);
        String antes = u.avatar;
        u.avatar = avatares.validar(avatar, carpeta);
        if (!Objects.equals(antes, u.avatar)) {
            avatares.borrarAnterior(antes, u.avatar, carpeta);
            Bitacora.anotar(quien, n, CHOFER, u.id,
                    (u.avatar == null ? "Quitó la foto de " : "Cambió la foto de ") + u.nombre,
                    (antes == null ? "sin foto" : "foto anterior") + " → " + (u.avatar == null ? "sin foto" : "foto nueva"));
        }
        return choferDto(n, u);
    }

    /** El chofer del sitio, o 404. */
    public Usuario chofer(Negocio n, Long id) {
        Usuario u = Usuario.findById(id);
        if (u == null || !Rol.CHOFER.equals(u.rol) || u.negocio == null || !u.negocio.id.equals(n.id)) {
            throw Errores.de(Status.NOT_FOUND, "No existe ese chofer en el sitio.");
        }
        return u;
    }

    private static void aplicar(TaxiChofer f, EdicionChofer e) {
        f.licencia = limpio(e.licencia() == null ? null : e.licencia().toUpperCase());
        f.licenciaVence = e.licenciaVence();
        f.notas = limpio(e.notas());
        f.actualizado = Instant.now();
    }

    static String describir(Usuario u, TaxiChofer f) {
        List<String> p = new ArrayList<>();
        p.add(u.nombre);
        p.add("tel. " + u.telefono);
        p.add("licencia " + (f.licencia == null ? "sin capturar" : f.licencia)
                + (f.licenciaVence == null ? "" : " vence " + f.licenciaVence));
        if (f.notas != null) p.add("notas: " + f.notas);
        if (!u.activo) p.add("sin acceso");
        return String.join(", ", p);
    }

    private ChoferDto choferDto(Negocio n, Usuario u) {
        LocalDate hoy = Hora.hoy();
        TaxiChofer f = TaxiChofer.<TaxiChofer>findByIdOptional(u.id).orElse(null);
        String titular = TaxiUnidad.<TaxiUnidad>find("negocio = ?1 and titular = ?2", n, u).firstResultOptional()
                .map(x -> x.numero).orElse(null);
        String delDia = ChoferDia.<ChoferDia>find("chofer = ?1 and llave.fecha = ?2", u, hoy).firstResultOptional()
                .map(x -> x.unidad.numero).orElse(null);
        LocalDate vence = f == null ? null : f.licenciaVence;
        return new ChoferDto(u.id, u.nombre, u.telefono, u.activo, f == null ? null : f.licencia, vence,
                vence != null && vence.isBefore(hoy), f == null ? null : f.notas, titular, delDia, u.dePrueba, u.avatar);
    }

    // ------------------------------------------------------------------ Utilidades

    static String limpio(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }

    /** El teléfono normalizado a 10 dígitos, si no es ya de otra cuenta del equipo. */
    static String telefonoLibre(String telefono, Usuario excepto) {
        String t = Cliente.normalizarTelefono(telefono);
        if (t == null) {
            throw Errores.de(Status.BAD_REQUEST, "El teléfono debe tener 10 dígitos.");
        }
        Usuario.<Usuario>find("telefono", t).firstResultOptional()
                .filter(otro -> excepto == null || !Objects.equals(otro.id, excepto.id))
                .ifPresent(otro -> {
                    throw Errores.de(Status.CONFLICT, "El teléfono " + t + " ya es de " + otro.nombre + ".");
                });
        return t;
    }

    /** 12 letras en tres grupos («abcd-efgh-jkmn»): fácil de dictar por teléfono. */
    static String contrasenaNueva() {
        StringBuilder sb = new StringBuilder(14);
        for (int i = 0; i < 12; i++) {
            if (i > 0 && i % 4 == 0) sb.append('-');
            sb.append(LETRAS.charAt(AZAR.nextInt(LETRAS.length())));
        }
        return sb.toString();
    }
}
