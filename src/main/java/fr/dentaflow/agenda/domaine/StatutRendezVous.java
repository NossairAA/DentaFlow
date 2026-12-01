package fr.dentaflow.agenda.domaine;

/** Cycle de vie d'un rendez-vous, défini dans les workflows du produit. */
public enum StatutRendezVous {
    PLANIFIE,
    ARRIVE,
    EN_COURS,
    TERMINE,
    ANNULE,
    ABSENT;

    /** Vrai si le rendez-vous occupe son créneau. Un rendez-vous annulé ou manqué le libère. */
    public boolean occupeLeCreneau() {
        return this != ANNULE && this != ABSENT;
    }
}
