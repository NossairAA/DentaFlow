package fr.dentaflow.identite.application;

import static org.assertj.core.api.Assertions.assertThat;

import fr.dentaflow.identite.application.ServiceDoubleAuthentification.Proposition;
import org.junit.jupiter.api.Test;

class PropositionTest {

    private static final String URI = "otpauth://totp/DentaFlow:test?secret=AEBAG";

    @Test
    void compareLeContenuDuSecretSansJamaisLAfficher() {
        byte[] secret = {1, 2, 3};
        Proposition proposition = new Proposition(secret, "AEBAG", URI);
        secret[0] = 9;

        assertThat(proposition)
                .isEqualTo(new Proposition(new byte[] {1, 2, 3}, "AEBAG", URI))
                .hasSameHashCodeAs(new Proposition(new byte[] {1, 2, 3}, "AEBAG", URI))
                .isNotEqualTo(new Proposition(new byte[] {1, 2, 4}, "AEBAG", URI))
                .isNotEqualTo(new Proposition(new byte[] {1, 2, 3}, "AEBAH", URI))
                .isNotEqualTo(new Proposition(new byte[] {1, 2, 3}, "AEBAG", URI + "x"))
                .isNotEqualTo("AEBAG");
        assertThat(proposition.toString()).isEqualTo("Proposition[secret=***]").doesNotContain("AEBAG");
        assertThat(proposition.secret()).containsExactly(1, 2, 3);
        proposition.secret()[0] = 7;
        assertThat(proposition.secret()).containsExactly(1, 2, 3);
    }
}
