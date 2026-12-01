package fr.dentaflow.identite.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Code TOTP à six chiffres, ou code de secours au second facteur. Le code n'apparaît jamais dans
 * {@link #toString()}.
 */
record DemandeCodeMfa(@NotBlank @Size(max = 32) String code) {

    @Override
    public String toString() {
        return "DemandeCodeMfa[code=***]";
    }
}
