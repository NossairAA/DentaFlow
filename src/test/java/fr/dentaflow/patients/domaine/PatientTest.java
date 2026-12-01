package fr.dentaflow.patients.domaine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.dentaflow.commun.ConflitMetierException;
import fr.dentaflow.commun.ErreurMetier;
import fr.dentaflow.commun.RegleMetierException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PatientTest {

    static final Instant MAINTENANT = Instant.parse("2026-12-01T10:00:00Z");
    static final LocalDate AUJOURDHUI = LocalDate.of(2026, 12, 1);

    static DonneesPatient donnees(String prenom) {
        return new DonneesPatient(" Exemple ", prenom, LocalDate.of(1990, 5, 12), " ", "fictif@example.test", null);
    }

    static Patient patient() {
        return Patient.creer(donnees("Élodie"), AUJOURDHUI, MAINTENANT);
    }

    @Test
    void creeUnDossierActifAvecDesChampsNettoyes() {
        Patient patient = patient();

        assertThat(patient.statut()).isEqualTo(StatutPatient.ACTIF);
        assertThat(patient.archive()).isFalse();
        assertThat(patient.nom()).isEqualTo("Exemple");
        assertThat(patient.telephone()).isNull();
        assertThat(patient.courriel()).isEqualTo("fictif@example.test");
        assertThat(patient.patientId().valeur()).isEqualTo(patient.id());
        assertThat(patient.resume().prenom()).isEqualTo("Élodie");
        assertThat(patient.resume().archive()).isFalse();
    }

    @Test
    void modifieSiLaVersionLueEstCourante() {
        Patient patient = patient();

        patient.modifier(donnees("Élodie Marie"), 0, AUJOURDHUI, MAINTENANT.plusSeconds(60));

        assertThat(patient.prenom()).isEqualTo("Élodie Marie");
    }

    @Test
    void refuseUneVersionPerimee() {
        Patient patient = patient();

        assertThatThrownBy(() -> patient.modifier(donnees("Autre"), 3, AUJOURDHUI, MAINTENANT))
                .isInstanceOf(ConflitMetierException.class)
                .extracting(erreur -> ((ErreurMetier) erreur).code())
                .isEqualTo("MODIFICATION_CONCURRENTE");
        assertThat(patient.prenom()).isEqualTo("Élodie");
    }

    @Test
    void unDossierArchiveRefuseToutEcriture() {
        Patient patient = patient();
        UUID auteur = UUID.randomUUID();

        patient.archiver(auteur, MAINTENANT);

        assertThat(patient.archive()).isTrue();
        assertThat(patient.archiveLe()).isEqualTo(MAINTENANT);
        assertThat(patient.resume().archive()).isTrue();
        for (Runnable ecriture : new Runnable[] {
            () -> patient.modifier(donnees("Autre"), 0, AUJOURDHUI, MAINTENANT),
            () -> patient.archiver(auteur, MAINTENANT),
            patient::verifierModifiable
        }) {
            assertThatThrownBy(ecriture::run)
                    .isInstanceOf(ConflitMetierException.class)
                    .extracting(erreur -> ((ErreurMetier) erreur).code())
                    .isEqualTo("PATIENTS_DOSSIER_ARCHIVE");
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"2026-12-02", "1899-12-31"})
    void refuseUneDateDeNaissanceFutureOuTropAncienne(String date) {
        DonneesPatient donnees = new DonneesPatient("Exemple", "Jean", LocalDate.parse(date), null, null, null);

        assertThatThrownBy(() -> Patient.creer(donnees, AUJOURDHUI, MAINTENANT))
                .isInstanceOf(RegleMetierException.class)
                .extracting(erreur -> ((ErreurMetier) erreur).code())
                .isEqualTo("PATIENTS_DATE_NAISSANCE_INVALIDE");
    }

    @Test
    void accepteUneNaissanceDuJourEtDu1erJanvier1900() {
        assertThat(Patient.creer(
                                new DonneesPatient("Exemple", "Jean", AUJOURDHUI, null, null, null),
                                AUJOURDHUI,
                                MAINTENANT)
                        .dateNaissance())
                .isEqualTo(AUJOURDHUI);
        assertThat(Patient.creer(
                                new DonneesPatient("Exemple", "Jean", Validation.DATE_MINIMALE, null, null, null),
                                AUJOURDHUI,
                                MAINTENANT)
                        .dateNaissance())
                .isEqualTo(Validation.DATE_MINIMALE);
    }

    @Test
    void refuseUnNomVideOuTropLongEtDesCoordonneesTropLongues() {
        String long101 = "a".repeat(Patient.LONGUEUR_MAXIMALE_NOM + 1);
        LocalDate naissance = LocalDate.of(1990, 1, 1);

        assertThatThrownBy(() -> Patient.creer(
                        new DonneesPatient("  ", "Jean", naissance, null, null, null), AUJOURDHUI, MAINTENANT))
                .extracting(erreur -> ((ErreurMetier) erreur).code())
                .isEqualTo("PATIENTS_NOM_INVALIDE");
        assertThatThrownBy(() -> Patient.creer(
                        new DonneesPatient("Exemple", long101, naissance, null, null, null), AUJOURDHUI, MAINTENANT))
                .extracting(erreur -> ((ErreurMetier) erreur).code())
                .isEqualTo("PATIENTS_PRENOM_INVALIDE");
        assertThatThrownBy(() -> Patient.creer(
                        new DonneesPatient("Exemple", "Jean", naissance, "0".repeat(21), null, null),
                        AUJOURDHUI,
                        MAINTENANT))
                .extracting(erreur -> ((ErreurMetier) erreur).code())
                .isEqualTo("PATIENTS_TELEPHONE_INVALIDE");
        assertThatThrownBy(() -> Patient.creer(
                        new DonneesPatient("Exemple", "Jean", naissance, null, "a".repeat(255), null),
                        AUJOURDHUI,
                        MAINTENANT))
                .extracting(erreur -> ((ErreurMetier) erreur).code())
                .isEqualTo("PATIENTS_COURRIEL_INVALIDE");
        assertThatThrownBy(() -> Patient.creer(
                        new DonneesPatient("Exemple", "Jean", naissance, null, null, "a".repeat(301)),
                        AUJOURDHUI,
                        MAINTENANT))
                .extracting(erreur -> ((ErreurMetier) erreur).code())
                .isEqualTo("PATIENTS_ADRESSE_INVALIDE");
        assertThat(Patient.creer(
                                new DonneesPatient("a".repeat(100), "Jean", naissance, "0".repeat(20), null, null),
                                AUJOURDHUI,
                                MAINTENANT)
                        .nom())
                .hasSize(100);
    }
}
