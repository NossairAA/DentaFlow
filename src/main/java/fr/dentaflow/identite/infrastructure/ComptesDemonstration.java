package fr.dentaflow.identite.infrastructure;

import fr.dentaflow.identite.Role;
import fr.dentaflow.identite.domaine.Base32;
import fr.dentaflow.identite.domaine.ChiffrementMfa;
import fr.dentaflow.identite.domaine.IdentifiantConnexion;
import fr.dentaflow.identite.domaine.PolitiqueMotDePasse;
import fr.dentaflow.identite.domaine.Totp;
import fr.dentaflow.identite.domaine.Utilisateur;
import fr.dentaflow.identite.domaine.UtilisateurRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Crée un compte fictif par rôle pour la démonstration, s'il n'existe pas encore.
 *
 * <p>Actif seulement si {@code dentaflow.demo.actif} vaut {@code true}. Le mot de passe commun vient
 * de la variable d'environnement {@code DENTAFLOW_DEMO_MOT_DE_PASSE}, jamais du dépôt. Il doit
 * respecter la politique de mot de passe, sinon le démarrage échoue.
 *
 * <p>Si {@code DENTAFLOW_DEMO_SECRET_TOTP} est fourni, les comptes de démonstration dont le rôle
 * impose la double authentification la reçoivent avec ce secret, s'ils ne l'ont pas encore. Le
 * secret n'est jamais écrit dans le dépôt ni dans la documentation (ADR-0014).
 */
@Component
@ConditionalOnBooleanProperty("dentaflow.demo.actif")
class ComptesDemonstration implements ApplicationRunner {

    private static final Logger LOG = LoggerFactory.getLogger(ComptesDemonstration.class);
    static final int SECRET_MINIMAL = 16;

    record CompteDemo(String identifiant, String nomAffiche, Role role) {}

    static final List<CompteDemo> COMPTES = List.of(
            new CompteDemo("dentiste.demo", "Dr Claire Fictive", Role.DENTISTE),
            new CompteDemo("assistant.demo", "Hugo Fictif", Role.ASSISTANT),
            new CompteDemo("secretaire.demo", "Léa Fictive", Role.SECRETAIRE),
            new CompteDemo("admin.demo", "Admin Fictif", Role.ADMIN));

    private final UtilisateurRepository utilisateurs;
    private final PolitiqueMotDePasse politique;
    private final PasswordEncoder encodeur;
    private final Clock horloge;
    private final String motDePasse;
    private final ChiffrementMfa chiffrement;
    private final String secretTotp;

    ComptesDemonstration(
            UtilisateurRepository utilisateurs,
            PolitiqueMotDePasse politique,
            PasswordEncoder encodeur,
            Clock horloge,
            @Value("${dentaflow.demo.mot-de-passe:}") String motDePasse,
            ChiffrementMfa chiffrement,
            @Value("${dentaflow.demo.secret-totp:}") String secretTotp) {
        this.utilisateurs = utilisateurs;
        this.politique = politique;
        this.encodeur = encodeur;
        this.horloge = horloge;
        this.motDePasse = motDePasse;
        this.chiffrement = chiffrement;
        this.secretTotp = secretTotp;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments arguments) {
        for (CompteDemo demo : COMPTES) {
            IdentifiantConnexion identifiant = IdentifiantConnexion.de(demo.identifiant());
            if (utilisateurs.existsByIdentifiant(identifiant.valeur())) {
                utilisateurs.findByIdentifiant(identifiant.valeur()).ifPresent(this::activerDoubleAuthentification);
                continue;
            }
            try {
                politique.verifier(motDePasse, identifiant);
            } catch (RuntimeException erreur) {
                throw new IllegalStateException(
                        "DENTAFLOW_DEMO_MOT_DE_PASSE ne respecte pas la politique de mot de passe : "
                                + erreur.getMessage(),
                        erreur);
            }
            Utilisateur compte = utilisateurs.save(Utilisateur.creer(
                    identifiant,
                    demo.nomAffiche(),
                    demo.role(),
                    encodeur.encode(motDePasse),
                    false,
                    horloge.instant()));
            LOG.info("Compte de démonstration créé : {}", identifiant.valeur());
            activerDoubleAuthentification(compte);
        }
    }

    private void activerDoubleAuthentification(Utilisateur compte) {
        if (secretTotp.isBlank() || compte.mfaActive() || !compte.role().doubleAuthentificationObligatoire()) {
            return;
        }
        byte[] secret = Base32.decoder(secretTotp)
                .filter(octets -> octets.length >= SECRET_MINIMAL)
                .orElseThrow(() ->
                        new IllegalStateException("DENTAFLOW_DEMO_SECRET_TOTP doit être un secret Base32 d'au moins "
                                + SECRET_MINIMAL + " octets"));
        Instant maintenant = horloge.instant();
        // Aucun pas n'a encore été utilisé : le dernier pas accepté précède la fenêtre de tolérance.
        compte.activerMfa(chiffrement.chiffrer(secret, compte.id()), Totp.pas(maintenant) - 2, maintenant);
        LOG.info(
                "Double authentification activée pour le compte de démonstration : {}",
                compte.identifiant().valeur());
    }
}
