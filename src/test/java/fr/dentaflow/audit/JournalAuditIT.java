package fr.dentaflow.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.dentaflow.ConteneurPostgres;
import fr.dentaflow.TestIntegration;
import fr.dentaflow.identite.MfaFictive;
import fr.dentaflow.identite.Role;
import fr.dentaflow.identite.domaine.ChiffrementMfa;
import fr.dentaflow.identite.domaine.IdentifiantConnexion;
import fr.dentaflow.identite.domaine.Utilisateur;
import fr.dentaflow.identite.domaine.UtilisateurRepository;
import jakarta.servlet.http.Cookie;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.IllegalTransactionStateException;

/**
 * Journal d'audit sur l'application complète et PostgreSQL : événements de connexion et actions de
 * l'administrateur, ajout seul garanti par la base, chaînage vérifié, consultation réservée à
 * l'administrateur (ADR-0005). Chaque test crée ses comptes et utilise sa propre adresse IP.
 */
@AutoConfigureMockMvc
class JournalAuditIT extends TestIntegration {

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

    @Autowired
    JournalAudit journal;

    private final String ip = "10.2.%d.%d".formatted(COMPTEUR_IP.get() / 250, COMPTEUR_IP.getAndIncrement() % 250);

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

    private MvcTestResult connexion(String identifiant, String motDePasse) {
        return mvc.post()
                .uri("/api/v1/session")
                .with(avecCsrf())
                .with(depuisMonIp())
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
                .with(depuisMonIp())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\": \"%s\"}".formatted(MfaFictive.codeFrais(compte.id(), jdbc, horloge)))
                .exchange();
        assertThat(second).hasStatusOk();
        return (MockHttpSession) second.getRequest().getSession(false);
    }

    /** Entrées visant une ressource, dans l'ordre de la chaîne. */
    private List<Map<String, Object>> entreesSur(UUID ressource) {
        return jdbc.sql("""
                        select action, resultat, motif, utilisateur_id, nom_affiche, role, type_ressource, adresse_ip
                        from entree_audit where ressource_id = :ressource order by numero""").param("ressource", ressource).query().listOfRows();
    }

    private long nombreDEntrees() {
        return jdbc.sql("select count(*) from entree_audit").query(Long.class).single();
    }

    // Événements de connexion

    @Test
    void journaliseLEchecLaConnexionEtLaDeconnexion() {
        Utilisateur dentiste = compte(Role.DENTISTE);
        assertThat(connexion(dentiste.identifiant().valeur(), "Mauvaise phrase fictive"))
                .hasStatus(HttpStatus.UNAUTHORIZED);
        MockHttpSession session = session(dentiste);
        assertThat(mvc.delete()
                        .uri("/api/v1/session")
                        .session(session)
                        .with(avecCsrf())
                        .with(depuisMonIp())
                        .exchange())
                .hasStatus(HttpStatus.NO_CONTENT);

        List<Map<String, Object>> entrees = entreesSur(dentiste.id());

        assertThat(entrees)
                .extracting(e -> e.get("action"), e -> e.get("resultat"), e -> e.get("motif"))
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("CONNEXION_ECHOUEE", "ECHEC", "MOT_DE_PASSE_INCORRECT"),
                        org.assertj.core.groups.Tuple.tuple("PREMIER_FACTEUR_VALIDE", "SUCCES", null),
                        org.assertj.core.groups.Tuple.tuple("CONNEXION_REUSSIE", "SUCCES", "TOTP"),
                        org.assertj.core.groups.Tuple.tuple("DECONNEXION", "SUCCES", null));
        assertThat(entrees).allSatisfy(e -> {
            assertThat(e).containsEntry("adresse_ip", ip).containsEntry("type_ressource", "COMPTE");
        });
        assertThat(entrees.getFirst()).containsEntry("utilisateur_id", null).containsEntry("nom_affiche", null);
        assertThat(entrees.get(1))
                .containsEntry("utilisateur_id", dentiste.id())
                .containsEntry("nom_affiche", "Compte fictif DENTISTE")
                .containsEntry("role", "DENTISTE");
    }

    @Test
    void journaliseUnCompteInconnuSansActeurNiRessource() {
        assertThat(connexion("inconnu.fictif", MOT_DE_PASSE)).hasStatus(HttpStatus.UNAUTHORIZED);

        assertThat(jdbc.sql("""
                        select action, motif, utilisateur_id, ressource_id from entree_audit
                        where adresse_ip = :ip order by numero""").param("ip", ip).query().listOfRows())
                .singleElement()
                .satisfies(e -> assertThat(e)
                        .containsEntry("action", "CONNEXION_ECHOUEE")
                        .containsEntry("motif", "COMPTE_INCONNU")
                        .containsEntry("utilisateur_id", null)
                        .containsEntry("ressource_id", null));
    }

    @Test
    void journaliseLeVerrouillagePuisLesTentativesSurUnCompteVerrouille() {
        Utilisateur assistant = compte(Role.ASSISTANT);
        for (int i = 0; i < Utilisateur.ECHECS_AVANT_VERROUILLAGE; i++) {
            connexion(assistant.identifiant().valeur(), "Mauvaise phrase fictive");
        }
        connexion(assistant.identifiant().valeur(), MOT_DE_PASSE);

        assertThat(entreesSur(assistant.id()))
                .extracting(e -> e.get("action") + ":" + e.get("motif"))
                .containsExactly(
                        "CONNEXION_ECHOUEE:MOT_DE_PASSE_INCORRECT",
                        "CONNEXION_ECHOUEE:MOT_DE_PASSE_INCORRECT",
                        "CONNEXION_ECHOUEE:MOT_DE_PASSE_INCORRECT",
                        "CONNEXION_ECHOUEE:MOT_DE_PASSE_INCORRECT",
                        "CONNEXION_ECHOUEE:MOT_DE_PASSE_INCORRECT",
                        "COMPTE_VERROUILLE:null",
                        "CONNEXION_ECHOUEE:COMPTE_VERROUILLE");
    }

    @Test
    void journaliseLeChangementDeMotDePasseMemeRefuse() {
        Utilisateur secretaire = compte(Role.SECRETAIRE);
        MockHttpSession session = session(secretaire);

        for (String actuel : List.of("Mauvaise phrase fictive", MOT_DE_PASSE)) {
            mvc.put()
                    .uri("/api/v1/session/mot-de-passe")
                    .session(session)
                    .with(avecCsrf())
                    .with(depuisMonIp())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                            {"motDePasseActuel": "%s", "nouveauMotDePasse": "Nouvelle phrase fictive 7"}""".formatted(actuel))
                    .exchange();
        }

        assertThat(entreesSur(secretaire.id()))
                .extracting(e -> e.get("action") + ":" + e.get("resultat") + ":" + e.get("motif"))
                .containsExactly(
                        "CONNEXION_REUSSIE:SUCCES:null",
                        "MOT_DE_PASSE_CHANGE:ECHEC:MOT_DE_PASSE_ACTUEL_INCORRECT",
                        "MOT_DE_PASSE_CHANGE:SUCCES:null");
    }

    // Actions de l'administrateur

    @Test
    void journaliseLesActionsDeLAdministrateurAvecSonIdentite() {
        Utilisateur admin = compte(Role.ADMIN);
        MockHttpSession session = session(admin);
        String identifiant = "cree." + UUID.randomUUID().toString().substring(0, 8);

        MvcTestResult creation = mvc.post()
                .uri("/api/v1/comptes")
                .session(session)
                .with(avecCsrf())
                .with(depuisMonIp())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"identifiant": "%s", "nomAffiche": "Fictif", "role": "DENTISTE",
                         "motDePasseProvisoire": "%s"}""".formatted(identifiant, MOT_DE_PASSE))
                .exchange();
        assertThat(creation).hasStatus(HttpStatus.CREATED);
        UUID cree = utilisateurs.findByIdentifiant(identifiant).orElseThrow().id();
        mvc.put()
                .uri("/api/v1/comptes/{id}/role", cree)
                .session(session)
                .with(avecCsrf())
                .with(depuisMonIp())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"role\": \"ASSISTANT\"}")
                .exchange();
        mvc.post()
                .uri("/api/v1/comptes/{id}/desactivation", cree)
                .session(session)
                .with(avecCsrf())
                .with(depuisMonIp())
                .exchange();

        List<Map<String, Object>> entrees = entreesSur(cree);
        assertThat(entrees)
                .extracting(e -> e.get("action"))
                .containsExactly("COMPTE_CREE", "ROLE_CHANGE", "COMPTE_DESACTIVE");
        assertThat(entrees)
                .allSatisfy(e -> assertThat(e)
                        .containsEntry("utilisateur_id", admin.id())
                        .containsEntry("role", "ADMIN")
                        .containsEntry("resultat", "SUCCES")
                        .containsEntry("adresse_ip", ip));
    }

    @Test
    void uneActionRefuseeNeLaissePasDEntree() {
        Utilisateur admin = compte(Role.ADMIN);
        MockHttpSession session = session(admin);

        assertThat(mvc.post()
                        .uri("/api/v1/comptes/{id}/desactivation", admin.id())
                        .session(session)
                        .with(avecCsrf())
                        .exchange())
                .hasStatus(HttpStatus.UNPROCESSABLE_CONTENT);

        assertThat(entreesSur(admin.id()))
                .extracting(e -> e.get("action"))
                .containsExactly("PREMIER_FACTEUR_VALIDE", "CONNEXION_REUSSIE");
    }

    // Consultation et vérification

    @Test
    void laConsultationEstReserveeALAdministrateur() {
        assertThat(mvc.get().uri("/api/v1/audit/entrees").exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
        for (Role role : List.of(Role.DENTISTE, Role.ASSISTANT, Role.SECRETAIRE)) {
            MockHttpSession session = session(compte(role));
            assertThat(mvc.get().uri("/api/v1/audit/entrees").session(session).exchange())
                    .hasStatus(HttpStatus.FORBIDDEN);
            assertThat(mvc.get()
                            .uri("/api/v1/audit/verification")
                            .session(session)
                            .exchange())
                    .hasStatus(HttpStatus.FORBIDDEN);
        }
    }

    @Test
    void lAdministrateurConsulteLeJournalDuPlusRecentAuPlusAncien() {
        Utilisateur admin = compte(Role.ADMIN);
        MockHttpSession session = session(admin);

        MvcTestResult resultat = mvc.get()
                .uri("/api/v1/audit/entrees?page=0&taille=2")
                .session(session)
                .exchange();

        assertThat(resultat).hasStatusOk();
        assertThat(resultat).bodyJson().extractingPath("$.taille").isEqualTo(2);
        assertThat(resultat).bodyJson().extractingPath("$.elements.length()").isEqualTo(2);
        assertThat(resultat).bodyJson().extractingPath("$.elements[0].action").isEqualTo("CONNEXION_REUSSIE");
        assertThat(resultat)
                .bodyJson()
                .extractingPath("$.elements[0].utilisateurId")
                .isEqualTo(admin.id().toString());
        assertThat(resultat)
                .bodyJson()
                .extractingPath("$.elements[0].empreinte")
                .asString()
                .hasSize(64);
        assertThat(mvc.get()
                        .uri("/api/v1/audit/entrees?taille=201")
                        .session(session)
                        .exchange())
                .hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void laChaineEstIntegreApresDesEcrituresSimultanees() throws Exception {
        long avant = nombreDEntrees();
        try (ExecutorService executeur = Executors.newFixedThreadPool(8)) {
            List<Future<?>> taches = IntStream.range(0, 80)
                    .<Future<?>>mapToObj(i -> executeur.submit(() -> journal.enregistrer(
                            EvenementAudit.succes("TEST_CONCURRENCE").depuis("10.9.9." + (i % 250)))))
                    .toList();
            for (Future<?> tache : taches) {
                tache.get();
            }
        }

        assertThat(nombreDEntrees()).isEqualTo(avant + 80);
        assertThat(jdbc.sql("select max(numero) from entree_audit")
                        .query(Long.class)
                        .single())
                .isEqualTo(nombreDEntrees());
        MockHttpSession admin = session(compte(Role.ADMIN));
        MvcTestResult verification =
                mvc.get().uri("/api/v1/audit/verification").session(admin).exchange();
        assertThat(verification).hasStatusOk();
        assertThat(verification).bodyJson().extractingPath("$.integre").isEqualTo(true);
        assertThat(verification).bodyJson().extractingPath("$.numeroEnDefaut").isNull();
    }

    @Test
    void laVerificationDetecteUneAlterationFaiteDirectementEnBase() throws SQLException {
        MockHttpSession admin = session(compte(Role.ADMIN));
        long numero = jdbc.sql("select max(numero) from entree_audit where action = 'CONNEXION_REUSSIE'")
                .query(Long.class)
                .single();
        String origine = jdbc.sql("select action from entree_audit where numero = :n")
                .param("n", numero)
                .query(String.class)
                .single();

        try (Connection proprietaire = ConteneurPostgres.connexionProprietaire()) {
            modifierSansDeclencheur(proprietaire, numero, "CONNEXION_ECHOUEE");
            try {
                MvcTestResult verification = mvc.get()
                        .uri("/api/v1/audit/verification")
                        .session(admin)
                        .exchange();
                assertThat(verification).hasStatusOk();
                assertThat(verification).bodyJson().extractingPath("$.integre").isEqualTo(false);
                assertThat(verification).bodyJson().extractingPath("$.anomalie").isEqualTo("CONTENU_ALTERE");
                assertThat(verification)
                        .bodyJson()
                        .extractingPath("$.numeroEnDefaut")
                        .asNumber()
                        .isEqualTo((int) numero);
            } finally {
                modifierSansDeclencheur(proprietaire, numero, origine);
            }
        }
        assertThat(mvc.get().uri("/api/v1/audit/verification").session(admin).exchange())
                .bodyJson()
                .extractingPath("$.integre")
                .isEqualTo(true);
    }

    /** Simule un administrateur de base qui retire le déclencheur pour modifier une entrée. */
    private static void modifierSansDeclencheur(Connection proprietaire, long numero, String action)
            throws SQLException {
        try (Statement sql = proprietaire.createStatement()) {
            sql.execute("alter table dentaflow.entree_audit disable trigger entree_audit_ajout_seul");
            sql.execute("update dentaflow.entree_audit set action = '%s' where numero = %d".formatted(action, numero));
            sql.execute("alter table dentaflow.entree_audit enable trigger entree_audit_ajout_seul");
        }
    }

    // Garanties de la base

    @Test
    void leRoleApplicatifNePeutNiModifierNiSupprimerUneEntree() {
        journal.enregistrer(EvenementAudit.succes("TEST_DROITS").depuis(ip));

        for (String requete : List.of(
                "update entree_audit set action = 'ALTERE' where adresse_ip = '" + ip + "'",
                "delete from entree_audit where adresse_ip = '" + ip + "'",
                "truncate entree_audit")) {
            assertThatThrownBy(() -> jdbc.sql(requete).update())
                    .isInstanceOf(DataAccessException.class)
                    .rootCause()
                    .hasMessageContaining("permission denied for table entree_audit");
        }
        assertThat(jdbc.sql("select has_table_privilege(current_user, 'dentaflow.entree_audit', 'INSERT')")
                        .query(Boolean.class)
                        .single())
                .isTrue();
    }

    @Test
    void leDeclencheurRefuseLaModificationMemeAuProprietaire() throws SQLException {
        journal.enregistrer(EvenementAudit.succes("TEST_DROITS").depuis(ip));

        try (Connection proprietaire = ConteneurPostgres.connexionProprietaire();
                Statement sql = proprietaire.createStatement()) {
            for (String requete : List.of(
                    "update dentaflow.entree_audit set action = 'ALTERE' where adresse_ip = '" + ip + "'",
                    "delete from dentaflow.entree_audit where adresse_ip = '" + ip + "'",
                    "truncate dentaflow.entree_audit")) {
                assertThatThrownBy(() -> sql.execute(requete))
                        .isInstanceOf(SQLException.class)
                        .hasMessageContaining("Le journal d'audit est en ajout seul");
            }
        }
        assertThat(jdbc.sql("select count(*) from entree_audit where adresse_ip = :ip")
                        .param("ip", ip)
                        .query(Long.class)
                        .single())
                .isEqualTo(1);
    }

    @Test
    void uneModificationExigeUneTransactionEnCours() {
        EvenementAudit evenement = EvenementAudit.succes("TEST_TRANSACTION");

        assertThatThrownBy(() -> journal.enregistrerDansLaTransaction(evenement))
                .isInstanceOf(IllegalTransactionStateException.class);
    }
}
