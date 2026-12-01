package fr.dentaflow.agenda.web;

import fr.dentaflow.identite.FicheCompte;
import java.util.UUID;

/** Compte dentiste actif qui peut devenir praticien. */
record CompteDisponible(UUID id, String nomAffiche) {

    static CompteDisponible de(FicheCompte compte) {
        return new CompteDisponible(compte.id(), compte.nomAffiche());
    }
}
