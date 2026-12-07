package fr.dentaflow.odontogramme.web;

import fr.dentaflow.odontogramme.application.OuvertureAjout;
import java.time.Instant;
import java.time.LocalDate;

/** Possibilité d'ajouter un acte oublié, telle que l'écran l'affiche. */
record OuvertureAjoutVue(boolean possible, LocalDate dateSoin, Instant ouvertJusquAu, String raison) {

    static OuvertureAjoutVue de(OuvertureAjout ouverture) {
        return new OuvertureAjoutVue(
                ouverture.possible(), ouverture.dateSoin(), ouverture.ouvertJusquAu(), ouverture.raison());
    }
}
