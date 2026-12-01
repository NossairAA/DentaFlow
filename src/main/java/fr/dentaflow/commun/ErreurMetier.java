package fr.dentaflow.commun;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Erreur métier attendue, traduite en réponse {@code ProblemDetail} (RFC 9457) avec un code stable.
 *
 * <p>Le code suit le format {@code MODULE_CAUSE}, par exemple {@code AGENDA_CRENEAU_INDISPONIBLE}.
 * Le message est destiné à l'utilisateur. Il ne contient jamais de donnée technique.
 */
public abstract sealed class ErreurMetier extends RuntimeException
        permits RessourceIntrouvableException, ConflitMetierException, RegleMetierException {

    private static final Pattern FORMAT_CODE = Pattern.compile("[A-Z][A-Z0-9]*+(?:_[A-Z0-9]++)++");

    private final String code;

    protected ErreurMetier(String code, String message) {
        super(Objects.requireNonNull(message, "Le message est obligatoire"));
        Objects.requireNonNull(code, "Le code est obligatoire");
        if (!FORMAT_CODE.matcher(code).matches()) {
            throw new IllegalArgumentException("Code d'erreur invalide : " + code);
        }
        this.code = code;
    }

    public String code() {
        return code;
    }
}
