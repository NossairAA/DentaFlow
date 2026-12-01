package fr.dentaflow.commun.web;

import static org.assertj.core.api.Assertions.assertThat;

import fr.dentaflow.commun.ConflitMetierException;
import fr.dentaflow.commun.RegleMetierException;
import fr.dentaflow.commun.RessourceIntrouvableException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Format des erreurs de l'API : {@code ProblemDetail} avec un code stable, sans détail technique.
 *
 * <p>Les filtres de sécurité sont désactivés : ce test isole le gestionnaire d'erreurs. Les refus de
 * sécurité sont vérifiés par {@code IdentiteIT}.
 */
@AutoConfigureMockMvc(addFilters = false)
@WebMvcTest(
        controllers = GestionnaireErreursApiTest.ControleurDeTest.class,
        properties = "logging.structured.format.console=")
@Import(GestionnaireErreursApiTest.ControleurDeTest.class)
class GestionnaireErreursApiTest {

    @Autowired
    MockMvcTester mvc;

    @Test
    void traduitUneRessourceIntrouvableEn404() {
        assertThat(mvc.get().uri("/api/v1/test/introuvable"))
                .hasStatus(HttpStatus.NOT_FOUND)
                .hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
                .bodyJson()
                .extractingPath("$.code")
                .isEqualTo("TEST_PATIENT_INTROUVABLE");
    }

    @Test
    void traduitUnConflitEn409() {
        assertThat(mvc.get().uri("/api/v1/test/conflit"))
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson()
                .extractingPath("$.detail")
                .isEqualTo("Créneau déjà pris.");
    }

    @Test
    void traduitUneRegleMetierEn422() {
        assertThat(mvc.get().uri("/api/v1/test/regle"))
                .hasStatus(HttpStatus.UNPROCESSABLE_CONTENT)
                .bodyJson()
                .extractingPath("$.code")
                .isEqualTo("TEST_PAIEMENT_SUPERIEUR_AU_RESTE_DU");
    }

    @Test
    void traduitUneModificationConcurrenteEn409() {
        assertThat(mvc.get().uri("/api/v1/test/concurrence"))
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson()
                .extractingPath("$.code")
                .isEqualTo("MODIFICATION_CONCURRENTE");
    }

    @Test
    void masqueLesDetailsDUneErreurInattendue() {
        var reponse = assertThat(mvc.get().uri("/api/v1/test/panne"));

        reponse.hasStatus(HttpStatus.INTERNAL_SERVER_ERROR)
                .bodyJson()
                .extractingPath("$.code")
                .isEqualTo("ERREUR_INTERNE");
        reponse.bodyText()
                .doesNotContain("secret technique")
                .doesNotContain("IllegalStateException")
                .doesNotContain("traceId");
    }

    /** MockMvc exécute la requête dans le fil du test : le MDC ne doit pas fuir d'un test à l'autre. */
    @AfterEach
    void viderLeMdc() {
        MDC.clear();
    }

    @Test
    void renvoieLIdentifiantDeTraceDUneErreurInattendue() {
        assertThat(mvc.get().uri("/api/v1/test/panne-tracee"))
                .hasStatus(HttpStatus.INTERNAL_SERVER_ERROR)
                .bodyJson()
                .extractingPath("$.traceId")
                .isEqualTo(TRACE);
    }

    @Test
    void detailleLesChampsInvalides() {
        assertThat(mvc.post()
                        .uri("/api/v1/test/validation")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nom\": \"\"}"))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson()
                .hasPathSatisfying("$.code", code -> assertThat(code).asString().isEqualTo("REQUETE_INVALIDE"))
                .hasPathSatisfying(
                        "$.champs[0].champ",
                        champ -> assertThat(champ).asString().isEqualTo("nom"));
    }

    @Test
    void ajouteUnCodeAuxErreursHttpStandard() {
        assertThat(mvc.delete().uri("/api/v1/test/conflit"))
                .hasStatus(HttpStatus.METHOD_NOT_ALLOWED)
                .bodyJson()
                .extractingPath("$.code")
                .isEqualTo("METHODE_NON_AUTORISEE");
    }

    record Demande(@NotBlank String nom) {}

    private static final String TRACE = "4bf92f3577b34da6a3ce929d0e0e4736";

    @RestController
    @RequestMapping("/api/v1/test")
    static class ControleurDeTest {

        /** Comme Micrometer Tracing, qui place l'identifiant de trace dans le MDC de la requête. */
        @GetMapping("/panne-tracee")
        void panneTracee() {
            MDC.put(GestionnaireErreursApi.CLE_MDC_TRACE, TRACE);
            throw new IllegalStateException("secret technique");
        }

        @GetMapping("/introuvable")
        void introuvable() {
            throw new RessourceIntrouvableException("TEST_PATIENT_INTROUVABLE", "Patient introuvable.");
        }

        @GetMapping("/conflit")
        void conflit() {
            throw new ConflitMetierException("TEST_CRENEAU_INDISPONIBLE", "Créneau déjà pris.");
        }

        @GetMapping("/regle")
        void regle() {
            throw new RegleMetierException("TEST_PAIEMENT_SUPERIEUR_AU_RESTE_DU", "Paiement trop élevé.");
        }

        @GetMapping("/concurrence")
        void concurrence() {
            throw new OptimisticLockingFailureException("version 3 attendue");
        }

        @GetMapping("/panne")
        void panne() {
            throw new IllegalStateException("secret technique");
        }

        @PostMapping("/validation")
        String validation(@Valid @RequestBody Demande demande) {
            return demande.nom();
        }
    }
}
