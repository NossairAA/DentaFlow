package fr.dentaflow.agenda.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.dentaflow.commun.ConflitMetierException;
import java.sql.SQLException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

class ContraintesTest {

    private static DataIntegrityViolationException violation(String contrainte) {
        SQLException cause = new SQLException(
                "ERROR: conflicting key value violates exclusion constraint \"" + contrainte + "\"", "23P01");
        return new DataIntegrityViolationException("could not execute statement", cause);
    }

    @Test
    void indiqueLaRessourceOccupee() {
        assertThat(Contraintes.traduire(violation("ex_rendez_vous_praticien")))
                .get()
                .satisfies(erreur -> {
                    assertThat(erreur.code()).isEqualTo("AGENDA_CRENEAU_INDISPONIBLE");
                    assertThat(erreur.getMessage()).contains("praticien");
                });
        assertThat(Contraintes.traduire(violation("ex_rendez_vous_fauteuil")))
                .get()
                .extracting(Throwable::getMessage)
                .asString()
                .contains("fauteuil");
        assertThat(Contraintes.traduire(violation("ex_rendez_vous_patient")))
                .get()
                .extracting(Throwable::getMessage)
                .asString()
                .contains("patient");
        assertThat(Contraintes.traduire(violation("uq_fauteuil_libelle")))
                .get()
                .extracting(ConflitMetierException::code)
                .isEqualTo("AGENDA_FAUTEUIL_EN_DOUBLE");
        assertThat(Contraintes.traduire(violation("uq_praticien_utilisateur")))
                .get()
                .extracting(ConflitMetierException::code)
                .isEqualTo("AGENDA_PRATICIEN_EN_DOUBLE");
    }

    @Test
    void laisseRemonterUneViolationInconnue() {
        DataIntegrityViolationException inconnue = violation("ck_rendez_vous_motif");
        assertThat(Contraintes.traduire(inconnue)).isEmpty();
        assertThat(Contraintes.traduire(new DataIntegrityViolationException(null)))
                .isEmpty();
        assertThatThrownBy(() -> Contraintes.ecrire(() -> {
                    throw inconnue;
                }))
                .isSameAs(inconnue);
    }

    @Test
    void traduitLaViolationPendantLEcriture() {
        assertThat(Contraintes.ecrire(() -> "écrit")).isEqualTo("écrit");
        assertThatThrownBy(() -> Contraintes.ecrire(() -> {
                    throw violation("ex_rendez_vous_fauteuil");
                }))
                .isInstanceOf(ConflitMetierException.class)
                .hasMessageContaining("fauteuil");
    }
}
