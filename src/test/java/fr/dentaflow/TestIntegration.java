package fr.dentaflow;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;

/**
 * Base des tests d'intégration : un vrai PostgreSQL, partagé par toute la suite de tests.
 *
 * <p>Le conteneur exécute le même script d'initialisation que Docker Compose. Flyway s'exécute
 * avec le rôle propriétaire et l'application avec le rôle applicatif, comme en production. C'est
 * pour cette raison que la configuration passe par {@link DynamicPropertySource} et non par
 * {@code @ServiceConnection}, qui imposerait un seul compte.
 */
@SpringBootTest(properties = "logging.structured.format.console=")
public abstract class TestIntegration {

    protected static final String ROLE_PROPRIETAIRE = "dentaflow_owner";
    protected static final String ROLE_APPLICATIF = "dentaflow_app";
    private static final String MDP_PROPRIETAIRE = "proprietaire-test";
    private static final String MDP_APPLICATIF = "applicatif-test";

    protected static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18-alpine")
            .withEnv("DENTAFLOW_DB_NAME", "dentaflow")
            .withEnv("DENTAFLOW_DB_OWNER_USER", ROLE_PROPRIETAIRE)
            .withEnv("DENTAFLOW_DB_OWNER_PASSWORD", MDP_PROPRIETAIRE)
            .withEnv("DENTAFLOW_DB_APP_USER", ROLE_APPLICATIF)
            .withEnv("DENTAFLOW_DB_APP_PASSWORD", MDP_APPLICATIF)
            .withCopyFileToContainer(
                    MountableFile.forHostPath("docker/postgres/initialisation/01-roles-et-base.sh", 0755),
                    "/docker-entrypoint-initdb.d/01-roles-et-base.sh");

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void proprietesBaseDeDonnees(DynamicPropertyRegistry registre) {
        registre.add("spring.datasource.url", TestIntegration::urlJdbc);
        registre.add("spring.datasource.username", () -> ROLE_APPLICATIF);
        registre.add("spring.datasource.password", () -> MDP_APPLICATIF);
        registre.add("spring.flyway.user", () -> ROLE_PROPRIETAIRE);
        registre.add("spring.flyway.password", () -> MDP_PROPRIETAIRE);
        registre.add("spring.flyway.placeholders.roleApplicatif", () -> ROLE_APPLICATIF);
    }

    protected static String urlJdbc() {
        return "jdbc:postgresql://%s:%d/dentaflow?currentSchema=dentaflow"
                .formatted(POSTGRES.getHost(), POSTGRES.getMappedPort(PostgreSQLContainer.POSTGRESQL_PORT));
    }
}
