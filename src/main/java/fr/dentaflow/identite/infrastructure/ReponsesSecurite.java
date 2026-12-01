package fr.dentaflow.identite.infrastructure;

import fr.dentaflow.identite.application.IdentifiantsInvalidesException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.csrf.CsrfException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Réponses {@code ProblemDetail} des refus de sécurité, au même format que les autres erreurs de
 * l'API : 401 sans session valide, 403 pour un rôle insuffisant, un jeton CSRF absent, ou une
 * connexion pas encore complète (second facteur, mot de passe provisoire, enrôlement imposé). Jamais de redirection ni de page HTML.
 */
public final class ReponsesSecurite implements AuthenticationEntryPoint, AccessDeniedHandler {

    private final JsonMapper json;

    ReponsesSecurite(JsonMapper json) {
        this.json = json;
    }

    /** Refus d'accès traduit en {@code ProblemDetail}, partagé avec le gestionnaire d'erreurs MVC. */
    public static ProblemDetail refus(AccessDeniedException refus, Authentication authentification) {
        if (refus instanceof CsrfException) {
            return probleme(
                    HttpStatus.FORBIDDEN,
                    "IDENTITE_JETON_CSRF_INVALIDE",
                    "La requête ne porte pas de jeton CSRF valide. Rechargez la page.");
        }
        if (authentification == null || authentification instanceof AnonymousAuthenticationToken) {
            return nonAuthentifie();
        }
        return switch (EtapeConnexion.de(authentification).orElse(EtapeConnexion.COMPLETE)) {
            case MFA_A_VERIFIER ->
                probleme(
                        HttpStatus.FORBIDDEN,
                        "IDENTITE_MFA_A_VERIFIER",
                        "Saisissez le code de votre application d'authentification avant de continuer.");
            case MOT_DE_PASSE_A_CHANGER ->
                probleme(
                        HttpStatus.FORBIDDEN,
                        "IDENTITE_MOT_DE_PASSE_A_CHANGER",
                        "Choisissez un nouveau mot de passe avant de continuer.");
            case MFA_A_CONFIGURER ->
                probleme(
                        HttpStatus.FORBIDDEN,
                        "IDENTITE_MFA_A_CONFIGURER",
                        "Activez la double authentification, imposée par votre rôle, avant de continuer.");
            case COMPLETE ->
                probleme(
                        HttpStatus.FORBIDDEN,
                        "IDENTITE_ACCES_REFUSE",
                        "Votre rôle ne permet pas d'effectuer cette action.");
        };
    }

    public static ProblemDetail nonAuthentifie() {
        return probleme(
                HttpStatus.UNAUTHORIZED, "IDENTITE_NON_AUTHENTIFIE", "Connectez-vous pour accéder à cette ressource.");
    }

    public static ProblemDetail identifiantsInvalides() {
        return probleme(
                HttpStatus.UNAUTHORIZED, IdentifiantsInvalidesException.CODE, IdentifiantsInvalidesException.MESSAGE);
    }

    @Override
    public void commence(HttpServletRequest requete, HttpServletResponse reponse, AuthenticationException erreur)
            throws IOException {
        ecrire(requete, reponse, nonAuthentifie());
    }

    @Override
    public void handle(HttpServletRequest requete, HttpServletResponse reponse, AccessDeniedException refus)
            throws IOException {
        Authentication authentification =
                SecurityContextHolder.getContextHolderStrategy().getContext().getAuthentication();
        ecrire(requete, reponse, refus(refus, authentification));
    }

    private void ecrire(HttpServletRequest requete, HttpServletResponse reponse, ProblemDetail probleme)
            throws IOException {
        Map<String, Object> corps = new LinkedHashMap<>();
        corps.put("title", probleme.getTitle());
        corps.put("status", probleme.getStatus());
        corps.put("detail", probleme.getDetail());
        corps.put("instance", requete.getRequestURI());
        if (probleme.getProperties() != null) {
            corps.putAll(probleme.getProperties());
        }
        reponse.setStatus(probleme.getStatus());
        reponse.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        reponse.setCharacterEncoding("UTF-8");
        json.writeValue(reponse.getOutputStream(), corps);
    }

    private static ProblemDetail probleme(HttpStatus statut, String code, String detail) {
        ProblemDetail probleme = ProblemDetail.forStatusAndDetail(statut, detail);
        probleme.setProperty("code", code);
        return probleme;
    }
}
