package fr.dentaflow.identite.infrastructure;

import fr.dentaflow.audit.JournalAudit;
import fr.dentaflow.identite.Role;
import fr.dentaflow.identite.domaine.ChiffrementMfa;
import fr.dentaflow.identite.domaine.LimiteurTentatives;
import fr.dentaflow.identite.domaine.PolitiqueMotDePasse;
import fr.dentaflow.identite.domaine.UtilisateurRepository;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.DelegatingPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy;
import org.springframework.security.web.authentication.session.CompositeSessionAuthenticationStrategy;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfAuthenticationStrategy;
import org.springframework.security.web.header.writers.CrossOriginOpenerPolicyHeaderWriter.CrossOriginOpenerPolicy;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import tools.jackson.databind.json.JsonMapper;

/**
 * Configuration Spring Security de toute l'application (ADR-0009).
 *
 * <p>Session côté serveur et cookie {@code HttpOnly}, jeton CSRF dans le cookie {@code XSRF-TOKEN}
 * lu par Angular, refus par défaut, en-têtes de durcissement et CSP stricte. La connexion passe par
 * {@code POST /api/v1/session}, la déconnexion par {@code DELETE /api/v1/session}.
 */
@Configuration(proxyBeanMethods = false)
@EnableWebSecurity
@EnableMethodSecurity
@EnableConfigurationProperties(ProprietesSecurite.class)
class ConfigurationSecurite {

    static final String COOKIE_SESSION = "DENTAFLOW_SESSION";

    /** Aucun script ni style en ligne. Le build Angular est configuré pour s'en passer. */
    static final String POLITIQUE_CONTENU = String.join(
            "; ",
            "default-src 'self'",
            "script-src 'self'",
            "style-src 'self'",
            "img-src 'self' data:",
            "font-src 'self'",
            "connect-src 'self'",
            "object-src 'none'",
            "base-uri 'self'",
            "form-action 'self'",
            "frame-ancestors 'none'");

    static final String POLITIQUE_PERMISSIONS =
            "camera=(), microphone=(), geolocation=(), payment=(), usb=(), browsing-topics=()";

    private static final String ID_ARGON2 = "argon2";

    private static final String[] ROLES =
            Arrays.stream(Role.values()).map(Role::name).toArray(String[]::new);

    private static final String[] AUTORITES_DES_ROLES =
            Arrays.stream(Role.values()).map(Role::autorite).toArray(String[]::new);

    /** Rôles, ou enrôlement imposé : seule l'étape de l'enrôlement y donne accès en plus des rôles. */
    private static final String[] ROLES_OU_ENROLEMENT = ajouter(AUTORITES_DES_ROLES, EtapeConnexion.MFA_A_CONFIGURER);

    /** Rôles, enrôlement imposé ou mot de passe provisoire : tout sauf le second facteur en attente. */
    private static final String[] PREMIER_FACTEUR_COMPLET =
            ajouter(ROLES_OU_ENROLEMENT, EtapeConnexion.MOT_DE_PASSE_A_CHANGER);

