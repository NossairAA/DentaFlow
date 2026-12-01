package fr.dentaflow.agenda.domaine;

/**
 * Motif d'un rendez-vous, dans une liste fermée. Pas de texte libre : le secrétariat voit l'agenda,
 * aucune donnée médicale saisie librement ne doit y figurer.
 */
public enum MotifRendezVous {
    CONSULTATION,
    CONTROLE,
    DETARTRAGE,
    SOIN,
    URGENCE,
    CHIRURGIE,
    AUTRE
}
