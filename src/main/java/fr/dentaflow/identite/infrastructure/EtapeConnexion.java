package fr.dentaflow.identite.infrastructure;

import fr.dentaflow.identite.UtilisateurConnecte;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;

/**
 * Étape de la connexion, portée par l'autorité unique de la session (ADR-0012, ADR-0014).
 *
 * <p>Tant que la connexion n'est pas complète, la session n'a aucun rôle : seules les routes de
 * l'étape en cours sont accessibles.
 */
public enum EtapeConnexion {
    /** Mot de passe correct, code TOTP ou code de secours attendu. */
    MFA_A_VERIFIER,
    /** Mot de passe provisoire à remplacer. */
    MOT_DE_PASSE_A_CHANGER,
    /** Rôle qui impose la double authentification, pas encore activée. */
    MFA_A_CONFIGURER,
    /** Connexion complète : la session porte le rôle du compte. */
    COMPLETE;

    /** Autorité Spring Security de l'étape. N'a pas de sens pour {@link #COMPLETE}. */
    public String autorite() {
        return name();
    }

    /** Étape d'une session complète d'après l'état du compte, une fois les facteurs vérifiés. */
    public static EtapeConnexion pour(UtilisateurConnecte utilisateur) {
        if (utilisateur.motDePasseProvisoire()) {
            return MOT_DE_PASSE_A_CHANGER;
        }
        return utilisateur.mfaAConfigurer() ? MFA_A_CONFIGURER : COMPLETE;
    }

    /** Étape d'une session authentifiée, ou vide pour une session anonyme. */
    public static Optional<EtapeConnexion> de(Authentication authentification) {
        if (authentification == null
                || !authentification.isAuthenticated()
                || authentification instanceof AnonymousAuthenticationToken) {
            return Optional.empty();
        }
        Set<String> autorites = authentification.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toSet());
        for (EtapeConnexion etape : values()) {
            if (etape != COMPLETE && autorites.contains(etape.autorite())) {
                return Optional.of(etape);
            }
        }
        return Optional.of(COMPLETE);
    }
}
