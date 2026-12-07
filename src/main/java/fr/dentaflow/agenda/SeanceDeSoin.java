package fr.dentaflow.agenda;

import fr.dentaflow.commun.PatientId;
import fr.dentaflow.commun.PraticienId;
import fr.dentaflow.commun.RendezVousId;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Rendez-vous vu comme une séance de soin, par exemple par le schéma dentaire qui y rattache les
 * actes réalisés (ADR-0019).
 *
 * @param rendezVousId rendez-vous
 * @param patientId patient reçu
 * @param praticienId praticien qui reçoit
 * @param comptePraticien compte dentiste du praticien (ADR-0017)
 * @param nomPraticien nom affiché du praticien
 * @param debut début prévu du rendez-vous
 * @param enCours vrai si le rendez-vous est EN_COURS, seul état où des actes s'enregistrent
 * @param termineLe instant de fin du soin si le rendez-vous est TERMINE, absent sinon. Un acte oublié
 *     s'ajoute pendant un délai compté à partir de cet instant (ADR-0021)
 */
public record SeanceDeSoin(
        RendezVousId rendezVousId,
        PatientId patientId,
        PraticienId praticienId,
        UUID comptePraticien,
        String nomPraticien,
        Instant debut,
        boolean enCours,
        Instant termineLe) {

    public SeanceDeSoin {
        Objects.requireNonNull(rendezVousId, "Le rendez-vous est obligatoire");
        Objects.requireNonNull(patientId, "Le patient est obligatoire");
        Objects.requireNonNull(praticienId, "Le praticien est obligatoire");
        Objects.requireNonNull(comptePraticien, "Le compte du praticien est obligatoire");
        Objects.requireNonNull(nomPraticien, "Le nom du praticien est obligatoire");
        Objects.requireNonNull(debut, "Le début est obligatoire");
    }
}
