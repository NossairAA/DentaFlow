package fr.dentaflow.identite.application;

import fr.dentaflow.audit.EvenementAudit;
import fr.dentaflow.audit.JournalAudit;
import fr.dentaflow.commun.RegleMetierException;
import fr.dentaflow.identite.UtilisateurConnecte;
import fr.dentaflow.identite.domaine.Base32;
import fr.dentaflow.identite.domaine.ChiffrementMfa;
import fr.dentaflow.identite.domaine.CodeSecours;
import fr.dentaflow.identite.domaine.CodeSecoursRepository;
import fr.dentaflow.identite.domaine.CodesSecours;
import fr.dentaflow.identite.domaine.LimiteurTentatives;
import fr.dentaflow.identite.domaine.Totp;
import fr.dentaflow.identite.domaine.Utilisateur;
import fr.dentaflow.identite.domaine.UtilisateurRepository;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Double authentification TOTP du titulaire d'un compte (ADR-0014) : second facteur à la connexion,
 * enrôlement, désactivation et régénération des codes de secours.
 *
 * <p>Un code faux compte dans le verrouillage du compte. L'échec est écrit dans la transaction qui le
 * compte, puis l'exception est levée hors de cette transaction : le compteur et l'entrée d'audit
 * survivent au refus.
 */
@Service
public class ServiceDoubleAuthentification {

    private static final Logger LOG = LoggerFactory.getLogger(ServiceDoubleAuthentification.class);
    static final String EMETTEUR = "DentaFlow";
    private static final String MOTIF_CODE_INCORRECT = "CODE_MFA_INCORRECT";

    /**
     * Secret proposé à l'enrôlement, gardé dans la session jusqu'à sa confirmation. L'égalité porte
     * sur le contenu du secret, et {@link #toString()} ne le révèle jamais. Classe finale plutôt que
     * record : le secret est un tableau, copié à l'entrée et à la sortie.
     */
    public static final class Proposition {

        private final byte[] secret;
        private final String secretBase32;
        private final String uri;

        public Proposition(byte[] secret, String secretBase32, String uri) {
            this.secret = secret.clone();
            this.secretBase32 = Objects.requireNonNull(secretBase32);
            this.uri = Objects.requireNonNull(uri);
        }

        public byte[] secret() {
            return secret.clone();
        }

        public String secretBase32() {
            return secretBase32;
        }

        public String uri() {
            return uri;
        }

        @Override
        public boolean equals(Object autre) {
            return autre instanceof Proposition proposition
                    && Arrays.equals(secret, proposition.secret)
                    && secretBase32.equals(proposition.secretBase32)
                    && uri.equals(proposition.uri);
        }

        @Override
        public int hashCode() {
            return 31 * Objects.hash(secretBase32, uri) + Arrays.hashCode(secret);
        }

        @Override
        public String toString() {
            return "Proposition[secret=***]";
        }
    }

    public record Etat(boolean active, boolean obligatoire, long codesSecoursRestants) {}

    /** Résultat d'une activation : session à renouveler et codes de secours à montrer une seule fois. */
    public record Activation(UtilisateurConnecte utilisateur, List<String> codesSecours) {}

    private record Issue<T>(T valeur, boolean refusee, boolean verrouillage) {}

    private final UtilisateurRepository utilisateurs;
    private final CodeSecoursRepository codesSecours;
    private final ChiffrementMfa chiffrement;
    private final LimiteurTentatives limiteurParIp;
    private final TransactionTemplate transaction;
    private final Clock horloge;
    private final JournalAudit journal;
    private final SecureRandom aleatoire;

    ServiceDoubleAuthentification(
            UtilisateurRepository utilisateurs,
            CodeSecoursRepository codesSecours,
            ChiffrementMfa chiffrement,
            LimiteurTentatives limiteurParIp,
            TransactionTemplate transaction,
            Clock horloge,
            JournalAudit journal,
            SecureRandom aleatoire) {
        this.utilisateurs = utilisateurs;
        this.codesSecours = codesSecours;
        this.chiffrement = chiffrement;
        this.limiteurParIp = limiteurParIp;
        this.transaction = transaction;
        this.horloge = horloge;
        this.journal = journal;
        this.aleatoire = aleatoire;
    }

