package fr.dentaflow.patients.web;

import fr.dentaflow.patients.application.DossierMedical;
import fr.dentaflow.patients.domaine.Allergie;
import fr.dentaflow.patients.domaine.Antecedent;
import fr.dentaflow.patients.domaine.Consentement;
import fr.dentaflow.patients.domaine.ObjetConsentement;
import fr.dentaflow.patients.domaine.Retrait;
import fr.dentaflow.patients.domaine.Severite;
import fr.dentaflow.patients.domaine.TypeAntecedent;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Dossier médical, réservé au dentiste et à l'assistant. Les entrées retirées restent visibles. */
record DossierMedicalVue(
        List<AntecedentVue> antecedents, List<AllergieVue> allergies, List<ConsentementVue> consentements) {

    static DossierMedicalVue de(DossierMedical dossier) {
        return new DossierMedicalVue(
                dossier.antecedents().stream().map(AntecedentVue::de).toList(),
                dossier.allergies().stream().map(AllergieVue::de).toList(),
                dossier.consentements().stream().map(ConsentementVue::de).toList());
    }

    record RetraitVue(Instant le, String par, String motif) {

        static RetraitVue de(Retrait retrait) {
            return retrait == null
                    ? null
                    : new RetraitVue(retrait.retireLe(), retrait.retireParNom(), retrait.motifRetrait());
        }
    }

    record AntecedentVue(
            UUID id,
            TypeAntecedent type,
            String description,
            LocalDate dateSurvenue,
            String saisiPar,
            Instant saisiLe,
            RetraitVue retrait) {

        static AntecedentVue de(Antecedent antecedent) {
            return new AntecedentVue(
                    antecedent.id(),
                    antecedent.type(),
                    antecedent.description(),
                    antecedent.dateSurvenue(),
                    antecedent.saisiParNom(),
                    antecedent.saisiLe(),
                    RetraitVue.de(antecedent.retrait()));
        }
    }

    record AllergieVue(
            UUID id, String substance, Severite severite, String saisiPar, Instant saisiLe, RetraitVue retrait) {

        static AllergieVue de(Allergie allergie) {
            return new AllergieVue(
                    allergie.id(),
                    allergie.substance(),
                    allergie.severite(),
                    allergie.saisiParNom(),
                    allergie.saisiLe(),
                    RetraitVue.de(allergie.retrait()));
        }
    }

    record ConsentementVue(
            UUID id,
            ObjetConsentement objet,
            LocalDate dateSignature,
            String recueilliPar,
            Instant enregistreLe,
            Instant revoqueLe,
            String revoquePar) {

        static ConsentementVue de(Consentement consentement) {
            return new ConsentementVue(
                    consentement.id(),
                    consentement.objet(),
                    consentement.dateSignature(),
                    consentement.recueilliParNom(),
                    consentement.enregistreLe(),
                    consentement.revoqueLe(),
                    consentement.revoqueParNom());
        }
    }
}
