package fr.dentaflow.identite.domaine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.dentaflow.commun.RegleMetierException;
import fr.dentaflow.identite.Role;
import fr.dentaflow.identite.UtilisateurConnecte;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class UtilisateurTest {

    private static final Instant T0 = Instant.parse("2026-11-30T08:00:00Z");
    private static final UUID ADMIN = UUID.randomUUID();

    private static Utilisateur compte() {
        return Utilisateur.creer(
                new IdentifiantConnexion("claire.martin"),
                "  Dr Claire Fictive ",
                Role.DENTISTE,
                "{argon2}e1",
                false,
                T0);
    }

    private static void echouer(Utilisateur compte, int fois, Instant instant) {
        for (int i = 0; i < fois; i++) {
            compte.enregistrerEchec(instant);
        }
    }

    @Test
    void creeUnCompteActifNonVerrouille() {
        Utilisateur compte = compte();

        assertThat(compte.id()).isNotNull();
        assertThat(compte.identifiant().valeur()).isEqualTo("claire.martin");
        assertThat(compte.nomAffiche()).isEqualTo("Dr Claire Fictive");
        assertThat(compte.role()).isEqualTo(Role.DENTISTE);
        assertThat(compte.empreinteMotDePasse()).isEqualTo("{argon2}e1");
        assertThat(compte.actif()).isTrue();
        assertThat(compte.motDePasseProvisoire()).isFalse();
        assertThat(compte.estVerrouille(T0)).isFalse();
        assertThat(compte.echecsConsecutifs()).isZero();
        assertThat(compte.verrouilleJusqua()).isNull();
        assertThat(compte.versionSecurite()).isZero();
        assertThat(compte.creeLe()).isEqualTo(T0);
        assertThat(compte.modifieLe()).isEqualTo(T0);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   ", "nom\navec retour"})
    void refuseUnNomAfficheInvalide(String nom) {
        assertThatThrownBy(() ->
                        Utilisateur.creer(new IdentifiantConnexion("abc"), nom, Role.ADMIN, "{argon2}e", false, T0))
                .isInstanceOfSatisfying(
                        RegleMetierException.class,
                        erreur -> assertThat(erreur.code()).isEqualTo("IDENTITE_NOM_INVALIDE"));
    }

    @Test
    void accepteCentCaracteresEtRefuseAuDela() {
        IdentifiantConnexion id = new IdentifiantConnexion("abc");
        assertThat(Utilisateur.creer(id, "n".repeat(100), Role.ADMIN, "{argon2}e", false, T0)
                        .nomAffiche())
                .hasSize(100);
        assertThatThrownBy(() -> Utilisateur.creer(id, "n".repeat(101), Role.ADMIN, "{argon2}e", false, T0))
                .isInstanceOf(RegleMetierException.class);
    }

    @Test
    void quatreEchecsNeVerrouillentPas() {
        Utilisateur compte = compte();
        echouer(compte, 4, T0);

        assertThat(compte.estVerrouille(T0)).isFalse();
        assertThat(compte.echecsConsecutifs()).isEqualTo(4);
    }

    @Test
    void leCinquiemeEchecVerrouillePendantQuinzeMinutes() {
        Utilisateur compte = compte();
        echouer(compte, 4, T0);
        Instant cinquieme = T0.plusSeconds(10);

        assertThat(compte.enregistrerEchec(cinquieme)).isTrue();

        assertThat(compte.verrouilleJusqua()).isEqualTo(cinquieme.plus(Duration.ofMinutes(15)));
        assertThat(compte.estVerrouille(cinquieme.plus(Duration.ofMinutes(15)).minusNanos(1)))
                .isTrue();
        assertThat(compte.estVerrouille(cinquieme.plus(Duration.ofMinutes(15)))).isFalse();
        assertThat(compte.echecsConsecutifs()).isZero();
        assertThat(compte.modifieLe()).isEqualTo(cinquieme);
    }

    @Test
    void unEchecPendantLeVerrouillageNeLeProlongePas() {
        Utilisateur compte = compte();
        echouer(compte, 5, T0);
        Instant fin = compte.verrouilleJusqua();

        assertThat(compte.enregistrerEchec(T0.plusSeconds(60))).isFalse();

        assertThat(compte.verrouilleJusqua()).isEqualTo(fin);
        assertThat(compte.echecsConsecutifs()).isZero();
    }

    @Test
    void apresLeVerrouillageCinqNouveauxEchecsSontNecessaires() {
        Utilisateur compte = compte();
        echouer(compte, 5, T0);
        Instant apres = T0.plus(Duration.ofMinutes(16));

        echouer(compte, 4, apres);
        assertThat(compte.estVerrouille(apres)).isFalse();
        assertThat(compte.enregistrerEchec(apres)).isTrue();
    }

    @Test
    void unSuccesRemetLeCompteurAZero() {
        Utilisateur compte = compte();
        echouer(compte, 4, T0);

        compte.enregistrerSucces();

        assertThat(compte.echecsConsecutifs()).isZero();
        assertThat(compte.enregistrerEchec(T0)).isFalse();
    }

    @Test
    void lAdministrateurPeutDeverrouiller() {
        Utilisateur compte = compte();
        echouer(compte, 5, T0);

        compte.deverrouiller(T0.plusSeconds(1));

        assertThat(compte.estVerrouille(T0.plusSeconds(1))).isFalse();
        assertThat(compte.echecsConsecutifs()).isZero();
        assertThat(compte.modifieLe()).isEqualTo(T0.plusSeconds(1));
    }

    @Test
    void changerLeMotDePasseRevoqueLesSessionsEtLeveLeVerrouillage() {
        Utilisateur compte = compte();
        echouer(compte, 5, T0);

        compte.changerMotDePasse("{argon2}e2", true, T0.plusSeconds(5));

        assertThat(compte.empreinteMotDePasse()).isEqualTo("{argon2}e2");
        assertThat(compte.motDePasseProvisoire()).isTrue();
        assertThat(compte.versionSecurite()).isEqualTo(1);
        assertThat(compte.estVerrouille(T0.plusSeconds(5))).isFalse();
        assertThat(compte.echecsConsecutifs()).isZero();
        assertThat(compte.modifieLe()).isEqualTo(T0.plusSeconds(5));
    }

    @Test
    void rehacherNeRevoquePasLesSessions() {
        Utilisateur compte = compte();

        compte.rehacher("{argon2}e3");

        assertThat(compte.empreinteMotDePasse()).isEqualTo("{argon2}e3");
        assertThat(compte.versionSecurite()).isZero();
    }

    @Test
    void changerDeRoleRevoqueLesSessions() {
        Utilisateur compte = compte();

        compte.changerRole(Role.SECRETAIRE, ADMIN, T0.plusSeconds(1));

        assertThat(compte.role()).isEqualTo(Role.SECRETAIRE);
        assertThat(compte.versionSecurite()).isEqualTo(1);
        assertThat(compte.modifieLe()).isEqualTo(T0.plusSeconds(1));
    }

    @Test
    void garderLeMemeRoleNeRevoqueRien() {
        Utilisateur compte = compte();

        compte.changerRole(Role.DENTISTE, ADMIN, T0.plusSeconds(1));

        assertThat(compte.versionSecurite()).isZero();
        assertThat(compte.modifieLe()).isEqualTo(T0);
    }

    @Test
    void personneNeModifieSonPropreRoleNiNeSeDesactive() {
        Utilisateur compte = compte();

        assertThatThrownBy(() -> compte.changerRole(Role.ADMIN, compte.id(), T0))
                .isInstanceOfSatisfying(
                        RegleMetierException.class,
                        erreur -> assertThat(erreur.code()).isEqualTo("IDENTITE_AUTO_MODIFICATION_INTERDITE"));
        assertThatThrownBy(() -> compte.desactiver(compte.id(), T0)).isInstanceOf(RegleMetierException.class);
        assertThat(compte.role()).isEqualTo(Role.DENTISTE);
        assertThat(compte.actif()).isTrue();
    }

    @Test
    void desactiverPuisReactiverRevoqueLesSessionsAChaqueFois() {
        Utilisateur compte = compte();
        echouer(compte, 5, T0);

        compte.desactiver(ADMIN, T0.plusSeconds(1));
        compte.desactiver(ADMIN, T0.plusSeconds(2));
        assertThat(compte.actif()).isFalse();
        assertThat(compte.versionSecurite()).isEqualTo(1);
        assertThat(compte.modifieLe()).isEqualTo(T0.plusSeconds(1));

        compte.reactiver(T0.plusSeconds(3));
        compte.reactiver(T0.plusSeconds(4));
        assertThat(compte.actif()).isTrue();
        assertThat(compte.versionSecurite()).isEqualTo(2);
        assertThat(compte.estVerrouille(T0.plusSeconds(3))).isFalse();
        assertThat(compte.modifieLe()).isEqualTo(T0.plusSeconds(3));
    }

    @Test
    void laVueDeSessionNeContientQueDesDonneesPubliques() {
        Utilisateur compte = compte();
        compte.changerMotDePasse("{argon2}e2", true, T0);

        UtilisateurConnecte connecte = compte.versConnecte();

        assertThat(connecte)
                .isEqualTo(new UtilisateurConnecte(
                        compte.id(), "claire.martin", "Dr Claire Fictive", Role.DENTISTE, true, false, 1));
    }

    @Test
    void lEtatDeSecuriteValideUneSessionAJour() {
        assertThat(new EtatSecurite(true, 3).autorise(3)).isTrue();
        assertThat(new EtatSecurite(true, 3).autorise(2)).isFalse();
        assertThat(new EtatSecurite(false, 3).autorise(3)).isFalse();
    }

    // Double authentification

    private static final byte[] SECRET_CHIFFRE = {1, 2, 3};

    @Test
    void activerLaDoubleAuthentificationRevoqueLesSessionsEtInterditLeRejeuDuCodeDeConfirmation() {
        Utilisateur compte = compte();

        compte.activerMfa(SECRET_CHIFFRE, 100, T0.plusSeconds(1));

        assertThat(compte.mfaActive()).isTrue();
        assertThat(compte.versionSecurite()).isEqualTo(1);
        assertThat(compte.modifieLe()).isEqualTo(T0.plusSeconds(1));
        assertThat(compte.secretTotpChiffre()).isEqualTo(SECRET_CHIFFRE).isNotSameAs(compte.secretTotpChiffre());
        assertThat(compte.versConnecte().mfaActive()).isTrue();
        assertThat(compte.accepterPasTotp(100)).isFalse();
        assertThat(compte.accepterPasTotp(99)).isFalse();
        assertThat(compte.accepterPasTotp(101)).isTrue();
        assertThat(compte.totpDernierPas()).isEqualTo(101);
    }

    @Test
    void refuseUneSecondeActivation() {
        Utilisateur compte = compte();
        compte.activerMfa(SECRET_CHIFFRE, 100, T0);

        assertThatThrownBy(() -> compte.activerMfa(SECRET_CHIFFRE, 200, T0))
                .isInstanceOf(RegleMetierException.class)
                .extracting("code")
                .isEqualTo("IDENTITE_MFA_DEJA_ACTIVE");
    }

    @Test
    void sansDoubleAuthentificationLePremierPasEstAccepte() {
        Utilisateur compte = compte();

        assertThat(compte.mfaActive()).isFalse();
        assertThat(compte.secretTotpChiffre()).isNull();
        assertThat(compte.accepterPasTotp(0)).isTrue();
    }

    @Test
    void unDentisteNePeutPasDesactiverSaDoubleAuthentification() {
        Utilisateur compte = compte();
        compte.activerMfa(SECRET_CHIFFRE, 100, T0);

        assertThatThrownBy(() -> compte.desactiverMfa(T0))
                .isInstanceOf(RegleMetierException.class)
                .extracting("code")
                .isEqualTo("IDENTITE_MFA_OBLIGATOIRE");
        assertThat(compte.mfaActive()).isTrue();
    }

    @Test
    void uneSecretaireDesactiveSaDoubleAuthentification() {
        Utilisateur compte = Utilisateur.creer(
                new IdentifiantConnexion("lea.fictive"), "Léa", Role.SECRETAIRE, "{argon2}e1", false, T0);
        compte.activerMfa(SECRET_CHIFFRE, 100, T0);

        compte.desactiverMfa(T0.plusSeconds(5));

        assertThat(compte.mfaActive()).isFalse();
        assertThat(compte.totpDernierPas()).isNull();
        assertThat(compte.versionSecurite()).isEqualTo(2);
        compte.desactiverMfa(T0.plusSeconds(6));
        assertThat(compte.versionSecurite()).isEqualTo(2);
    }

    @Test
    void lAdministrateurReinitialiseLaDoubleAuthentificationDUnAutreCompte() {
        Utilisateur compte = compte();
        compte.activerMfa(SECRET_CHIFFRE, 100, T0);

        compte.reinitialiserMfa(ADMIN, T0.plusSeconds(5));

        assertThat(compte.mfaActive()).isFalse();
        assertThat(compte.versionSecurite()).isEqualTo(2);
        assertThat(compte.modifieLe()).isEqualTo(T0.plusSeconds(5));
        assertThatThrownBy(() -> compte.reinitialiserMfa(compte.id(), T0))
                .isInstanceOf(RegleMetierException.class)
                .extracting("code")
                .isEqualTo("IDENTITE_AUTO_MODIFICATION_INTERDITE");
    }

    @Test
    void unCodeFauxQuiVerrouilleRevoqueAussiLesSessions() {
        Utilisateur compte = compte();
        for (int i = 0; i < 4; i++) {
            assertThat(compte.enregistrerEchecSecondFacteur(T0)).isFalse();
        }
        assertThat(compte.versionSecurite()).isZero();

        assertThat(compte.enregistrerEchecSecondFacteur(T0)).isTrue();

        assertThat(compte.estVerrouille(T0)).isTrue();
        assertThat(compte.versionSecurite()).isEqualTo(1);
        assertThat(compte.enregistrerEchecSecondFacteur(T0)).isFalse();
        assertThat(compte.versionSecurite()).isEqualTo(1);
    }

    @Test
    void seulsLeDentisteEtLAdministrateurDoiventActiverLaDoubleAuthentification() {
        assertThat(Role.values())
                .filteredOn(Role::doubleAuthentificationObligatoire)
                .containsExactlyInAnyOrder(Role.DENTISTE, Role.ADMIN);
        assertThat(compte().versConnecte().mfaAConfigurer()).isTrue();
    }
}
