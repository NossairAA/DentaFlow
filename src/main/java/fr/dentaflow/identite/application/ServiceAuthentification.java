package fr.dentaflow.identite.application;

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
 * </ul>
 *
 * <p>Les événements sont journalisés sans mot de passe ni identifiant saisi. Ils seront aussi
 * écrits dans le journal d'audit par F-010.
 */
@Service
public class ServiceAuthentification {

    private static final Logger LOG = LoggerFactory.getLogger(ServiceAuthentification.class);

    private final UtilisateurRepository utilisateurs;
    private final PasswordEncoder encodeur;
    private final LimiteurTentatives limiteurParIp;
    private final TransactionTemplate transaction;
    private final Clock horloge;
    private final String empreinteFactice;

    ServiceAuthentification(
            UtilisateurRepository utilisateurs,
            PasswordEncoder encodeur,
            LimiteurTentatives limiteurParIp,
            TransactionTemplate transaction,
            Clock horloge) {
        this.utilisateurs = utilisateurs;
        this.encodeur = encodeur;
        this.limiteurParIp = limiteurParIp;
        this.transaction = transaction;
        this.horloge = horloge;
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
            echec(adresseIp, maintenant, compte.map(Utilisateur::id).orElse(null), compte.isPresent());
            throw new IdentifiantsInvalidesException();
        }

        Utilisateur utilisateur = compte.get();
        if (!encodeur.matches(motDePasse, utilisateur.empreinteMotDePasse())) {
            Boolean verrouille = transaction.execute(_ -> utilisateurs
                    .verrouillerParId(utilisateur.id())
                    .map(aJour -> aJour.enregistrerEchec(maintenant))
                    .orElse(false));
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
            throw new IdentifiantsInvalidesException();
        }

        UtilisateurConnecte connecte = transaction.execute(_ -> {
            Utilisateur aJour =
                    utilisateurs.verrouillerParId(utilisateur.id()).orElseThrow(IdentifiantsInvalidesException::new);
            if (!aJour.actif() || aJour.estVerrouille(maintenant)) {
                throw new IdentifiantsInvalidesException();
            }
            aJour.enregistrerSucces();
            if (encodeur.upgradeEncoding(aJour.empreinteMotDePasse())) {
                aJour.rehacher(encodeur.encode(motDePasse));
            }
            return aJour.versConnecte();
        });
        LOG.atInfo()
                .addKeyValue("evenement", "CONNEXION_REUSSIE")
                .addKeyValue("utilisateurId", connecte.id())
                .addKeyValue("ip", adresseIp)
                .log("Connexion réussie");
        return connecte;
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
