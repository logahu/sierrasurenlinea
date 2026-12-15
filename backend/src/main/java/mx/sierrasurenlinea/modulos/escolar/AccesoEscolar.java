package mx.sierrasurenlinea.modulos.escolar;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.comun.Errores;
import mx.sierrasurenlinea.plataforma.seguridad.Rol;
import mx.sierrasurenlinea.plataforma.seguridad.SesionActual;
import mx.sierrasurenlinea.plataforma.seguridad.Usuario;

import java.util.Arrays;

/**
 * Quién puede hacer qué en una escuela. El administrador y el encargado, todo. El personal de la
 * escuela (maestro, caja) solo lo de su rol, en su escuela; el maestro, además, solo sus grupos y
 * materias. Los resources lo llaman antes de tocar nada.
 */
@RequestScoped
public class AccesoEscolar {

    @Inject
    SesionActual sesion;

    public Usuario usuario() {
        return sesion.usuario();
    }

    /** La escuela para quien la administra (administrador o su encargado). */
    public Negocio administrar(String slug) {
        return ConfiguracionEscolar.exigirModulo(sesion.negocioEditable(slug));
    }

    /**
     * La escuela para quien la administra o para su personal con alguno de esos roles. A cualquier
     * otro (o al personal de otra escuela) se le niega.
     */
    public Negocio comoPersonal(String slug, String... roles) {
        Usuario u = sesion.usuario();
        if (!Arrays.asList(roles).contains(u.rol)) {
            return administrar(slug);
        }
        Negocio n = Negocio.porSlug(slug).orElseThrow(() -> Errores.de(Status.NOT_FOUND, "No existe el negocio " + slug + "."));
        if (u.negocio == null || !u.negocio.id.equals(n.id)) {
            throw Errores.de(Status.FORBIDDEN, "Solo puedes entrar a tu escuela.");
        }
        return ConfiguracionEscolar.exigirModulo(n);
    }

    public boolean esMaestro() {
        return Rol.MAESTRO.equals(sesion.usuario().rol);
    }

    /** Un maestro solo pasa lista en sus grupos. */
    public void exigirGrupo(Grupo g) {
        if (esMaestro() && !Asignacion.tieneGrupo(sesion.usuario(), g)) {
            throw Errores.de(Status.FORBIDDEN, g.etiqueta() + " no es uno de tus grupos.");
        }
    }

    /** Un maestro solo captura calificaciones de las materias que da en el grupo. */
    public void exigirMateria(Grupo g, Long materiaId) {
        if (esMaestro() && !Asignacion.daMateria(sesion.usuario(), g, materiaId)) {
            throw Errores.de(Status.FORBIDDEN, "Esa materia de " + g.etiqueta() + " no está a tu cargo.");
        }
    }
}
