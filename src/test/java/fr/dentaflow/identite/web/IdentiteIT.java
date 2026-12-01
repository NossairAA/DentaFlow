package fr.dentaflow.identite.web;

import static org.assertj.core.api.Assertions.assertThat;

import fr.dentaflow.TestIntegration;
import fr.dentaflow.identite.MfaFictive;
import fr.dentaflow.identite.Role;
import fr.dentaflow.identite.domaine.ChiffrementMfa;
import fr.dentaflow.identite.domaine.IdentifiantConnexion;
import fr.dentaflow.identite.domaine.Utilisateur;
import fr.dentaflow.identite.domaine.UtilisateurRepository;
import jakarta.servlet.http.Cookie;
import java.time.Clock;
import java.time.Duration;
import java.util.Arrays;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * Authentification, session, CSRF, verrouillage, autorisations et gestion des comptes, sur
 * l'application complète et PostgreSQL. Chaque test crée ses propres comptes et utilise sa propre
 * adresse IP, pour rester indépendant des autres.
 */
@AutoConfigureMockMvc
class IdentiteIT extends TestIntegration {

    private static final String MOT_DE_PASSE = "Phrase de passe fictive 42";
    private static final String AUTRE_MOT_DE_PASSE = "Autre phrase fictive 2026";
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

    private final String ip = "10.1.%d.%d".formatted(COMPTEUR_IP.get() / 250, COMPTEUR_IP.getAndIncrement() % 250);

    // Outils

    private Utilisateur compte(Role role, boolean provisoire) {
        String identifiant =
                role.name().toLowerCase() + "." + UUID.randomUUID().toString().substring(0, 8);
        return utilisateurs.save(Utilisateur.creer(
                IdentifiantConnexion.de(identifiant),
                "Compte fictif " + role,
                role,
                encodeur.encode(MOT_DE_PASSE),
                provisoire,
                horloge.instant()));
    }

    /**
     * Jeton CSRF envoyé comme Angular : cookie {@code XSRF-TOKEN} et en-tête {@code X-XSRF-TOKEN}.
     *
     * <p>{@code SecurityMockMvcRequestPostProcessors.csrf()} n'est pas utilisé : il remplace
     * durablement le dépôt de jetons du filtre partagé par le contexte de test, et le cookie
     * {@code XSRF-TOKEN} n'est alors plus jamais déposé.
     */
    private static RequestPostProcessor avecCsrf() {
        return requete -> {
            requete.setCookies(new Cookie("XSRF-TOKEN", JETON_CSRF));
            requete.addHeader("X-XSRF-TOKEN", JETON_CSRF);
            return requete;
        };
    }

    private RequestPostProcessor depuis(String adresse) {
        return requete -> {
            requete.setRemoteAddr(adresse);
            return requete;
        };
    }

