package fr.dentaflow.identite.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.junit.jupiter.api.Test;

class GenerateurQrCodeTest {

    private static final String PREFIXE = "data:image/svg+xml;base64,";

    @Test
    void produitUnSvgEnUriDataSansScript() {
        String uri = GenerateurQrCode.enUriData("otpauth://totp/DentaFlow:dentiste.demo?secret=MZXW6YTBOI");

        assertThat(uri).startsWith(PREFIXE);
        String svg = new String(Base64.getDecoder().decode(uri.substring(PREFIXE.length())), StandardCharsets.UTF_8);
        assertThat(svg)
                .startsWith("<svg xmlns=\"http://www.w3.org/2000/svg\"")
                .contains("<path fill=\"#000\" d=\"M")
                .doesNotContain("<script")
                .endsWith("</svg>");
    }

    @Test
    void deuxTextesDifferentsDonnentDeuxQrCodesDifferents() {
        assertThat(GenerateurQrCode.enUriData("otpauth://totp/a"))
                .isNotEqualTo(GenerateurQrCode.enUriData("otpauth://totp/b"));
    }
}
