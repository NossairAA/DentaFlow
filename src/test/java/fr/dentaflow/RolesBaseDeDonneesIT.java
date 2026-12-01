package fr.dentaflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/** Vérifie le moindre privilège en base : l'application ne peut pas modifier le schéma (ADR-0009). */
class RolesBaseDeDonneesIT extends TestIntegration {

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    Flyway flyway;

    @Test
    void lApplicationSeConnecteAvecLeRoleApplicatif() {
        assertThat(jdbc.queryForObject("select current_user", String.class)).isEqualTo(ROLE_APPLICATIF);
    }

    @Test
    void leRoleApplicatifNePeutPasCreerDeTable() {
        assertThatThrownBy(() -> jdbc.execute("create table dentaflow.intrusion (id int)"))
                .rootCause()
                .hasMessageContaining("permission denied for schema dentaflow");
    }

    @Test
    void leRoleApplicatifNePeutPasModifierUneTableExistante() {
        assertThatThrownBy(() -> jdbc.execute("alter table dentaflow.event_publication add column intrusion int"))
                .rootCause()
                .hasMessageContaining("must be owner of table event_publication");
    }

    @Test
    void leRoleApplicatifPeutLireEtEcrireLeRegistreDesEvenements() {
        assertThat(jdbc.queryForObject("select count(*) from event_publication", Long.class))
                .isNotNull();
        assertThat(jdbc.queryForObject(
                        "select has_table_privilege(current_user, 'dentaflow.event_publication', 'INSERT')",
                        Boolean.class))
                .isTrue();
    }

    @Test
    void leRoleApplicatifNePeutPasSupprimerDeCompte() {
        assertThatThrownBy(() -> jdbc.update("delete from utilisateur"))
                .rootCause()
                .hasMessageContaining("permission denied for table utilisateur");
        assertThat(jdbc.queryForObject(
                        "select has_table_privilege(current_user, 'dentaflow.utilisateur', 'UPDATE')", Boolean.class))
                .isTrue();
    }

    @Test
    void leRoleApplicatifNePeutRienSupprimerDuDossierPatient() {
        for (String table : new String[] {"patient", "antecedent", "allergie", "consentement"}) {
            assertThatThrownBy(() -> jdbc.update("delete from " + table))
                    .rootCause()
                    .hasMessageContaining("permission denied for table " + table);
            assertThat(jdbc.queryForObject(
                            "select has_table_privilege(current_user, 'dentaflow." + table + "', 'TRUNCATE')",
                            Boolean.class))
                    .isFalse();
        }
    }

    @Test
    void leRoleApplicatifNePeutRienSupprimerDeLAgenda() {
        for (String table : new String[] {"praticien", "fauteuil", "rendez_vous"}) {
            assertThatThrownBy(() -> jdbc.update("delete from " + table))
                    .rootCause()
                    .hasMessageContaining("permission denied for table " + table);
            assertThat(jdbc.queryForObject(
                            "select has_table_privilege(current_user, 'dentaflow." + table + "', 'TRUNCATE')",
                            Boolean.class))
                    .isFalse();
            assertThat(jdbc.queryForObject(
                            "select has_table_privilege(current_user, 'dentaflow." + table + "', 'UPDATE')",
                            Boolean.class))
                    .isTrue();
        }
    }

    @Test
    void lesMigrationsSontAppliqueesParLeRoleProprietaire() {
        assertThat(flyway.info().applied())
                .isNotEmpty()
                .allSatisfy(migration -> assertThat(migration.getInstalledBy()).isEqualTo(ROLE_PROPRIETAIRE));
    }
}
