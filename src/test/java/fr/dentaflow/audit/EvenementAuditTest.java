package fr.dentaflow.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class EvenementAuditTest {

    private static final Acteur ACTEUR = new Acteur(UUID.randomUUID(), "Dr Claire Fictive", "DENTISTE");

    @Test
    void construitUnEvenementComplet() {
        UUID dossier = UUID.randomUUID();
        UUID patient = UUID.randomUUID();

        EvenementAudit evenement = EvenementAudit.succes("DOSSIER_CONSULTE")
                .par(ACTEUR)
                .sur("DOSSIER", dossier)
                .concernant(patient)
                .depuis("2001:db8::1")
                .avecMotif("URGENCE");

        assertThat(evenement)
                .isEqualTo(new EvenementAudit(
                        "DOSSIER_CONSULTE",
                        ResultatAudit.SUCCES,
                        "URGENCE",
                        ACTEUR,
                        "DOSSIER",
                        dossier,
                        patient,
                        "2001:db8::1"));
    }

    @Test
    void unEchecPorteSonMotif() {
        EvenementAudit evenement = EvenementAudit.echec("CONNEXION_ECHOUEE", "COMPTE_INCONNU");

        assertThat(evenement.resultat()).isEqualTo(ResultatAudit.ECHEC);
        assertThat(evenement.motif()).isEqualTo("COMPTE_INCONNU");
        assertThat(evenement.acteur()).isNull();
        assertThatThrownBy(() -> EvenementAudit.echec("CONNEXION_ECHOUEE", null))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void refuseLesCodesMalFormes() {
        assertThatThrownBy(() -> EvenementAudit.succes(null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> EvenementAudit.succes("connexion")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> EvenementAudit.succes("AB")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> EvenementAudit.succes("A".repeat(51))).isInstanceOf(IllegalArgumentException.class);
        assertThat(EvenementAudit.succes("A".repeat(50)).action()).hasSize(50);
        assertThatThrownBy(() -> EvenementAudit.echec("CONNEXION_ECHOUEE", "motif libre"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> EvenementAudit.succes("COMPTE_CREE").sur("compte", UUID.randomUUID()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> EvenementAudit.succes("COMPTE_CREE").sur("C" + "O".repeat(30), null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void uneRessourceIdentifieeAUnType() {
        assertThatThrownBy(() -> EvenementAudit.succes("COMPTE_CREE").sur(null, UUID.randomUUID()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(EvenementAudit.succes("JOURNAL_VERIFIE").sur("JOURNAL", null).typeRessource())
                .isEqualTo("JOURNAL");
    }

    @Test
    void refuseUneAdresseIpInvalide() {
        assertThatThrownBy(() -> EvenementAudit.succes("DECONNEXION").depuis(" "))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> EvenementAudit.succes("DECONNEXION").depuis("1".repeat(46)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(EvenementAudit.succes("DECONNEXION").depuis("1".repeat(45)).adresseIp())
                .hasSize(45);
    }

    @Test
    void unActeurEstComplet() {
        UUID id = UUID.randomUUID();
        assertThatThrownBy(() -> new Acteur(null, "Nom", "ADMIN")).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new Acteur(id, null, "ADMIN")).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new Acteur(id, "Nom", null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new Acteur(id, " ", "ADMIN")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Acteur(id, "N".repeat(101), "ADMIN")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Acteur(id, "Nom", "admin")).isInstanceOf(IllegalArgumentException.class);
        assertThat(new Acteur(id, "N".repeat(100), "ADMIN").nomAffiche()).hasSize(100);
    }
}
