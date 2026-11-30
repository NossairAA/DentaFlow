package fr.dentaflow.identite.application;

import fr.dentaflow.commun.ConflitMetierException;
import fr.dentaflow.commun.RegleMetierException;
import fr.dentaflow.commun.RessourceIntrouvableException;
import fr.dentaflow.identite.Role;
import fr.dentaflow.identite.UtilisateurConnecte;
import fr.dentaflow.identite.domaine.IdentifiantConnexion;
import fr.dentaflow.identite.domaine.PolitiqueMotDePasse;
import fr.dentaflow.identite.domaine.Utilisateur;
import fr.dentaflow.identite.domaine.UtilisateurRepository;
import java.time.Clock;
import java.util.UUID;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gestion des comptes par l'administrateur. Le contrôle du rôle est fait à l'entrée de l'API.
 *
 * <p>Un compte créé ou réinitialisé reçoit un mot de passe provisoire, que l'utilisateur doit
 * remplacer à sa première connexion. Les actions sont journalisées, et seront écrites dans le
 * journal d'audit par F-010.
 */
@Service
@Transactional
public class ServiceComptes {

    private static final Logger LOG = LoggerFactory.getLogger(ServiceComptes.class);

    private final UtilisateurRepository utilisateurs;
    private final PolitiqueMotDePasse politique;
    private final PasswordEncoder encodeur;
    private final Clock horloge;

    ServiceComptes(
            UtilisateurRepository utilisateurs,
            PolitiqueMotDePasse politique,
            PasswordEncoder encodeur,
            Clock horloge) {
        this.utilisateurs = utilisateurs;
        this.politique = politique;
        this.encodeur = encodeur;
        this.horloge = horloge;
    }

    @Transactional(readOnly = true)
    public Page<Utilisateur> lister(int page, int taille) {
        return utilisateurs.findAllByOrderByIdentifiantAsc(PageRequest.of(page, taille));
    }

    public Utilisateur creer(
            String identifiantSaisi,
            String nomAffiche,
            Role role,
            String motDePasseProvisoire,
            UtilisateurConnecte auteur) {
        IdentifiantConnexion identifiant = IdentifiantConnexion.de(identifiantSaisi);
        if (utilisateurs.existsByIdentifiant(identifiant.valeur())) {
            throw new ConflitMetierException("IDENTITE_IDENTIFIANT_DEJA_UTILISE", "Cet identifiant est déjà utilisé.");
        }
        politique.verifier(motDePasseProvisoire, identifiant);
        Utilisateur compte = utilisateurs.save(Utilisateur.creer(
                identifiant, nomAffiche, role, encodeur.encode(motDePasseProvisoire), true, horloge.instant()));
        journaliser("COMPTE_CREE", compte, auteur);
        return compte;
    }

    public Utilisateur changerRole(UUID id, Role role, UtilisateurConnecte auteur) {
        return modifier(id, "ROLE_CHANGE", auteur, compte -> compte.changerRole(role, auteur.id(), horloge.instant()));
    }

    public Utilisateur desactiver(UUID id, UtilisateurConnecte auteur) {
        return modifier(id, "COMPTE_DESACTIVE", auteur, compte -> compte.desactiver(auteur.id(), horloge.instant()));
    }

    public Utilisateur reactiver(UUID id, UtilisateurConnecte auteur) {
        return modifier(id, "COMPTE_REACTIVE", auteur, compte -> compte.reactiver(horloge.instant()));
    }

    public Utilisateur deverrouiller(UUID id, UtilisateurConnecte auteur) {
        return modifier(id, "COMPTE_DEVERROUILLE", auteur, compte -> compte.deverrouiller(horloge.instant()));
    }

    /** Fixe un nouveau mot de passe provisoire, par exemple après un oubli. Révoque les sessions. */
    public Utilisateur reinitialiserMotDePasse(UUID id, String motDePasseProvisoire, UtilisateurConnecte auteur) {
        return modifier(id, "MOT_DE_PASSE_REINITIALISE", auteur, compte -> {
            if (compte.id().equals(auteur.id())) {
                throw new RegleMetierException(
                        "IDENTITE_AUTO_MODIFICATION_INTERDITE",
                        "Un administrateur change son propre mot de passe depuis son profil.");
            }
            politique.verifier(motDePasseProvisoire, compte.identifiant());
            compte.changerMotDePasse(encodeur.encode(motDePasseProvisoire), true, horloge.instant());
        });
    }

    private Utilisateur modifier(UUID id, String evenement, UtilisateurConnecte auteur, Consumer<Utilisateur> action) {
        Utilisateur compte = utilisateurs
                .findById(id)
                .orElseThrow(() ->
                        new RessourceIntrouvableException("IDENTITE_COMPTE_INTROUVABLE", "Ce compte n'existe pas."));
        action.accept(compte);
        journaliser(evenement, compte, auteur);
        return compte;
    }

    private static void journaliser(String evenement, Utilisateur compte, UtilisateurConnecte auteur) {
        LOG.atInfo()
                .addKeyValue("evenement", evenement)
                .addKeyValue("utilisateurId", compte.id())
                .addKeyValue("auteurId", auteur.id())
                .log("Action d'administration sur un compte");
    }
}
