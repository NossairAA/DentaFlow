package fr.dentaflow.audit.infrastructure;

import fr.dentaflow.audit.ResultatAudit;
import fr.dentaflow.audit.domaine.DepotJournal;
import fr.dentaflow.audit.domaine.EntreeAudit;
import fr.dentaflow.audit.domaine.Maillon;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Journal stocké dans la table {@code entree_audit}, en SQL explicite.
 *
 * <p>Pas d'entité JPA : aucun mécanisme de mise à jour automatique ne peut toucher une entrée. La
 * base refuse de toute façon {@code UPDATE}, {@code DELETE} et {@code TRUNCATE} (migration V4).
 */
@Repository
class DepotJournalJdbc implements DepotJournal {

    /** Clé du verrou consultatif PostgreSQL qui sérialise les écritures du journal. */
    static final long CLE_VERROU_CHAINE = 7_310_000_001L;

    private static final String COLONNES = """
            numero, id, horodatage, utilisateur_id, nom_affiche, role, action, type_ressource, ressource_id,
            patient_id, resultat, motif, adresse_ip, empreinte_precedente, empreinte""";

    private final JdbcClient jdbc;

    DepotJournalJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void verrouillerLaChaine() {
        jdbc.sql("select pg_advisory_xact_lock(:cle)")
                .param("cle", CLE_VERROU_CHAINE)
                .query((ligne, rang) -> rang)
                .list();
    }

    @Override
    public Optional<Maillon> dernierMaillon() {
        return jdbc.sql("select numero, empreinte from entree_audit order by numero desc limit 1")
                .query((ligne, rang) -> new Maillon(ligne.getLong("numero"), ligne.getString("empreinte")))
                .optional();
    }

    @Override
    public void ajouter(EntreeAudit entree) {
        jdbc.sql("insert into entree_audit (" + COLONNES + """
                        ) values (:numero, :id, :horodatage, :utilisateurId, :nomAffiche, :role, :action,
                        :typeRessource, :ressourceId, :patientId, :resultat, :motif, :adresseIp,
                        :empreintePrecedente, :empreinte)""")
                .param("numero", entree.numero())
                .param("id", entree.id())
                .param("horodatage", OffsetDateTime.ofInstant(entree.horodatage(), ZoneOffset.UTC))
                .param("utilisateurId", entree.utilisateurId())
                .param("nomAffiche", entree.nomAffiche())
                .param("role", entree.role())
                .param("action", entree.action())
                .param("typeRessource", entree.typeRessource())
                .param("ressourceId", entree.ressourceId())
                .param("patientId", entree.patientId())
                .param("resultat", entree.resultat().name())
                .param("motif", entree.motif())
                .param("adresseIp", entree.adresseIp())
                .param("empreintePrecedente", entree.empreintePrecedente())
                .param("empreinte", entree.empreinte())
                .update();
    }

    @Override
    public List<EntreeAudit> lirePage(int page, int taille) {
        return jdbc.sql("select " + COLONNES + " from entree_audit order by numero desc limit :taille offset :decalage")
                .param("taille", taille)
                .param("decalage", (long) page * taille)
                .query(DepotJournalJdbc::entree)
                .list();
    }

    @Override
    public long compter() {
        return jdbc.sql("select count(*) from entree_audit").query(Long.class).single();
    }

    @Override
    public List<EntreeAudit> lireApres(long numero, int limite) {
        return jdbc.sql("select " + COLONNES
                        + " from entree_audit where numero > :numero order by numero limit :limite")
                .param("numero", numero)
                .param("limite", limite)
                .query(DepotJournalJdbc::entree)
                .list();
    }

    private static EntreeAudit entree(ResultSet ligne, int rang) throws SQLException {
        return new EntreeAudit(
                ligne.getLong("numero"),
                ligne.getObject("id", UUID.class),
                ligne.getObject("horodatage", OffsetDateTime.class).toInstant(),
                ligne.getObject("utilisateur_id", UUID.class),
                ligne.getString("nom_affiche"),
                ligne.getString("role"),
                ligne.getString("action"),
                ligne.getString("type_ressource"),
                ligne.getObject("ressource_id", UUID.class),
                ligne.getObject("patient_id", UUID.class),
                ResultatAudit.valueOf(ligne.getString("resultat")),
                ligne.getString("motif"),
                ligne.getString("adresse_ip"),
                ligne.getString("empreinte_precedente"),
                ligne.getString("empreinte"));
    }
}
