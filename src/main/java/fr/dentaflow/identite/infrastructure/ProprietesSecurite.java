package fr.dentaflow.identite.infrastructure;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Réglages de sécurité, préfixe {@code dentaflow.securite}.
 *
 * @param cookiesSecurises attribut {@code Secure} des cookies de session et CSRF, faux seulement en
 *     développement local sur HTTP
 * @param dureeMaximaleSession durée absolue d'une session, quelle que soit l'activité
 * @param echecsMaxParIp nombre d'échecs de connexion tolérés par adresse IP sur la fenêtre
 * @param fenetreParIp fenêtre glissante de la limite par adresse IP
 * @param mfaCle clé maîtresse de la double authentification, 32 octets en Base64, variable
 *     {@code DENTAFLOW_MFA_CLE}. Le démarrage échoue si elle est absente ou mal formée
 * @param dureeEtapeMfa durée de vie de la session intermédiaire qui attend le second facteur
 */
@Validated
@ConfigurationProperties("dentaflow.securite")
record ProprietesSecurite(
        boolean cookiesSecurises,
        @NotNull Duration dureeMaximaleSession,
        @Min(1) int echecsMaxParIp,
        @NotNull Duration fenetreParIp,
        String mfaCle,
        @NotNull Duration dureeEtapeMfa) {

    /** Masque la clé, qui ne doit jamais apparaître dans un log ou un rapport d'erreur. */
    @Override
    public String toString() {
        return "ProprietesSecurite[cookiesSecurises=%s, dureeMaximaleSession=%s, echecsMaxParIp=%d, fenetreParIp=%s, dureeEtapeMfa=%s]"
                .formatted(cookiesSecurises, dureeMaximaleSession, echecsMaxParIp, fenetreParIp, dureeEtapeMfa);
    }
}
