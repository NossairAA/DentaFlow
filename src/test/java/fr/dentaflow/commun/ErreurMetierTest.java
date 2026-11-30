package fr.dentaflow.commun;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;

class ErreurMetierTest {

    @Test
    void conserveLeCodeEtLeMessage() {
        ErreurMetier erreur = new ConflitMetierException("AGENDA_CRENEAU_INDISPONIBLE", "Créneau déjà pris.");

        assertThat(erreur.code()).isEqualTo("AGENDA_CRENEAU_INDISPONIBLE");
        assertThat(erreur).hasMessage("Créneau déjà pris.");
    }

    @Test
    void refuseUnCodeHorsFormat() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new RegleMetierException("creneau indisponible", "Message"));
        assertThatIllegalArgumentException().isThrownBy(() -> new RegleMetierException("AGENDA", "Message"));
    }
}
