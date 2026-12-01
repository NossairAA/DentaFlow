package fr.dentaflow.identite.domaine;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.OptionalLong;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class TotpTest {

    /** Secret SHA1 de l'annexe B de la RFC 6238. */
    private static final byte[] SECRET_RFC = "12345678901234567890".getBytes(StandardCharsets.US_ASCII);

    private static final Instant T0 = Instant.parse("2026-12-01T10:00:00Z");

    /** Vecteurs de la RFC 6238 : les six derniers chiffres des codes à huit chiffres. */
    @ParameterizedTest
    @CsvSource({
        "59, 287082",
        "1111111109, 081804",
        "1111111111, 050471",
        "1234567890, 005924",
        "2000000000, 279037",
        "20000000000, 353130"
    })
    void respecteLesVecteursDeLaRfc6238(long secondes, String attendu) {
        assertThat(Totp.code(SECRET_RFC, Totp.pas(Instant.ofEpochSecond(secondes))))
                .isEqualTo(attendu);
    }

    @Test
    void decoupeLeTempsEnPasDeTrenteSecondes() {
        assertThat(Totp.pas(Instant.ofEpochSecond(0))).isZero();
        assertThat(Totp.pas(Instant.ofEpochSecond(29))).isZero();
        assertThat(Totp.pas(Instant.ofEpochSecond(30))).isEqualTo(1);
        assertThat(Totp.pas(Instant.ofEpochSecond(-1))).isEqualTo(-1);
    }

    @Test
    void accepteLePasCourantEtUnPasDeDeriveDeChaqueCote() {
        long courant = Totp.pas(T0);

        for (long decalage = -1; decalage <= 1; decalage++) {
            String code = Totp.code(SECRET_RFC, courant + decalage);
            assertThat(Totp.verifier(SECRET_RFC, code, T0, null)).hasValue(courant + decalage);
        }
    }

    @Test
    void refuseUnCodeAuDelaDeLaTolerance() {
        long courant = Totp.pas(T0);

        assertThat(Totp.verifier(SECRET_RFC, Totp.code(SECRET_RFC, courant - 2), T0, null))
                .isEmpty();
        assertThat(Totp.verifier(SECRET_RFC, Totp.code(SECRET_RFC, courant + 2), T0, null))
                .isEmpty();
    }

    @Test
    void refuseUnPasDejaAccepteOuAnterieur() {
        long courant = Totp.pas(T0);
        String code = Totp.code(SECRET_RFC, courant);

        assertThat(Totp.verifier(SECRET_RFC, code, T0, courant)).isEmpty();
        assertThat(Totp.verifier(SECRET_RFC, code, T0, courant + 1)).isEmpty();
        assertThat(Totp.verifier(SECRET_RFC, code, T0, courant - 1)).hasValue(courant);
    }

    @Test
    void refuseLeCodeDUnAutreSecret() {
        byte[] autre = Totp.nouveauSecret(new SecureRandom());
        String code = Totp.code(autre, Totp.pas(T0));

        OptionalLong resultat = Totp.verifier(SECRET_RFC, code, T0, null);

        assertThat(resultat.isPresent()).isEqualTo(code.equals(Totp.code(SECRET_RFC, Totp.pas(T0))));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"12345", "1234567", "12a456", " 123456", "１２３４５６"})
    void refuseUnTexteQuiNEstPasUnCodeASixChiffres(String saisi) {
        assertThat(Totp.aLaFormeDUnCode(saisi)).isFalse();
        assertThat(Totp.verifier(SECRET_RFC, saisi, T0, null)).isEmpty();
    }

    @Test
    void tireUnSecretDeCentSoixanteBits() {
        SecureRandom aleatoire = new SecureRandom();

        byte[] premier = Totp.nouveauSecret(aleatoire);
        byte[] second = Totp.nouveauSecret(aleatoire);

        assertThat(premier).hasSize(20).isNotEqualTo(second);
    }
}
