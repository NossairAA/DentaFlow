package fr.dentaflow.identite.application;

import fr.dentaflow.audit.EvenementAudit;
import fr.dentaflow.audit.JournalAudit;
import fr.dentaflow.identite.UtilisateurConnecte;
import fr.dentaflow.identite.domaine.IdentifiantConnexion;
import fr.dentaflow.identite.domaine.LimiteurTentatives;
import fr.dentaflow.identite.domaine.Utilisateur;
import fr.dentaflow.identite.domaine.UtilisateurRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Vérifie un identifiant et un mot de passe (ADR-0009).
 *
 * <ul>
 *   <li>Une adresse IP qui a trop échoué est refusée avant toute vérification.
 *   <li>Un compte inconnu ou verrouillé déclenche quand même un calcul Argon2id sur une empreinte
 *       factice : la durée de réponse ne révèle pas l'existence du compte.
 *   <li>Le mot de passe est vérifié hors transaction. Seule la mise à jour du compteur d'échecs
 *       verrouille la ligne, brièvement, pour que deux échecs simultanés soient bien comptés.
 *   <li>Une empreinte calculée avec d'anciens paramètres est recalculée à la connexion.
 *   <li>Sur un compte à double authentification, le mot de passe n'est que le premier facteur : le
 *       compteur d'échecs n'est remis à zéro qu'après le second (ADR-0014). Sinon, un attaquant qui
 *       connaît le mot de passe pourrait essayer des codes sans fin, en se reconnectant tous les
 *       quatre essais.
 * </ul>
 *
 * <p>Les événements sont journalisés sans mot de passe ni identifiant saisi, dans les logs et dans
 * le journal d'audit (ADR-0005). Un échec est écrit dans une transaction propre, ou dans celle qui
 * compte l'échec. Une connexion réussie est écrite dans la transaction qui la valide. Les refus par
 * limite d'adresse IP restent dans les logs : ils ne doivent pas permettre de remplir le journal.
 */
@Service
public class ServiceAuthentification {

    private static final Logger LOG = LoggerFactory.getLogger(ServiceAuthentification.class);
    static final String RESSOURCE_COMPTE = "COMPTE";

    private final UtilisateurRepository utilisateurs;
    private final PasswordEncoder encodeur;
    private final LimiteurTentatives limiteurParIp;
    private final TransactionTemplate transaction;
    private final Clock horloge;
    private final JournalAudit journal;
    private final String empreinteFactice;

    ServiceAuthentification(
            UtilisateurRepository utilisateurs,
            PasswordEncoder encodeur,
            LimiteurTentatives limiteurParIp,
            TransactionTemplate transaction,
            Clock horloge,
            JournalAudit journal) {
        this.utilisateurs = utilisateurs;
        this.encodeur = encodeur;
        this.limiteurParIp = limiteurParIp;
        this.transaction = transaction;
        this.horloge = horloge;
        this.journal = journal;
        this.empreinteFactice = encodeur.encode(UUID.randomUUID().toString());
    }

