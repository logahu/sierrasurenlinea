package mx.sierrasurenlinea.modulos.escolar;

import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.modulos.escolar.EscolarDtos.AlumnoDetalle;
import mx.sierrasurenlinea.modulos.escolar.EscolarDtos.AlumnoResumen;
import mx.sierrasurenlinea.modulos.escolar.EscolarDtos.CicloDto;
import mx.sierrasurenlinea.modulos.escolar.EscolarDtos.EdicionAlumno;
import mx.sierrasurenlinea.modulos.escolar.EscolarDtos.EdicionCiclo;
import mx.sierrasurenlinea.modulos.escolar.EscolarDtos.EdicionGrupo;
import mx.sierrasurenlinea.modulos.escolar.EscolarDtos.EdicionNivel;
import mx.sierrasurenlinea.modulos.escolar.EscolarDtos.EdicionTutor;
import mx.sierrasurenlinea.modulos.escolar.EscolarDtos.GrupoDto;
import mx.sierrasurenlinea.modulos.escolar.EscolarDtos.NivelDto;
import mx.sierrasurenlinea.modulos.escolar.EscolarDtos.NuevaInscripcion;
import mx.sierrasurenlinea.modulos.escolar.EscolarDtos.NuevoGrupo;
import mx.sierrasurenlinea.modulos.escolar.EscolarDtos.ResumenEscolarDto;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.seguridad.Rol;
import mx.sierrasurenlinea.plataforma.seguridad.SesionActual;

import java.util.List;

/**
 * Control escolar de una escuela desde el panel: niveles, ciclos, grupos, alumnos, tutores e
 * inscripciones. Lo usan el administrador y el encargado, y solo si la escuela tiene prendido el
 * módulo escolar. Aquí solo se revisa el permiso y se traduce HTTP; la lógica vive en
 * {@link ConfiguracionEscolar} y {@link ControlDeAlumnos}.
 */
@Path("/api/admin/negocios/{slug}/escolar")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@RolesAllowed({Rol.DUENO, Rol.ENCARGADO})
public class AdminEscolarResource {

    @Inject
    SesionActual sesion;

    @Inject
    ConfiguracionEscolar configuracion;

    @Inject
    ControlDeAlumnos alumnos;

    @Inject
    ImportacionDeAlumnos importacion;

    @Inject
    AccesoEscolar acceso;

    private Negocio escuela(String slug) {
        return ConfiguracionEscolar.exigirModulo(sesion.negocioEditable(slug));
    }

    // ---------------------------------------------------------------- Resumen

    @GET
    @Path("/resumen")
    @Transactional
    public ResumenEscolarDto resumen(@PathParam("slug") String slug) {
        return alumnos.resumen(escuela(slug));
    }

    // ---------------------------------------------------------------- Niveles

    @GET
    @Path("/niveles")
    @Transactional
    public List<NivelDto> niveles(@PathParam("slug") String slug) {
        return configuracion.niveles(escuela(slug));
    }

    @PUT
    @Path("/niveles/{nivel}")
    @Transactional
    public NivelDto guardarNivel(@PathParam("slug") String slug, @PathParam("nivel") String nivel,
                                 @Valid @NotNull EdicionNivel e) {
        return configuracion.guardarNivel(escuela(slug), nivel, e, sesion.usuario());
    }

    // ---------------------------------------------------------------- Ciclos

    @GET
    @Path("/ciclos")
    @Transactional
    public List<CicloDto> ciclos(@PathParam("slug") String slug) {
        return configuracion.ciclos(escuela(slug));
    }

    @POST
    @Path("/ciclos")
    @Transactional
    public Response crearCiclo(@PathParam("slug") String slug, @Valid @NotNull EdicionCiclo e) {
        CicloDto c = configuracion.crearCiclo(escuela(slug), e, sesion.usuario());
        return Response.status(Status.CREATED).entity(c).build();
    }

    @PUT
    @Path("/ciclos/{id}")
    @Transactional
    public CicloDto editarCiclo(@PathParam("slug") String slug, @PathParam("id") Long id, @Valid @NotNull EdicionCiclo e) {
        return configuracion.editarCiclo(escuela(slug), id, e, sesion.usuario());
    }

    // ---------------------------------------------------------------- Grupos

    @GET
    @Path("/grupos")
    @Transactional
    public List<GrupoDto> grupos(@PathParam("slug") String slug, @QueryParam("ciclo") Long ciclo) {
        return configuracion.grupos(escuela(slug), ciclo);
    }

