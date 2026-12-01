package fr.dentaflow.agenda.domaine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.dentaflow.commun.ConflitMetierException;
import fr.dentaflow.commun.ErreurMetier;
import fr.dentaflow.commun.RegleMetierException;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Praticiens, fauteuils et auteurs. */
class RessourcesCabinetTest {

    private static final Instant MAINTENANT = Instant.parse("2027-03-01T08:00:00Z");

    private static void refuse(Runnable action, String code) {
        assertThatThrownBy(action::run)
                .isInstanceOf(ErreurMetier.class)
                .extracting(erreur -> ((ErreurMetier) erreur).code())
                .isEqualTo(code);
    }

    @Test
    void creeEtModifieUnPraticien() {
        UUID compte = UUID.randomUUID();
        Praticien praticien = Praticien.creer(compte, "  Dr Fictif  ", Specialite.ORTHODONTIE, MAINTENANT);

        assertThat(praticien.id()).isNotNull();
        assertThat(praticien.praticienId().valeur()).isEqualTo(praticien.id());
        assertThat(praticien.utilisateurId()).isEqualTo(compte);
        assertThat(praticien.nom()).isEqualTo("Dr Fictif");
        assertThat(praticien.specialite()).isEqualTo(Specialite.ORTHODONTIE);
        assertThat(praticien.actif()).isTrue();
        assertThat(praticien.version()).isZero();

        praticien.modifier(Specialite.PEDODONTIE, false, 0, MAINTENANT);
        assertThat(praticien.specialite()).isEqualTo(Specialite.PEDODONTIE);
        assertThat(praticien.actif()).isFalse();
    }

    @Test
    void refuseUnPraticienInvalide() {
        UUID compte = UUID.randomUUID();
        refuse(() -> Praticien.creer(compte, "Dr Fictif", null, MAINTENANT), "AGENDA_SPECIALITE_INVALIDE");
        assertThatThrownBy(() -> Praticien.creer(compte, " ", Specialite.OMNIPRATIQUE, MAINTENANT))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Praticien.creer(compte, "x".repeat(101), Specialite.OMNIPRATIQUE, MAINTENANT))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(Praticien.creer(compte, "x".repeat(100), Specialite.OMNIPRATIQUE, MAINTENANT)
                        .nom())
                .hasSize(100);
        assertThatThrownBy(() -> Praticien.creer(null, "Dr Fictif", Specialite.OMNIPRATIQUE, MAINTENANT))
                .isInstanceOf(NullPointerException.class);

        Praticien praticien = Praticien.creer(compte, "Dr Fictif", Specialite.OMNIPRATIQUE, MAINTENANT);
        refuse(() -> praticien.modifier(Specialite.OMNIPRATIQUE, true, 1, MAINTENANT), "MODIFICATION_CONCURRENTE");
        refuse(() -> praticien.modifier(null, true, 0, MAINTENANT), "AGENDA_SPECIALITE_INVALIDE");
    }

    @Test
    void creeEtModifieUnFauteuil() {
        Fauteuil fauteuil = Fauteuil.creer("  Salle   Été  ", MAINTENANT);
        assertThat(fauteuil.id()).isNotNull();
        assertThat(fauteuil.libelle()).isEqualTo("Salle Été");
        assertThat(fauteuil.libelleNormalise()).isEqualTo("salle ete");
        assertThat(fauteuil.actif()).isTrue();
        assertThat(fauteuil.version()).isZero();

        fauteuil.modifier("Fauteuil 2", false, 0, MAINTENANT);
        assertThat(fauteuil.libelle()).isEqualTo("Fauteuil 2");
        assertThat(fauteuil.actif()).isFalse();
        assertThat(Fauteuil.normaliser(" SALLE  été ")).isEqualTo("salle ete");
    }

    @Test
    void refuseUnFauteuilInvalide() {
        refuse(() -> Fauteuil.creer(null, MAINTENANT), "AGENDA_LIBELLE_INVALIDE");
        refuse(() -> Fauteuil.creer("   ", MAINTENANT), "AGENDA_LIBELLE_INVALIDE");
        refuse(() -> Fauteuil.creer("x".repeat(41), MAINTENANT), "AGENDA_LIBELLE_INVALIDE");
        assertThat(Fauteuil.creer("x".repeat(40), MAINTENANT).libelle()).hasSize(40);

        Fauteuil fauteuil = Fauteuil.creer("Fauteuil 1", MAINTENANT);
        assertThatThrownBy(() -> fauteuil.modifier("Fauteuil 1", true, 2, MAINTENANT))
                .isInstanceOf(ConflitMetierException.class);
        refuse(() -> fauteuil.modifier("", true, 0, MAINTENANT), "AGENDA_LIBELLE_INVALIDE");
        assertThat(fauteuil.actif()).isTrue();
    }

    @Test
    void valideLAuteur() {
        assertThat(Auteur.demonstration().id()).isNull();
        assertThat(Auteur.demonstration().nom()).isEqualTo("Données de démonstration");
        assertThatThrownBy(() -> new Auteur(null, null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new Auteur(null, " ")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Auteur(null, "x".repeat(101))).isInstanceOf(IllegalArgumentException.class);
        assertThat(new Auteur(null, "x".repeat(100)).nom()).hasSize(100);
    }

    @Test
    void refuseUneErreurDeSaisieAvecUnCodeStable() {
        assertThatThrownBy(() -> Fauteuil.creer("", MAINTENANT)).isInstanceOf(RegleMetierException.class);
    }
}
