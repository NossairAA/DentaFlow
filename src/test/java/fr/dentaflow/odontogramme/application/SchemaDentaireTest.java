package fr.dentaflow.odontogramme.application;

import static org.assertj.core.api.Assertions.assertThat;

import fr.dentaflow.commun.Montant;
import fr.dentaflow.commun.PatientId;
import fr.dentaflow.odontogramme.domaine.ActeRealise;
import fr.dentaflow.odontogramme.domaine.Auteur;
import fr.dentaflow.odontogramme.domaine.Constat;
import fr.dentaflow.odontogramme.domaine.EtatDentaire;
import fr.dentaflow.odontogramme.domaine.NumeroDent;
import fr.dentaflow.patients.ResumePatient;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** État courant des dents, déduit des constats validés, et actes neutralisés par une annulation. */
class SchemaDentaireTest {

    private static final UUID PATIENT = UUID.randomUUID();
    private static final ResumePatient PATIENT_RESUME =
            new ResumePatient(new PatientId(PATIENT), "Fictif", "Patient", LocalDate.parse("1990-01-01"), false);
    private static final Auteur DENTISTE = new Auteur(UUID.randomUUID(), "Dr Fictif");
    private static final Auteur ASSISTANT = new Auteur(UUID.randomUUID(), "Assistant Fictif");
    private static final Instant T1 = Instant.parse("2027-03-01T08:00:00Z");
    private static final Instant T2 = Instant.parse("2027-03-02T08:00:00Z");
    private static final Instant T3 = Instant.parse("2027-03-03T08:00:00Z");

    private static Constat constat(int dent, EtatDentaire etat, Auteur auteur, boolean valide, Instant quand) {
        return Constat.saisir(PATIENT, new NumeroDent(dent), etat, null, auteur, valide, quand);
    }

    @Test
    void lEtatDUneDentEstCeluiDuDernierConstatValide() {
        Constat ancien = constat(36, EtatDentaire.CARIEE, DENTISTE, true, T1);
        Constat recent = constat(36, EtatDentaire.OBTUREE, DENTISTE, true, T2);
        Constat enAttente = constat(36, EtatDentaire.FRACTUREE, ASSISTANT, false, T3);
        Constat rejete = constat(11, EtatDentaire.ABSENTE, ASSISTANT, false, T1);
        rejete.rejeter(DENTISTE, "Dent présente", T2);
        Constat valideTard = constat(21, EtatDentaire.CARIEE, ASSISTANT, false, T1);
        valideTard.valider(DENTISTE, T3);
        Constat valideTot = constat(21, EtatDentaire.SAINE, DENTISTE, true, T2);

        SchemaDentaire schema = new SchemaDentaire(
                PATIENT_RESUME,
                List.of(enAttente, recent, valideTot, ancien, rejete, valideTard),
                List.of(),
                Optional.empty());

        assertThat(schema.etats())
                .containsExactly(
                        java.util.Map.entry(21, EtatDentaire.CARIEE), java.util.Map.entry(36, EtatDentaire.OBTUREE));
    }

    @Test
    void repereLesActesAnnules() {
        ActeRealise.Seance seance = new ActeRealise.Seance(PATIENT, UUID.randomUUID(), UUID.randomUUID());
        ActeRealise.TarifFige tarif = new ActeRealise.TarifFige(
                "DFCO001", "Consultation", false, false, Montant.de("30.00"), Montant.de("23.00"));
        LocalDate jour = LocalDate.parse("2027-03-01");
        ActeRealise garde = ActeRealise.realiser(seance, tarif, null, null, DENTISTE, jour, T1);
        ActeRealise annule = ActeRealise.realiser(seance, tarif, null, null, DENTISTE, jour, T1);
        ActeRealise annulation = annule.annuler(DENTISTE, "Doublon", jour, T2);

        SchemaDentaire schema =
                new SchemaDentaire(PATIENT_RESUME, List.of(), List.of(annulation, annule, garde), Optional.empty());

        assertThat(schema.actesAnnules()).containsExactly(annule.id());
    }
}