    private MvcTestResult connexion(String identifiant, String motDePasse) {
        return mvc.post()
                .uri("/api/v1/session")
                .with(avecCsrf())
                .with(depuis(ip))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"identifiant": "%s", "motDePasse": "%s"}""".formatted(identifiant, motDePasse))
                .exchange();
    }

    /**
     * Session complète. Un administrateur ou un dentiste active d'abord la double authentification,
     * imposée par son rôle, puis donne son code après le mot de passe.
     */
    private MockHttpSession session(Utilisateur compte) {
        boolean mfa = compte.role().doubleAuthentificationObligatoire() && !compte.motDePasseProvisoire();
        if (mfa) {
            MfaFictive.activer(compte.id(), utilisateurs, chiffrement, horloge);
        }
        MvcTestResult resultat = connexion(compte.identifiant().valeur(), MOT_DE_PASSE);
        assertThat(resultat).hasStatusOk();
        MockHttpSession session = (MockHttpSession) resultat.getRequest().getSession(false);
        if (!mfa) {
            return session;
        }
        MvcTestResult second = mvc.post()
                .uri("/api/v1/session/verification-mfa")
                .session(session)
                .with(avecCsrf())
                .with(depuis(ip))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\": \"%s\"}".formatted(MfaFictive.codeFrais(compte.id(), jdbc, horloge)))
                .exchange();
        assertThat(second).hasStatusOk();
        return (MockHttpSession) second.getRequest().getSession(false);
    }

    private static void problemeAvecCode(MvcTestResult resultat, HttpStatus statut, String code) {
        assertThat(resultat)
                .hasStatus(statut)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
                .bodyJson()
                .extractingPath("$.code")
                .isEqualTo(code);
    }

    // Session et CSRF

    @Test
    void uneSessionAnonymeRecoitLeCookieCsrf() throws Exception {
        MvcTestResult resultat = mvc.get().uri("/api/v1/session").exchange();

        assertThat(resultat)
                .hasStatusOk()
                .bodyJson()
                .extractingPath("$.authentifie")
                .isEqualTo(false);
        Cookie xsrf = resultat.getResponse().getCookie("XSRF-TOKEN");
        assertThat(xsrf).isNotNull();
        assertThat(xsrf.isHttpOnly()).isFalse();
        assertThat(xsrf.getSecure()).isTrue();
        assertThat(xsrf.getAttribute("SameSite")).isEqualTo("Lax");
    }

    @Test
    void seConnecteAvecLeJetonCsrfDuCookieCommeAngular() {
        Utilisateur compte = compte(Role.DENTISTE, false);
        Cookie xsrf = mvc.get().uri("/api/v1/session").exchange().getResponse().getCookie("XSRF-TOKEN");

        MvcTestResult resultat = mvc.post()
                .uri("/api/v1/session")
                .with(depuis(ip))
                .cookie(xsrf)
                .header("X-XSRF-TOKEN", xsrf.getValue())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"identifiant": "%s", "motDePasse": "%s"}""".formatted(compte.identifiant().valeur(), MOT_DE_PASSE))
                .exchange();

        assertThat(resultat)
                .hasStatusOk()
                .bodyJson()
                .extractingPath("$.utilisateur.role")
                .isEqualTo("DENTISTE");
        // Le jeton est effacé puis renouvelé dans la même réponse : le navigateur garde le dernier cookie.
        Cookie renouvele = Arrays.stream(resultat.getResponse().getCookies())
                .filter(cookie -> cookie.getName().equals("XSRF-TOKEN"))
                .reduce((premier, second) -> second)
                .orElseThrow();
        assertThat(renouvele.getValue()).isNotBlank().isNotEqualTo(xsrf.getValue());
    }

    @Test
    void refuseUneConnexionSansJetonCsrf() {
        Utilisateur compte = compte(Role.DENTISTE, false);

        MvcTestResult resultat = mvc.post()
                .uri("/api/v1/session")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"identifiant": "%s", "motDePasse": "%s"}""".formatted(compte.identifiant().valeur(), MOT_DE_PASSE))
                .exchange();

        problemeAvecCode(resultat, HttpStatus.FORBIDDEN, "IDENTITE_JETON_CSRF_INVALIDE");
    }

    @Test
    void laConnexionRenvoieLUtilisateurSansDonneeSensible() {
        Utilisateur compte = compte(Role.SECRETAIRE, false);

        MvcTestResult resultat = connexion("  " + compte.identifiant().valeur().toUpperCase() + " ", MOT_DE_PASSE);

        assertThat(resultat).hasStatusOk().bodyText().doesNotContain("argon2").doesNotContain("versionSecurite");
        var json = assertThat(resultat).bodyJson();
        json.extractingPath("$.authentifie").asBoolean().isTrue();
        json.extractingPath("$.utilisateur.identifiant")
                .asString()
                .isEqualTo(compte.identifiant().valeur());
        json.extractingPath("$.utilisateur.nomAffiche").asString().isEqualTo("Compte fictif SECRETAIRE");
        json.extractingPath("$.utilisateur.motDePasseProvisoire").asBoolean().isFalse();
    }

    @Test
    void changeLIdentifiantDeSessionALaConnexion() {
        Utilisateur compte = compte(Role.DENTISTE, false);
        MockHttpSession existante = new MockHttpSession();
        String avant = existante.getId();

        MvcTestResult resultat = mvc.post()
                .uri("/api/v1/session")
                .session(existante)
                .with(requete -> {
                    // Comme un navigateur qui renvoie le cookie d'une session existante.
                    requete.setRequestedSessionId(avant);
                    requete.setRequestedSessionIdValid(true);
                    return requete;
                })
                .with(avecCsrf())
                .with(depuis(ip))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"identifiant": "%s", "motDePasse": "%s"}""".formatted(compte.identifiant().valeur(), MOT_DE_PASSE))
                .exchange();

        assertThat(resultat).hasStatusOk();
        assertThat(resultat.getRequest().getSession(false).getId()).isNotEqualTo(avant);
    }

    @Test
    void laSessionDonneAccesALEtatConnecte() {
        Utilisateur compte = compte(Role.ASSISTANT, false);
        MockHttpSession session = session(compte);

        assertThat(mvc.get().uri("/api/v1/session").session(session))
                .hasStatusOk()
                .bodyJson()
                .extractingPath("$.utilisateur.role")
                .isEqualTo("ASSISTANT");
    }

    @Test
    void laDeconnexionInvalideLaSession() {
        MockHttpSession session = session(compte(Role.DENTISTE, false));

        MvcTestResult resultat = mvc.delete()
                .uri("/api/v1/session")
                .session(session)
                .with(avecCsrf())
                .exchange();

        assertThat(resultat).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(session.isInvalid()).isTrue();
    }

    @Test
    void laDeconnexionExigeLeJetonCsrf() {
        MockHttpSession session = session(compte(Role.DENTISTE, false));

        problemeAvecCode(
                mvc.delete().uri("/api/v1/session").session(session).exchange(),
                HttpStatus.FORBIDDEN,
                "IDENTITE_JETON_CSRF_INVALIDE");
        assertThat(session.isInvalid()).isFalse();
    }

    @Test
    void fermeLaSessionApresSaDureeMaximale() {
        MockHttpSession session = session(compte(Role.DENTISTE, false));
        session.setAttribute(
                "dentaflow.identite.debutSession",
                horloge.instant().minus(Duration.ofHours(10)).minusSeconds(1));

        assertThat(mvc.get().uri("/api/v1/session").session(session))
                .hasStatusOk()
                .bodyJson()
                .extractingPath("$.authentifie")
                .isEqualTo(false);
        assertThat(session.isInvalid()).isTrue();
    }

    // Échecs, verrouillage et limitation

    @Test
    void unMauvaisMotDePasseEtUnCompteInconnuDonnentLaMemeReponse() throws Exception {
        Utilisateur compte = compte(Role.DENTISTE, false);

        MvcTestResult mauvais = connexion(compte.identifiant().valeur(), "Mauvaise phrase fictive");
        MvcTestResult inconnu = connexion("inconnu.fictif", MOT_DE_PASSE);
        MvcTestResult invalide = connexion("x", MOT_DE_PASSE);

        problemeAvecCode(mauvais, HttpStatus.UNAUTHORIZED, "IDENTITE_IDENTIFIANTS_INVALIDES");
        assertThat(mauvais.getResponse().getContentAsString())
                .isEqualTo(inconnu.getResponse().getContentAsString())
                .isEqualTo(invalide.getResponse().getContentAsString());
    }

    @Test
    void verrouilleLeCompteApresCinqEchecsMemeAvecLeBonMotDePasse() {
        Utilisateur compte = compte(Role.DENTISTE, false);
        for (int i = 0; i < 5; i++) {
            assertThat(connexion(compte.identifiant().valeur(), "Mauvaise phrase fictive"))
                    .hasStatus(HttpStatus.UNAUTHORIZED);
        }

        problemeAvecCode(
                connexion(compte.identifiant().valeur(), MOT_DE_PASSE),
                HttpStatus.UNAUTHORIZED,
                "IDENTITE_IDENTIFIANTS_INVALIDES");
        assertThat(utilisateurs.findById(compte.id()).orElseThrow().estVerrouille(horloge.instant()))
                .isTrue();
    }

    @Test
    void unCompteDesactiveNePeutPasSeConnecter() {
        Utilisateur compte = compte(Role.DENTISTE, false);
        compte.desactiver(UUID.randomUUID(), horloge.instant());
        utilisateurs.save(compte);

        problemeAvecCode(
                connexion(compte.identifiant().valeur(), MOT_DE_PASSE),
                HttpStatus.UNAUTHORIZED,
                "IDENTITE_IDENTIFIANTS_INVALIDES");
    }

    @Test
    void limiteLesEchecsParAdresseIp() {
        for (int i = 0; i < 30; i++) {
            assertThat(connexion("inconnu" + i + ".fictif", MOT_DE_PASSE)).hasStatus(HttpStatus.UNAUTHORIZED);
        }
        Utilisateur compte = compte(Role.DENTISTE, false);

        MvcTestResult resultat = connexion(compte.identifiant().valeur(), MOT_DE_PASSE);

        problemeAvecCode(resultat, HttpStatus.TOO_MANY_REQUESTS, "IDENTITE_TROP_DE_TENTATIVES");
        // Nombre entier de secondes, de 1 à 900 (fenêtre de 15 minutes), vérifié sans conversion.
        assertThat(resultat.getResponse().getHeader(HttpHeaders.RETRY_AFTER)).matches("[1-9]\\d?|[1-8]\\d\\d|900");
    }

    @Test
    void stockeUneEmpreinteArgon2idEtJamaisLeMotDePasse() {
        Utilisateur compte = compte(Role.DENTISTE, false);

        String empreinte = jdbc.sql("select empreinte_mot_de_passe from utilisateur where id = ?")
                .param(compte.id())
                .query(String.class)
                .single();

        assertThat(empreinte)
                .startsWith("{argon2}$argon2id$v=19$m=19456,t=2,p=1$")
                .doesNotContain(MOT_DE_PASSE);
    }

    // Autorisations

    @Test
    void uneRouteDApiExigeUneSession() {
        problemeAvecCode(
                mvc.get().uri("/api/v1/comptes").exchange(), HttpStatus.UNAUTHORIZED, "IDENTITE_NON_AUTHENTIFIE");
        problemeAvecCode(
                mvc.get().uri("/api/v1/inconnue").exchange(), HttpStatus.UNAUTHORIZED, "IDENTITE_NON_AUTHENTIFIE");
    }

    @Test
    void laGestionDesComptesEstReserveeALAdministrateur() {
        MockHttpSession dentiste = session(compte(Role.DENTISTE, false));

        problemeAvecCode(
                mvc.get().uri("/api/v1/comptes").session(dentiste).exchange(),
                HttpStatus.FORBIDDEN,
                "IDENTITE_ACCES_REFUSE");
    }

    @Test
    void unMotDePasseProvisoireBloqueToutJusquAuChangement() {
        Utilisateur compte = compte(Role.SECRETAIRE, true);
        MockHttpSession session = session(compte);

        assertThat(mvc.get().uri("/api/v1/session").session(session))
                .bodyJson()
                .extractingPath("$.utilisateur.motDePasseProvisoire")
                .isEqualTo(true);
        problemeAvecCode(
                mvc.get().uri("/api/v1/inconnue").session(session).exchange(),
                HttpStatus.FORBIDDEN,
                "IDENTITE_MOT_DE_PASSE_A_CHANGER");

        MvcTestResult changement = mvc.put()
                .uri("/api/v1/session/mot-de-passe")
                .session(session)
                .with(avecCsrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"motDePasseActuel": "%s", "nouveauMotDePasse": "%s"}""".formatted(MOT_DE_PASSE, AUTRE_MOT_DE_PASSE))
                .exchange();

        assertThat(changement)
                .hasStatusOk()
                .bodyJson()
                .extractingPath("$.utilisateur.motDePasseProvisoire")
                .isEqualTo(false);
        MockHttpSession renouvelee = (MockHttpSession) changement.getRequest().getSession(false);
        problemeAvecCode(
                mvc.get().uri("/api/v1/inconnue").session(renouvelee).exchange(),
                HttpStatus.NOT_FOUND,
                "RESSOURCE_INTROUVABLE");
    }

    @Test
    void changerSonMotDePasseVerifieLActuelEtLaPolitique() {
        MockHttpSession session = session(compte(Role.DENTISTE, false));

        problemeAvecCode(
                changerMotDePasse(session, "Mauvaise phrase fictive", AUTRE_MOT_DE_PASSE),
                HttpStatus.UNPROCESSABLE_CONTENT,
                "IDENTITE_MOT_DE_PASSE_ACTUEL_INCORRECT");
        problemeAvecCode(
                changerMotDePasse(session, MOT_DE_PASSE, MOT_DE_PASSE),
                HttpStatus.UNPROCESSABLE_CONTENT,
                "IDENTITE_MOT_DE_PASSE_INCHANGE");
        problemeAvecCode(
                changerMotDePasse(session, MOT_DE_PASSE, "Motdepasse123!"),
                HttpStatus.UNPROCESSABLE_CONTENT,
                "IDENTITE_MOT_DE_PASSE_COURANT");
    }

    private MvcTestResult changerMotDePasse(MockHttpSession session, String actuel, String nouveau) {
        return mvc.put()
                .uri("/api/v1/session/mot-de-passe")
                .session(session)
                .with(avecCsrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"motDePasseActuel": "%s", "nouveauMotDePasse": "%s"}""".formatted(actuel, nouveau))
                .exchange();
    }

    // Gestion des comptes par l'administrateur

    @Test
    void lAdministrateurCreeUnCompteAvecUnMotDePasseProvisoire() {
        MockHttpSession admin = session(compte(Role.ADMIN, false));
        String identifiant = "nouveau." + UUID.randomUUID().toString().substring(0, 8);

        MvcTestResult creation = mvc.post()
                .uri("/api/v1/comptes")
                .session(admin)
                .with(avecCsrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"identifiant": "%s", "nomAffiche": "Nouveau Fictif", "role": "ASSISTANT",
                         "motDePasseProvisoire": "%s"}""".formatted(identifiant, MOT_DE_PASSE))
                .exchange();

        var json = assertThat(creation).hasStatus(HttpStatus.CREATED).bodyJson();
        json.extractingPath("$.motDePasseProvisoire").asBoolean().isTrue();
        json.extractingPath("$.actif").asBoolean().isTrue();
        json.extractingPath("$.role").asString().isEqualTo("ASSISTANT");
        assertThat(creation.getResponse().getHeader(HttpHeaders.LOCATION)).startsWith("/api/v1/comptes/");
        assertThat(connexion(identifiant, MOT_DE_PASSE))
                .bodyJson()
                .extractingPath("$.utilisateur.motDePasseProvisoire")
                .isEqualTo(true);
    }

    @Test
    void refuseUnIdentifiantDejaUtiliseEtUnMotDePasseFaible() {
        MockHttpSession admin = session(compte(Role.ADMIN, false));
        Utilisateur existant = compte(Role.DENTISTE, false);

        problemeAvecCode(
                creerCompte(admin, existant.identifiant().valeur(), MOT_DE_PASSE),
                HttpStatus.CONFLICT,
                "IDENTITE_IDENTIFIANT_DEJA_UTILISE");
        problemeAvecCode(
                creerCompte(admin, "faible." + UUID.randomUUID().toString().substring(0, 8), "Azerty123456"),
                HttpStatus.UNPROCESSABLE_CONTENT,
                "IDENTITE_MOT_DE_PASSE_COURANT");
    }

    @Test
    void valideLesEntreesDeLaGestionDesComptes() {
        MockHttpSession admin = session(compte(Role.ADMIN, false));

        problemeAvecCode(
                mvc.get().uri("/api/v1/comptes?taille=1000").session(admin).exchange(),
                HttpStatus.BAD_REQUEST,
                "REQUETE_INVALIDE");
        problemeAvecCode(
                mvc.post()
                        .uri("/api/v1/comptes")
                        .session(admin)
                        .with(avecCsrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifiant\": \"abc.def\", \"role\": \"ROI\"}")
                        .exchange(),
                HttpStatus.BAD_REQUEST,
                "REQUETE_INVALIDE");
        problemeAvecCode(
                mvc.post()
                        .uri("/api/v1/comptes/" + UUID.randomUUID() + "/desactivation")
                        .session(admin)
                        .with(avecCsrf())
                        .exchange(),
                HttpStatus.NOT_FOUND,
                "IDENTITE_COMPTE_INTROUVABLE");
    }

    private MvcTestResult creerCompte(MockHttpSession admin, String identifiant, String motDePasse) {
        return mvc.post()
                .uri("/api/v1/comptes")
                .session(admin)
                .with(avecCsrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"identifiant": "%s", "nomAffiche": "Fictif", "role": "DENTISTE",
                         "motDePasseProvisoire": "%s"}""".formatted(identifiant, motDePasse))
                .exchange();
    }

    @Test
    void lAdministrateurListeLesComptesSansEmpreinte() {
        Utilisateur admin = compte(Role.ADMIN, false);

        MvcTestResult liste = mvc.get()
                .uri("/api/v1/comptes?taille=100")
                .session(session(admin))
                .exchange();

        assertThat(liste)
                .hasStatusOk()
                .bodyText()
                .doesNotContain("argon2")
                .contains(admin.identifiant().valeur());
        assertThat(liste).bodyJson().extractingPath("$.taille").isEqualTo(100);
    }

    @Test
    void lAdministrateurNeModifiePasSonPropreCompte() {
        Utilisateur admin = compte(Role.ADMIN, false);
        MockHttpSession session = session(admin);

        problemeAvecCode(
                mvc.put()
                        .uri("/api/v1/comptes/" + admin.id() + "/role")
                        .session(session)
                        .with(avecCsrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\": \"DENTISTE\"}")
                        .exchange(),
                HttpStatus.UNPROCESSABLE_CONTENT,
                "IDENTITE_AUTO_MODIFICATION_INTERDITE");
        problemeAvecCode(
                mvc.post()
                        .uri("/api/v1/comptes/" + admin.id() + "/desactivation")
                        .session(session)
                        .with(avecCsrf())
                        .exchange(),
                HttpStatus.UNPROCESSABLE_CONTENT,
                "IDENTITE_AUTO_MODIFICATION_INTERDITE");
    }

    @Test
    void desactiverUnCompteFermeSesSessionsOuvertes() {
        MockHttpSession admin = session(compte(Role.ADMIN, false));
        Utilisateur dentiste = compte(Role.DENTISTE, false);
        MockHttpSession sessionDentiste = session(dentiste);

        assertThat(mvc.post()
                        .uri("/api/v1/comptes/" + dentiste.id() + "/desactivation")
                        .session(admin)
                        .with(avecCsrf()))
                .hasStatusOk()
                .bodyJson()
                .extractingPath("$.actif")
                .isEqualTo(false);

        problemeAvecCode(
                mvc.get().uri("/api/v1/inconnue").session(sessionDentiste).exchange(),
                HttpStatus.UNAUTHORIZED,
                "IDENTITE_NON_AUTHENTIFIE");
        assertThat(sessionDentiste.isInvalid()).isTrue();
    }

    @Test
    void changerLeRoleFermeLesSessionsOuvertes() {
        MockHttpSession admin = session(compte(Role.ADMIN, false));
        Utilisateur assistant = compte(Role.ASSISTANT, false);
        MockHttpSession sessionAssistant = session(assistant);

        assertThat(mvc.put()
                        .uri("/api/v1/comptes/" + assistant.id() + "/role")
                        .session(admin)
                        .with(avecCsrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\": \"SECRETAIRE\"}"))
                .hasStatusOk()
                .bodyJson()
                .extractingPath("$.role")
                .isEqualTo("SECRETAIRE");

        assertThat(mvc.get().uri("/api/v1/session").session(sessionAssistant))
                .bodyJson()
                .extractingPath("$.authentifie")
                .isEqualTo(false);
    }

    @Test
    void lAdministrateurDeverrouilleEtReinitialiseUnCompte() {
        MockHttpSession admin = session(compte(Role.ADMIN, false));
        Utilisateur compte = compte(Role.DENTISTE, false);
        for (int i = 0; i < 5; i++) {
            connexion(compte.identifiant().valeur(), "Mauvaise phrase fictive");
        }

        assertThat(mvc.post()
                        .uri("/api/v1/comptes/" + compte.id() + "/deverrouillage")
                        .session(admin)
                        .with(avecCsrf()))
                .hasStatusOk()
                .bodyJson()
                .extractingPath("$.verrouille")
                .isEqualTo(false);
        assertThat(mvc.put()
                        .uri("/api/v1/comptes/" + compte.id() + "/mot-de-passe-provisoire")
                        .session(admin)
                        .with(avecCsrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"motDePasseProvisoire\": \"%s\"}".formatted(AUTRE_MOT_DE_PASSE)))
                .hasStatusOk()
                .bodyJson()
                .extractingPath("$.motDePasseProvisoire")
                .isEqualTo(true);

        assertThat(connexion(compte.identifiant().valeur(), AUTRE_MOT_DE_PASSE))
                .hasStatusOk()
                .bodyJson()
                .extractingPath("$.utilisateur.motDePasseProvisoire")
                .isEqualTo(true);
    }

    // En-têtes de sécurité

    @Test
    void ajouteLesEnTetesDeDurcissement() {
        MvcTestResult resultat = mvc.get().uri("/").exchange();

        assertThat(resultat.getResponse().getHeader("Content-Security-Policy"))
                .contains("script-src 'self'", "style-src 'self'", "frame-ancestors 'none'", "object-src 'none'")
                .doesNotContain("unsafe-inline", "unsafe-eval");
        assertThat(resultat.getResponse().getHeader("X-Frame-Options")).isEqualTo("DENY");
        assertThat(resultat.getResponse().getHeader("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(resultat.getResponse().getHeader("Referrer-Policy")).isEqualTo("same-origin");
        assertThat(resultat.getResponse().getHeader("Permissions-Policy")).contains("camera=()", "geolocation=()");
        assertThat(resultat.getResponse().getHeader("Cross-Origin-Opener-Policy"))
                .isEqualTo("same-origin");
    }

    @Test
    void ajouteHstsSurHttps() {
        MvcTestResult resultat = mvc.get().uri("https://localhost/").exchange();

        assertThat(resultat.getResponse().getHeader("Strict-Transport-Security"))
                .isEqualTo("max-age=31536000 ; includeSubDomains");
    }

    @Test
    void refuseLesMethodesDEcritureHorsDeLApi() {
        assertThat(mvc.post().uri("/").with(avecCsrf()).exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
    }
}
