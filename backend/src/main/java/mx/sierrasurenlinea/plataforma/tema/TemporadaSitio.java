package mx.sierrasurenlinea.plataforma.tema;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import io.quarkus.panache.common.Sort;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Una temporada del sitio (Navidad, Reyes…) con sus fechas de cada año y el saludo de la portada.
 * Las temporadas son las que el sitio sabe pintar ({@link TemasDisponibles}); desde el panel se
 * cambian fechas, saludo y si está activa.
 */
@Entity
@Table(name = "temporada_sitio")
public class TemporadaSitio extends PanacheEntityBase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(nullable = false, unique = true, length = 30)
    public String slug;

    @Column(nullable = false, length = 60)
    public String nombre;

    @Column(name = "inicio_mes", nullable = false)
    public int inicioMes;

    @Column(name = "inicio_dia", nullable = false)
    public int inicioDia;

    @Column(name = "fin_mes", nullable = false)
    public int finMes;

    @Column(name = "fin_dia", nullable = false)
    public int finDia;

    @Column(nullable = false, length = 160)
    public String saludo;

    @Column(nullable = false)
    public boolean activa = true;

    @Column(nullable = false)
    public int orden;

    public static List<TemporadaSitio> enOrden() {
        return listAll(Sort.by("orden").and("id"));
    }

    public static Optional<TemporadaSitio> porSlug(String slug) {
        return find("slug", slug).firstResultOptional();
    }

    /** Si la fecha cae dentro (fechas inclusivas; el rango puede cruzar el año, p. ej. 26 dic → 6 ene). */
    public boolean incluye(LocalDate fecha) {
        return incluye(inicioMes, inicioDia, finMes, finDia, fecha);
    }

    static boolean incluye(int im, int id, int fm, int fd, LocalDate fecha) {
        int hoy = fecha.getMonthValue() * 100 + fecha.getDayOfMonth();
        int ini = im * 100 + id;
        int fin = fm * 100 + fd;
        return ini <= fin ? hoy >= ini && hoy <= fin : hoy >= ini || hoy <= fin;
    }
}