    @Bean
    SecurityFilterChain chaineSecurite(
            HttpSecurity http,
            ProprietesSecurite proprietes,
            CookieCsrfTokenRepository depotCsrf,
            SecurityContextRepository depotContexte,
            ReponsesSecurite reponses,
            UtilisateurRepository utilisateurs,
            Clock horloge,
            JournalAudit journal)
            throws Exception {
        http.securityContext(contexte -> contexte.securityContextRepository(depotContexte))
                .csrf(csrf -> csrf.spa().csrfTokenRepository(depotCsrf))
                .sessionManagement(session -> session.sessionFixation().changeSessionId())
                .requestCache(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(deconnexion -> deconnexion
                        .logoutRequestMatcher(
                                PathPatternRequestMatcher.pathPattern(HttpMethod.DELETE, "/api/v1/session"))
                        .addLogoutHandler(new JournalDeconnexion(journal))
                        .logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT))
                        .deleteCookies(COOKIE_SESSION))
                .exceptionHandling(
                        erreurs -> erreurs.authenticationEntryPoint(reponses).accessDeniedHandler(reponses))
                .addFilterAfter(
                        new FiltreValiditeSession(
                                utilisateurs,
                                horloge,
                                proprietes.dureeMaximaleSession(),
                                proprietes.dureeEtapeMfa(),
                                journal),
                        SecurityContextHolderFilter.class)
                .headers(entetes -> entetes.contentSecurityPolicy(csp -> csp.policyDirectives(POLITIQUE_CONTENU))
                        .frameOptions(cadres -> cadres.deny())
                        .referrerPolicy(referent -> referent.policy(ReferrerPolicy.SAME_ORIGIN))
                        .permissionsPolicyHeader(permissions -> permissions.policy(POLITIQUE_PERMISSIONS))
                        .crossOriginOpenerPolicy(coop -> coop.policy(CrossOriginOpenerPolicy.SAME_ORIGIN))
                        .httpStrictTransportSecurity(
                                hsts -> hsts.includeSubDomains(true).maxAgeInSeconds(31_536_000)))
                .authorizeHttpRequests(acces -> acces
                        // Session : état, connexion et déconnexion ouverts.
                        .requestMatchers(HttpMethod.GET, "/api/v1/session", "/api/v1/application")
                        .permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/session")
                        .permitAll()
                        .requestMatchers(HttpMethod.DELETE, "/api/v1/session")
                        .permitAll()
                        // Second facteur : seulement depuis la session intermédiaire (ADR-0014).
                        .requestMatchers(HttpMethod.POST, "/api/v1/session/verification-mfa")
                        .hasAuthority(EtapeConnexion.MFA_A_VERIFIER.autorite())
                        // Changement de mot de passe : toute session dont le premier facteur est complet.
                        .requestMatchers(HttpMethod.PUT, "/api/v1/session/mot-de-passe")
                        .hasAnyAuthority(PREMIER_FACTEUR_COMPLET)
                        // Enrôlement : aussi pour un rôle qui l'impose et ne l'a pas encore fait.
                        .requestMatchers(HttpMethod.GET, "/api/v1/mfa")
                        .hasAnyAuthority(ROLES_OU_ENROLEMENT)
                        .requestMatchers(HttpMethod.POST, "/api/v1/mfa/enrolement", "/api/v1/mfa/activation")
                        .hasAnyAuthority(ROLES_OU_ENROLEMENT)
                        // Toute autre route d'API exige un rôle. Un mot de passe provisoire n'en donne aucun.
                        .requestMatchers("/api/**")
                        .hasAnyRole(ROLES)
                        .requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/**", "/actuator/info")
                        .permitAll()
                        .requestMatchers("/actuator/**")
                        .denyAll()
                        // Contrat OpenAPI, exposé seulement avec le profil local.
                        .requestMatchers(
                                HttpMethod.GET, "/v3/api-docs", "/v3/api-docs/**", "/swagger-ui.html", "/swagger-ui/**")
                        .permitAll()
                        .requestMatchers("/error")
                        .permitAll()
                        // Front Angular : fichiers statiques et routes, en lecture seule.
                        .requestMatchers(HttpMethod.GET, "/**")
                        .permitAll()
                        .anyRequest()
                        .denyAll());
        return http.build();
    }

    private static String[] ajouter(String[] autorites, EtapeConnexion etape) {
        String[] resultat = Arrays.copyOf(autorites, autorites.length + 1);
        resultat[autorites.length] = etape.autorite();
        return resultat;
    }

    @Bean
    SecureRandom aleatoire() {
        return new SecureRandom();
    }

    /** Clé maîtresse lue au démarrage : l'application refuse de démarrer sans clé valide. */
    @Bean
    ChiffrementMfa chiffrementMfa(ProprietesSecurite proprietes, SecureRandom aleatoire) {
        return new ChiffrementMfaAes(proprietes.mfaCle(), aleatoire);
    }

    @Bean
    CookieCsrfTokenRepository depotCsrf(ProprietesSecurite proprietes) {
        // Sans HttpOnly par conception : Angular lit ce cookie pour renvoyer le jeton dans l'en-tête
        // X-XSRF-TOKEN (double soumission). Il ne porte aucune session. Le cookie de session reste HttpOnly.
        CookieCsrfTokenRepository depot = CookieCsrfTokenRepository.withHttpOnlyFalse(); // NOSONAR java:S3330
        depot.setCookieCustomizer(cookie ->
                cookie.secure(proprietes.cookiesSecurises()).sameSite("Lax").path("/"));
        return depot;
    }

    @Bean
    SecurityContextRepository depotContexte() {
        return new HttpSessionSecurityContextRepository();
    }

    @Bean
    OuvreurSession ouvreurSession(
            SecurityContextRepository depotContexte, CookieCsrfTokenRepository depotCsrf, Clock horloge) {
        SessionAuthenticationStrategy strategie = new CompositeSessionAuthenticationStrategy(
                List.of(new ChangeSessionIdAuthenticationStrategy(), new CsrfAuthenticationStrategy(depotCsrf)));
        return new OuvreurSession(depotContexte, strategie, horloge);
    }

    @Bean
    ReponsesSecurite reponsesSecurite(JsonMapper json) {
        return new ReponsesSecurite(json);
    }

    /**
     * Argon2id aux paramètres recommandés par l'OWASP : 19 Mio de mémoire, 2 itérations, 1 fil.
     * L'empreinte est préfixée par {@code {argon2}} pour pouvoir changer d'algorithme plus tard.
     */
    @Bean
    PasswordEncoder encodeurMotsDePasse() {
        PasswordEncoder argon2 = new Argon2PasswordEncoder(16, 32, 1, 19_456, 2);
        return new DelegatingPasswordEncoder(ID_ARGON2, Map.of(ID_ARGON2, argon2));
    }

    @Bean
    PolitiqueMotDePasse politiqueMotDePasse() throws IOException {
        try (InputStream liste = new ClassPathResource("identite/mots-de-passe-courants.txt").getInputStream()) {
            Set<String> mots = new String(liste.readAllBytes(), StandardCharsets.UTF_8)
                    .lines()
                    .filter(ligne -> !ligne.isBlank() && !ligne.startsWith("#"))
                    .collect(Collectors.toSet());
            return new PolitiqueMotDePasse(mots);
        }
    }

    @Bean
    LimiteurTentatives limiteurParIp(ProprietesSecurite proprietes) {
        return new LimiteurTentatives(proprietes.echecsMaxParIp(), proprietes.fenetreParIp());
    }
}
