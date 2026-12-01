package fr.dentaflow.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import fr.dentaflow.DentaFlowApplication;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.docs.Documenter;

/** Frontières des modules vérifiées par Spring Modulith, et documentation générée (ADR-0003, ADR-0005). */
class ArchitectureModulesTest {

    private static final String DOSSIER_DOCUMENTATION = "target/spring-modulith-docs";

    static final ApplicationModules MODULES = ApplicationModules.of(DentaFlowApplication.class);

    @Test
    void respecteLesFrontieresEntreModules() {
        MODULES.verify();
    }

    @Test
    void declareLesModulesPrevusParLArchitecture() {
        assertThat(MODULES.stream().map(module -> module.getIdentifier().toString()))
                .containsExactlyInAnyOrder(
                        "patients",
                        "agenda",
                        "catalogue",
                        "odontogramme",
                        "traitements",
                        "facturation",
                        "rappels",
                        "documents",
                        "identite",
                        "audit",
                        "commun");
    }

    @Test
    void genereLaDocumentationDesModules() {
        new Documenter(MODULES, Documenter.Options.defaults().withOutputFolder(DOSSIER_DOCUMENTATION))
                .writeDocumentation();

        assertThat(Path.of(DOSSIER_DOCUMENTATION))
                .isDirectoryContaining("glob:**/components.puml")
                .isDirectoryContaining("glob:**/module-agenda.puml");
    }
}
