package fr.dentaflow.patients.web;

import static fr.dentaflow.identite.SessionsFictives.avecCsrf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;

import fr.dentaflow.TestIntegration;
import fr.dentaflow.audit.JournalAudit;
import fr.dentaflow.identite.Role;
import fr.dentaflow.identite.SessionsFictives;
import fr.dentaflow.identite.SessionsFictives.Connecte;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.AopTestUtils;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * Fermeture en cas d'échec (ADR-0005) : si l'entrée d'audit ne peut pas être écrite, la lecture est
 * refusée sans renvoyer de donnée, et la modification est annulée.
 */
@AutoConfigureMockMvc
class AuditPatientsIndisponibleIT extends TestIntegration {

    @Autowired
    MockMvcTester mvc;

    @Autowired
    ApplicationContext contexte;

    @Autowired
    JdbcClient jdbc;

    @MockitoSpyBean
    JournalAudit journal;

    /** Le journal est derrière son proxy transactionnel : on programme l'espion qu'il enveloppe. */
    private JournalAudit espion() {
        return AopTestUtils.getUltimateTargetObject(journal);
    }

    @AfterEach
    void retablir() {
        reset(espion());
    }

    private MvcTestResult creer(Connecte qui, String nom) {
        return mvc.post()
                .uri("/api/v1/patients")
                .session(qui.session())
                .with(avecCsrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"nom\": \"%s\", \"prenom\": \"Audit\", \"dateNaissance\": \"1980-01-01\"}".formatted(nom))
                .exchange();
    }

    @Test
    void refuseLaLectureSiLAuditEchoue() throws Exception {
        Connecte secretaire = new SessionsFictives(mvc, contexte).ouvrir(Role.SECRETAIRE);
        MvcTestResult cree = creer(secretaire, "Lecture");
        assertThat(cree).hasStatus(HttpStatus.CREATED);
        String id = com.jayway.jsonpath.JsonPath.read(
                cree.getResponse().getContentAsString(StandardCharsets.UTF_8), "$.id");

        doThrow(new IllegalStateException("Journal indisponible"))
                .when(espion())
                .enregistrer(any());
        MvcTestResult lecture = mvc.get()
                .uri("/api/v1/patients/" + id)
                .session(secretaire.session())
                .exchange();

        assertThat(lecture)
                .hasStatus(HttpStatus.INTERNAL_SERVER_ERROR)
                .bodyJson()
                .extractingPath("$.code")
                .isEqualTo("ERREUR_INTERNE");
        assertThat(lecture.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain("Lecture");
    }

    @Test
    void annuleLaModificationSiLAuditEchoue() {
        Connecte secretaire = new SessionsFictives(mvc, contexte).ouvrir(Role.SECRETAIRE);
        String nom = PatientsIT.nomUnique();

        doThrow(new IllegalStateException("Journal indisponible"))
                .when(espion())
                .enregistrerDansLaTransaction(any());

        assertThat(creer(secretaire, nom)).hasStatus(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(jdbc.sql("select count(*) from patient where nom = ?")
                        .param(nom)
                        .query(Long.class)
                        .single())
                .isZero();
    }
}
