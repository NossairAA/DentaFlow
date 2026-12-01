package fr.dentaflow.identite.web;

import fr.dentaflow.identite.Role;
import fr.dentaflow.identite.domaine.Utilisateur;
import java.time.Instant;
import java.util.UUID;

/** Vue d'un compte pour l'administrateur. Jamais d'empreinte de mot de passe. */
record CompteResume(
        UUID id,
        String identifiant,
        String nomAffiche,
        Role role,
        boolean actif,
        boolean verrouille,
        boolean motDePasseProvisoire,
        boolean mfaActive,
        Instant creeLe) {

    static CompteResume de(Utilisateur compte, Instant maintenant) {
        return new CompteResume(
                compte.id(),
                compte.identifiant().valeur(),
                compte.nomAffiche(),
                compte.role(),
                compte.actif(),
                compte.estVerrouille(maintenant),
                compte.motDePasseProvisoire(),
                compte.mfaActive(),
                compte.creeLe());
    }
}
