package fr.dentaflow.identite.domaine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CodeSecoursTest {

    private static final Instant T0 = Instant.parse("2026-12-01T10:00:00Z");

    @Test
    void unCodeNeSertQuUneFois() {
        UUID compte = UUID.randomUUID();
        CodeSecours code = new CodeSecours(compte, "a".repeat(64), T0);
        assertThat(code.id()).isNotNull();
        assertThat(code.utilisateurId()).isEqualTo(compte);
        assertThat(code.utilise()).isFalse();

        code.utiliser(T0.plusSeconds(1));

        assertThat(code.utilise()).isTrue();
        assertThatThrownBy(() -> code.utiliser(T0.plusSeconds(2))).isInstanceOf(IllegalStateException.class);
    }
}
