package mx.turamohoy.arquitectura;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;
import static com.tngtech.archunit.library.freeze.FreezingArchRule.freeze;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.Dependency;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import com.tngtech.archunit.library.dependencies.SliceAssignment;
import com.tngtech.archunit.library.dependencies.SliceIdentifier;

/**
 * Reglas de arquitectura del backend (paso 1 del plan de refactor:
 * docs/superpowers/plans/2026-12-10-refactor-monolito-modular.md).
 *
 * <p>Todas las reglas están "congeladas" ({@code FreezingArchRule}): las violaciones que ya
 * existían quedan registradas en {@code src/test/resources/archunit_store} como línea base.
 * Una violación NUEVA rompe la prueba (y el CI). Cuando se corrige una violación vieja, ArchUnit
 * la quita del registro al correr las pruebas: hay que hacer commit del registro actualizado.
 *
 * <p>No se debe "recongelar" para tapar una violación nueva: si una regla estorba, se discute
 * en el PR y se cambia la regla.
 */
@AnalyzeClasses(packages = ArquitecturaTest.RAIZ, importOptions = ImportOption.DoNotIncludeTests.class)
class ArquitecturaTest {

    static final String RAIZ = "mx.turamohoy";

    /**
     * Núcleo de la plataforma (futuro paquete {@code plataforma}): identidad de los negocios,
     * usuarios y sesiones, clientes, fotos, bitácora y colonias. Lo usan todos los módulos.
     */
    static final Set<String> NUCLEO = Set.of("admin", "catalogo", "clientes", "colonias", "fotos", "historial");

    /** Módulos funcionales (futuro paquete {@code modulos}): cada negocio activa los que usa. */
    static final Set<String> MODULOS = Set.of(
            "agenda", "cobros", "lealtad", "pedidos", "publicidad", "recepcion",
            "tablero", "taxis", "tianguis", "whatsapp");

    /**
     * 1. No hay ciclos directos entre paquetes de primer nivel (A usa B y B usa A).
     *
     * <p>No se usa {@code slices().beFreeOfCycles()}: corta en 100 ciclos y su orden no es fijo,
     * así que no sirve como línea base congelada. Esta versión reporta cada dependencia que forma
     * parte de un par A ↔ B, siempre igual. Los ciclos más largos los atrapan las reglas 2 y 3.
     */
    @ArchTest
    static final ArchRule sin_ciclos_entre_modulos = freeze(
            classes().that().resideInAPackage(RAIZ + "..")
                    .should(new SinCiclosDirectos())
                    .because("los ciclos impiden separar, probar o reemplazar un módulo sin tocar los demás"));

    /** 2. El núcleo no conoce a los módulos funcionales. */
    @ArchTest
    static final ArchRule nucleo_no_depende_de_modulos = freeze(
            noClasses().that().resideInAnyPackage(paquetes(NUCLEO))
                    .should().dependOnClassesThat().resideInAnyPackage(paquetes(MODULOS))
                    .because("el núcleo debe poder usarse con cualquier combinación de módulos; "
                            + "si un módulo necesita reaccionar a algo del núcleo, se usa un evento CDI"));

    /** 3. Los módulos funcionales no se usan entre sí directamente (solo vía núcleo o eventos). */
    @ArchTest
    static final ArchRule modulos_independientes_entre_si = freeze(
            slices().assignedFrom(new SoloModulos())
                    .should().notDependOnEachOther()
                    .because("un negocio nuevo debe poder activar un módulo sin arrastrar a los demás"));

    /** 4. Nadie llama a un Resource (capa HTTP); la lógica compartida va en servicios. */
    @ArchTest
    static final ArchRule nadie_usa_resources = freeze(
            noClasses().that(DescribedPredicate.not(dentroDeUnResource()))
                    .should().dependOnClassesThat(dentroDeUnResource())
                    .because("los Resources solo traducen HTTP; la lógica que otros necesitan va en una clase de servicio"));

    // ------------------------------------------------------------------

    private static String[] paquetes(Set<String> modulos) {
        return modulos.stream().map(m -> RAIZ + "." + m + "..").sorted().toArray(String[]::new);
    }

    /** Clases cuyo nombre (o el de su clase contenedora de primer nivel) termina en "Resource". */
    private static DescribedPredicate<JavaClass> dentroDeUnResource() {
        return DescribedPredicate.describe("están dentro de un Resource",
                c -> nombrePrimerNivel(c).endsWith("Resource"));
    }

    private static String nombrePrimerNivel(JavaClass c) {
        String nombre = c.getName();
        int punto = nombre.lastIndexOf('.');
        String simple = nombre.substring(punto + 1);
        int dolar = simple.indexOf('$');
        return dolar < 0 ? simple : simple.substring(0, dolar);
    }

    /** Paquete de primer nivel bajo la raíz ("pedidos" para mx.turamohoy.pedidos.dto), o null. */
    static String modulo(JavaClass c) {
        String pkg = c.getPackageName();
        if (!pkg.startsWith(RAIZ + ".")) {
            return null;
        }
        String resto = pkg.substring(RAIZ.length() + 1);
        int punto = resto.indexOf('.');
        return punto < 0 ? resto : resto.substring(0, punto);
    }

    /** Reporta cada dependencia A → B cuando también existe alguna dependencia B → A. */
    static final class SinCiclosDirectos extends ArchCondition<JavaClass> {
        private final Set<String> aristas = new HashSet<>();

        SinCiclosDirectos() {
            super("no formar ciclos directos entre paquetes de primer nivel");
        }

        @Override
        public void init(Collection<JavaClass> todas) {
            for (JavaClass c : todas) {
                String origen = modulo(c);
                for (Dependency d : c.getDirectDependenciesFromSelf()) {
                    String destino = modulo(d.getTargetClass());
                    if (origen != null && destino != null && !origen.equals(destino)) {
                        aristas.add(origen + ">" + destino);
                    }
                }
            }
        }

        @Override
        public void check(JavaClass c, ConditionEvents eventos) {
            String origen = modulo(c);
            for (Dependency d : c.getDirectDependenciesFromSelf()) {
                String destino = modulo(d.getTargetClass());
                if (origen != null && destino != null && !origen.equals(destino)
                        && aristas.contains(destino + ">" + origen)) {
                    eventos.add(SimpleConditionEvent.violated(d,
                            "ciclo " + origen + " <-> " + destino + ": " + d.getDescription()));
                }
            }
        }
    }

    /** Asigna cada clase a su módulo funcional; el núcleo y lo demás se ignoran. */
    static final class SoloModulos implements SliceAssignment {
        @Override
        public SliceIdentifier getIdentifierOf(JavaClass c) {
            String modulo = modulo(c);
            return modulo != null && MODULOS.contains(modulo) ? SliceIdentifier.of(modulo) : SliceIdentifier.ignore();
        }

        @Override
        public String getDescription() {
            return "módulos funcionales";
        }
    }
}
