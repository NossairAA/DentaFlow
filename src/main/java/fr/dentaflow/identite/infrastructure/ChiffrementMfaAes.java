package fr.dentaflow.identite.infrastructure;

import fr.dentaflow.identite.domaine.ChiffrementMfa;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Chiffrement des secrets TOTP en AES-256-GCM et empreinte des codes de secours en HMAC-SHA256
 * (ADR-0014).
 *
 * <p>Deux clés sont dérivées de la clé maîtresse {@code DENTAFLOW_MFA_CLE} par HMAC-SHA256 avec une
 * étiquette distincte : une clé ne sert jamais à deux usages. Format d'un chiffré : octet de version
 * de clé, vecteur d'initialisation aléatoire de 12 octets, chiffré et étiquette de 16 octets.
 * L'identifiant du compte est authentifié comme donnée associée.
 */
final class ChiffrementMfaAes implements ChiffrementMfa {

    static final int OCTETS_CLE = 32;
    private static final byte VERSION_CLE = 1;
    private static final int OCTETS_IV = 12;
    private static final int BITS_ETIQUETTE = 128;
    private static final String HMAC = "HmacSHA256";

    private final SecretKey cleChiffrement;
    private final SecretKey cleCodesSecours;
    private final SecureRandom aleatoire;

    ChiffrementMfaAes(String cleMaitresseBase64, SecureRandom aleatoire) {
        byte[] maitresse = decoder(cleMaitresseBase64);
        this.cleChiffrement = new SecretKeySpec(deriver(maitresse, "dentaflow-mfa-secret-totp"), "AES");
        this.cleCodesSecours = new SecretKeySpec(deriver(maitresse, "dentaflow-mfa-codes-secours"), HMAC);
        Arrays.fill(maitresse, (byte) 0);
        this.aleatoire = aleatoire;
    }

    @Override
    public byte[] chiffrer(byte[] secret, UUID compte) {
        byte[] iv = new byte[OCTETS_IV];
        aleatoire.nextBytes(iv);
        try {
            Cipher chiffreur = Cipher.getInstance("AES/GCM/NoPadding");
            chiffreur.init(Cipher.ENCRYPT_MODE, cleChiffrement, new GCMParameterSpec(BITS_ETIQUETTE, iv));
            chiffreur.updateAAD(donneesAssociees(compte));
            byte[] chiffre = chiffreur.doFinal(secret);
            return ByteBuffer.allocate(1 + OCTETS_IV + chiffre.length)
                    .put(VERSION_CLE)
                    .put(iv)
                    .put(chiffre)
                    .array();
        } catch (GeneralSecurityException erreur) {
            throw new IllegalStateException("Chiffrement du secret TOTP impossible", erreur);
        }
    }

    @Override
    public byte[] dechiffrer(byte[] chiffre, UUID compte) {
        if (chiffre == null || chiffre.length <= 1 + OCTETS_IV || chiffre[0] != VERSION_CLE) {
            throw new IllegalStateException("Secret TOTP chiffré illisible ou de version inconnue");
        }
        try {
            Cipher dechiffreur = Cipher.getInstance("AES/GCM/NoPadding");
            dechiffreur.init(
                    Cipher.DECRYPT_MODE, cleChiffrement, new GCMParameterSpec(BITS_ETIQUETTE, chiffre, 1, OCTETS_IV));
            dechiffreur.updateAAD(donneesAssociees(compte));
            return dechiffreur.doFinal(chiffre, 1 + OCTETS_IV, chiffre.length - 1 - OCTETS_IV);
        } catch (GeneralSecurityException erreur) {
            throw new IllegalStateException("Secret TOTP altéré, d'un autre compte ou d'une autre clé", erreur);
        }
    }

    @Override
    public String empreinteCodeSecours(String codeNormalise) {
        try {
            Mac mac = Mac.getInstance(HMAC);
            mac.init(cleCodesSecours);
            return HexFormat.of().formatHex(mac.doFinal(codeNormalise.getBytes(StandardCharsets.US_ASCII)));
        } catch (GeneralSecurityException erreur) {
            throw new IllegalStateException("HMAC-SHA256 indisponible", erreur);
        }
    }

    private static byte[] donneesAssociees(UUID compte) {
        return ByteBuffer.allocate(16)
                .putLong(compte.getMostSignificantBits())
                .putLong(compte.getLeastSignificantBits())
                .array();
    }

    private static byte[] decoder(String cleBase64) {
        byte[] cle;
        try {
            cle = Base64.getDecoder().decode(cleBase64 == null ? "" : cleBase64.strip());
        } catch (IllegalArgumentException erreur) {
            throw new IllegalStateException("DENTAFLOW_MFA_CLE n'est pas un texte Base64 valide", erreur);
        }
        if (cle.length != OCTETS_CLE) {
            throw new IllegalStateException("DENTAFLOW_MFA_CLE doit contenir " + OCTETS_CLE
                    + " octets aléatoires encodés en Base64," + " par exemple avec : openssl rand -base64 32");
        }
        return cle;
    }

    private static byte[] deriver(byte[] maitresse, String etiquette) {
        try {
            Mac mac = Mac.getInstance(HMAC);
            mac.init(new SecretKeySpec(maitresse, HMAC));
            return mac.doFinal(etiquette.getBytes(StandardCharsets.US_ASCII));
        } catch (GeneralSecurityException erreur) {
            throw new IllegalStateException("HMAC-SHA256 indisponible", erreur);
        }
    }
}
