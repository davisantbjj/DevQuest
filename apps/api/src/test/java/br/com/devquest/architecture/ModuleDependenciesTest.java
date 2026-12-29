package br.com.devquest.architecture;

import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;
import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition;
import org.junit.jupiter.api.Test;

class ModuleDependenciesTest {

    private static final String[] MODULES = {
        "br.com.devquest.identity..",
        "br.com.devquest.content..",
        "br.com.devquest.assessment..",
        "br.com.devquest.progress..",
        "br.com.devquest.gamification..",
        "br.com.devquest.administration..",
        "br.com.devquest.dashboard.."
    };

    private static final JavaClasses APPLICATION = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("br.com.devquest");

    @Test
    void modulosNaoDependemUnsDosOutrosEmCirculo() {
        noCyclesIn("br.com.devquest").check(APPLICATION);
    }

    @Test
    void sharedNaoDependeDosModulos() {
        ArchRuleDefinition.noClasses()
                .that().resideInAPackage("br.com.devquest.shared..")
                .should().dependOnClassesThat().resideInAnyPackage(MODULES)
                .check(APPLICATION);
    }

    /** Garante que a regra pega um ciclo de verdade, mesmo enquanto os módulos estão vazios. */
    @Test
    void aRegraDetectaUmCiclo() {
        String example = "br.com.devquest.architecture.cycle";
        JavaClasses classes = new ClassFileImporter().importPackages(example);

        assertThat(noCyclesIn(example).evaluate(classes).hasViolation()).isTrue();
    }

    private static ArchRule noCyclesIn(String root) {
        return slices().matching(root + ".(*)..").should().beFreeOfCycles();
    }
}
