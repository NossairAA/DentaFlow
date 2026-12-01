package fr.dentaflow.identite.domaine;

import java.util.UUID;

/**
 * Protection des données de double authentification par une clé serveur (ADR-0014). La clé ne
 * quitte jamais l'implémentation.
 */
public interface ChiffrementMfa {

    /** Chiffre un secret TOTP, lié au compte : il ne se déchiffre pas sur un autre compte. */
    byte[] chiffrer(byte[] secret, UUID compte);

    /**
     * Déchiffre un secret TOTP.
     *
     * @throws IllegalStateException si le chiffré est altéré, lié à un autre compte ou chiffré avec
     *     une autre clé
     */
    byte[] dechiffrer(byte[] chiffre, UUID compte);

    /** Empreinte HMAC-SHA256 en hexadécimal d'un code de secours normalisé. */
    String empreinteCodeSecours(String codeNormalise);
}
