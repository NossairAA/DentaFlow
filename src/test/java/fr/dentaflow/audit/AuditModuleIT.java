package fr.dentaflow.audit;

import static org.assertj.core.api.Assertions.assertThat;

import fr.dentaflow.ConteneurPostgres;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;

/**
 * Le module {@code audit} est une feuille : il démarre seul, avec le module partagé {@code commun},
 * et écrit dans le journal sans aucun autre module (ADR-0005).
 */
@ApplicationModuleTest
@TestPropertySource(properties = "logging.structured.format.console=")
class AuditModuleIT {

    @DynamicPropertySource
    static void proprietesBaseDeDonnees(DynamicPropertyRegistry registre) {
        ConteneurPostgres.configurer(registre);
    }

    @Autowired
    JournalAudit journal;

    @Autowired
    ApplicationContext contexte;

    @Autowired
    JdbcClient jdbc;

    @Test
    void demarreSansLesAutresModules() {
        assertThat(contexte.getBeanDefinitionNames())
                .noneMatch(nom -> nom.toLowerCase().contains("authentification")
                        || nom.toLowerCase().contains("comptes"));
    }

    @Test
    void ecritDansLeJournalSeul() {
        journal.enregistrer(EvenementAudit.succes("TEST_MODULE").depuis("10.3.0.1"));

        assertThat(jdbc.sql("select count(*) from entree_audit where adresse_ip = '10.3.0.1'")
                        .query(Long.class)
                        .single())
                .isEqualTo(1);
    }
}
