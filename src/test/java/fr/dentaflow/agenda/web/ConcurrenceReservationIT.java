package fr.dentaflow.agenda.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.dentaflow.TestIntegration;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Deux réservations concurrentes du même créneau, chacune dans sa transaction, avec le rôle
 * applicatif. La contrainte d'exclusion fait attendre la seconde jusqu'à la validation de la première,
 * puis la rejette. Aucun contrôle applicatif ne peut offrir cette garantie.
 */
class ConcurrenceReservationIT extends TestIntegration {

    private static final String INSERTION = """
            insert into rendez_vous (id, patient_id, praticien_id, fauteuil_id, debut, fin, motif, statut,
                cree_par_nom, cree_le, modifie_le, version)
            values (?, ?, ?, ?, ?, ?, 'CONSULTATION', ?, 'Test de concurrence', now(), now(), 0)""";

    @Autowired
    DataSource source;

    private UUID inserer(
            Connection connexion, UUID patient, UUID praticien, UUID fauteuil, Instant debut, String statut)
            throws SQLException {
        UUID id = UUID.randomUUID();
        try (PreparedStatement requete = connexion.prepareStatement(INSERTION)) {
            requete.setObject(1, id);
            requete.setObject(2, patient);
            requete.setObject(3, praticien);
            requete.setObject(4, fauteuil);
            requete.setTimestamp(5, Timestamp.from(debut));
            requete.setTimestamp(6, Timestamp.from(debut.plus(30, ChronoUnit.MINUTES)));
            requete.setString(7, statut);
            requete.executeUpdate();
        }
        return id;
    }

    private UUID ressource(Connection connexion, String sql) throws SQLException {
        UUID id = UUID.randomUUID();
        try (PreparedStatement requete = connexion.prepareStatement(sql)) {
            requete.setObject(1, id);
            requete.setString(2, id.toString().substring(0, 30));
            requete.executeUpdate();
        }
        return id;
    }

    @Test
    void laBaseRejetteLaSecondeReservationConcurrenteDuMemePraticien() throws Exception {
        Instant debut = Instant.parse("2031-01-07T09:00:00Z");
        UUID praticien;
        UUID fauteuilA;
        UUID fauteuilB;
        try (Connection preparation = source.getConnection()) {
            praticien = ressource(
                    preparation,
                    "insert into praticien (id, utilisateur_id, nom, specialite, actif, cree_le, modifie_le, version)"
                            + " values (?, gen_random_uuid(), ?, 'OMNIPRATIQUE', true, now(), now(), 0)");
            String fauteuil =
                    "insert into fauteuil (id, libelle, libelle_normalise, actif, cree_le, modifie_le, version)"
                            + " values (?, ?, ?, true, now(), now(), 0)";
            fauteuilA = UUID.randomUUID();
            fauteuilB = UUID.randomUUID();
            for (UUID id : new UUID[] {fauteuilA, fauteuilB}) {
                try (PreparedStatement requete = preparation.prepareStatement(fauteuil)) {
                    requete.setObject(1, id);
                    requete.setString(2, id.toString().substring(0, 30));
                    requete.setString(3, id.toString().substring(0, 30));
                    requete.executeUpdate();
                }
            }
        }

        try (Connection premiere = source.getConnection();
                Connection seconde = source.getConnection()) {
            premiere.setAutoCommit(false);
            seconde.setAutoCommit(false);
            inserer(premiere, UUID.randomUUID(), praticien, fauteuilA, debut, "PLANIFIE");

            CompletableFuture<UUID> concurrente = CompletableFuture.supplyAsync(() -> {
                try {
                    return inserer(
                            seconde,
                            UUID.randomUUID(),
                            praticien,
                            fauteuilB,
                            debut.plus(15, ChronoUnit.MINUTES),
                            "PLANIFIE");
                } catch (SQLException erreur) {
                    throw new IllegalStateException(erreur);
                }
            });
            // La seconde transaction attend la décision de la première.
            assertThatThrownBy(() -> concurrente.get(500, TimeUnit.MILLISECONDS))
                    .isInstanceOf(TimeoutException.class);

            premiere.commit();
            assertThatThrownBy(() -> concurrente.get(10, TimeUnit.SECONDS))
                    .rootCause()
                    .isInstanceOf(SQLException.class)
                    .hasMessageContaining("ex_rendez_vous_praticien")
                    .extracting(erreur -> ((SQLException) erreur).getSQLState())
                    .isEqualTo("23P01");
            seconde.rollback();
        }

        // Un rendez-vous manqué ne bloque pas son créneau.
        try (Connection connexion = source.getConnection()) {
            inserer(connexion, UUID.randomUUID(), praticien, fauteuilB, debut.plus(60, ChronoUnit.MINUTES), "ABSENT");
            assertThat(inserer(
                            connexion,
                            UUID.randomUUID(),
                            praticien,
                            fauteuilB,
                            debut.plus(60, ChronoUnit.MINUTES),
                            "PLANIFIE"))
                    .isNotNull();
        }
    }
}