    /**
     * Second facteur de la connexion : code TOTP ou code de secours.
     *
     * @param enAttente utilisateur de la session intermédiaire, qui a déjà donné son mot de passe
     * @throws TropDeTentativesException si l'adresse IP a atteint la limite d'échecs
     * @throws CodeMfaInvalideException si le code est faux, rejoué ou mal formé
     * @throws IdentifiantsInvalidesException si le compte a changé depuis le mot de passe
     */
    public UtilisateurConnecte verifierALaConnexion(UtilisateurConnecte enAttente, String code, String adresseIp) {
        Instant maintenant = horloge.instant();
        limiteurParIp.attenteAvantNouvelEssai(adresseIp, maintenant).ifPresent(attente -> {
            throw new TropDeTentativesException(attente);
        });
        Issue<UtilisateurConnecte> issue = transaction.execute(_ -> {
            Utilisateur compte = utilisateurs
                    .verrouillerParId(enAttente.id())
                    .filter(Utilisateur::actif)
                    .filter(Utilisateur::mfaActive)
                    .filter(aJour -> !aJour.estVerrouille(maintenant))
                    .filter(aJour -> aJour.versionSecurite() == enAttente.versionSecurite())
                    .orElseThrow(IdentifiantsInvalidesException::new);
            Optional<String> moyen = verifierTotpOuCodeDeSecours(compte, code, maintenant);
            if (moyen.isEmpty()) {
                boolean verrouillage = echec(compte, "CONNEXION_ECHOUEE", adresseIp, maintenant);
                return new Issue<UtilisateurConnecte>(null, true, verrouillage);
            }
            compte.enregistrerSucces();
            UtilisateurConnecte connecte = compte.versConnecte();
            journal.enregistrerDansLaTransaction(EvenementAudit.succes("CONNEXION_REUSSIE")
                    .avecMotif(moyen.get())
                    .par(connecte.commeActeur())
                    .sur(ServiceAuthentification.RESSOURCE_COMPTE, connecte.id())
                    .depuis(adresseIp));
            return new Issue<>(connecte, false, false);
        });
        if (issue.refusee()) {
            limiteurParIp.enregistrerEchec(adresseIp, maintenant);
            LOG.atWarn()
                    .addKeyValue("evenement", "CONNEXION_ECHOUEE")
                    .addKeyValue("utilisateurId", enAttente.id())
                    .addKeyValue("motif", MOTIF_CODE_INCORRECT)
                    .addKeyValue("compteVerrouille", issue.verrouillage())
                    .addKeyValue("ip", adresseIp)
                    .log("Second facteur refusé");
            throw new CodeMfaInvalideException(issue.verrouillage());
        }
        LOG.atInfo()
                .addKeyValue("evenement", "CONNEXION_REUSSIE")
                .addKeyValue("utilisateurId", enAttente.id())
                .addKeyValue("ip", adresseIp)
                .log("Connexion réussie avec double authentification");
        return issue.valeur();
    }

    @Transactional(readOnly = true)
    public Etat etat(UtilisateurConnecte utilisateur) {
        Utilisateur compte = compteActif(utilisateur);
        return new Etat(
                compte.mfaActive(),
                compte.role().doubleAuthentificationObligatoire(),
                compte.mfaActive() ? codesSecours.countByUtilisateurIdAndUtiliseLeIsNull(compte.id()) : 0);
    }

