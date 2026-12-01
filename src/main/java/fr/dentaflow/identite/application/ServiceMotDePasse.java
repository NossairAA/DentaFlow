package fr.dentaflow.identite.application;

import fr.dentaflow.commun.RegleMetierException;
import fr.dentaflow.identite.UtilisateurConnecte;
import fr.dentaflow.identite.domaine.PolitiqueMotDePasse;
import fr.dentaflow.identite.domaine.Utilisateur;
import fr.dentaflow.identite.domaine.UtilisateurRepository;
import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Changement de son propre mot de passe, obligatoire après un mot de passe provisoire. */
@Service
public class ServiceMotDePasse {

    private static final Logger LOG = LoggerFactory.getLogger(ServiceMotDePasse.class);

    private final UtilisateurRepository utilisateurs;
    private final PolitiqueMotDePasse politique;
    private final PasswordEncoder encodeur;
    private final Clock horloge;

    ServiceMotDePasse(
            UtilisateurRepository utilisateurs,
            PolitiqueMotDePasse politique,
            PasswordEncoder encodeur,
            Clock horloge) {
        this.utilisateurs = utilisateurs;
        this.politique = politique;
        this.encodeur = encodeur;
        this.horloge = horloge;
    }

    /**
     * Remplace le mot de passe après vérification du mot de passe actuel.
     *
     * @return l'utilisateur avec sa nouvelle version de sécurité, pour renouveler la session
     */
    @Transactional
    public UtilisateurConnecte changer(UtilisateurConnecte courant, String actuel, String nouveau) {
        Utilisateur compte = utilisateurs
                .verrouillerParId(courant.id())
                .filter(Utilisateur::actif)
                .orElseThrow(IdentifiantsInvalidesException::new);
        if (!encodeur.matches(actuel, compte.empreinteMotDePasse())) {
            throw new RegleMetierException(
                    "IDENTITE_MOT_DE_PASSE_ACTUEL_INCORRECT", "Le mot de passe actuel est incorrect.");
        }
        if (encodeur.matches(nouveau, compte.empreinteMotDePasse())) {
            throw new RegleMetierException(
                    "IDENTITE_MOT_DE_PASSE_INCHANGE", "Le nouveau mot de passe doit être différent de l'actuel.");
        }
        politique.verifier(nouveau, compte.identifiant());
        compte.changerMotDePasse(encodeur.encode(nouveau), false, horloge.instant());
        LOG.atInfo()
                .addKeyValue("evenement", "MOT_DE_PASSE_CHANGE")
                .addKeyValue("utilisateurId", compte.id())
                .log("Mot de passe changé par son titulaire");
        return compte.versConnecte();
    }
}
