package mx.sierrasurenlinea.plataforma.seguridad;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;

import java.time.Instant;
import java.util.Locale;
import java.util.Optional;

/** Persona que entra al panel de administración. */
@Entity
@Table(name = "usuario")
public class Usuario extends PanacheEntityBase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    /** Siempre en minúsculas y sin espacios. Opcional: también se puede entrar con el teléfono. */
    @Column(unique = true, length = 120)
    public String correo;

    /** 10 dígitos; con él se entra al panel (igual que los clientes en el sitio). */
    @Column(unique = true, length = 10)
    public String telefono;

    @Column(nullable = false, length = 80)
    public String nombre;

    /** «avatar:flor» (dibujo del sitio), URL de su foto de perfil o vacío (iniciales). */
    @Column(length = 500)
    public String avatar;

    /** Hash bcrypt de la contraseña; la contraseña nunca se guarda. */
    @Column(name = "contrasena_hash", nullable = false, length = 100)
    public String contrasenaHash;

    /** {@link Rol#DUENO} o {@link Rol#ENCARGADO}. */
    @Column(nullable = false, length = 10)
    public String rol;

    /** Negocio que atiende el encargado; nulo para el dueño. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "negocio_id")
    public Negocio negocio;

    /** Un usuario inactivo no puede entrar y sus sesiones abiertas dejan de servir. */
    @Column(nullable = false)
    public boolean activo = true;

    @Column(name = "intentos_fallidos", nullable = false)
    public int intentosFallidos;

    /** Tras varios intentos fallidos, la cuenta espera hasta esta hora. */
    @Column(name = "bloqueado_hasta")
    public Instant bloqueadoHasta;

    @Column(nullable = false)
    public Instant creado = Instant.now();

    /** «Cortes, barba»: se muestra al cliente al elegir con quién (empleados). */
    @Column(length = 200)
    public String especialidades;

    /** El encargado también atiende citas (los empleados siempre). */
    @Column(name = "atiende_citas", nullable = false)
    public boolean atiendeCitas;

    /** Cuenta creada con «Crear usuarios de prueba». */
    @Column(name = "de_prueba", nullable = false)
    public boolean dePrueba;

    /**
     * Sesión única: id del último inicio de sesión de un chofer (va en el claim {@code sid} del
     * token). Si entra en otro celular, cambia y el token anterior deja de servir.
     */
    @Column(name = "sesion_id", length = 36)
    public String sesionId;

    /** Igual que {@link #sesionId}, para la app Android del chofer. Las dos pueden estar abiertas a la vez. */
    @Column(name = "sesion_app_id", length = 36)
    public String sesionAppId;

    /** Roles con sesión única (una app y un navegador a la vez). El panel sí se usa en PC y celular. */
    public boolean tieneSesionUnica() {
        return Rol.CHOFER.equals(rol);
    }

    /**
     * Inicia una sesión nueva: la anterior del mismo tipo (app o navegador) de un rol con sesión única
     * deja de servir.
     */
    public String nuevaSesion(boolean enApp) {
        if (!tieneSesionUnica()) {
            return null;
        }
        String id = java.util.UUID.randomUUID().toString();
        if (enApp) {
            sesionAppId = id;
        } else {
            sesionId = id;
        }
        return id;
    }

    /** Cierra la app y el navegador (contraseña nueva: pudo perder el celular). */
    public void cerrarSesiones() {
        nuevaSesion(true);
        nuevaSesion(false);
    }

    /** {@code sid}: el del token. Sin ninguna sesión registrada valen los tokens de antes de la sesión única. */
    boolean sesionVigente(String sid) {
        return !tieneSesionUnica() || (sesionId == null && sesionAppId == null)
                || (sid != null && (sid.equals(sesionId) || sid.equals(sesionAppId)));
    }

    public boolean esDueno() {
        return Rol.DUENO.equals(rol);
    }

    /** El dueño puede con todos los negocios; el encargado, solo con el suyo. */
    public boolean puedeEditar(Negocio n) {
        return esDueno() || (Rol.ENCARGADO.equals(rol) && negocio != null && negocio.id.equals(n.id));
    }

    /** ¿Aparece en la agenda de su negocio? */
    public boolean atiendeEnAgenda() {
        return activo && negocio != null
                && (Rol.EMPLEADO.equals(rol) || (Rol.ENCARGADO.equals(rol) && atiendeCitas));
    }

    /** Quienes atienden citas en el negocio, por nombre. */
    public static java.util.List<Usuario> profesionalesDe(Negocio n) {
        return Usuario.<Usuario>list("negocio = ?1 and activo = true and (rol = ?2 or (rol = ?3 and atiendeCitas = true))"
                + " order by nombre", n, Rol.EMPLEADO, Rol.ENCARGADO);
    }

    public static String normalizarCorreo(String correo) {
        return correo == null ? null : correo.trim().toLowerCase(Locale.ROOT);
    }

    public static Optional<Usuario> porCorreo(String correo) {
        return find("correo", normalizarCorreo(correo)).firstResultOptional();
    }

    public static Optional<Usuario> porTelefono(String telefono) {
        String t = mx.sierrasurenlinea.plataforma.clientes.Cliente.normalizarTelefono(telefono);
        return t == null ? Optional.empty() : find("telefono", t).firstResultOptional();
    }

    /** Lo que escribió para entrar: si tiene @ es correo; si no, teléfono. */
    public static Optional<Usuario> porCorreoOTelefono(String usuario) {
        if (usuario == null || usuario.isBlank()) {
            return Optional.empty();
        }
        return usuario.contains("@") ? porCorreo(usuario) : porTelefono(usuario);
    }

    /** Encargado activo de un negocio, si lo tiene. */
    public static Optional<Usuario> encargadoDe(Negocio n) {
        return find("rol = ?1 and negocio = ?2 and activo = true", Rol.ENCARGADO, n).firstResultOptional();
    }
}
