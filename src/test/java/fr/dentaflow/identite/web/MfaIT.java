package fr.dentaflow.identite.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import fr.dentaflow.TestIntegration;
import fr.dentaflow.identite.MfaFictive;
import fr.dentaflow.identite.Role;
import fr.dentaflow.identite.domaine.Base32;
import fr.dentaflow.identite.domaine.ChiffrementMfa;
import fr.dentaflow.identite.domaine.IdentifiantConnexion;
import fr.dentaflow.identite.domaine.Totp;
import fr.dentaflow.identite.domaine.Utilisateur;
import fr.dentaflow.identite.domaine.UtilisateurRepository;
import jakarta.servlet.http.Cookie;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * Double authentification TOTP (ADR-0014) sur l'application complète et PostgreSQL : enrôlement
 * imposé par le rôle, connexion en deux étapes, anti-rejeu, verrouillage, codes de secours,
 * désactivation et réinitialisation par l'administrateur.
 */
@AutoConfigureMockMvc
class MfaIT extends TestIntegration {

    private static final String MOT_DE_PASSE = "Phrase de passe fictive 42";
    private static final AtomicInteger COMPTEUR_IP = new AtomicInteger(1);
    private static final String JETON_CSRF = UUID.randomUUID().toString();

    @Autowired
    MockMvcTester mvc;

    @Autowired
    UtilisateurRepository utilisateurs;

    @Autowired
    PasswordEncoder encodeur;

    @Autowired
    ChiffrementMfa chiffrement;

    @Autowired
    Clock horloge;

    @Autowired
    JdbcClient jdbc;

    private final String ip = "10.4.%d.%d".formatted(COMPTEUR_IP.get() / 250, COMPTEUR_IP.getAndIncrement() % 250);

    // Outils

    private Utilisateur compte(Role role) {
        String identifiant =
                role.name().toLowerCase() + "." + UUID.randomUUID().toString().substring(0, 8);
        return utilisateurs.save(Utilisateur.creer(
                IdentifiantConnexion.de(identifiant),
                "Compte fictif " + role,
                role,
                encodeur.encode(MOT_DE_PASSE),
                false,
                horloge.instant()));
    }

    private Utilisateur compteAvecMfa(Role role) {
        return MfaFictive.activer(compte(role).id(), utilisateurs, chiffrement, horloge);
    }

    private static RequestPostProcessor avecCsrf() {
        return requete -> {
            requete.setCookies(new Cookie("XSRF-TOKEN", JETON_CSRF));
            requete.addHeader("X-XSRF-TOKEN", JETON_CSRF);
            return requete;
        };
    }

    private RequestPostProcessor depuisMonIp() {
        return requete -> {
            requete.setRemoteAddr(ip);
            return requete;
        };
    }