    /** Nouveau secret à scanner. Rien n'est écrit en base avant la confirmation. */
    @Transactional(readOnly = true)
    public Proposition proposer(UtilisateurConnecte utilisateur) {
        Utilisateur compte = compteActif(utilisateur);
        if (compte.mfaActive()) {
            throw dejaActive();
        }
        byte[] secret = Totp.nouveauSecret(aleatoire);
        String base32 = Base32.encoder(secret);
        String libelle = URLEncoder.encode(EMETTEUR + ":" + compte.identifiant().valeur(), StandardCharsets.UTF_8)
                .replace("+", "%20");
        String uri = "otpauth://totp/%s?secret=%s&issuer=%s&algorithm=SHA1&digits=%d&period=%d"
                .formatted(libelle, base32, EMETTEUR, Totp.CHIFFRES, Totp.DUREE_PAS_SECONDES);
        return new Proposition(secret, base32, uri);
    }

    /**
     * Active la double authentification si le code prouve que le secret proposé a été enregistré.
     *
     * @param secretPropose secret gardé dans la session, ou {@code null} si aucun n'a été proposé
     */
    @Transactional
    public Activation activer(UtilisateurConnecte utilisateur, byte[] secretPropose, String code) {
        if (secretPropose == null) {
            throw new RegleMetierException(
                    "IDENTITE_ENROLEMENT_MFA_ABSENT", "Affichez d'abord le QR code à scanner, puis saisissez le code.");
        }
        Utilisateur compte = utilisateurs
                .verrouillerParId(utilisateur.id())
                .filter(Utilisateur::actif)
                .orElseThrow(IdentifiantsInvalidesException::new);
        if (compte.mfaActive()) {
            throw dejaActive();
        }
        Instant maintenant = horloge.instant();
        OptionalLong pas = Totp.verifier(secretPropose, code, maintenant, null);
        if (pas.isEmpty()) {
            throw codeIncorrect();
        }
        compte.activerMfa(chiffrement.chiffrer(secretPropose, compte.id()), pas.getAsLong(), maintenant);
        List<String> codes = remplacerCodesDeSecours(compte, maintenant);
        journaliser("MFA_ACTIVEE", compte);
        return new Activation(compte.versConnecte(), codes);
    }

    /** Désactivation par le titulaire, avec un code TOTP valide. Refusée si le rôle l'impose. */
    public UtilisateurConnecte desactiver(UtilisateurConnecte utilisateur, String code) {
        return avecCodeTotpValide(utilisateur, code, "MFA_DESACTIVEE", compte -> {
            compte.desactiverMfa(horloge.instant());
            codesSecours.supprimerTous(compte.id());
            return compte.versConnecte();
        });
    }

    /** Nouveaux codes de secours, avec un code TOTP valide. Les anciens ne valent plus rien. */
    public List<String> regenererCodesDeSecours(UtilisateurConnecte utilisateur, String code) {
        return avecCodeTotpValide(
                utilisateur,
                code,
                "CODES_SECOURS_REGENERES",
                compte -> remplacerCodesDeSecours(compte, horloge.instant()));
    }

    private <T> T avecCodeTotpValide(
            UtilisateurConnecte utilisateur, String code, String action, Function<Utilisateur, T> operation) {
        Instant maintenant = horloge.instant();
        Issue<T> issue = transaction.execute(_ -> {
            Utilisateur compte = utilisateurs
                    .verrouillerParId(utilisateur.id())
                    .filter(Utilisateur::actif)
                    .orElseThrow(IdentifiantsInvalidesException::new);
            if (!compte.mfaActive()) {
                throw new RegleMetierException(
                        "IDENTITE_MFA_INACTIVE", "La double authentification n'est pas active sur ce compte.");
            }
            if (!totpValide(compte, code, maintenant)) {
                return new Issue<T>(null, true, echec(compte, action, null, maintenant));
            }
            T resultat = operation.apply(compte);
            journaliser(action, compte);
            return new Issue<>(resultat, false, false);
        });
        if (issue.refusee()) {
            throw codeIncorrect();
        }
        return issue.valeur();
    }

