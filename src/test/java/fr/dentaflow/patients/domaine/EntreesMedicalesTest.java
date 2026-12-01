package fr.dentaflow.patients.domaine;

import static fr.dentaflow.patients.domaine.PatientTest.AUJOURDHUI;
import static fr.dentaflow.patients.domaine.PatientTest.MAINTENANT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.dentaflow.commun.ConflitMetierException;
import fr.dentaflow.commun.ErreurMetier;
import fr.dentaflow.commun.RegleMetierException;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class EntreesMedicalesTest {

    private final Auteur dentiste = new Auteur(UUID.randomUUID(), "Dr Fictive");

    private static String code(Throwable erreur) {
        return ((ErreurMetier) erreur).code();
    }

    // Antécédents

    @Test
    void saisitPuisRetireUnAntecedent() {
        Patient patient = PatientTest.patient();
        Antecedent antecedent = Antecedent.saisir(
                patient, TypeAntecedent.MEDICAL, " Asthme  fictif ", null, dentiste, AUJOURDHUI, MAINTENANT);

        assertThat(antecedent.patientId()).isEqualTo(patient.id());
        assertThat(antecedent.description()).isEqualTo("Asthme fictif");
        assertThat(antecedent.saisiParNom()).isEqualTo("Dr Fictive");
        assertThat(antecedent.retire()).isFalse();

        antecedent.retirer(dentiste, "Erreur de saisie", MAINTENANT.plusSeconds(5));

        assertThat(antecedent.retire()).isTrue();
        assertThat(antecedent.retrait())
                .isEqualTo(new Retrait(MAINTENANT.plusSeconds(5), dentiste.id(), "Dr Fictive", "Erreur de saisie"));
        assertThatThrownBy(() -> antecedent.retirer(dentiste, "Encore", MAINTENANT))
                .isInstanceOf(ConflitMetierException.class)
                .extracting(EntreesMedicalesTest::code)
                .isEqualTo("PATIENTS_ENTREE_DEJA_RETIREE");
    }

    @Test
    void refuseUnAntecedentDateDansLeFuturOuSansDescription() {
        Patient patient = PatientTest.patient();

        assertThatThrownBy(() -> Antecedent.saisir(
                        patient,
                        TypeAntecedent.CHIRURGICAL,
                        "Opération",
                        AUJOURDHUI.plusDays(1),
                        dentiste,
                        AUJOURDHUI,
                        MAINTENANT))
                .isInstanceOf(RegleMetierException.class)
                .extracting(EntreesMedicalesTest::code)
                .isEqualTo("PATIENTS_DATE_INVALIDE");
        assertThatThrownBy(() -> Antecedent.saisir(
                        patient, TypeAntecedent.AUTRE, "x".repeat(501), null, dentiste, AUJOURDHUI, MAINTENANT))
                .extracting(EntreesMedicalesTest::code)
                .isEqualTo("PATIENTS_DESCRIPTION_INVALIDE");
        assertThat(Antecedent.saisir(
                                patient,
                                TypeAntecedent.CHIRURGICAL,
                                "Opération",
                                AUJOURDHUI,
                                dentiste,
                                AUJOURDHUI,
                                MAINTENANT)
                        .dateSurvenue())
                .isEqualTo(AUJOURDHUI);
    }

    @Test
    void unRetraitExigeUnMotifEtUnAuteurIdentifie() {
        Antecedent antecedent = Antecedent.saisir(
                PatientTest.patient(),
                TypeAntecedent.MEDICAL,
                "Asthme",
                null,
                Auteur.demonstration(),
                AUJOURDHUI,
                MAINTENANT);

        assertThatThrownBy(() -> antecedent.retirer(dentiste, "  ", MAINTENANT))
                .extracting(EntreesMedicalesTest::code)
                .isEqualTo("PATIENTS_MOTIF_INVALIDE");
        assertThatThrownBy(() -> antecedent.retirer(Auteur.demonstration(), "Motif", MAINTENANT))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(antecedent.retire()).isFalse();
    }

    // Allergies

    @Test
    void saisitUneAllergieAvecSaSubstanceNormalisee() {
        Allergie allergie =
                Allergie.saisir(PatientTest.patient(), "Pénicilline ", Severite.SEVERE, dentiste, MAINTENANT);

        assertThat(allergie.substance()).isEqualTo("Pénicilline");
        assertThat(allergie.substanceNormalisee()).isEqualTo("penicilline");
        assertThat(allergie.severite()).isEqualTo(Severite.SEVERE);
        assertThat(allergie.saisiLe()).isEqualTo(MAINTENANT);

        allergie.retirer(dentiste, "Test négatif", MAINTENANT);

        assertThat(allergie.retire()).isTrue();
        assertThatThrownBy(() -> allergie.retirer(dentiste, "Encore", MAINTENANT))
                .extracting(EntreesMedicalesTest::code)
                .isEqualTo("PATIENTS_ENTREE_DEJA_RETIREE");
    }

    // Consentements

    @Test
    void enregistrePuisRevoqueUnConsentement() {
        Consentement consentement = Consentement.enregistrer(
                PatientTest.patient(), ObjetConsentement.CHIRURGIE, AUJOURDHUI, dentiste, AUJOURDHUI, MAINTENANT);

        assertThat(consentement.revoque()).isFalse();
        assertThat(consentement.recueilliParNom()).isEqualTo("Dr Fictive");

        consentement.revoquer(dentiste, MAINTENANT.plusSeconds(1));

        assertThat(consentement.revoque()).isTrue();
        assertThat(consentement.revoqueLe()).isEqualTo(MAINTENANT.plusSeconds(1));
        assertThat(consentement.revoqueParNom()).isEqualTo("Dr Fictive");
        assertThatThrownBy(() -> consentement.revoquer(dentiste, MAINTENANT))
                .extracting(EntreesMedicalesTest::code)
                .isEqualTo("PATIENTS_ENTREE_DEJA_RETIREE");
    }

    @Test
    void refuseUneSignatureFuture() {
        assertThatThrownBy(() -> Consentement.enregistrer(
                        PatientTest.patient(),
                        ObjetConsentement.ANESTHESIE,
                        AUJOURDHUI.plusDays(1),
                        dentiste,
                        AUJOURDHUI,
                        MAINTENANT))
                .extracting(EntreesMedicalesTest::code)
                .isEqualTo("PATIENTS_DATE_SIGNATURE_INVALIDE");
    }

    // Dossier archivé

    @Test
    void unDossierArchiveRefuseToutNouvelleEntree() {
        Patient patient = PatientTest.patient();
        patient.archiver(dentiste.id(), MAINTENANT);
        LocalDate signature = AUJOURDHUI;

        assertThatThrownBy(() -> Antecedent.saisir(
                        patient, TypeAntecedent.MEDICAL, "Asthme", null, dentiste, AUJOURDHUI, MAINTENANT))
                .extracting(EntreesMedicalesTest::code)
                .isEqualTo("PATIENTS_DOSSIER_ARCHIVE");
        assertThatThrownBy(() -> Allergie.saisir(patient, "Latex", Severite.LEGERE, dentiste, MAINTENANT))
                .extracting(EntreesMedicalesTest::code)
                .isEqualTo("PATIENTS_DOSSIER_ARCHIVE");
        assertThatThrownBy(() -> Consentement.enregistrer(
                        patient, ObjetConsentement.CHIRURGIE, signature, dentiste, AUJOURDHUI, MAINTENANT))
                .extracting(EntreesMedicalesTest::code)
                .isEqualTo("PATIENTS_DOSSIER_ARCHIVE");
    }

    // Auteur

    @Test
    void unAuteurPorteUnNomValide() {
        assertThat(Auteur.demonstration().id()).isNull();
        assertThatThrownBy(() -> new Auteur(UUID.randomUUID(), " ")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Auteur(UUID.randomUUID(), "x".repeat(101)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(new Auteur(null, "x".repeat(100)).nom()).hasSize(100);
    }
}