    @POST
    @Path("/grupos")
    @Transactional
    public Response crearGrupo(@PathParam("slug") String slug, @Valid @NotNull NuevoGrupo e) {
        GrupoDto g = configuracion.crearGrupo(escuela(slug), e, sesion.usuario());
        return Response.status(Status.CREATED).entity(g).build();
    }

    @PUT
    @Path("/grupos/{id}")
    @Transactional
    public GrupoDto editarGrupo(@PathParam("slug") String slug, @PathParam("id") Long id, @Valid @NotNull EdicionGrupo e) {
        return configuracion.editarGrupo(escuela(slug), id, e, sesion.usuario());
    }

    // ---------------------------------------------------------------- Alumnos

    @GET
    @Path("/alumnos")
    @RolesAllowed({Rol.DUENO, Rol.ENCARGADO, Rol.CAJA})
    @Transactional
    public List<AlumnoResumen> buscar(@PathParam("slug") String slug, @QueryParam("q") String q,
                                      @QueryParam("grupo") Long grupo) {
        return alumnos.buscar(acceso.comoPersonal(slug, Rol.CAJA), q, grupo);
    }

    @POST
    @Path("/alumnos")
    @Transactional
    public Response crearAlumno(@PathParam("slug") String slug, @Valid @NotNull EdicionAlumno e) {
        AlumnoDetalle a = alumnos.crear(escuela(slug), e, sesion.usuario());
        return Response.status(Status.CREATED).entity(a).build();
    }

    /**
     * Alta masiva desde un CSV (el cuerpo es el texto del archivo). Sin confirmar = vista previa:
     * revisa todo y no guarda nada. Con confirmar=true guarda solo si no hubo errores; con
     * soloCorrectos=true, guarda los renglones buenos y devuelve los que fallaron.
     */
    @POST
    @Path("/alumnos/importar")
    @Consumes({"text/csv", MediaType.TEXT_PLAIN})
    @Transactional
    public ImportacionDeAlumnos.Resultado importar(@PathParam("slug") String slug,
                                                   @QueryParam("confirmar") boolean confirmar,
                                                   @QueryParam("soloCorrectos") boolean soloCorrectos, String csv) {
        return importacion.importar(escuela(slug), csv, confirmar, soloCorrectos, sesion.usuario());
    }

    @GET
    @Path("/alumnos/{id}")
    @RolesAllowed({Rol.DUENO, Rol.ENCARGADO, Rol.CAJA})
    @Transactional
    public AlumnoDetalle alumno(@PathParam("slug") String slug, @PathParam("id") Long id) {
        return alumnos.detalle(acceso.comoPersonal(slug, Rol.CAJA), id);
    }

    @PUT
    @Path("/alumnos/{id}")
    @Transactional
    public AlumnoDetalle editarAlumno(@PathParam("slug") String slug, @PathParam("id") Long id,
                                      @Valid @NotNull EdicionAlumno e) {
        return alumnos.editar(escuela(slug), id, e, sesion.usuario());
    }

    @POST
    @Path("/alumnos/{id}/tutores")
    @Transactional
    public AlumnoDetalle agregarTutor(@PathParam("slug") String slug, @PathParam("id") Long id,
                                      @Valid @NotNull EdicionTutor e) {
        return alumnos.agregarTutor(escuela(slug), id, e, sesion.usuario());
    }

    @DELETE
    @Path("/alumnos/{id}/tutores/{tutor}")
    @Transactional
    public AlumnoDetalle quitarTutor(@PathParam("slug") String slug, @PathParam("id") Long id,
                                     @PathParam("tutor") Long tutor) {
        return alumnos.quitarTutor(escuela(slug), id, tutor, sesion.usuario());
    }

    @POST
    @Path("/alumnos/{id}/inscripcion")
    @Transactional
    public AlumnoDetalle inscribir(@PathParam("slug") String slug, @PathParam("id") Long id,
                                   @Valid @NotNull NuevaInscripcion e) {
        return alumnos.inscribir(escuela(slug), id, e.grupoId(), sesion.usuario());
    }

    @POST
    @Path("/alumnos/{id}/baja")
    @Transactional
    public AlumnoDetalle baja(@PathParam("slug") String slug, @PathParam("id") Long id) {
        return alumnos.baja(escuela(slug), id, sesion.usuario());
    }

    @POST
    @Path("/alumnos/{id}/reactivar")
    @Transactional
    public AlumnoDetalle reactivar(@PathParam("slug") String slug, @PathParam("id") Long id) {
        return alumnos.reactivar(escuela(slug), id, sesion.usuario());
    }
}
