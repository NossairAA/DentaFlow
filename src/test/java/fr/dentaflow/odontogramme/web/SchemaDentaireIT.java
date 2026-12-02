package fr.dentaflow.odontogramme.web;

import static fr.dentaflow.identite.SessionsFictives.avecCsrf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.jayway.jsonpath.JsonPath;
import fr.dentaflow.ConteneurPostgres;
import fr.dentaflow.TestIntegration;
import fr.dentaflow.agenda.SeancesDeSoin;
import fr.dentaflow.commun.Montant;
import fr.dentaflow.commun.RendezVousId;
import fr.dentaflow.identite.Role;
import fr.dentaflow.identite.SessionsFictives;
import fr.dentaflow.identite.SessionsFictives.Connecte;
import fr.dentaflow.odontogramme.ActeFacturable;
import fr.dentaflow.odontogramme.ActesRealises;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Schéma dentaire sur l'application complète et PostgreSQL : constats et validation, actes à tarif
 * figé pendant un rendez-vous EN_COURS, annulation par l'auteur, matrice des rôles, audit, ajout seul
 * garanti par la base et verrou partagé sur le rendez-vous.
 *
 * <p>Chaque test crée ses comptes, son praticien, son fauteuil, son patient et ses actes de catalogue.
 * Le rendez-vous EN_COURS est inséré directement : son cycle de vie est testé par {@code AgendaIT}.
 */
@AutoConfigureMockMvc
class SchemaDentaireIT extends TestIntegration {

    @Autowired
    MockMvcTester mvc;

    @Autowired
    ApplicationContext contexte;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    Clock horloge;

    @Autowired
    ActesRealises actesRealises;

    @Autowired
    SeancesDeSoin seances;

    @Autowired
    PlatformTransactionManager transactions;

    private Connecte dentiste;
    private Connecte autreDentiste;
    private Connecte assistant;
    private Connecte secretaire;
    private Connecte admin;
    private UUID praticien;
    private UUID fauteuil;
    private UUID patient;
    private UUID rendezVous;
    private String obturation;
    private String consultation;

    @BeforeEach
    void preparer() {
        SessionsFictives sessions = new SessionsFictives(mvc, contexte);
        dentiste = sessions.ouvrir(Role.DENTISTE);
        autreDentiste = sessions.ouvrir(Role.DENTISTE);
        assistant = sessions.ouvrir(Role.ASSISTANT);
        secretaire = sessions.ouvrir(Role.SECRETAIRE);
        admin = sessions.ouvrir(Role.ADMIN);
        praticien = creer(
                admin,
                "/api/v1/agenda/praticiens",
                "{\"utilisateurId\": \"%s\", \"specialite\": \"OMNIPRATIQUE\"}".formatted(dentiste.id()));
        creer(
                admin,
                "/api/v1/agenda/praticiens",
                "{\"utilisateurId\": \"%s\", \"specialite\": \"OMNIPRATIQUE\"}".formatted(autreDentiste.id()));
        fauteuil = creer(
                admin,
                "/api/v1/agenda/fauteuils",
                "{\"libelle\": \"Schéma %s\"}"
                        .formatted(UUID.randomUUID().toString().substring(0, 8)));
        patient = creerPatient();
        rendezVous = insererRendezVous(patient, "EN_COURS", 0);
        obturation = insererActeCatalogue("Obturation fictive de deux faces", true, true, "70.00", "45.38");
        consultation = insererActeCatalogue("Consultation fictive", false, false, "30.00", "23.00");
    }

    // Outils

    private MvcTestResult get(Connecte qui, String uri) {
        return mvc.get().uri(uri).session(qui.session()).exchange();
    }

