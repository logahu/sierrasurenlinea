package mx.sierrasurenlinea.plataforma.seguridad;

import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.clientes.Cliente;
import mx.sierrasurenlinea.plataforma.comun.Errores;

/**
 * Reglas para dar de alta usuarios del panel: teléfono y correo sin repetir, un encargado por
 * negocio. La usan la pantalla de Usuarios, el equipo de cada negocio y el alta de negocios.
 * La bitácora la anota quien llama.
 */
public final class AltaDeUsuarios {

    private AltaDeUsuarios() {
    }

    /** Crea un encargado del negocio (ya validados teléfono, correo y contraseña). */
    public static Usuario encargado(Negocio negocio, String nombre, String telefono, String correo, String contrasena) {
        String t = telefonoLibre(telefono, null);
        String c = correoLibre(correo, null);
        Contrasenas.validarNueva(contrasena);
        exigirSinEncargado(negocio, null);
        Usuario u = new Usuario();
        u.nombre = nombre.trim();
        u.telefono = t;
        u.correo = c;
        u.rol = Rol.ENCARGADO;
        u.negocio = negocio;
        u.contrasenaHash = Contrasenas.cifrar(contrasena);
        u.persist();
        return u;
    }

    /** El teléfono a 10 dígitos, si nadie más lo usa (salvo {@code excepto}). */
    public static String telefonoLibre(String telefono, Usuario excepto) {
        String t = Cliente.normalizarTelefono(telefono);
        if (t == null) {
            throw Errores.de(Status.BAD_REQUEST, "El teléfono debe tener 10 dígitos.");
        }
        Usuario.<Usuario>find("telefono", t).firstResultOptional()
                .filter(otro -> excepto == null || !otro.id.equals(excepto.id))
                .ifPresent(otro -> {
                    throw Errores.de(Status.CONFLICT, "El teléfono " + t + " ya es de " + otro.nombre + ".");
                });
        return t;
    }

    /** El correo normalizado (o null si viene vacío), si nadie más lo usa (salvo {@code excepto}). */
    public static String correoLibre(String correo, Usuario excepto) {
        if (correo == null || correo.isBlank()) {
            return null;
        }
        String c = Usuario.normalizarCorreo(correo);
        Usuario.porCorreo(c).filter(otro -> excepto == null || !otro.id.equals(excepto.id))
                .ifPresent(otro -> {
                    throw Errores.de(Status.CONFLICT, "Ya existe un usuario con el correo " + c + ".");
                });
        return c;
    }

    /** Falla si el negocio ya tiene un encargado activo (salvo {@code excepto}). */
    public static void exigirSinEncargado(Negocio negocio, Usuario excepto) {
        Usuario.encargadoDe(negocio)
                .filter(otro -> excepto == null || !otro.id.equals(excepto.id))
                .ifPresent(otro -> {
                    throw Errores.de(Status.CONFLICT,
                            negocio.nombre + " ya tiene encargado: " + otro.nombre + ". Desactívalo primero.");
                });
    }
}
