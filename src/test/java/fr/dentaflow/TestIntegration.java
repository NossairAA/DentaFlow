package fr.dentaflow;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Base des tests d'intégration : l'application complète sur un vrai PostgreSQL, partagé par toute la
 * suite de tests (voir {@link PostgresDeTest}).
 *
 * <p>La configuration passe par {@link DynamicPropertySource} et non par {@code @ServiceConnection},
 * qui imposerait un seul compte : Flyway et l'application utilisent deux rôles distincts.
 */
@SpringBootTest(properties = "logging.structured.format.console=")
public abstract class TestIntegration {

    protected static final String ROLE_PROPRIETAIRE = PostgresDeTest.ROLE_PROPRIETAIRE;
    protected static final String ROLE_APPLICATIF = PostgresDeTest.ROLE_APPLICATIF;

    @DynamicPropertySource
    static void proprietesBaseDeDonnees(DynamicPropertyRegistry registre) {
        PostgresDeTest.configurer(registre);
    }

    protected static String urlJdbc() {
        return PostgresDeTest.urlJdbc();
    }
}