    private MvcTestResult connexion(Utilisateur compte) {
        return mvc.post()
                .uri("/api/v1/session")
                .with(avecCsrf())
                .with(depuisMonIp())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"identifiant": "%s", "motDePasse": "%s"}""".formatted(compte.identifiant().valeur(), MOT_DE_PASSE))
                .exchange();
    }

    /** Session après le mot de passe : intermédiaire si la double authentification est active. */
    private MockHttpSession premierFacteur(Utilisateur compte) {
        MvcTestResult resultat = connexion(compte);
        assertThat(resultat).hasStatusOk();
        return (MockHttpSession) resultat.getRequest().getSession(false);
    }

    private MvcTestResult poster(String uri, MockHttpSession session, String corps) {
        return mvc.post()
                .uri(uri)
                .session(session)
                .with(avecCsrf())
                .with(depuisMonIp())
                .contentType(MediaType.APPLICATION_JSON)
                .content(corps)
                .exchange();
    }

    private MvcTestResult secondFacteur(MockHttpSession session, String code) {
        return poster("/api/v1/session/verification-mfa", session, "{\"code\": \"%s\"}".formatted(code));
    }

    private MockHttpSession sessionComplete(Utilisateur compte) {
        MvcTestResult resultat =
                secondFacteur(premierFacteur(compte), MfaFictive.codeFrais(compte.id(), jdbc, horloge));
        assertThat(resultat).hasStatusOk();
        return (MockHttpSession) resultat.getRequest().getSession(false);
    }

    /** Code du pas courant d'un secret enrôlé par l'API, après avoir oublié le dernier pas accepté. */
    private String codeFrais(UUID compte, byte[] secret) {
        jdbc.sql("UPDATE utilisateur SET totp_dernier_pas = NULL WHERE id = ?")
                .param(compte)
                .update();
        return Totp.code(secret, Totp.pas(horloge.instant()));
    }

    private static String texte(MvcTestResult resultat, String chemin) throws Exception {
        return JsonPath.read(resultat.getResponse().getContentAsString(), chemin);
    }

    private static void problemeAvecCode(MvcTestResult resultat, HttpStatus statut, String code) {
        assertThat(resultat)
                .hasStatus(statut)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
                .bodyJson()
                .extractingPath("$.code")
                .isEqualTo(code);
    }

    /** Enrôle le compte par l'API et renvoie le secret et les codes de secours. */
    private record Enrolement(byte[] secret, List<String> codesSecours, MockHttpSession session) {}

    private Enrolement enroler(MockHttpSession session, UUID compte) throws Exception {
        MvcTestResult proposition = poster("/api/v1/mfa/enrolement", session, "");
        assertThat(proposition).hasStatusOk();
        byte[] secret = Base32.decoder(texte(proposition, "$.secret")).orElseThrow();
        MvcTestResult activation =
                poster("/api/v1/mfa/activation", session, "{\"code\": \"%s\"}".formatted(codeFrais(compte, secret)));
        assertThat(activation).hasStatusOk();
        List<String> codes = JsonPath.read(activation.getResponse().getContentAsString(), "$.codesSecours");
        return new Enrolement(
                secret, codes, (MockHttpSession) activation.getRequest().getSession(false));
    }

    private List<String> actionsAuditees(UUID compte) {
        return jdbc.sql("SELECT action FROM entree_audit WHERE ressource_id = ? ORDER BY numero")
                .param(compte)
                .query(String.class)
                .list();
    }

    // Enrôlement imposé par le rôle

    @Test
    void unAdministrateurSansDoubleAuthentificationDoitLActiverAvantTout() throws Exception {
        Utilisateur admin = compte(Role.ADMIN);
        MvcTestResult connexion = connexion(admin);
        assertThat(connexion).hasStatusOk().bodyJson().extractingPath("$.etape").isEqualTo("MFA_A_CONFIGURER");
        MockHttpSession session = (MockHttpSession) connexion.getRequest().getSession(false);

        problemeAvecCode(
                mvc.get().uri("/api/v1/comptes").session(session).exchange(),
                HttpStatus.FORBIDDEN,
                "IDENTITE_MFA_A_CONFIGURER");
        assertThat(mvc.get().uri("/api/v1/mfa").session(session))
                .hasStatusOk()
                .bodyJson()
                .isLenientlyEqualTo("""
                        {"active": false, "obligatoire": true, "codesSecoursRestants": 0}""");

        MvcTestResult proposition = poster("/api/v1/mfa/enrolement", session, "");
        assertThat(proposition).hasStatusOk();
        assertThat(texte(proposition, "$.secret")).matches("([A-Z2-7]{4} ){7}[A-Z2-7]{4}");
        assertThat(texte(proposition, "$.uri"))
                .startsWith("otpauth://totp/DentaFlow%3A" + admin.identifiant().valeur() + "?secret=")
                .contains("&issuer=DentaFlow&algorithm=SHA1&digits=6&period=30");
        assertThat(texte(proposition, "$.qrCode")).startsWith("data:image/svg+xml;base64,");
        byte[] secret = Base32.decoder(texte(proposition, "$.secret")).orElseThrow();

        problemeAvecCode(
                poster("/api/v1/mfa/activation", session, "{\"code\": \"000000\"}"),
                HttpStatus.UNPROCESSABLE_CONTENT,
                "IDENTITE_CODE_MFA_INVALIDE");
        MvcTestResult activation = poster(
                "/api/v1/mfa/activation",
                session,
                "{\"code\": \"%s\"}".formatted(Totp.code(secret, Totp.pas(horloge.instant()))));

        assertThat(activation).hasStatusOk();
        var json = assertThat(activation).bodyJson();
        json.extractingPath("$.session.etape").isEqualTo("COMPLETE");
        json.extractingPath("$.session.utilisateur.mfaActive").isEqualTo(true);
        List<String> codes = JsonPath.read(activation.getResponse().getContentAsString(), "$.codesSecours");
        assertThat(codes).hasSize(10).allMatch(code -> code.matches("[0-9A-Z]{5}-[0-9A-Z]{5}"));
        MockHttpSession renouvelee = (MockHttpSession) activation.getRequest().getSession(false);
        assertThat(mvc.get().uri("/api/v1/comptes").session(renouvelee)).hasStatusOk();
        assertThat(mvc.get().uri("/api/v1/mfa").session(renouvelee))
                .bodyJson()
                .extractingPath("$.codesSecoursRestants")
                .isEqualTo(10);
        assertThat(actionsAuditees(admin.id())).containsExactly("CONNEXION_REUSSIE", "MFA_ACTIVEE");
    }

    @Test
    void leSecretEstChiffreEnBaseEtLesCodesDeSecoursHaches() throws Exception {
        Utilisateur assistant = compte(Role.ASSISTANT);
        Enrolement enrolement = enroler(premierFacteur(assistant), assistant.id());

        byte[] stocke = jdbc.sql("SELECT secret_totp_chiffre FROM utilisateur WHERE id = ?")
                .param(assistant.id())
                .query(byte[].class)
                .single();
        assertThat(stocke).hasSize(1 + 12 + 20 + 16).startsWith((byte) 1);
        assertThat(new String(stocke, java.nio.charset.StandardCharsets.ISO_8859_1))
                .doesNotContain(new String(enrolement.secret(), java.nio.charset.StandardCharsets.ISO_8859_1));
        List<String> empreintes = jdbc.sql("SELECT empreinte FROM code_secours WHERE utilisateur_id = ?")
                .param(assistant.id())
                .query(String.class)
                .list();
        assertThat(empreintes).hasSize(10).allMatch(empreinte -> empreinte.matches("[0-9a-f]{64}"));
        assertThat(empreintes).doesNotContainAnyElementsOf(enrolement.codesSecours());
    }

    @Test
    void lActivationExigeUnSecretProposeEtFermeLesAutresSessions() throws Exception {
        Utilisateur assistant = compte(Role.ASSISTANT);
        MockHttpSession autreAppareil = premierFacteur(assistant);
        MockHttpSession session = premierFacteur(assistant);

        problemeAvecCode(
                poster("/api/v1/mfa/activation", session, "{\"code\": \"123456\"}"),
                HttpStatus.UNPROCESSABLE_CONTENT,
                "IDENTITE_ENROLEMENT_MFA_ABSENT");
        Enrolement enrolement = enroler(session, assistant.id());

        assertThat(mvc.get().uri("/api/v1/session").session(autreAppareil))
                .bodyJson()
                .extractingPath("$.authentifie")
                .isEqualTo(false);
        assertThat(mvc.get().uri("/api/v1/session").session(enrolement.session()))
                .bodyJson()
                .extractingPath("$.authentifie")
                .isEqualTo(true);
        problemeAvecCode(
                poster("/api/v1/mfa/enrolement", enrolement.session(), ""),
                HttpStatus.UNPROCESSABLE_CONTENT,
                "IDENTITE_MFA_DEJA_ACTIVE");
    }

    // Connexion en deux étapes

    @Test
    void leMotDePasseNOuvreQuUneSessionIntermediaireSansDonneeDuCompte() {
        Utilisateur dentiste = compteAvecMfa(Role.DENTISTE);

        MvcTestResult resultat = connexion(dentiste);

        assertThat(resultat).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"authentifie": false, "etape": "MFA_A_VERIFIER", "utilisateur": null}""");
        assertThat(resultat).bodyText().doesNotContain(dentiste.identifiant().valeur());
        MockHttpSession session = (MockHttpSession) resultat.getRequest().getSession(false);
        assertThat(mvc.get().uri("/api/v1/session").session(session)).bodyJson().isLenientlyEqualTo("""
                        {"authentifie": false, "etape": "MFA_A_VERIFIER", "utilisateur": null}""");
        problemeAvecCode(
                mvc.get().uri("/api/v1/inconnue").session(session).exchange(),
                HttpStatus.FORBIDDEN,
                "IDENTITE_MFA_A_VERIFIER");
        problemeAvecCode(
                mvc.get().uri("/api/v1/mfa").session(session).exchange(),
                HttpStatus.FORBIDDEN,
                "IDENTITE_MFA_A_VERIFIER");
        problemeAvecCode(
                mvc.put()
                        .uri("/api/v1/session/mot-de-passe")
                        .session(session)
                        .with(avecCsrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"motDePasseActuel\": \"%s\", \"nouveauMotDePasse\": \"Nouvelle phrase fictive 7\"}"
                                .formatted(MOT_DE_PASSE))
                        .exchange(),
                HttpStatus.FORBIDDEN,
                "IDENTITE_MFA_A_VERIFIER");
    }

    @Test
    void leCodeOuvreLaSessionCompleteAvecUnNouvelIdentifiant() {
        Utilisateur dentiste = compteAvecMfa(Role.DENTISTE);
        MockHttpSession session = premierFacteur(dentiste);
        String avant = session.getId();

        MvcTestResult resultat = mvc.post()
                .uri("/api/v1/session/verification-mfa")
                .session(session)
                .with(requete -> {
                    // Comme un navigateur qui renvoie le cookie de la session intermédiaire.
                    requete.setRequestedSessionId(avant);
                    requete.setRequestedSessionIdValid(true);
                    return requete;
                })
                .with(avecCsrf())
                .with(depuisMonIp())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\": \"%s\"}".formatted(MfaFictive.codeFrais(dentiste.id(), jdbc, horloge)))
                .exchange();

        assertThat(resultat).hasStatusOk();
        var json = assertThat(resultat).bodyJson();
        json.extractingPath("$.authentifie").isEqualTo(true);
        json.extractingPath("$.etape").isEqualTo("COMPLETE");
        json.extractingPath("$.utilisateur.role").isEqualTo("DENTISTE");
        json.extractingPath("$.utilisateur.mfaActive").isEqualTo(true);
        assertThat(resultat.getRequest().getSession(false).getId()).isNotEqualTo(avant);
        assertThat(actionsAuditees(dentiste.id())).containsExactly("PREMIER_FACTEUR_VALIDE", "CONNEXION_REUSSIE");
    }

    @Test
    void leSecondFacteurExigeUneSessionIntermediaire() {
        Utilisateur assistant = compte(Role.ASSISTANT);

        problemeAvecCode(
                secondFacteur(new MockHttpSession(), "123456"), HttpStatus.UNAUTHORIZED, "IDENTITE_NON_AUTHENTIFIE");
        problemeAvecCode(
                secondFacteur(premierFacteur(assistant), "123456"), HttpStatus.FORBIDDEN, "IDENTITE_ACCES_REFUSE");
    }

    @Test
    void unCodeDejaAccepteNEstJamaisRejoue() {
        Utilisateur dentiste = compteAvecMfa(Role.DENTISTE);
        String code = MfaFictive.codeFrais(dentiste.id(), jdbc, horloge);
        assertThat(secondFacteur(premierFacteur(dentiste), code)).hasStatusOk();

        problemeAvecCode(
                secondFacteur(premierFacteur(dentiste), code), HttpStatus.UNAUTHORIZED, "IDENTITE_CODE_MFA_INVALIDE");
    }

    @Test
    void laSessionIntermediaireExpireApresCinqMinutes() {
        Utilisateur dentiste = compteAvecMfa(Role.DENTISTE);
        MockHttpSession session = premierFacteur(dentiste);
        session.setAttribute(
                "dentaflow.identite.debutEtapeMfa",
                horloge.instant().minus(Duration.ofMinutes(5)).minusSeconds(1));

        problemeAvecCode(
                secondFacteur(session, MfaFictive.codeFrais(dentiste.id(), jdbc, horloge)),
                HttpStatus.UNAUTHORIZED,
                "IDENTITE_NON_AUTHENTIFIE");
        assertThat(session.isInvalid()).isTrue();
    }

    @Test
    void cinqCodesFauxVerrouillentLeCompteEtFermentLaSessionIntermediaire() {
        Utilisateur dentiste = compteAvecMfa(Role.DENTISTE);
        MockHttpSession session = premierFacteur(dentiste);
        for (int i = 0; i < 4; i++) {
            problemeAvecCode(secondFacteur(session, "000000"), HttpStatus.UNAUTHORIZED, "IDENTITE_CODE_MFA_INVALIDE");
        }

        problemeAvecCode(secondFacteur(session, "000000"), HttpStatus.UNAUTHORIZED, "IDENTITE_IDENTIFIANTS_INVALIDES");

        assertThat(session.isInvalid()).isTrue();
        assertThat(utilisateurs.findById(dentiste.id()).orElseThrow().estVerrouille(horloge.instant()))
                .isTrue();
        problemeAvecCode(connexion(dentiste), HttpStatus.UNAUTHORIZED, "IDENTITE_IDENTIFIANTS_INVALIDES");
    }

    @Test
    void seReconnecterAvecLeMotDePasseNeRemetPasLesEchecsDeCodeAZero() {
        Utilisateur dentiste = compteAvecMfa(Role.DENTISTE);
        MockHttpSession premiere = premierFacteur(dentiste);
        for (int i = 0; i < 4; i++) {
            secondFacteur(premiere, "000000");
        }

        MockHttpSession seconde = premierFacteur(dentiste);

        problemeAvecCode(secondFacteur(seconde, "000000"), HttpStatus.UNAUTHORIZED, "IDENTITE_IDENTIFIANTS_INVALIDES");
        assertThat(utilisateurs.findById(dentiste.id()).orElseThrow().estVerrouille(horloge.instant()))
                .isTrue();
    }

    @Test
    void unBonCodeRemetLesEchecsAZero() {
        Utilisateur dentiste = compteAvecMfa(Role.DENTISTE);
        MockHttpSession session = premierFacteur(dentiste);
        for (int i = 0; i < 4; i++) {
            secondFacteur(session, "000000");
        }

        assertThat(secondFacteur(session, MfaFictive.codeFrais(dentiste.id(), jdbc, horloge)))
                .hasStatusOk();

        assertThat(utilisateurs.findById(dentiste.id()).orElseThrow().echecsConsecutifs())
                .isZero();
    }

    // Codes de secours

    @Test
    void unCodeDeSecoursRemplaceLeCodeTotpUneSeuleFois() throws Exception {
        Utilisateur assistant = compte(Role.ASSISTANT);
        Enrolement enrolement = enroler(premierFacteur(assistant), assistant.id());
        String code = enrolement.codesSecours().getFirst();
        String saisi = " " + code.toLowerCase().replace("-", " ") + " ";

        MvcTestResult resultat = secondFacteur(premierFacteur(assistant), saisi);

        assertThat(resultat).hasStatusOk().bodyJson().extractingPath("$.etape").isEqualTo("COMPLETE");
        MockHttpSession session = (MockHttpSession) resultat.getRequest().getSession(false);
        assertThat(mvc.get().uri("/api/v1/mfa").session(session))
                .bodyJson()
                .extractingPath("$.codesSecoursRestants")
                .isEqualTo(9);
        problemeAvecCode(
                secondFacteur(premierFacteur(assistant), code), HttpStatus.UNAUTHORIZED, "IDENTITE_CODE_MFA_INVALIDE");
        String motif = jdbc.sql(
                        "SELECT motif FROM entree_audit WHERE ressource_id = ? AND action = 'CONNEXION_REUSSIE' ORDER BY numero DESC LIMIT 1")
                .param(assistant.id())
                .query(String.class)
                .single();
        assertThat(motif).isEqualTo("CODE_SECOURS");
    }

    @Test
    void regenererLesCodesDeSecoursInvalideLesAnciens() throws Exception {
        Utilisateur assistant = compte(Role.ASSISTANT);
        Enrolement enrolement = enroler(premierFacteur(assistant), assistant.id());

        problemeAvecCode(
                poster("/api/v1/mfa/codes-de-secours", enrolement.session(), "{\"code\": \"000000\"}"),
                HttpStatus.UNPROCESSABLE_CONTENT,
                "IDENTITE_CODE_MFA_INVALIDE");
        MvcTestResult regeneration = poster(
                "/api/v1/mfa/codes-de-secours",
                enrolement.session(),
                "{\"code\": \"%s\"}".formatted(codeFrais(assistant.id(), enrolement.secret())));

        assertThat(regeneration).hasStatusOk();
        List<String> nouveaux = JsonPath.read(regeneration.getResponse().getContentAsString(), "$.codesSecours");
        assertThat(nouveaux).hasSize(10).doesNotContainAnyElementsOf(enrolement.codesSecours());
        problemeAvecCode(
                secondFacteur(
                        premierFacteur(assistant), enrolement.codesSecours().getFirst()),
                HttpStatus.UNAUTHORIZED,
                "IDENTITE_CODE_MFA_INVALIDE");
        assertThat(secondFacteur(premierFacteur(assistant), nouveaux.getFirst()))
                .hasStatusOk();
        assertThat(actionsAuditees(assistant.id()))
                .contains("MFA_ACTIVEE", "CODES_SECOURS_REGENERES")
                .filteredOn("CODES_SECOURS_REGENERES"::equals)
                .hasSize(2);
    }

    // Désactivation et réinitialisation

    @Test
    void uneAssistanteDesactiveSaDoubleAuthentificationAvecUnCode() throws Exception {
        Utilisateur assistant = compte(Role.ASSISTANT);
        Enrolement enrolement = enroler(premierFacteur(assistant), assistant.id());

        problemeAvecCode(
                poster("/api/v1/mfa/desactivation", enrolement.session(), "{\"code\": \"000000\"}"),
                HttpStatus.UNPROCESSABLE_CONTENT,
                "IDENTITE_CODE_MFA_INVALIDE");
        MvcTestResult desactivation = poster(
                "/api/v1/mfa/desactivation",
                enrolement.session(),
                "{\"code\": \"%s\"}".formatted(codeFrais(assistant.id(), enrolement.secret())));

        assertThat(desactivation)
                .hasStatusOk()
                .bodyJson()
                .extractingPath("$.utilisateur.mfaActive")
                .isEqualTo(false);
        assertThat(connexion(assistant)).bodyJson().extractingPath("$.etape").isEqualTo("COMPLETE");
        assertThat(jdbc.sql("SELECT count(*) FROM code_secours WHERE utilisateur_id = ?")
                        .param(assistant.id())
                        .query(Long.class)
                        .single())
                .isZero();
    }

    @Test
    void unDentisteNePeutPasDesactiverSaDoubleAuthentification() {
        Utilisateur dentiste = compteAvecMfa(Role.DENTISTE);
        MockHttpSession session = sessionComplete(dentiste);

        problemeAvecCode(
                poster(
                        "/api/v1/mfa/desactivation",
                        session,
                        "{\"code\": \"%s\"}".formatted(MfaFictive.codeFrais(dentiste.id(), jdbc, horloge))),
                HttpStatus.UNPROCESSABLE_CONTENT,
                "IDENTITE_MFA_OBLIGATOIRE");
        assertThat(utilisateurs.findById(dentiste.id()).orElseThrow().mfaActive())
                .isTrue();
    }

    @Test
    void lAdministrateurReinitialiseLaDoubleAuthentificationDUnCompte() {
        Utilisateur admin = compteAvecMfa(Role.ADMIN);
        MockHttpSession sessionAdmin = sessionComplete(admin);
        Utilisateur dentiste = compteAvecMfa(Role.DENTISTE);
        MockHttpSession sessionDentiste = sessionComplete(dentiste);

        assertThat(mvc.post()
                        .uri("/api/v1/comptes/{id}/reinitialisation-mfa", dentiste.id())
                        .session(sessionAdmin)
                        .with(avecCsrf()))
                .hasStatusOk()
                .bodyJson()
                .extractingPath("$.mfaActive")
                .isEqualTo(false);

        problemeAvecCode(
                mvc.get().uri("/api/v1/mfa").session(sessionDentiste).exchange(),
                HttpStatus.UNAUTHORIZED,
                "IDENTITE_NON_AUTHENTIFIE");
        assertThat(connexion(dentiste)).bodyJson().extractingPath("$.etape").isEqualTo("MFA_A_CONFIGURER");
        problemeAvecCode(
                mvc.post()
                        .uri("/api/v1/comptes/{id}/reinitialisation-mfa", admin.id())
                        .session(sessionAdmin)
                        .with(avecCsrf())
                        .exchange(),
                HttpStatus.UNPROCESSABLE_CONTENT,
                "IDENTITE_AUTO_MODIFICATION_INTERDITE");
        assertThat(actionsAuditees(dentiste.id())).contains("MFA_REINITIALISEE");
    }

    @Test
    void laReinitialisationEstReserveeALAdministrateur() {
        Utilisateur dentiste = compteAvecMfa(Role.DENTISTE);
        MockHttpSession session = sessionComplete(dentiste);

        problemeAvecCode(
                mvc.post()
                        .uri("/api/v1/comptes/{id}/reinitialisation-mfa", dentiste.id())
                        .session(session)
                        .with(avecCsrf())
                        .exchange(),
                HttpStatus.FORBIDDEN,
                "IDENTITE_ACCES_REFUSE");
    }

    @Test
    void lesRoutesDeDoubleAuthentificationExigentUneSessionEtLeJetonCsrf() {
        problemeAvecCode(mvc.get().uri("/api/v1/mfa").exchange(), HttpStatus.UNAUTHORIZED, "IDENTITE_NON_AUTHENTIFIE");
        Utilisateur assistant = compte(Role.ASSISTANT);
        MockHttpSession session = premierFacteur(assistant);

        problemeAvecCode(
                mvc.post().uri("/api/v1/mfa/enrolement").session(session).exchange(),
                HttpStatus.FORBIDDEN,
                "IDENTITE_JETON_CSRF_INVALIDE");
    }
}
