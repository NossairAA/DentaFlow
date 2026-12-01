package fr.dentaflow.identite.web;

import fr.dentaflow.identite.application.IdentifiantsInvalidesException;
import fr.dentaflow.identite.application.TropDeTentativesException;
import fr.dentaflow.identite.infrastructure.ReponsesSecurite;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Erreurs d'authentification et refus d'accès levés dans les contrôleurs, par exemple par
 * {@code @PreAuthorize}. Placé avant le gestionnaire général, qui les traiterait sinon comme des
 * erreurs internes.
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
class GestionnaireErreursIdentite {

    @ExceptionHandler(IdentifiantsInvalidesException.class)
    ProblemDetail identifiantsInvalides() {
        return ReponsesSecurite.identifiantsInvalides();
    }

    @ExceptionHandler(TropDeTentativesException.class)
    ResponseEntity<ProblemDetail> tropDeTentatives(TropDeTentativesException erreur) {
        ProblemDetail probleme = ProblemDetail.forStatusAndDetail(HttpStatus.TOO_MANY_REQUESTS, erreur.getMessage());
        probleme.setProperty("code", TropDeTentativesException.CODE);
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(erreur.attenteEnSecondes()))
                .body(probleme);
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ProblemDetail> accesRefuse(AccessDeniedException refus) {
        Authentication authentification =
                SecurityContextHolder.getContextHolderStrategy().getContext().getAuthentication();
        ProblemDetail probleme = ReponsesSecurite.refus(refus, authentification);
        return ResponseEntity.status(probleme.getStatus()).body(probleme);
    }
}
