package fr.dentaflow.identite.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class ChiffrementMfaAesTest {

    private static final SecureRandom ALEATOIRE = new SecureRandom();
    private static final UUID COMPTE = UUID.randomUUID();
    private static final byte[] SECRET = "secret totp fictif !".getBytes(java.nio.charset.StandardCharsets.US_ASCII);

    private static String cle() {
        byte[] cle = new byte[32];
        ALEATOIRE.nextBytes(cle);
        return Base64.getEncoder().encodeToString(cle);
    }

    private final ChiffrementMfaAes chiffrement = new ChiffrementMfaAes(cle(), ALEATOIRE);

    @Test
    void retrouveLeSecretDuMemeCompte() {
        byte[] chiffre = chiffrement.chiffrer(SECRET, COMPTE);

        assertThat(chiffrement.dechiffrer(chiffre, COMPTE)).isEqualTo(SECRET);
    }

    @Test
    void produitUnChiffreVersionneEtDifferentAChaqueFois() {
        byte[] premier = chiffrement.chiffrer(SECRET, COMPTE);
        byte[] second = chiffrement.chiffrer(SECRET, COMPTE);

        assertThat(premier).hasSize(1 + 12 + SECRET.length + 16).startsWith((byte) 1);
        assertThat(premier).isNotEqualTo(second);
    }

    @Test
    void refuseLeSecretDUnAutreCompte() {
        byte[] chiffre = chiffrement.chiffrer(SECRET, COMPTE);

        assertThatThrownBy(() -> chiffrement.dechiffrer(chiffre, UUID.randomUUID()))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void refuseUnChiffreAltereOuDUneAutreCle() {
        byte[] chiffre = chiffrement.chiffrer(SECRET, COMPTE);
        byte[] altere = chiffre.clone();
        altere[altere.length - 1] ^= 1;
        byte[] versionInconnue = chiffre.clone();
        versionInconnue[0] = 2;

        assertThatThrownBy(() -> chiffrement.dechiffrer(altere, COMPTE)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> chiffrement.dechiffrer(versionInconnue, COMPTE))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> chiffrement.dechiffrer(new byte[5], COMPTE)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new ChiffrementMfaAes(cle(), ALEATOIRE).dechiffrer(chiffre, COMPTE))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void lEmpreinteDUnCodeDeSecoursDependDeLaCle() {
        String empreinte = chiffrement.empreinteCodeSecours("7K3QDM9XAP");

        assertThat(empreinte).matches("[0-9a-f]{64}").isEqualTo(chiffrement.empreinteCodeSecours("7K3QDM9XAP"));
        assertThat(chiffrement.empreinteCodeSecours("7K3QDM9XAQ")).isNotEqualTo(empreinte);
        assertThat(new ChiffrementMfaAes(cle(), ALEATOIRE).empreinteCodeSecours("7K3QDM9XAP"))
                .isNotEqualTo(empreinte);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"pas du base64 !", "AAAA", "YWJjZGVmZ2hpamtsbW5vcHFyc3R1dnd4eXo="})
    void refuseDeDemarrerSansCleDeTrenteDeuxOctets(String cle) {
        assertThatThrownBy(() -> new ChiffrementMfaAes(cle, ALEATOIRE))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("DENTAFLOW_MFA_CLE");
    }
}
