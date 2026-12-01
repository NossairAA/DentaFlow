package fr.dentaflow.identite.domaine;

import fr.dentaflow.commun.Identifiants;
import fr.dentaflow.commun.RegleMetierException;
import fr.dentaflow.identite.Role;
import fr.dentaflow.identite.UtilisateurConnecte;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Compte de connexion d'un membre du cabinet.
 *
 * <p>Porte les règles de verrouillage : après {@value #ECHECS_AVANT_VERROUILLAGE} échecs consécutifs,
 * le compte est verrouillé pendant {@link #DUREE_VERROUILLAGE}. Toute modification qui touche à la
 * sécurité (mot de passe, rôle, activation) incrémente la version de sécurité, ce qui révoque les
 * sessions ouvertes. Un compte n'est jamais supprimé, il est désactivé.
 *
 * <p>La double authentification (ADR-0014) est active quand le compte porte un secret TOTP chiffré.
 * L'activer, la désactiver ou la réinitialiser révoque aussi les sessions. Un code faux saisi au
 * second facteur compte comme un échec de connexion, et le verrouillage qu'il provoque ferme les
 * sessions du compte, dont la session intermédiaire de l'attaquant.
 */
@Entity
@Table(name = "utilisateur")
public class Utilisateur {

    public static final int ECHECS_AVANT_VERROUILLAGE = 5;
    public static final Duration DUREE_VERROUILLAGE = Duration.ofMinutes(15);
    static final int LONGUEUR_MAXIMALE_NOM = 100;

    @Id
    private UUID id;

    private String identifiant;

    private String nomAffiche;

    private String empreinteMotDePasse;

    @Enumerated(EnumType.STRING)
    private Role role;

    private boolean actif;

    private boolean motDePasseProvisoire;

    private int echecsConsecutifs;

    @Column(name = "verrouille_jusqu_a")
    private Instant verrouilleJusqua;

    private int versionSecurite;

    private byte[] secretTotpChiffre;

    private Instant mfaActiveeLe;

    private Long totpDernierPas;

    private Instant creeLe;

    private Instant modifieLe;

    @Version
    private long version;

    protected Utilisateur() {
        // Pour JPA.
    }

    private Utilisateur(
            IdentifiantConnexion identifiant,
            String nomAffiche,
            Role role,
            String empreinteMotDePasse,
            boolean motDePasseProvisoire,
            Instant maintenant) {
        this.id = Identifiants.nouveau();
        this.identifiant = identifiant.valeur();
        this.nomAffiche = nomValide(nomAffiche);
        this.role = Objects.requireNonNull(role, "Le rôle est obligatoire");
        this.empreinteMotDePasse = Objects.requireNonNull(empreinteMotDePasse, "L'empreinte est obligatoire");
        this.motDePasseProvisoire = motDePasseProvisoire;
        this.actif = true;
        this.creeLe = maintenant;
        this.modifieLe = maintenant;
    }

    /**
     * Crée un compte actif.
     *
     * @param motDePasseProvisoire vrai si l'utilisateur doit choisir son mot de passe à la première
     *     connexion
     */
    public static Utilisateur creer(
            IdentifiantConnexion identifiant,
            String nomAffiche,
            Role role,
            String empreinteMotDePasse,
            boolean motDePasseProvisoire,
            Instant maintenant) {
        return new Utilisateur(identifiant, nomAffiche, role, empreinteMotDePasse, motDePasseProvisoire, maintenant);
    }

    public boolean estVerrouille(Instant maintenant) {
        return verrouilleJusqua != null && maintenant.isBefore(verrouilleJusqua);
    }

    /**
     * Enregistre un mot de passe erroné. Sans effet pendant un verrouillage, pour ne pas le prolonger.
     *
     * @return vrai si cet échec verrouille le compte
     */
    public boolean enregistrerEchec(Instant maintenant) {
        if (estVerrouille(maintenant)) {
            return false;
        }
        echecsConsecutifs++;
        if (echecsConsecutifs < ECHECS_AVANT_VERROUILLAGE) {
            return false;
        }
        echecsConsecutifs = 0;
        verrouilleJusqua = maintenant.plus(DUREE_VERROUILLAGE);
        modifieLe = maintenant;
        return true;
    }

    /**
     * Enregistre un code faux au second facteur. Comme {@link #enregistrerEchec(Instant)}, mais un
     * verrouillage révoque aussi les sessions, intermédiaire comprise.
     *
     * @return vrai si cet échec verrouille le compte
     */
    public boolean enregistrerEchecSecondFacteur(Instant maintenant) {
        boolean verrouillage = enregistrerEchec(maintenant);
        if (verrouillage) {
            versionSecurite++;
        }
        return verrouillage;
    }

    /** Enregistre une connexion réussie : remet à zéro le compteur d'échecs. */
    public void enregistrerSucces() {
        echecsConsecutifs = 0;
        verrouilleJusqua = null;
    }

    /** Levée anticipée du verrouillage par un administrateur. */
    public void deverrouiller(Instant maintenant) {
        echecsConsecutifs = 0;
        verrouilleJusqua = null;
        modifieLe = maintenant;
    }

    /**
     * Remplace le mot de passe et révoque les sessions ouvertes.
     *
     * @param provisoire vrai si le mot de passe est fixé par un administrateur
     */
    public void changerMotDePasse(String nouvelleEmpreinte, boolean provisoire, Instant maintenant) {
        empreinteMotDePasse = Objects.requireNonNull(nouvelleEmpreinte, "L'empreinte est obligatoire");
        motDePasseProvisoire = provisoire;
        echecsConsecutifs = 0;
        verrouilleJusqua = null;
        versionSecurite++;
        modifieLe = maintenant;
    }

    /** Recalcule l'empreinte avec les paramètres de hachage courants, sans révoquer les sessions. */
    public void rehacher(String nouvelleEmpreinte) {
        empreinteMotDePasse = Objects.requireNonNull(nouvelleEmpreinte, "L'empreinte est obligatoire");
    }

    /**
     * Change le rôle du compte et révoque ses sessions.
     *
     * @param auteur compte de l'administrateur qui fait la modification
     */
    public void changerRole(Role nouveauRole, UUID auteur, Instant maintenant) {
        refuserSurSoiMeme(auteur, "modifier son propre rôle");
        Objects.requireNonNull(nouveauRole, "Le rôle est obligatoire");
        if (nouveauRole == role) {
            return;
        }
        role = nouveauRole;
        versionSecurite++;
        modifieLe = maintenant;
    }

    /** Désactive le compte et révoque ses sessions. */
    public void desactiver(UUID auteur, Instant maintenant) {
        refuserSurSoiMeme(auteur, "désactiver son propre compte");
        if (!actif) {
            return;
        }
        actif = false;
        versionSecurite++;
        modifieLe = maintenant;
    }

    public void reactiver(Instant maintenant) {
        if (actif) {
            return;
        }
        actif = true;
        echecsConsecutifs = 0;
        verrouilleJusqua = null;
        versionSecurite++;
        modifieLe = maintenant;
    }

    public boolean mfaActive() {
        return secretTotpChiffre != null;
    }

    /**
     * Mémorise le pas TOTP accepté, contre le rejeu.
     *
     * @return faux si ce pas ou un pas postérieur a déjà été accepté
     */
    public boolean accepterPasTotp(long pas) {
        if (totpDernierPas != null && pas <= totpDernierPas) {
            return false;
        }
        totpDernierPas = pas;
        return true;
    }

    /**
     * Active la double authentification avec un secret déjà confirmé par un code valide.
     *
     * @param pasConfirme pas du code de confirmation, qui ne pourra pas être rejoué
     */
    public void activerMfa(byte[] secretChiffre, long pasConfirme, Instant maintenant) {
        if (mfaActive()) {
            throw new RegleMetierException(
                    "IDENTITE_MFA_DEJA_ACTIVE", "La double authentification est déjà active sur ce compte.");
        }
        secretTotpChiffre = Objects.requireNonNull(secretChiffre, "Le secret est obligatoire")
                .clone();
        mfaActiveeLe = maintenant;
        totpDernierPas = pasConfirme;
        versionSecurite++;
        modifieLe = maintenant;
    }

    /** Désactivation par le titulaire, refusée si son rôle impose la double authentification. */
    public void desactiverMfa(Instant maintenant) {
        if (role.doubleAuthentificationObligatoire()) {
            throw new RegleMetierException("IDENTITE_MFA_OBLIGATOIRE", "Votre rôle impose la double authentification.");
        }
        retirerMfa(maintenant);
    }

    /** Réinitialisation par un administrateur, par exemple après la perte du téléphone. */
    public void reinitialiserMfa(UUID auteur, Instant maintenant) {
        refuserSurSoiMeme(auteur, "réinitialiser sa propre double authentification");
        retirerMfa(maintenant);
    }

    private void retirerMfa(Instant maintenant) {
        if (!mfaActive()) {
            return;
        }
        secretTotpChiffre = null;
        mfaActiveeLe = null;
        totpDernierPas = null;
        versionSecurite++;
        modifieLe = maintenant;
    }

    /** Vue de session du compte, sans aucune donnée d'authentification. */
    public UtilisateurConnecte versConnecte() {
        return new UtilisateurConnecte(
                id, identifiant, nomAffiche, role, motDePasseProvisoire, mfaActive(), versionSecurite);
    }

    private void refuserSurSoiMeme(UUID auteur, String action) {
        if (id.equals(auteur)) {
            throw new RegleMetierException(
                    "IDENTITE_AUTO_MODIFICATION_INTERDITE", "Un administrateur ne peut pas " + action + ".");
        }
    }

    private static String nomValide(String nom) {
        String nettoye = nom == null ? "" : nom.strip();
        if (nettoye.isEmpty()
                || nettoye.length() > LONGUEUR_MAXIMALE_NOM
                || nettoye.codePoints().anyMatch(Character::isISOControl)) {
            throw new RegleMetierException(
                    "IDENTITE_NOM_INVALIDE",
                    "Le nom affiché est obligatoire et contient au plus " + LONGUEUR_MAXIMALE_NOM + " caractères.");
        }
        return nettoye;
    }

    public UUID id() {
        return id;
    }

    public IdentifiantConnexion identifiant() {
        return new IdentifiantConnexion(identifiant);
    }

    public String nomAffiche() {
        return nomAffiche;
    }

    public String empreinteMotDePasse() {
        return empreinteMotDePasse;
    }

    public Role role() {
        return role;
    }

    public boolean actif() {
        return actif;
    }

    public boolean motDePasseProvisoire() {
        return motDePasseProvisoire;
    }

    public int echecsConsecutifs() {
        return echecsConsecutifs;
    }

    public Instant verrouilleJusqua() {
        return verrouilleJusqua;
    }

    public int versionSecurite() {
        return versionSecurite;
    }

    /** Secret TOTP chiffré, ou {@code null} sans double authentification. */
    public byte[] secretTotpChiffre() {
        return secretTotpChiffre == null ? null : secretTotpChiffre.clone();
    }

    public Long totpDernierPas() {
        return totpDernierPas;
    }

    public Instant creeLe() {
        return creeLe;
    }

    public Instant modifieLe() {
        return modifieLe;
    }
}
