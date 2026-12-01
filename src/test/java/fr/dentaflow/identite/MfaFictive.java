package fr.dentaflow.identite;

import fr.dentaflow.identite.domaine.ChiffrementMfa;
import fr.dentaflow.identite.domaine.Totp;
import fr.dentaflow.identite.domaine.Utilisateur;
import fr.dentaflow.identite.domaine.UtilisateurRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Double authentification des comptes de test : un secret fictif fixe, connu des tests seulement.
 *
 * <p>L'anti-rejeu refuse un pas déjà accepté. Les tests se connectent souvent plusieurs fois dans
 * le même pas de 30 secondes : {@link #codeFrais} oublie le dernier pas accepté avant de calculer le
 * code, comme si le pas suivant était arrivé.
 */
public final class MfaFictive {

    private static final byte[] SECRET = secretFictif();

    private MfaFictive() {}

    public static byte[] secret() {
        return SECRET.clone();
    }

    /** Active la double authentification du compte avec le secret fictif. Révoque ses sessions. */
    public static Utilisateur activer(
            UUID compte, UtilisateurRepository utilisateurs, ChiffrementMfa chiffrement, Clock horloge) {
        Utilisateur aJour = utilisateurs.findById(compte).orElseThrow();
        Instant maintenant = horloge.instant();
        aJour.activerMfa(chiffrement.chiffrer(SECRET, aJour.id()), Totp.pas(maintenant) - 2, maintenant);
        return utilisateurs.save(aJour);
    }

    /** Code TOTP du pas courant, utilisable même si un code de ce pas a déjà été accepté. */
    public static String codeFrais(UUID compte, JdbcClient jdbc, Clock horloge) {
        jdbc.sql("UPDATE utilisateur SET totp_dernier_pas = NULL WHERE id = ?")
                .param(compte)
                .update();
        return code(horloge.instant());
    }

    public static String code(Instant instant) {
        return Totp.code(SECRET, Totp.pas(instant));
    }

    private static byte[] secretFictif() {
        byte[] secret = new byte[Totp.OCTETS_SECRET];
        for (int i = 0; i < secret.length; i++) {
            secret[i] = (byte) (i * 7 + 3);
        }
        return secret;
    }
}
