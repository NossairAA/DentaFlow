package fr.dentaflow.identite.domaine;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.OptionalLong;
import java.util.regex.Pattern;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Mots de passe à usage unique basés sur le temps (RFC 6238), compatibles avec les applications
 * d'authentification courantes : HMAC-SHA1, 6 chiffres, pas de 30 secondes.
 *
 * <p>Un code est accepté pour le pas courant et pour un pas avant ou après, pour tolérer la dérive
 * d'horloge du téléphone. Un pas déjà accepté pour le compte n'est jamais accepté une seconde fois.
 */
public final class Totp {

    public static final int OCTETS_SECRET = 20;
    public static final int CHIFFRES = 6;
    public static final long DUREE_PAS_SECONDES = 30;
    static final int TOLERANCE_PAS = 1;

    private static final Pattern FORMAT_CODE = Pattern.compile("\\d{" + CHIFFRES + "}");
    private static final int MODULO = 1_000_000;

    private Totp() {}

    /** Nouveau secret de 160 bits, la taille recommandée par la RFC 4226 pour HMAC-SHA1. */
    public static byte[] nouveauSecret(SecureRandom aleatoire) {
        byte[] secret = new byte[OCTETS_SECRET];
        aleatoire.nextBytes(secret);
        return secret;
    }

    /** Vrai si le texte a la forme d'un code TOTP : exactement six chiffres. */
    public static boolean aLaFormeDUnCode(String code) {
        return code != null && FORMAT_CODE.matcher(code).matches();
    }

    public static long pas(Instant instant) {
        return Math.floorDiv(instant.getEpochSecond(), DUREE_PAS_SECONDES);
    }

    /** Code du pas donné, sur six chiffres, complété par des zéros à gauche. */
    public static String code(byte[] secret, long pas) {
        byte[] compteur = new byte[8];
        long valeur = pas;
        for (int i = 7; i >= 0; i--) {
            compteur[i] = (byte) (valeur & 0xFF);
            valeur >>= 8;
        }
        byte[] empreinte = hmacSha1(secret, compteur);
        int decalage = empreinte[empreinte.length - 1] & 0x0F;
        int binaire = ((empreinte[decalage] & 0x7F) << 24)
                | ((empreinte[decalage + 1] & 0xFF) << 16)
                | ((empreinte[decalage + 2] & 0xFF) << 8)
                | (empreinte[decalage + 3] & 0xFF);
        return String.format("%0" + CHIFFRES + "d", binaire % MODULO);
    }

    /**
     * Vérifie un code saisi.
     *
     * @param dernierPasAccepte dernier pas déjà utilisé par le compte, ou {@code null}
     * @return le pas reconnu, à mémoriser, ou vide si le code est faux, mal formé ou rejoué
     */
    public static OptionalLong verifier(byte[] secret, String saisi, Instant maintenant, Long dernierPasAccepte) {
        if (!aLaFormeDUnCode(saisi)) {
            return OptionalLong.empty();
        }
        long courant = pas(maintenant);
        byte[] attendu = saisi.getBytes(StandardCharsets.US_ASCII);
        OptionalLong reconnu = OptionalLong.empty();
        // Tous les pas sont calculés, sans sortie anticipée : la durée ne dépend pas du pas reconnu.
        for (long candidat = courant - TOLERANCE_PAS; candidat <= courant + TOLERANCE_PAS; candidat++) {
            byte[] calcule = code(secret, candidat).getBytes(StandardCharsets.US_ASCII);
            boolean nonRejoue = dernierPasAccepte == null || candidat > dernierPasAccepte;
            if (MessageDigest.isEqual(calcule, attendu) && nonRejoue && reconnu.isEmpty()) {
                reconnu = OptionalLong.of(candidat);
            }
        }
        return reconnu;
    }

    /**
     * HMAC-SHA1, imposé par la RFC 6238 et seul algorithme reconnu par toutes les applications
     * d'authentification. SHA-1 n'y sert pas de fonction de hachage seule : la sécurité de HMAC
     * repose sur la fonction de compression avec une clé secrète, et les collisions de SHA-1 ne
     * permettent pas de forger un code. Le code n'est valable qu'une fois et 90 secondes au plus.
     */
    private static byte[] hmacSha1(byte[] cle, byte[] message) {
        try {
            Mac mac = Mac.getInstance("HmacSHA1"); // NOSONAR java:S4790
            mac.init(new SecretKeySpec(cle, "HmacSHA1"));
            return mac.doFinal(message);
        } catch (GeneralSecurityException erreur) {
            throw new IllegalStateException("HMAC-SHA1 indisponible", erreur);
        }
    }
}