    private MvcTestResult post(Connecte qui, String uri, String corps) {
        return mvc.post()
                .uri(uri)
                .session(qui.session())
                .with(avecCsrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(corps)
                .exchange();
    }

    private static String corps(MvcTestResult resultat) {
        try {
            return resultat.getResponse().getContentAsString(StandardCharsets.UTF_8);
        } catch (UnsupportedEncodingException erreur) {
            throw new IllegalStateException(erreur);
        }
    }

    private static <T> T lire(MvcTestResult resultat, String chemin) {
        return JsonPath.read(corps(resultat), chemin);
    }

    private static UUID id(MvcTestResult resultat) {
        return UUID.fromString(lire(resultat, "$.id"));
    }

    private static void refuse(MvcTestResult resultat, HttpStatus statut, String code) {
        assertThat(resultat).hasStatus(statut);
        assertThat((String) lire(resultat, "$.code")).isEqualTo(code);
    }

    private static void interdit(MvcTestResult resultat) {
        assertThat(resultat).hasStatus(HttpStatus.FORBIDDEN);
    }

    private UUID creer(Connecte qui, String uri, String corps) {
        MvcTestResult resultat = post(qui, uri, corps);
        assertThat(resultat).hasStatus(HttpStatus.CREATED);
        return id(resultat);
    }

    private UUID creerPatient() {
        return creer(
                secretaire,
                "/api/v1/patients",
                "{\"nom\": \"Schema\", \"prenom\": \"Fictif\", \"dateNaissance\": \"1990-06-12\"}");
    }

    /** Rendez-vous de 30 minutes, décalé de {@code decalageHeures} par rapport à maintenant. */
    private UUID insererRendezVous(UUID pourPatient, String statut, int decalageHeures) {
        UUID id = UUID.randomUUID();
        Instant debut = horloge.instant()
                .truncatedTo(ChronoUnit.MINUTES)
                .plus(decalageHeures, ChronoUnit.HOURS)
                .minus(10, ChronoUnit.MINUTES);
        Timestamp maintenant = Timestamp.from(horloge.instant());
        jdbc.sql("""
                        insert into rendez_vous (id, patient_id, praticien_id, fauteuil_id, debut, fin, motif, statut,
                            cree_par_nom, cree_le, modifie_le, arrive_le, commence_le, version)
                        values (?, ?, ?, ?, ?, ?, 'SOIN', ?, 'Essai', ?, ?, ?, ?, 0)""")
                .params(
                        id,
                        pourPatient,
                        praticien,
                        fauteuil,
                        Timestamp.from(debut),
                        Timestamp.from(debut.plus(30, ChronoUnit.MINUTES)),
                        statut,
                        maintenant,
                        maintenant,
                        maintenant,
                        maintenant)
                .update();
        return id;
    }

    private String insererActeCatalogue(
            String libelle, boolean porteSurDent, boolean invasif, String montant, String base) {
        ThreadLocalRandom aleatoire = ThreadLocalRandom.current();
        String code = "Z" + (char) ('A' + aleatoire.nextInt(26)) + (char) ('A' + aleatoire.nextInt(26))
                + (char) ('A' + aleatoire.nextInt(26)) + "%03d".formatted(aleatoire.nextInt(1000));
        UUID acte = UUID.randomUUID();
        Timestamp maintenant = Timestamp.from(horloge.instant());
        jdbc.sql("""
                        insert into acte_catalogue (id, code, libelle, porte_sur_dent, invasif, actif, cree_le,
                            modifie_le, version)
                        values (?, ?, ?, ?, ?, true, ?, ?, 0)""")
                .params(acte, code, libelle, porteSurDent, invasif, maintenant, maintenant)
                .update();
        jdbc.sql("""
                        insert into tarif_acte (id, acte_id, montant, base_remboursement, debut_validite, cree_le)
                        values (?, ?, ?::numeric, ?::numeric, ?, ?)""")
                .params(UUID.randomUUID(), acte, montant, base, LocalDate.of(2020, 1, 1), maintenant)
                .update();
        return code;
    }

    private String schema() {
        return "/api/v1/patients/%s/schema-dentaire".formatted(patient);
    }

    private String constats() {
        return "/api/v1/patients/%s/constats".formatted(patient);
    }

    private String actes() {
        return "/api/v1/patients/%s/actes".formatted(patient);
    }

    private static String constat(int dent, String etat) {
        return "{\"numeroDent\": %d, \"etat\": \"%s\", \"commentaire\": \"Constat fictif\"}".formatted(dent, etat);
    }

    private String acte(UUID rdv, String code, Integer dent, String faces) {
        return "{\"rendezVousId\": \"%s\", \"code\": \"%s\", \"numeroDent\": %s, \"faces\": %s}"
                .formatted(rdv, code, dent, faces);
    }

    private long audits(String action, UUID ressource) {
        return jdbc.sql("select count(*) from entree_audit where action = ? and ressource_id = ? and patient_id = ?")
                .params(action, ressource, patient)
                .query(Long.class)
                .single();
    }

    // Constats

    @Test
    void unConstatDAssistantNeFixeLEtatQuApresValidationParUnDentiste() {
        MvcTestResult saisi = post(assistant, constats(), constat(36, "CARIEE"));
        assertThat(saisi).hasStatus(HttpStatus.CREATED);
        UUID constat = id(saisi);
        assertThat((String) lire(saisi, "$.statut")).isEqualTo("A_VALIDER");
        assertThat((List<?>) lire(get(dentiste, schema()), "$.dents")).isEmpty();

        interdit(post(assistant, constats() + "/" + constat + "/validation", "{}"));
        MvcTestResult valide = post(dentiste, constats() + "/" + constat + "/validation", "{}");

        assertThat(valide).hasStatusOk();
        assertThat((String) lire(valide, "$.statut")).isEqualTo("VALIDE");
        assertThat((String) lire(valide, "$.traiteParNom")).isEqualTo(dentiste.nomAffiche());
        MvcTestResult lu = get(assistant, schema());
        assertThat((Integer) lire(lu, "$.dents[0].numero")).isEqualTo(36);
        assertThat((String) lire(lu, "$.dents[0].etat")).isEqualTo("CARIEE");
        assertThat(audits("CONSTAT_SAISI", constat)).isOne();
        assertThat(audits("CONSTAT_VALIDE", constat)).isOne();
        refuse(
                post(dentiste, constats() + "/" + constat + "/validation", "{}"),
                HttpStatus.CONFLICT,
                "ODONTOGRAMME_CONSTAT_DEJA_TRAITE");
    }

    @Test
    void unConstatDeDentisteEstValideDOfficeEtUnRejetExigeUnMotif() {
        MvcTestResult saisi = post(dentiste, constats(), constat(55, "ABSENTE"));
        assertThat((String) lire(saisi, "$.statut")).isEqualTo("VALIDE");

        UUID aRejeter = id(post(assistant, constats(), constat(11, "FRACTUREE")));
        assertThat(post(dentiste, constats() + "/" + aRejeter + "/rejet", "{\"motif\": \" \"}"))
                .hasStatus(HttpStatus.BAD_REQUEST);
        MvcTestResult rejete =
                post(dentiste, constats() + "/" + aRejeter + "/rejet", "{\"motif\": \"Dent saine à l'examen\"}");

        assertThat((String) lire(rejete, "$.statut")).isEqualTo("REJETE");
        assertThat((String) lire(rejete, "$.motifRejet")).isEqualTo("Dent saine à l'examen");
        assertThat(audits("CONSTAT_REJETE", aRejeter)).isOne();
        MvcTestResult lu = get(dentiste, schema());
        assertThat((List<?>) lire(lu, "$.dents")).hasSize(1);
        assertThat((Integer) lire(lu, "$.dents[0].numero")).isEqualTo(55);
        assertThat((List<?>) lire(lu, "$.constats")).hasSize(2);
    }

    @Test
    void refuseUneDentHorsNotationFdiEtUnConstatInconnu() {
        refuse(
                post(dentiste, constats(), constat(19, "SAINE")),
                HttpStatus.UNPROCESSABLE_CONTENT,
                "ODONTOGRAMME_DENT_INVALIDE");
        refuse(
                post(dentiste, constats() + "/" + UUID.randomUUID() + "/validation", "{}"),
                HttpStatus.NOT_FOUND,
                "ODONTOGRAMME_CONSTAT_INTROUVABLE");
        assertThat(post(dentiste, constats(), "{\"numeroDent\": 11, \"etat\": \"INCONNU\"}"))
                .hasStatus(HttpStatus.BAD_REQUEST);
    }

    // Actes

    @Test
    void unActeFigeLeTarifDuJourEtSeLitParLaFacturation() {
        MvcTestResult enregistre = post(dentiste, actes(), acte(rendezVous, obturation, 36, "[\"O\", \"M\"]"));

        assertThat(enregistre).hasStatus(HttpStatus.CREATED);
        UUID acte = id(enregistre);
        assertThat((String) lire(enregistre, "$.code")).isEqualTo(obturation);
        assertThat((String) lire(enregistre, "$.faces")).isEqualTo("MO");
        assertThat((Double) lire(enregistre, "$.montant")).isEqualTo(70.0);
        assertThat((Boolean) lire(enregistre, "$.invasif")).isTrue();
        assertThat(audits("ACTE_ENREGISTRE", acte)).isOne();

        jdbc.sql("update tarif_acte set montant = 99.00 where acte_id = (select id from acte_catalogue where code = ?)")
                .param(obturation)
                .update();
        assertThat(actesRealises.facturables(new RendezVousId(rendezVous)))
                .singleElement()
                .satisfies(facturable -> {
                    assertThat(facturable.acteRealiseId()).isEqualTo(acte);
                    assertThat(facturable.montant()).isEqualTo(Montant.de("70.00"));
                    assertThat(facturable.baseRemboursement()).isEqualTo(Montant.de("45.38"));
                    assertThat(facturable.numeroDent()).isEqualTo(36);
                });
        MvcTestResult lu = get(dentiste, schema());
        assertThat((String) lire(lu, "$.actes[0].id")).isEqualTo(acte.toString());
        assertThat((String) lire(lu, "$.seanceEnCours.rendezVousId")).isEqualTo(rendezVous.toString());
        assertThat((Boolean) lire(lu, "$.seanceEnCours.praticienConnecte")).isTrue();
        assertThat((Boolean) lire(get(assistant, schema()), "$.seanceEnCours.praticienConnecte"))
                .isFalse();
    }

    @Test
    void appliqueLesReglesDeDentEtDeCatalogue() {
        refuse(
                post(dentiste, actes(), acte(rendezVous, obturation, null, "null")),
                HttpStatus.UNPROCESSABLE_CONTENT,
                "ODONTOGRAMME_DENT_OBLIGATOIRE");
        refuse(
                post(dentiste, actes(), acte(rendezVous, consultation, 11, "null")),
                HttpStatus.UNPROCESSABLE_CONTENT,
                "ODONTOGRAMME_DENT_INATTENDUE");
        refuse(
                post(dentiste, actes(), acte(rendezVous, obturation, 36, "[\"X\"]")),
                HttpStatus.UNPROCESSABLE_CONTENT,
                "ODONTOGRAMME_FACE_INVALIDE");
        refuse(
                post(dentiste, actes(), acte(rendezVous, "ZZZZ999", null, "null")),
                HttpStatus.UNPROCESSABLE_CONTENT,
                "ODONTOGRAMME_ACTE_INCONNU");
        assertThat(post(dentiste, actes(), acte(rendezVous, consultation, null, "null")))
                .hasStatus(HttpStatus.CREATED);
    }

    @Test
    void unActeExigeLeRendezVousEnCoursDuPatientEtSonPraticien() {
        UUID planifie = insererRendezVous(patient, "PLANIFIE", 3);
        UUID autrePatient = creerPatient();
        UUID rdvAutrePatient = insererRendezVous(autrePatient, "EN_COURS", 6);

        refuse(
                post(dentiste, actes(), acte(planifie, consultation, null, "null")),
                HttpStatus.CONFLICT,
                "ODONTOGRAMME_RENDEZ_VOUS_NON_EN_COURS");
        refuse(
                post(dentiste, actes(), acte(rdvAutrePatient, consultation, null, "null")),
                HttpStatus.UNPROCESSABLE_CONTENT,
                "ODONTOGRAMME_RENDEZ_VOUS_AUTRE_PATIENT");
        refuse(
                post(autreDentiste, actes(), acte(rendezVous, consultation, null, "null")),
                HttpStatus.UNPROCESSABLE_CONTENT,
                "ODONTOGRAMME_AUTRE_PRATICIEN");
        refuse(
                post(dentiste, actes(), acte(UUID.randomUUID(), consultation, null, "null")),
                HttpStatus.NOT_FOUND,
                "ODONTOGRAMME_RENDEZ_VOUS_INTROUVABLE");
    }

    @Test
    void lAuteurAnnuleUnActeUneSeuleFoisTantQueLeRendezVousEstEnCours() {
        UUID garde = id(post(dentiste, actes(), acte(rendezVous, consultation, null, "null")));
        UUID annule = id(post(dentiste, actes(), acte(rendezVous, obturation, 26, "[\"D\"]")));
        String annulation = actes() + "/" + annule + "/annulation";

        refuse(
                post(autreDentiste, annulation, "{\"motif\": \"Erreur\"}"),
                HttpStatus.UNPROCESSABLE_CONTENT,
                "ODONTOGRAMME_AUTRE_PRATICIEN");
        MvcTestResult annulee = post(dentiste, annulation, "{\"motif\": \"Erreur de dent\"}");

        assertThat(annulee).hasStatus(HttpStatus.CREATED);
        assertThat((String) lire(annulee, "$.nature")).isEqualTo("ANNULATION");
        assertThat((String) lire(annulee, "$.acteAnnuleId")).isEqualTo(annule.toString());
        assertThat(audits("ACTE_ANNULE", annule)).isOne();
        refuse(
                post(dentiste, annulation, "{\"motif\": \"Encore\"}"),
                HttpStatus.CONFLICT,
                "ODONTOGRAMME_ACTE_DEJA_ANNULE");
        String annulationDAnnulation = actes() + "/" + id(annulee) + "/annulation";
        refuse(
                post(dentiste, annulationDAnnulation, "{\"motif\": \"Erreur\"}"),
                HttpStatus.CONFLICT,
                "ODONTOGRAMME_ANNULATION_NON_ANNULABLE");
        assertThat(actesRealises.facturables(new RendezVousId(rendezVous)))
                .extracting(ActeFacturable::acteRealiseId)
                .containsExactly(garde);
        MvcTestResult lu = get(dentiste, schema());
        assertThat((List<Boolean>) lire(lu, "$.actes[?(@.id == '%s')].annule".formatted(annule)))
                .containsExactly(true);

        jdbc.sql("update rendez_vous set statut = 'TERMINE', termine_le = now() where id = ?")
                .param(rendezVous)
                .update();
        refuse(
                post(dentiste, actes() + "/" + garde + "/annulation", "{\"motif\": \"Trop tard\"}"),
                HttpStatus.CONFLICT,
                "ODONTOGRAMME_RENDEZ_VOUS_NON_EN_COURS");
        refuse(
                post(dentiste, actes() + "/" + UUID.randomUUID() + "/annulation", "{\"motif\": \"Inconnu\"}"),
                HttpStatus.NOT_FOUND,
                "ODONTOGRAMME_ACTE_INTROUVABLE");
    }

    // Rôles, archivage, audit

    @Test
    void appliqueLaMatriceDesRoles() {
        interdit(get(secretaire, schema()));
        interdit(get(admin, schema()));
        interdit(post(secretaire, constats(), constat(11, "SAINE")));
        interdit(post(assistant, actes(), acte(rendezVous, consultation, null, "null")));
        interdit(post(admin, actes(), acte(rendezVous, consultation, null, "null")));
        assertThat(get(assistant, schema())).hasStatusOk();
    }

    @Test
    void unDossierArchiveEstEnLectureSeule() {
        UUID constat = id(post(assistant, constats(), constat(21, "CARIEE")));
        assertThat(post(dentiste, "/api/v1/patients/%s/archivage".formatted(patient), "{}"))
                .hasStatusOk();

        refuse(post(dentiste, constats(), constat(11, "SAINE")), HttpStatus.CONFLICT, "PATIENTS_DOSSIER_ARCHIVE");
        refuse(
                post(dentiste, constats() + "/" + constat + "/validation", "{}"),
                HttpStatus.CONFLICT,
                "PATIENTS_DOSSIER_ARCHIVE");
        refuse(
                post(dentiste, actes(), acte(rendezVous, consultation, null, "null")),
                HttpStatus.CONFLICT,
                "PATIENTS_DOSSIER_ARCHIVE");
        assertThat((Boolean) lire(get(dentiste, schema()), "$.archive")).isTrue();
    }

    @Test
    void chaqueLectureEstJournaliseeEtUnPatientInconnuEstRefuse() {
        assertThat(get(dentiste, schema())).hasStatusOk();

        assertThat(audits("SCHEMA_DENTAIRE_CONSULTE", patient)).isOne();
        MvcTestResult lu = get(assistant, schema());
        assertThat((String) lire(lu, "$.patient.nom")).isEqualTo("Schema");
        assertThat((String) lire(lu, "$.patient.dateNaissance")).isEqualTo("1990-06-12");
        assertThat((Boolean) lire(lu, "$.archive")).isFalse();
        refuse(
                get(dentiste, "/api/v1/patients/%s/schema-dentaire".formatted(UUID.randomUUID())),
                HttpStatus.NOT_FOUND,
                "PATIENTS_INTROUVABLE");
    }

    // Garanties de la base

    @Test
    void laBaseRefuseToutVidageModificationOuSuppressionDUnActe() {
        UUID acte = id(post(dentiste, actes(), acte(rendezVous, consultation, null, "null")));

        assertThatThrownBy(() -> jdbc.sql("update acte_realise set montant = 0 where id = ?")
                        .param(acte)
                        .update())
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbc.sql("delete from acte_realise where id = ?")
                        .param(acte)
                        .update())
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void leRendezVousResteVerrouilleJusquALaFinDeLEnregistrement() throws SQLException {
        assertThatThrownBy(() -> seances.verrouiller(new RendezVousId(rendezVous)))
                .isInstanceOf(IllegalTransactionStateException.class);

        new TransactionTemplate(transactions).executeWithoutResult(statut -> {
            assertThat(seances.verrouiller(new RendezVousId(rendezVous))).hasValueSatisfying(seance -> {
                assertThat(seance.enCours()).isTrue();
                assertThat(seance.praticienId().valeur()).isEqualTo(praticien);
            });
            assertThatThrownBy(() -> terminerDepuisUneAutreConnexion())
                    .isInstanceOf(SQLException.class)
                    .extracting(erreur -> ((SQLException) erreur).getSQLState())
                    .isEqualTo("55P03");
        });

        assertThat(terminerDepuisUneAutreConnexion()).isOne();
    }

    private int terminerDepuisUneAutreConnexion() throws SQLException {
        try (Connection connexion = ConteneurPostgres.connexionProprietaire();
                Statement reglage = connexion.createStatement();
                PreparedStatement terminer = connexion.prepareStatement(
                        "update rendez_vous set statut = 'TERMINE', termine_le = now() where id = ?")) {
            reglage.execute("set lock_timeout = '300ms'");
            terminer.setObject(1, rendezVous);
            return terminer.executeUpdate();
        }
    }
}
