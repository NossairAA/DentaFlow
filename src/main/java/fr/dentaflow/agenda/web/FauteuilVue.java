package fr.dentaflow.agenda.web;

import fr.dentaflow.agenda.domaine.Fauteuil;
import java.util.UUID;

/** Fauteuil tel que l'API l'expose. */
record FauteuilVue(UUID id, String libelle, boolean actif, long version) {

    static FauteuilVue de(Fauteuil fauteuil) {
        return new FauteuilVue(fauteuil.id(), fauteuil.libelle(), fauteuil.actif(), fauteuil.version());
    }
}
