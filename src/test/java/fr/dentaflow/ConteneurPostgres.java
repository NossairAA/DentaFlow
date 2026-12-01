package fr.dentaflow;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;

/**
 * Conteneur PostgreSQL unique pour toute la suite de tests, initialisé par le même script que Docker
 * Compose. Flyway se connecte avec le rôle propriétaire, l'application avec le rôle applicatif.
 */
public final class ConteneurPostgres {

    public static final String ROLE_PROPRIETAIRE = "dentaflow_owner";
    public static final String ROLE_APPLICATIF = "dentaflow_app";
    private static final String MDP_PROPRIETAIRE = "proprietaire-test";
    private static final String MDP_APPLICATIF = "applicatif-test";

    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:19-alpine")
            .withEnv("DENTAFLOW_DB_NAME", "dentaflow")
            .withEnv("DENTAFLOW_DB_OWNER_USER", ROLE_PROPRIETAIRE)
            .withEnv("DENTAFLOW_DB_OWNER_PASSWORD", MDP_PROPRIETAIRE)
            .withEnv("DENTAFLOW_DB_APP_USER", ROLE_APPLICATIF)
            .withEnv("DENTAFLOW_DB_APP_PASSWORD", MDP_APPLICATIF)
            .withCopyFileToContainer(
                    MountableFile.forHostPath("docker/postgres/initialisation/01-roles-et-base.sh", 0755),
                    "/docker-entrypoint-initdb.d/01-roles-et-base.sh");

    private static final java.security.SecureRandom ALEATOIRE = new java.security.SecureRandom();

    /** Clé de double authentification tirée au hasard pour chaque exécution des tests. */
    private static final String CLE_MFA = cleMfaAleatoire();

    static {
        POSTGRES.start();
    }

    private ConteneurPostgres() {}

    /** Propriétés de connexion des deux rôles, à appeler depuis un {@code @DynamicPropertySource}. */
    public static void configurer(DynamicPropertyRegistry registre) {
        registre.add("spring.datasource.url", ConteneurPostgres::urlJdbc);
        registre.add("spring.datasource.username", () -> ROLE_APPLICATIF);
        registre.add("spring.datasource.password", () -> MDP_APPLICATIF);
        registre.add("spring.flyway.user", () -> ROLE_PROPRIETAIRE);
        registre.add("spring.flyway.password", () -> MDP_PROPRIETAIRE);
        registre.add("spring.flyway.placeholders.roleApplicatif", () -> ROLE_APPLICATIF);
        registre.add("dentaflow.securite.mfa-cle", () -> CLE_MFA);
    }

    private static String cleMfaAleatoire() {
        byte[] cle = new byte[32];
        ALEATOIRE.nextBytes(cle);
        return java.util.Base64.getEncoder().encodeToString(cle);
    }

    /** Connexion directe avec le rôle propriétaire, pour simuler un accès hors de l'application. */
    public static Connection connexionProprietaire() throws SQLException {
        return DriverManager.getConnection(urlJdbc(), ROLE_PROPRIETAIRE, MDP_PROPRIETAIRE);
    }

    public static String urlJdbc() {
        return "jdbc:postgresql://%s:%d/dentaflow?currentSchema=dentaflow"
                .formatted(POSTGRES.getHost(), POSTGRES.getMappedPort(PostgreSQLContainer.POSTGRESQL_PORT));
    }
}
