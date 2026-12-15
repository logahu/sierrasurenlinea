package mx.sierrasurenlinea.modulos.escolar;

import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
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
import mx.sierrasurenlinea.modulos.escolar.AcademicoDtos.Boleta;
import mx.sierrasurenlinea.modulos.escolar.AcademicoDtos.CapturaCalificaciones;
import mx.sierrasurenlinea.modulos.escolar.AcademicoDtos.EdicionMateria;
import mx.sierrasurenlinea.modulos.escolar.AcademicoDtos.EdicionPeriodo;
import mx.sierrasurenlinea.modulos.escolar.AcademicoDtos.Falta;
import mx.sierrasurenlinea.modulos.escolar.AcademicoDtos.GuardarAsistencia;
import mx.sierrasurenlinea.modulos.escolar.AcademicoDtos.GuardarCalificaciones;
import mx.sierrasurenlinea.modulos.escolar.AcademicoDtos.MateriaDto;
import mx.sierrasurenlinea.modulos.escolar.AcademicoDtos.PaseDeLista;
import mx.sierrasurenlinea.modulos.escolar.AcademicoDtos.PeriodoDto;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.seguridad.Rol;
import mx.sierrasurenlinea.plataforma.seguridad.SesionActual;

import java.time.LocalDate;
import java.util.List;

/**
 * Lo académico de una escuela desde el panel: materias, periodos de evaluación, captura de
 * calificaciones y pase de lista por grupo, boleta y faltas del día. La lógica vive en {@link Academico}.
 */
@Path("/api/admin/negocios/{slug}/escolar/academico")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@RolesAllowed({Rol.DUENO, Rol.ENCARGADO})
public class AdminAcademicoResource {

    @Inject
    SesionActual sesion;

    @Inject
    Academico academico;

    @Inject
    AccesoEscolar acceso;

    private Negocio escuela(String slug) {
        return ConfiguracionEscolar.exigirModulo(sesion.negocioEditable(slug));
    }

    @GET
    @Path("/materias")
    @Transactional
    public List<MateriaDto> materias(@PathParam("slug") String slug, @QueryParam("nivel") String nivel,
                                     @QueryParam("grado") Integer grado) {
        return academico.materias(escuela(slug), nivel, grado);
    }

    @POST
    @Path("/materias")
    @Transactional
    public Response crearMateria(@PathParam("slug") String slug, @Valid @NotNull EdicionMateria e) {
        return Response.status(Status.CREATED).entity(academico.crearMateria(escuela(slug), e, sesion.usuario())).build();
    }

    @PUT
    @Path("/materias/{id}")
    @Transactional
    public MateriaDto editarMateria(@PathParam("slug") String slug, @PathParam("id") Long id, @Valid @NotNull EdicionMateria e) {
        return academico.editarMateria(escuela(slug), id, e, sesion.usuario());
    }

    @GET
    @Path("/periodos")
    @RolesAllowed({Rol.DUENO, Rol.ENCARGADO, Rol.MAESTRO})
    @Transactional
    public List<PeriodoDto> periodos(@PathParam("slug") String slug, @QueryParam("ciclo") Long ciclo) {
        return academico.periodos(acceso.comoPersonal(slug, Rol.MAESTRO), ciclo);
    }

    @POST
    @Path("/periodos")
    @Transactional
    public Response crearPeriodo(@PathParam("slug") String slug, @Valid @NotNull EdicionPeriodo e) {
        return Response.status(Status.CREATED).entity(academico.crearPeriodo(escuela(slug), e, sesion.usuario())).build();
    }

    @POST
    @Path("/periodos/trimestres")
    @Transactional
    public List<PeriodoDto> crearTrimestres(@PathParam("slug") String slug) {
        return academico.crearTrimestres(escuela(slug), sesion.usuario());
    }

    @PUT
    @Path("/periodos/{id}")
    @Transactional
    public PeriodoDto editarPeriodo(@PathParam("slug") String slug, @PathParam("id") Long id, @Valid @NotNull EdicionPeriodo e) {
        return academico.editarPeriodo(escuela(slug), id, e, sesion.usuario());
    }

    @GET
    @Path("/grupos/{grupo}/calificaciones")
    @RolesAllowed({Rol.DUENO, Rol.ENCARGADO, Rol.MAESTRO})
    @Transactional
    public CapturaCalificaciones captura(@PathParam("slug") String slug, @PathParam("grupo") Long grupo,
                                         @QueryParam("materia") Long materia, @QueryParam("periodo") Long periodo) {
        Negocio n = acceso.comoPersonal(slug, Rol.MAESTRO);
        acceso.exigirMateria(ConfiguracionEscolar.grupo(n, grupo), materia);
        return academico.captura(n, grupo, materia, periodo);
    }

    @PUT
    @Path("/grupos/{grupo}/calificaciones")
    @RolesAllowed({Rol.DUENO, Rol.ENCARGADO, Rol.MAESTRO})
    @Transactional
    public CapturaCalificaciones guardarCalificaciones(@PathParam("slug") String slug, @PathParam("grupo") Long grupo,
                                                       @Valid @NotNull GuardarCalificaciones e) {
        Negocio n = acceso.comoPersonal(slug, Rol.MAESTRO);
        acceso.exigirMateria(ConfiguracionEscolar.grupo(n, grupo), e.materiaId());
        return academico.guardarCalificaciones(n, grupo, e, acceso.usuario());
    }

    @GET
    @Path("/grupos/{grupo}/asistencia")
    @RolesAllowed({Rol.DUENO, Rol.ENCARGADO, Rol.MAESTRO})
    @Transactional
    public PaseDeLista paseDeLista(@PathParam("slug") String slug, @PathParam("grupo") Long grupo,
                                   @QueryParam("fecha") LocalDate fecha) {
        Negocio n = acceso.comoPersonal(slug, Rol.MAESTRO);
        acceso.exigirGrupo(ConfiguracionEscolar.grupo(n, grupo));
        return academico.paseDeLista(n, grupo, fecha);
    }

    @PUT
    @Path("/grupos/{grupo}/asistencia")
    @RolesAllowed({Rol.DUENO, Rol.ENCARGADO, Rol.MAESTRO})
    @Transactional
    public PaseDeLista guardarAsistencia(@PathParam("slug") String slug, @PathParam("grupo") Long grupo,
                                         @Valid @NotNull GuardarAsistencia e) {
        Negocio n = acceso.comoPersonal(slug, Rol.MAESTRO);
        acceso.exigirGrupo(ConfiguracionEscolar.grupo(n, grupo));
        return academico.guardarAsistencia(n, grupo, e, acceso.usuario());
    }

    @GET
    @Path("/faltas")
    @Transactional
    public List<Falta> faltas(@PathParam("slug") String slug, @QueryParam("fecha") LocalDate fecha) {
        return academico.faltas(escuela(slug), fecha);
    }

    @GET
    @Path("/alumnos/{id}/boleta")
    @Transactional
    public Boleta boleta(@PathParam("slug") String slug, @PathParam("id") Long id, @QueryParam("ciclo") Long ciclo) {
        return academico.boleta(escuela(slug), id, ciclo);
    }
}
