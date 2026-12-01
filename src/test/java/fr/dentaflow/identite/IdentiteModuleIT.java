package fr.dentaflow.identite;

import static org.assertj.core.api.Assertions.assertThat;

import fr.dentaflow.ConteneurPostgres;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpStatus;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/**
 * Le module {@code identite} démarre avec ses seules dépendances directes, {@code audit} et le module
 * partagé {@code commun} : il ne dépend d'aucun module métier. Sa configuration de sécurité protège
 * l'API dès ce démarrage isolé.
 */
@ApplicationModuleTest(mode = ApplicationModuleTest.BootstrapMode.DIRECT_DEPENDENCIES)
@TestPropertySource(properties = "logging.structured.format.console=")
@AutoConfigureMockMvc
class IdentiteModuleIT {

    @DynamicPropertySource
    static void proprietesBaseDeDonnees(DynamicPropertyRegistry registre) {
        ConteneurPostgres.configurer(registre);
    }

    @Autowired
    MockMvcTester mvc;

    @Autowired
    ApplicationContext contexte;

    @Test
    void demarreSansLesAutresModules() {
        assertThat(contexte.getBeanNamesForType(fr.dentaflow.identite.application.ServiceAuthentification.class))
                .hasSize(1);
        assertThat(contexte.getBeanDefinitionNames())
                .noneMatch(nom -> nom.toLowerCase().contains("facturation")
                        || nom.toLowerCase().contains("patient"));
    }

    @Test
    void protegeLApiDesLeDemarrageDuModule() {
        assertThat(mvc.get().uri("/api/v1/comptes"))
                .hasStatus(HttpStatus.UNAUTHORIZED)
                .bodyJson()
                .extractingPath("$.code")
                .isEqualTo("IDENTITE_NON_AUTHENTIFIE");
        assertThat(mvc.get().uri("/api/v1/session"))
                .hasStatusOk()
                .bodyJson()
                .extractingPath("$.authentifie")
                .isEqualTo(false);
    }
}
