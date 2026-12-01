package fr.dentaflow.identite.domaine;

import static org.assertj.core.api.Assertions.assertThat;

import java.security.SecureRandom;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class CodesSecoursTest {

    @Test
    void genereDixCodesDistinctsEnDeuxGroupesDeCinq() {
        List<String> codes = CodesSecours.generer(new SecureRandom());

        assertThat(codes)
                .hasSize(10)
                .doesNotHaveDuplicates()
                .allMatch(code -> code.matches("[0-9A-HJKMNP-TV-Z]{5}-[0-9A-HJKMNP-TV-Z]{5}"));
    }

    @Test
    void unCodeGenereEstSaPropreFormeNormaliseeSansTiret() {
        String code = CodesSecours.generer(new SecureRandom()).getFirst();

        assertThat(CodesSecours.normaliser(code)).hasValue(code.replace("-", ""));
    }

    @ParameterizedTest
    @CsvSource({"7k3qd-m9xap, 7K3QDM9XAP", "' 7K3QD M9XAP ', 7K3QDM9XAP", "ABCDE-OILPQ, ABCDE011PQ"})
    void normaliseLaCasseLesSeparateursEtLesCaracteresAmbigus(String saisi, String attendu) {
        assertThat(CodesSecours.normaliser(saisi)).hasValue(attendu);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"7K3QD-M9XA", "7K3QD-M9XAPQ", "7K3QD-M9XAU", "123456", "7K3QD_M9XAP"})
    void refuseCeQuiNePeutPasEtreUnCodeDeSecours(String saisi) {
        assertThat(CodesSecours.normaliser(saisi)).isEmpty();
    }
}
