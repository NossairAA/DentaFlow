package fr.dentaflow.agenda.domaine;

import fr.dentaflow.commun.PatientId;
import fr.dentaflow.commun.PraticienId;
import java.util.UUID;

/**
 * Ce qu'une prise ou un déplacement de rendez-vous fixe.
 *
 * @param patientId patient reçu
 * @param praticienId praticien qui reçoit
 * @param fauteuilId fauteuil occupé
 * @param creneau intervalle du rendez-vous
 * @param motif motif dans la liste fermée
 */
public record Reservation(
        PatientId patientId, PraticienId praticienId, UUID fauteuilId, Creneau creneau, MotifRendezVous motif) {}