    private Optional<String> verifierTotpOuCodeDeSecours(Utilisateur compte, String code, Instant maintenant) {
        if (Totp.aLaFormeDUnCode(code)) {
            return totpValide(compte, code, maintenant) ? Optional.of("TOTP") : Optional.empty();
        }
        return CodesSecours.normaliser(code)
                .map(chiffrement::empreinteCodeSecours)
                .flatMap(empreinte ->
                        codesSecours.findByUtilisateurIdAndEmpreinteAndUtiliseLeIsNull(compte.id(), empreinte))
                .map(codeSecours -> {
                    codeSecours.utiliser(maintenant);
                    return "CODE_SECOURS";
                });
    }

    private boolean totpValide(Utilisateur compte, String code, Instant maintenant) {
        byte[] chiffre = compte.secretTotpChiffre();
        if (chiffre == null) {
            // Sans double authentification active, aucun code TOTP n'est valide.
            return false;
        }
        byte[] secret = chiffrement.dechiffrer(chiffre, compte.id());
        try {
            OptionalLong pas = Totp.verifier(secret, code, maintenant, compte.totpDernierPas());
            return pas.isPresent() && compte.accepterPasTotp(pas.getAsLong());
        } finally {
            Arrays.fill(secret, (byte) 0);
        }
    }

    private List<String> remplacerCodesDeSecours(Utilisateur compte, Instant maintenant) {
        codesSecours.supprimerTous(compte.id());
        List<String> codes = CodesSecours.generer(aleatoire);
        for (String code : codes) {
            String empreinte = chiffrement.empreinteCodeSecours(
                    CodesSecours.normaliser(code).orElseThrow());
            codesSecours.save(new CodeSecours(compte.id(), empreinte, maintenant));
        }
        return codes;
    }

    /** Compte l'échec, verrouille au besoin et l'écrit dans le journal, dans la transaction courante. */
    private boolean echec(Utilisateur compte, String action, String adresseIp, Instant maintenant) {
        boolean verrouillage = compte.enregistrerEchecSecondFacteur(maintenant);
        UtilisateurConnecte acteur = compte.versConnecte();
        journal.enregistrerDansLaTransaction(EvenementAudit.echec(action, MOTIF_CODE_INCORRECT)
                .par(acteur.commeActeur())
                .sur(ServiceAuthentification.RESSOURCE_COMPTE, compte.id())
                .depuis(adresseIp));
        if (verrouillage) {
            journal.enregistrerDansLaTransaction(EvenementAudit.succes("COMPTE_VERROUILLE")
                    .sur(ServiceAuthentification.RESSOURCE_COMPTE, compte.id())
                    .depuis(adresseIp));
            LOG.atWarn()
                    .addKeyValue("evenement", "COMPTE_VERROUILLE")
                    .addKeyValue("utilisateurId", compte.id())
                    .log("Compte verrouillé après {} codes faux", Utilisateur.ECHECS_AVANT_VERROUILLAGE);
        }
        return verrouillage;
    }

    private void journaliser(String action, Utilisateur compte) {
        UtilisateurConnecte acteur = compte.versConnecte();
        journal.enregistrerDansLaTransaction(EvenementAudit.succes(action)
                .par(acteur.commeActeur())
                .sur(ServiceAuthentification.RESSOURCE_COMPTE, compte.id()));
        LOG.atInfo()
                .addKeyValue("evenement", action)
                .addKeyValue("utilisateurId", compte.id())
                .log("Double authentification modifiée par son titulaire");
    }

    private Utilisateur compteActif(UtilisateurConnecte utilisateur) {
        return utilisateurs
                .findById(utilisateur.id())
                .filter(Utilisateur::actif)
                .orElseThrow(IdentifiantsInvalidesException::new);
    }

    private static RegleMetierException dejaActive() {
        return new RegleMetierException(
                "IDENTITE_MFA_DEJA_ACTIVE", "La double authentification est déjà active sur ce compte.");
    }

    private static RegleMetierException codeIncorrect() {
        return new RegleMetierException(CodeMfaInvalideException.CODE, CodeMfaInvalideException.MESSAGE);
    }
}
