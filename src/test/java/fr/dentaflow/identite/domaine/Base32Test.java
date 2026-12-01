package fr.dentaflow.identite.domaine;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class Base32Test {

    private static final SecureRandom ALEATOIRE = new SecureRandom();

    /** Vecteurs de la RFC 4648, sans remplissage. */
    @ParameterizedTest
    @CsvSource({"'', ''", "f, MY", "fo, MZXQ", "foo, MZXW6", "foob, MZXW6YQ", "fooba, MZXW6YTB", "foobar, MZXW6YTBOI"})
    void respecteLesVecteursDeLaRfc4648(String texte, String attendu) {
        byte[] octets = texte.getBytes(StandardCharsets.US_ASCII);

        assertThat(Base32.encoder(octets)).isEqualTo(attendu);
        assertThat(Base32.decoder(attendu))
                .hasValueSatisfying(decode -> assertThat(decode).isEqualTo(octets));
    }

    @Test
    void ignoreLaCasseLesEspacesEtLeRemplissage() {
        assertThat(Base32.decoder(" mzxw 6ytb oi====== "))
                .hasValueSatisfying(
                        decode -> assertThat(decode).isEqualTo("foobar".getBytes(StandardCharsets.US_ASCII)));
    }

    @Test
    void refuseUnCaractereHorsDeLAlphabet() {
        assertThat(Base32.decoder("MZXW1")).isEmpty();
        assertThat(Base32.decoder("MZXW8")).isEmpty();
    }

    @RepeatedTest(20)
    void retrouveLesOctetsApresUnAllerRetour() {
        byte[] secret = new byte[20];
        ALEATOIRE.nextBytes(secret);

        assertThat(Base32.decoder(Base32.encoder(secret)))
                .hasValueSatisfying(decode -> assertThat(decode).isEqualTo(secret));
    }
}
