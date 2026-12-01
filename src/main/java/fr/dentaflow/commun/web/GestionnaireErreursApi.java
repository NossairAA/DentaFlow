package fr.dentaflow.commun.web;

import fr.dentaflow.commun.ConflitMetierException;
import fr.dentaflow.commun.ErreurMetier;
import fr.dentaflow.commun.RegleMetierException;
import fr.dentaflow.commun.RessourceIntrouvableException;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * Traduit toutes les erreurs en {@code ProblemDetail} (RFC 9457) avec un champ {@code code} stable.
 *
 * <p>Aucune trace de pile ni message technique n'est renvoyé au client. Une erreur inattendue est
 * journalisée côté serveur et renvoyée comme une erreur interne générique, avec l'identifiant de
 * trace de la requête : il permet de retrouver la trace de pile dans les logs, sans la divulguer.
 */
@RestControllerAdvice
class GestionnaireErreursApi extends ResponseEntityExceptionHandler {

    static final String PROPRIETE_CODE = "code";
    static final String PROPRIETE_CHAMPS = "champs";
    static final String PROPRIETE_TRACE = "traceId";

    /** Clé du MDC alimentée par Micrometer Tracing pour la requête en cours. */
    static final String CLE_MDC_TRACE = "traceId";

    private static final Logger LOG = LoggerFactory.getLogger(GestionnaireErreursApi.class);

    private static final Map<Integer, String> CODES_HTTP = Map.of(
            400, "REQUETE_INVALIDE",
            404, "RESSOURCE_INTROUVABLE",
            405, "METHODE_NON_AUTORISEE",
            406, "FORMAT_NON_ACCEPTABLE",
            415, "FORMAT_NON_SUPPORTE");

    @ExceptionHandler(ErreurMetier.class)
    ProblemDetail erreurMetier(ErreurMetier erreur) {
        HttpStatus statut = switch (erreur) {
            case RessourceIntrouvableException _ -> HttpStatus.NOT_FOUND;
            case ConflitMetierException _ -> HttpStatus.CONFLICT;
            case RegleMetierException _ -> HttpStatus.UNPROCESSABLE_CONTENT;
        };
        ProblemDetail probleme = ProblemDetail.forStatusAndDetail(statut, erreur.getMessage());
        probleme.setProperty(PROPRIETE_CODE, erreur.code());
        return probleme;
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    ProblemDetail modificationConcurrente() {
        ProblemDetail probleme = ProblemDetail.forStatusAndDetail(
                HttpStatus.CONFLICT, "La donnée a été modifiée entre-temps. Rechargez-la puis réessayez.");
        probleme.setProperty(PROPRIETE_CODE, "MODIFICATION_CONCURRENTE");
        return probleme;
    }

    @ExceptionHandler(Exception.class)
    ProblemDetail erreurInattendue(Exception erreur) {
        LOG.error("Erreur inattendue", erreur);
        ProblemDetail probleme =
                ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, "Une erreur interne est survenue.");
        probleme.setProperty(PROPRIETE_CODE, "ERREUR_INTERNE");
        String trace = MDC.get(CLE_MDC_TRACE);
        if (trace != null && !trace.isBlank()) {
            probleme.setProperty(PROPRIETE_TRACE, trace);
        }
        return probleme;
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException erreur, HttpHeaders entetes, HttpStatusCode statut, WebRequest requete) {
        ProblemDetail probleme = erreur.getBody();
        probleme.setDetail("La requête contient des champs invalides.");
        List<Map<String, String>> champs = erreur.getBindingResult().getFieldErrors().stream()
                .map(champ -> Map.of(
                        "champ", champ.getField(),
                        "message", String.valueOf(champ.getDefaultMessage())))
                .toList();
        probleme.setProperty(PROPRIETE_CHAMPS, champs);
        return handleExceptionInternal(erreur, probleme, entetes, statut, requete);
    }

    @Override
    protected ResponseEntity<Object> handleNoResourceFoundException(
            NoResourceFoundException erreur, HttpHeaders entetes, HttpStatusCode statut, WebRequest requete) {
        ProblemDetail probleme = erreur.getBody();
        probleme.setDetail("La ressource demandée n'existe pas.");
        return handleExceptionInternal(erreur, probleme, entetes, statut, requete);
    }

    @Override
    protected ResponseEntity<Object> createResponseEntity(
            Object corps, HttpHeaders entetes, HttpStatusCode statut, WebRequest requete) {
        if (corps instanceof ProblemDetail probleme
                && (probleme.getProperties() == null
                        || !probleme.getProperties().containsKey(PROPRIETE_CODE))) {
            probleme.setProperty(
                    PROPRIETE_CODE, CODES_HTTP.getOrDefault(statut.value(), "ERREUR_HTTP_" + statut.value()));
        }
        return super.createResponseEntity(corps, entetes, statut, requete);
    }
}
