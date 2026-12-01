package fr.dentaflow.identite.application;

import fr.dentaflow.audit.EvenementAudit;
import fr.dentaflow.audit.JournalAudit;
import fr.dentaflow.commun.ConflitMetierException;
import fr.dentaflow.commun.RegleMetierException;
import fr.dentaflow.commun.RessourceIntrouvableException;
import fr.dentaflow.identite.Role;
import fr.dentaflow.identite.UtilisateurConnecte;
import fr.dentaflow.identite.domaine.CodeSecoursRepository;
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
 * remplacer à sa première connexion. Chaque action est écrite dans le journal d'audit, dans la
 * transaction de la modification : les deux réussissent ou échouent ensemble (ADR-0005).
 */
@Service
@Transactional
public class ServiceComptes {

    private static final Logger LOG = LoggerFactory.getLogger(ServiceComptes.class);

    private final UtilisateurRepository utilisateurs;
    private final CodeSecoursRepository codesSecours;
    private final PolitiqueMotDePasse politique;
    private final PasswordEncoder encodeur;
    private final Clock horloge;
    private final JournalAudit journal;

    ServiceComptes(
            UtilisateurRepository utilisateurs,
            CodeSecoursRepository codesSecours,
            PolitiqueMotDePasse politique,
            PasswordEncoder encodeur,
            Clock horloge,
            JournalAudit journal) {
        this.utilisateurs = utilisateurs;
        this.codesSecours = codesSecours;
        this.politique = politique;
        this.encodeur = encodeur;
        this.horloge = horloge;
        this.journal = journal;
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

    /**
     * Retire la double authentification d'un compte, par exemple après la perte du téléphone. Le
     * compte se réenrôle à sa prochaine connexion si son rôle l'impose. Révoque les sessions.
     */
    public Utilisateur reinitialiserDoubleAuthentification(UUID id, UtilisateurConnecte auteur) {
        return modifier(id, "MFA_REINITIALISEE", auteur, compte -> {
            compte.reinitialiserMfa(auteur.id(), horloge.instant());
            codesSecours.supprimerTous(compte.id());
        });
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

    private void journaliser(String evenement, Utilisateur compte, UtilisateurConnecte auteur) {
        journal.enregistrerDansLaTransaction(EvenementAudit.succes(evenement)
                .par(auteur.commeActeur())
                .sur(ServiceAuthentification.RESSOURCE_COMPTE, compte.id()));
        LOG.atInfo()
                .addKeyValue("evenement", evenement)
                .addKeyValue("utilisateurId", compte.id())
                .addKeyValue("auteurId", auteur.id())
                .log("Action d'administration sur un compte");
    }
}
