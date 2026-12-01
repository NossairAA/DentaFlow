package fr.dentaflow.identite;

import static org.assertj.core.api.Assertions.assertThat;

import fr.dentaflow.identite.domaine.ChiffrementMfa;
import fr.dentaflow.identite.domaine.IdentifiantConnexion;
import fr.dentaflow.identite.domaine.Utilisateur;
import fr.dentaflow.identite.domaine.UtilisateurRepository;
import jakarta.servlet.http.Cookie;
import java.time.Clock;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.context.ApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * Ouvre une vraie session, par le parcours de connexion complet, pour les tests d'intégration des
 * autres modules. Chaque compte est créé à la demande, avec un nom affiché fictif.
 *
 * <p>Le dentiste et l'administrateur passent par la double authentification, imposée par leur rôle.
 */
public final class SessionsFictives {

    private static final String MOT_DE_PASSE = "Phrase de passe fictive 42";
    private static final String JETON_CSRF = UUID.randomUUID().toString();
    private static final AtomicInteger COMPTEUR_IP = new AtomicInteger(1);

    private final MockMvcTester mvc;
    private final UtilisateurRepository utilisateurs;
    private final PasswordEncoder encodeur;
    private final ChiffrementMfa chiffrement;
    private final Clock horloge;
    private final JdbcClient jdbc;
    private final String ip;

    public SessionsFictives(MockMvcTester mvc, ApplicationContext contexte) {
        this.mvc = mvc;
        this.utilisateurs = contexte.getBean(UtilisateurRepository.class);
        this.encodeur = contexte.getBean(PasswordEncoder.class);
        this.chiffrement = contexte.getBean(ChiffrementMfa.class);
        this.horloge = contexte.getBean(Clock.class);
        this.jdbc = contexte.getBean(JdbcClient.class);
        int numero = COMPTEUR_IP.getAndIncrement();
        this.ip = "10.9.%d.%d".formatted(numero / 250, numero % 250);
    }

    /** Jeton CSRF envoyé comme Angular : cookie {@code XSRF-TOKEN} et en-tête {@code X-XSRF-TOKEN}. */
    public static RequestPostProcessor avecCsrf() {
        return requete -> {
            requete.setCookies(new Cookie("XSRF-TOKEN", JETON_CSRF));
            requete.addHeader("X-XSRF-TOKEN", JETON_CSRF);
            return requete;
        };
    }

    /** Session complète d'un nouveau compte du rôle donné. */
    public Connecte ouvrir(Role role) {
        String identifiant =
                role.name().toLowerCase() + "." + UUID.randomUUID().toString().substring(0, 8);
        Utilisateur compte = utilisateurs.save(Utilisateur.creer(
                IdentifiantConnexion.de(identifiant),
                "Compte fictif " + role.name().toLowerCase(),
                role,
                encodeur.encode(MOT_DE_PASSE),
                false,
                horloge.instant()));
        boolean mfa = role.doubleAuthentificationObligatoire();
        if (mfa) {
            MfaFictive.activer(compte.id(), utilisateurs, chiffrement, horloge);
        }
        MvcTestResult premier = mvc.post()
                .uri("/api/v1/session")
                .with(avecCsrf())
                .with(depuisIp())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"identifiant\": \"%s\", \"motDePasse\": \"%s\"}".formatted(identifiant, MOT_DE_PASSE))
                .exchange();
        assertThat(premier).hasStatusOk();
        MockHttpSession session = (MockHttpSession) premier.getRequest().getSession(false);
        if (mfa) {
            MvcTestResult second = mvc.post()
                    .uri("/api/v1/session/verification-mfa")
                    .session(session)
                    .with(avecCsrf())
                    .with(depuisIp())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"code\": \"%s\"}".formatted(MfaFictive.codeFrais(compte.id(), jdbc, horloge)))
                    .exchange();
            assertThat(second).hasStatusOk();
            session = (MockHttpSession) second.getRequest().getSession(false);
        }
        return new Connecte(compte.id(), compte.nomAffiche(), session);
    }

    private RequestPostProcessor depuisIp() {
        return requete -> {
            requete.setRemoteAddr(ip);
            return requete;
        };
    }

    /**
     * Compte connecté.
     *
     * @param id identifiant du compte
     * @param nomAffiche nom affiché, figé dans les entrées d'audit
     * @param session session à joindre aux requêtes
     */
    public record Connecte(UUID id, String nomAffiche, MockHttpSession session) {}
}