    /**
     * Authentifie un utilisateur.
     *
     * @throws TropDeTentativesException si l'adresse IP a atteint la limite d'échecs
     * @throws IdentifiantsInvalidesException pour tout autre échec, avec un message unique
     */
    public UtilisateurConnecte authentifier(String identifiantSaisi, String motDePasse, String adresseIp) {
        Instant maintenant = horloge.instant();
        limiteurParIp.attenteAvantNouvelEssai(adresseIp, maintenant).ifPresent(attente -> {
            LOG.atWarn()
                    .addKeyValue("evenement", "CONNEXION_LIMITEE")
                    .addKeyValue("ip", adresseIp)
                    .log("Connexion refusée : trop d'échecs depuis cette adresse");
            throw new TropDeTentativesException(attente);
        });

        Optional<Utilisateur> compte =
                IdentifiantConnexion.lire(identifiantSaisi).flatMap(id -> utilisateurs.findByIdentifiant(id.valeur()));
        if (compte.isEmpty() || compte.get().estVerrouille(maintenant)) {
            encodeur.matches(motDePasse, empreinteFactice);
            UUID cible = compte.map(Utilisateur::id).orElse(null);
            echec(adresseIp, maintenant, cible, compte.isPresent());
            journal.enregistrer(
                    echecConnexion(compte.isEmpty() ? "COMPTE_INCONNU" : "COMPTE_VERROUILLE", cible, adresseIp));
            throw new IdentifiantsInvalidesException();
        }

        Utilisateur utilisateur = compte.get();
        if (!encodeur.matches(motDePasse, utilisateur.empreinteMotDePasse())) {
            Boolean verrouille = transaction.execute(_ -> {
                boolean verrouillage = utilisateurs
                        .verrouillerParId(utilisateur.id())
                        .map(aJour -> aJour.enregistrerEchec(maintenant))
                        .orElse(false);
                journal.enregistrerDansLaTransaction(
                        echecConnexion("MOT_DE_PASSE_INCORRECT", utilisateur.id(), adresseIp));
                if (verrouillage) {
                    journal.enregistrerDansLaTransaction(EvenementAudit.succes("COMPTE_VERROUILLE")
                            .sur(RESSOURCE_COMPTE, utilisateur.id())
                            .depuis(adresseIp));
                }
                return verrouillage;
            });
            echec(adresseIp, maintenant, utilisateur.id(), false);
            if (Boolean.TRUE.equals(verrouille)) {
                LOG.atWarn()
                        .addKeyValue("evenement", "COMPTE_VERROUILLE")
                        .addKeyValue("utilisateurId", utilisateur.id())
                        .addKeyValue("ip", adresseIp)
                        .log("Compte verrouillé après {} échecs consécutifs", Utilisateur.ECHECS_AVANT_VERROUILLAGE);
            }
            throw new IdentifiantsInvalidesException();
        }
        if (!utilisateur.actif()) {
            echec(adresseIp, maintenant, utilisateur.id(), false);
            journal.enregistrer(echecConnexion("COMPTE_DESACTIVE", utilisateur.id(), adresseIp));
            throw new IdentifiantsInvalidesException();
        }

        UtilisateurConnecte connecte = transaction.execute(_ -> {
            Utilisateur aJour =
                    utilisateurs.verrouillerParId(utilisateur.id()).orElseThrow(IdentifiantsInvalidesException::new);
            if (!aJour.actif() || aJour.estVerrouille(maintenant)) {
                throw new IdentifiantsInvalidesException();
            }
            if (!aJour.mfaActive()) {
                aJour.enregistrerSucces();
            }
            if (encodeur.upgradeEncoding(aJour.empreinteMotDePasse())) {
                aJour.rehacher(encodeur.encode(motDePasse));
            }
            UtilisateurConnecte resultat = aJour.versConnecte();
            journal.enregistrerDansLaTransaction(EvenementAudit.succes(evenementDeSucces(resultat))
                    .par(resultat.commeActeur())
                    .sur(RESSOURCE_COMPTE, resultat.id())
                    .depuis(adresseIp));
            return resultat;
        });
        LOG.atInfo()
                .addKeyValue("evenement", evenementDeSucces(connecte))
                .addKeyValue("utilisateurId", connecte.id())
                .addKeyValue("ip", adresseIp)
                .log(connecte.mfaActive() ? "Mot de passe vérifié, second facteur attendu" : "Connexion réussie");
        return connecte;
    }

    /** La connexion n'est réussie qu'après le second facteur, s'il est actif. */
    private static String evenementDeSucces(UtilisateurConnecte utilisateur) {
        return utilisateur.mfaActive() ? "PREMIER_FACTEUR_VALIDE" : "CONNEXION_REUSSIE";
    }

    /** Tentative anonyme : l'acteur est inconnu, le compte visé l'est parfois. */
    private static EvenementAudit echecConnexion(String motif, UUID compteVise, String adresseIp) {
        EvenementAudit evenement =
                EvenementAudit.echec("CONNEXION_ECHOUEE", motif).depuis(adresseIp);
        return compteVise == null ? evenement : evenement.sur(RESSOURCE_COMPTE, compteVise);
    }

    private void echec(String adresseIp, Instant maintenant, UUID utilisateurId, boolean dejaVerrouille) {
        limiteurParIp.enregistrerEchec(adresseIp, maintenant);
        LOG.atWarn()
                .addKeyValue("evenement", "CONNEXION_ECHOUEE")
                .addKeyValue("utilisateurId", utilisateurId)
                .addKeyValue("compteVerrouille", dejaVerrouille)
                .addKeyValue("ip", adresseIp)
                .log("Connexion échouée");
    }
}
