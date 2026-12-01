package fr.dentaflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/** Démarrage complet de l'application sur PostgreSQL : API, erreurs, santé et routage du front. */
@AutoConfigureMockMvc
class ApplicationIT extends TestIntegration {

    @Autowired
    MockMvcTester mvc;

    @Test
    void exposeLesInformationsDeLApplication() {
        assertThat(mvc.get().uri("/api/v1/application"))
                .hasStatusOk()
                .bodyJson()
                .hasPathSatisfying("$.nom", nom -> assertThat(nom).asString().isEqualTo("DentaFlow"))
                .hasPathSatisfying(
                        "$.donneesFictives",
                        fictif -> assertThat(fictif).asBoolean().isTrue());
    }

    @Test
    void renvoieUnProblemDetailPourUneRouteDApiInconnue() {
        assertThat(mvc.get()
                        .uri("/api/v1/inconnue")
                        .with(user("dentiste.fictif").roles("DENTISTE")))
                .hasStatus(HttpStatus.NOT_FOUND)
                .hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
                .bodyJson()
                .hasPathSatisfying("$.code", code -> assertThat(code).asString().isEqualTo("RESSOURCE_INTROUVABLE"))
                .hasPathSatisfying(
                        "$.detail",
                        detail -> assertThat(detail).asString().isEqualTo("La ressource demandée n'existe pas."));
    }

    @Test
    void renvoieIndexHtmlPourUneRouteDuFront() {
        assertThat(mvc.get().uri("/patients/123")).hasStatusOk().bodyText().contains("<app-root");
    }

    @Test
    void neRedirigePasUnFichierStatiqueAbsent() {
        assertThat(mvc.get().uri("/absent.js")).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void indiqueUneApplicationEnBonneSante() {
        assertThat(mvc.get().uri("/actuator/health"))
                .hasStatusOk()
                .bodyJson()
                .extractingPath("$.status")
                .isEqualTo("UP");
    }

    @Test
    void nExposePasLesPointsDeGestionSensibles() {
        assertThat(mvc.get().uri("/actuator/env")).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(mvc.get().uri("/actuator/env").with(user("admin.fictif").roles("ADMIN")))
                .hasStatus(HttpStatus.FORBIDDEN);
    }

    @Test
    void nExposePasLeContratOpenApiHorsDuProfilLocal() {
        assertThat(mvc.get().uri("/v3/api-docs")).hasStatus(HttpStatus.NOT_FOUND);
    }
}
