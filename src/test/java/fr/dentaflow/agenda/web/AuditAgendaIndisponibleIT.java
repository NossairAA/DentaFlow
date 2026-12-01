package fr.dentaflow.agenda.web;

import static fr.dentaflow.identite.SessionsFictives.avecCsrf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;

import com.jayway.jsonpath.JsonPath;
import fr.dentaflow.TestIntegration;
import fr.dentaflow.audit.JournalAudit;
import fr.dentaflow.identite.Role;
import fr.dentaflow.identite.SessionsFictives;
import fr.dentaflow.identite.SessionsFictives.Connecte;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.AopTestUtils;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * Fermeture en cas d'échec (ADR-0005) : si l'entrée d'audit ne peut pas être écrite, la lecture de
 * l'agenda est refusée sans renvoyer de rendez-vous.
 */
@AutoConfigureMockMvc
class AuditAgendaIndisponibleIT extends TestIntegration {

    @Autowired
    MockMvcTester mvc;

    @Autowired
    ApplicationContext contexte;

    @MockitoSpyBean
    JournalAudit journal;

    private JournalAudit espion() {
        return AopTestUtils.getUltimateTargetObject(journal);
    }

    @AfterEach
    void retablir() {
        reset(espion());
    }

    @Test
    void refuseLaLectureDeLAgendaEtDesRendezVousDUnPatientSiLAuditEchoue() throws Exception {
        Connecte secretaire = new SessionsFictives(mvc, contexte).ouvrir(Role.SECRETAIRE);
        MvcTestResult cree = mvc.post()
                .uri("/api/v1/patients")
                .session(secretaire.session())
                .with(avecCsrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"nom\": \"Agenda\", \"prenom\": \"Audit\", \"dateNaissance\": \"1980-01-01\"}")
                .exchange();
        assertThat(cree).hasStatus(HttpStatus.CREATED);
        String patient = JsonPath.read(cree.getResponse().getContentAsString(StandardCharsets.UTF_8), "$.id");

        doThrow(new IllegalStateException("Journal indisponible"))
                .when(espion())
                .enregistrer(any());

        MvcTestResult jour = mvc.get()
                .uri("/api/v1/agenda/rendez-vous?jour=" + LocalDate.of(2031, 1, 7))
                .session(secretaire.session())
                .exchange();
        assertThat(jour)
                .hasStatus(HttpStatus.INTERNAL_SERVER_ERROR)
                .bodyJson()
                .extractingPath("$.code")
                .isEqualTo("ERREUR_INTERNE");
        assertThat(jour.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain("rendezVous");

        assertThat(mvc.get()
                        .uri("/api/v1/agenda/patients/" + patient + "/rendez-vous")
                        .session(secretaire.session())
                        .exchange())
                .hasStatus(HttpStatus.INTERNAL_SERVER_ERROR);
    }
}
