package fr.dentaflow.identite.domaine;

import java.io.ByteArrayOutputStream;
import java.util.Locale;
import java.util.Optional;

/**
 * Encodage Base32 de la RFC 4648, sans remplissage, utilisé pour présenter le secret TOTP aux
 * applications d'authentification.
 */
public final class Base32 {

    private static final String ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";

    private Base32() {}

    public static String encoder(byte[] octets) {
        StringBuilder resultat = new StringBuilder((octets.length * 8 + 4) / 5);
        int tampon = 0;
        int bits = 0;
        for (byte octet : octets) {
            tampon = (tampon << 8) | (octet & 0xFF);
            bits += 8;
            while (bits >= 5) {
                resultat.append(ALPHABET.charAt((tampon >> (bits - 5)) & 0x1F));
                bits -= 5;
            }
        }
        if (bits > 0) {
            resultat.append(ALPHABET.charAt((tampon << (5 - bits)) & 0x1F));
        }
        return resultat.toString();
    }

    /**
     * Décode un texte Base32. Les espaces et le remplissage {@code =} sont ignorés, la casse aussi.
     *
     * @return vide si un caractère n'appartient pas à l'alphabet
     */
    public static Optional<byte[]> decoder(String texte) {
        String nettoye = texte.replaceAll("[\\s=]", "").toUpperCase(Locale.ROOT);
        ByteArrayOutputStream resultat = new ByteArrayOutputStream(nettoye.length() * 5 / 8);
        int tampon = 0;
        int bits = 0;
        for (int i = 0; i < nettoye.length(); i++) {
            int valeur = ALPHABET.indexOf(nettoye.charAt(i));
            if (valeur < 0) {
                return Optional.empty();
            }
            tampon = (tampon << 5) | valeur;
            bits += 5;
            if (bits >= 8) {
                resultat.write((tampon >> (bits - 8)) & 0xFF);
                bits -= 8;
            }
        }
        return Optional.of(resultat.toByteArray());
    }
}
