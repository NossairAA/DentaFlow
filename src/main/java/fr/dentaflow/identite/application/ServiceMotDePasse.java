package fr.dentaflow.identite.application;

import fr.dentaflow.audit.EvenementAudit;
import fr.dentaflow.audit.JournalAudit;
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

/**
 * Changement de son propre mot de passe, obligatoire après un mot de passe provisoire.
 *
 * <p>Un changement réussi est écrit dans le journal d'audit dans la transaction du changement. Un mot
 * de passe actuel erroné est écrit dans une transaction propre, qui survit au refus.
 */
@Service
public class ServiceMotDePasse {

    private static final Logger LOG = LoggerFactory.getLogger(ServiceMotDePasse.class);
    private static final String ACTION = "MOT_DE_PASSE_CHANGE";

    private final UtilisateurRepository utilisateurs;
    private final PolitiqueMotDePasse politique;
    private final PasswordEncoder encodeur;
    private final Clock horloge;
    private final JournalAudit journal;

    ServiceMotDePasse(
            UtilisateurRepository utilisateurs,
            PolitiqueMotDePasse politique,
            PasswordEncoder encodeur,
            Clock horloge,
            JournalAudit journal) {
        this.utilisateurs = utilisateurs;
        this.politique = politique;
        this.encodeur = encodeur;
        this.horloge = horloge;
        this.journal = journal;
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
            journal.enregistrer(EvenementAudit.echec(ACTION, "MOT_DE_PASSE_ACTUEL_INCORRECT")
                    .par(courant.commeActeur())
                    .sur(ServiceAuthentification.RESSOURCE_COMPTE, courant.id()));
            throw new RegleMetierException(
                    "IDENTITE_MOT_DE_PASSE_ACTUEL_INCORRECT", "Le mot de passe actuel est incorrect.");
        }
        if (encodeur.matches(nouveau, compte.empreinteMotDePasse())) {
            throw new RegleMetierException(
                    "IDENTITE_MOT_DE_PASSE_INCHANGE", "Le nouveau mot de passe doit être différent de l'actuel.");
        }
        politique.verifier(nouveau, compte.identifiant());
        compte.changerMotDePasse(encodeur.encode(nouveau), false, horloge.instant());
        journal.enregistrerDansLaTransaction(EvenementAudit.succes(ACTION)
                .par(courant.commeActeur())
                .sur(ServiceAuthentification.RESSOURCE_COMPTE, courant.id()));
        LOG.atInfo()
                .addKeyValue("evenement", ACTION)
                .addKeyValue("utilisateurId", compte.id())
                .log("Mot de passe changé par son titulaire");
        return compte.versConnecte();
    }
}
