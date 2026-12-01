package fr.dentaflow.patients.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import fr.dentaflow.patients.domaine.Allergie;
import fr.dentaflow.patients.domaine.Antecedent;
import fr.dentaflow.patients.domaine.Auteur;
import fr.dentaflow.patients.domaine.Consentement;
import fr.dentaflow.patients.domaine.ObjetConsentement;
import fr.dentaflow.patients.domaine.Patient;
import fr.dentaflow.patients.infrastructure.GenerateurPatientsDemonstration.PatientGenere;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class GenerateurPatientsDemonstrationTest {

    private static final LocalDate AUJOURDHUI = LocalDate.of(2026, 12, 1);
    private static final Instant MAINTENANT = Instant.parse("2026-12-01T09:00:00Z");
    private static final List<PatientGenere> JEU = GenerateurPatientsDemonstration.generer(AUJOURDHUI);

    private static int age(PatientGenere patient) {
        return Period.between(patient.donnees().dateNaissance(), AUJOURDHUI).getYears();
    }

    @Test
    void genereQuatreVingtsPatientsDeToutesLesGenerations() {
        assertThat(JEU).hasSize(80);
        assertThat(JEU).filteredOn(patient -> age(patient) < 18).hasSize(18);
        assertThat(JEU).filteredOn(patient -> age(patient) >= 65).hasSize(20);
        assertThat(JEU).allSatisfy(patient -> assertThat(age(patient)).isBetween(3, 92));
    }

    @Test
    void estReproductiblePourUneMemeDate() {
        assertThat(GenerateurPatientsDemonstration.generer(AUJOURDHUI)).isEqualTo(JEU);
    }

    @Test
    void neRepetePasUneIdentite() {
        assertThat(JEU.stream()
                        .map(patient -> patient.donnees().nom() + "|"
                                + patient.donnees().prenom())
                        .collect(Collectors.toSet()))
                .hasSize(80);
    }

    @Test
    void nUtiliseQueDesCoordonneesReserveesALaFiction() {
        assertThat(JEU).allSatisfy(patient -> {
            String telephone = patient.donnees().telephone();
            String courriel = patient.donnees().courriel();
            if (telephone != null) {
                assertThat(telephone).matches("01 99 00 \\d{2} \\d{2}");
            }
            if (courriel != null) {
                assertThat(courriel).matches("[a-z0-9.]+@example\\.test");
            }
        });
    }

    @Test
    void rattacheDesEnfantsAUnParentDuJeu() {
        long rattaches = JEU.stream()
                .filter(enfant -> age(enfant) < 18)
                .filter(enfant -> JEU.stream()
                        .anyMatch(parent -> age(parent) >= 18
                                && parent.donnees()
                                        .nom()
                                        .equals(enfant.donnees().nom())
                                && parent.donnees().adresse() != null
                                && parent.donnees()
                                        .adresse()
                                        .equals(enfant.donnees().adresse())))
                .count();
        assertThat(rattaches).isPositive();
    }

    @Test
    void contientUnDossierMedicalVarie() {
        assertThat(JEU).filteredOn(patient -> !patient.allergies().isEmpty()).isNotEmpty();
        assertThat(JEU).filteredOn(patient -> !patient.antecedents().isEmpty()).hasSizeGreaterThan(20);
        assertThat(JEU.stream()
                        .flatMap(patient -> patient.consentements().stream())
                        .map(GenerateurPatientsDemonstration.ConsentementGenere::objet)
                        .collect(Collectors.toSet()))
                .contains(ObjetConsentement.SOINS_CONSERVATEURS, ObjetConsentement.ORTHODONTIE);
    }

    @Test
    void accordeLeDossierMedicalAvecLAge() {
        assertThat(JEU).allSatisfy(patient -> {
            int age = age(patient);
            LocalDate naissance = patient.donnees().dateNaissance();
            patient.consentements().forEach(consentement -> {
                assertThat(consentement.dateSignature()).isBetween(naissance, AUJOURDHUI);
                if (consentement.objet() == ObjetConsentement.ORTHODONTIE) {
                    assertThat(age).isBetween(9, 16);
                }
                if (consentement.objet() == ObjetConsentement.IMPLANTOLOGIE) {
                    assertThat(age).isGreaterThanOrEqualTo(40);
                }
            });
            patient.antecedents().stream()
                    .filter(antecedent -> antecedent.dateSurvenue() != null)
                    .forEach(antecedent -> assertThat(antecedent.dateSurvenue()).isBetween(naissance, AUJOURDHUI));
            assertThat(patient.allergies().stream()
                            .map(GenerateurPatientsDemonstration.AllergieGeneree::substance)
                            .distinct())
                    .hasSize(patient.allergies().size());
        });
    }

    @Test
    void respecteLesReglesDuDomaine() {
        Auteur auteur = Auteur.demonstration();
        assertThat(JEU)
                .allSatisfy(genere -> assertThatCode(() -> {
                            Patient patient = Patient.creer(genere.donnees(), AUJOURDHUI, MAINTENANT);
                            genere.allergies()
                                    .forEach(allergie -> Allergie.saisir(
                                            patient, allergie.substance(), allergie.severite(), auteur, MAINTENANT));
                            genere.antecedents()
                                    .forEach(antecedent -> Antecedent.saisir(
                                            patient,
                                            antecedent.type(),
                                            antecedent.description(),
                                            antecedent.dateSurvenue(),
                                            auteur,
                                            AUJOURDHUI,
                                            MAINTENANT));
                            genere.consentements()
                                    .forEach(consentement -> Consentement.enregistrer(
                                            patient,
                                            consentement.objet(),
                                            consentement.dateSignature(),
                                            auteur,
                                            AUJOURDHUI,
                                            MAINTENANT));
                        })
                        .doesNotThrowAnyException());
    }
}
