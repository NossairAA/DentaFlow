package fr.dentaflow;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/**
 * Chaque requête reçoit un identifiant de trace, écrit dans les logs qu'elle produit (ADR-0015). Le
 * format texte des tests porte la corrélation {@code [traceId-spanId]}, le format ECS de production
 * porte les mêmes valeurs dans les champs {@code traceId} et {@code spanId}.
 */
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class TraceDansLesLogsIT extends TestIntegration {

    private static final Pattern CORRELATION =
            Pattern.compile("\\[([0-9a-f]{32})-([0-9a-f]{16})\\] .*Connexion échouée");

    @Autowired
    MockMvcTester mvc;

    @Test
    void unLogDeRequetePorteLIdentifiantDeTrace(CapturedOutput sortie) {
        assertThat(mvc.post()
                        .uri("/api/v1/session")
                        .with(requete -> {
                            requete.setCookies(new jakarta.servlet.http.Cookie("XSRF-TOKEN", "jeton-trace"));
                            requete.addHeader("X-XSRF-TOKEN", "jeton-trace");
                            requete.setRemoteAddr("10.5.0.1");
                            return requete;
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifiant\": \"inconnu.trace\", \"motDePasse\": \"Phrase fictive 42\"}"))
                .hasStatus(401);

        Matcher correlation = CORRELATION.matcher(sortie.getOut());
        assertThat(correlation.find())
                .as("log de connexion avec [traceId-spanId]")
                .isTrue();
        assertThat(correlation.group(1)).isNotEqualTo("0".repeat(32));
    }
}
