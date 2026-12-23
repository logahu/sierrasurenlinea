package mx.sierrasurenlinea.plataforma.catalogo.model;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

import java.io.Serializable;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.Set;

/**
 * Cuántos visitantes llegaron en un día a un negocio (o al sitio), según de dónde vinieron y
 * cuántos días hacía de su visita anterior. Son sumas: no se guarda nada de cada persona.
 *
 * <p>Con {@code diasDesde} se calculan los únicos de un periodo: cada quien cuenta el día en que
 * su visita anterior fue antes de que el periodo empezara.
 */
@Entity
@Table(name = "visitante_dia")
@IdClass(VisitanteDia.Llave.class)
public class VisitanteDia extends PanacheEntityBase {

    /** Todo el sitio, sin distinguir negocio. */
    public static final String SITIO = "/";

    /** Primera visita, o la anterior fue hace 90 días o más (el periodo más largo del tablero). */
    public static final int TOPE_DIAS = 90;

    /** De dónde llegó. «ssl» = ya andaba en el sitio y entró al negocio desde otra página. */
    public static final Set<String> ORIGENES = Set.of("facebook", "instagram", "whatsapp", "tiktok", "google",
            "qr", "app", "ssl", "otro", "directo");

    @Id
    @Column(length = 60)
    public String ambito;

    @Id
    public LocalDate dia;

    @Id
    @Column(name = "dias_desde")
    public int diasDesde;

    @Id
    @Column(length = 20)
    public String origen;

    @Column(nullable = false)
    public long total;

    /** El primer día con datos: antes de esa fecha no se contaban visitantes. Null si no hay. */
    public static LocalDate primerDia() {
        return VisitanteDia.<VisitanteDia>find("order by dia").firstResultOptional().map(v -> v.dia).orElse(null);
    }

    /**
     * ¿Es su primera visita del periodo que empieza en {@code desde}? Quien ya había venido
     * dentro del periodo se contó ese día.
     */
    public boolean esPrimeraDesde(LocalDate desde) {
        return !dia.isBefore(desde) && diasDesde > ChronoUnit.DAYS.between(desde, dia);
    }

    public static VisitanteDia nuevo(String ambito, LocalDate dia, int diasDesde, String origen) {
        VisitanteDia v = new VisitanteDia();
        v.ambito = ambito;
        v.dia = dia;
        v.diasDesde = diasDesde;
        v.origen = origen;
        v.total = 1;
        return v;
    }

    /** Suma un visitante de forma atómica. Devuelve cuántas filas cambió (0 si aún no existe). */
    public static int sumar(String ambito, LocalDate dia, int diasDesde, String origen) {
        return update("total = total + 1 where ambito = ?1 and dia = ?2 and diasDesde = ?3 and origen = ?4",
                ambito, dia, diasDesde, origen);
    }

    public static class Llave implements Serializable {
        public String ambito;
        public LocalDate dia;
        public int diasDesde;
        public String origen;

        @Override
        public boolean equals(Object o) {
            return o instanceof Llave l && diasDesde == l.diasDesde && Objects.equals(ambito, l.ambito)
                    && Objects.equals(dia, l.dia) && Objects.equals(origen, l.origen);
        }

        @Override
        public int hashCode() {
            return Objects.hash(ambito, dia, diasDesde, origen);
        }
    }
}
