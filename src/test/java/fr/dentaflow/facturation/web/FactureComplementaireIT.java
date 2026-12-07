package fr.dentaflow.facturation.web;

import static fr.dentaflow.identite.SessionsFictives.avecCsrf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.jayway.jsonpath.JsonPath;
import fr.dentaflow.TestIntegration;
import fr.dentaflow.agenda.RendezVousTermine;
import fr.dentaflow.commun.PatientId;
import fr.dentaflow.commun.PraticienId;
import fr.dentaflow.commun.RendezVousId;
import fr.dentaflow.facturation.application.ServiceFacturation;
import fr.dentaflow.identite.Role;
import fr.dentaflow.identite.SessionsFictives;
import fr.dentaflow.identite.SessionsFictives.Connecte;
import fr.dentaflow.odontogramme.ActeAjouteApresSeance;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * Acte oublié ajouté après la fin du rendez-vous et facture complémentaire (F-020, ADR-0021), sur
 * l'application complète et PostgreSQL : facture initiale inchangée, facture complémentaire qui la
 * référence, règles d'ajout, délai de 7 jours et émissions simultanées sans double facturation.
 */
@AutoConfigureMockMvc
class FactureComplementaireIT extends TestIntegration {

    private static final Duration DELAI_EMISSION = Duration.ofSeconds(10);

    @Autowired
    MockMvcTester mvc;

    @Autowired
    ApplicationContext contexte;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    Clock horloge;

    @Autowired
    ServiceFacturation facturation;

    private SessionsFictives sessions;
    private Connecte dentiste;
    private Connecte secretaire;
    private UUID praticien;
    private UUID fauteuil;
    private UUID patient;
    private String obturation;
    private String consultation;
    private int rendezVousCrees;

    @BeforeEach
    void preparer() {
        sessions = new SessionsFictives(mvc, contexte);
        dentiste = sessions.ouvrir(Role.DENTISTE);
        secretaire = sessions.ouvrir(Role.SECRETAIRE);
        Connecte admin = sessions.ouvrir(Role.ADMIN);
        praticien = creer(
                admin,
                "/api/v1/agenda/praticiens",
                "{\"utilisateurId\": \"%s\", \"specialite\": \"OMNIPRATIQUE\"}".formatted(dentiste.id()));
        fauteuil = creer(
                admin,
                "/api/v1/agenda/fauteuils",
                "{\"libelle\": \"Complément %s\"}"
                        .formatted(UUID.randomUUID().toString().substring(0, 8)));
        patient = creer(
                secretaire,
                "/api/v1/patients",
                "{\"nom\": \"Oubli%s\", \"prenom\": \"Jeanne\", \"dateNaissance\": \"1979-06-02\"}"
                        .formatted(lettres(6)));
        obturation = insererActeCatalogue("Obturation fictive", true, "70.00", "45.38");
        consultation = insererActeCatalogue("Consultation fictive", false, "30.00", "23.00");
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

    private static double nombre(MvcTestResult resultat, String chemin) {
        return ((Number) lire(resultat, chemin)).doubleValue();
    }

    private static void refuse(MvcTestResult resultat, HttpStatus statut, String code) {
        assertThat(resultat).hasStatus(statut);
        assertThat((String) lire(resultat, "$.code")).isEqualTo(code);
    }

    private UUID creer(Connecte qui, String uri, String corps) {
        MvcTestResult resultat = post(qui, uri, corps);
        assertThat(resultat).hasStatus(HttpStatus.CREATED);
        return UUID.fromString(lire(resultat, "$.id"));
    }

    private static String lettres(int nombre) {
        StringBuilder texte = new StringBuilder();
        for (int i = 0; i < nombre; i++) {
            texte.append((char) ('a' + ThreadLocalRandom.current().nextInt(26)));
        }
        return texte.toString();
    }

    /** Rendez-vous de 30 minutes, chacun une heure plus tôt que le précédent pour ne pas se chevaucher. */
    private UUID insererRendezVousEnCours() {
        UUID id = UUID.randomUUID();
        Instant debut = horloge.instant()
                .truncatedTo(ChronoUnit.MINUTES)
                .minus(10, ChronoUnit.MINUTES)
                .minus(rendezVousCrees++, ChronoUnit.HOURS);
        Timestamp maintenant = Timestamp.from(horloge.instant());
        jdbc.sql("""
                        insert into rendez_vous (id, patient_id, praticien_id, fauteuil_id, debut, fin, motif, statut,
                            cree_par_nom, cree_le, modifie_le, arrive_le, commence_le, version)
                        values (?, ?, ?, ?, ?, ?, 'SOIN', 'EN_COURS', 'Essai', ?, ?, ?, ?, 0)""")
                .params(
                        id,
                        patient,
                        praticien,
                        fauteuil,
                        Timestamp.from(debut),
                        Timestamp.from(debut.plus(30, ChronoUnit.MINUTES)),
                        maintenant,
                        maintenant,
                        maintenant,
                        maintenant)
                .update();
        return id;
    }

    private String insererActeCatalogue(String libelle, boolean porteSurDent, String montant, String base) {
        String code = "Y" + lettres(3).toUpperCase()
                + "%03d".formatted(ThreadLocalRandom.current().nextInt(1000));
        UUID acte = UUID.randomUUID();
        Timestamp maintenant = Timestamp.from(horloge.instant());
        jdbc.sql("""
                        insert into acte_catalogue (id, code, libelle, porte_sur_dent, invasif, actif, cree_le,
                            modifie_le, version)
                        values (?, ?, ?, ?, false, true, ?, ?, 0)""")
                .params(acte, code, libelle, porteSurDent, maintenant, maintenant)
                .update();
        jdbc.sql("""
                        insert into tarif_acte (id, acte_id, montant, base_remboursement, debut_validite, cree_le)
                        values (?, ?, ?::numeric, ?::numeric, ?, ?)""")
                .params(UUID.randomUUID(), acte, montant, base, LocalDate.of(2020, 1, 1), maintenant)
                .update();
        return code;
    }

    private void enregistrerActe(UUID rendezVous, String code, Integer dent) {
        creer(
                dentiste,
                "/api/v1/patients/%s/actes".formatted(patient),
                "{\"rendezVousId\": \"%s\", \"code\": \"%s\", \"numeroDent\": %s}".formatted(rendezVous, code, dent));
    }

    private MvcTestResult ajouterActeOublie(Connecte qui, UUID rendezVous, String code, Integer dent, String motif) {
        return post(
                qui,
                "/api/v1/patients/%s/rendez-vous/%s/actes-oublies".formatted(patient, rendezVous),
                "{\"code\": \"%s\", \"numeroDent\": %s, \"motif\": %s}"
                        .formatted(code, dent, motif == null ? "null" : "\"" + motif + "\""));
    }

    private MvcTestResult ouverture(Connecte qui, UUID rendezVous) {
        return get(qui, "/api/v1/patients/%s/rendez-vous/%s/ajout-acte".formatted(patient, rendezVous));
    }

    private void terminer(UUID rendezVous) {
        assertThat(post(dentiste, "/api/v1/agenda/rendez-vous/%s/fin".formatted(rendezVous), "{\"version\": 0}"))
                .hasStatus(HttpStatus.OK);
    }

    /** Attend la facture initiale émise par l'écouteur asynchrone et renvoie son identifiant. */
    private UUID attendreFactureInitiale(UUID rendezVous) {
        String uri = "/api/v1/rendez-vous/%s/facture".formatted(rendezVous);
        await().atMost(DELAI_EMISSION)
                .until(() -> get(secretaire, uri).getResponse().getStatus() == 200);
        return UUID.fromString(lire(get(secretaire, uri), "$.id"));
    }

    private long factures(UUID rendezVous) {
        return jdbc.sql("select count(*) from facture where rendez_vous_id = ?")
                .param(rendezVous)
                .query(Long.class)
                .single();
    }

    private long audits(String action, UUID ressource) {
        return jdbc.sql("select count(*) from entree_audit where action = ? and ressource_id = ?")
                .params(action, ressource)
                .query(Long.class)
                .single();
    }

    // Facture complémentaire

    @Test
    void unActeOublieEstFactureParUneFactureComplementaireSansToucherLaFactureInitiale() {
        UUID rendezVous = insererRendezVousEnCours();
        enregistrerActe(rendezVous, obturation, 36);
        terminer(rendezVous);
        UUID initiale = attendreFactureInitiale(rendezVous);
        String numeroInitial = lire(get(secretaire, "/api/v1/factures/" + initiale), "$.numero");

        MvcTestResult ouverte = ouverture(dentiste, rendezVous);
        assertThat(ouverte).hasStatus(HttpStatus.OK);
        assertThat((Boolean) lire(ouverte, "$.possible")).isTrue();
        assertThat((String) lire(ouverte, "$.ouvertJusquAu")).isNotBlank();

        MvcTestResult ajoute = ajouterActeOublie(dentiste, rendezVous, consultation, null, "Oubli de saisie");
        assertThat(ajoute).hasStatus(HttpStatus.CREATED);
        assertThat((String) lire(ajoute, "$.motifAjout")).isEqualTo("Oubli de saisie");
        UUID acte = UUID.fromString(lire(ajoute, "$.id"));
        assertThat(audits("ACTE_AJOUTE_APRES_SEANCE", acte)).isOne();

        await().atMost(DELAI_EMISSION).until(() -> factures(rendezVous) == 2);
        MvcTestResult lueInitiale = get(secretaire, "/api/v1/factures/" + initiale);
        assertThat((List<String>) lire(lueInitiale, "$.lignes[*].code")).containsExactly(obturation);
        assertThat(nombre(lueInitiale, "$.montantTotal")).isEqualTo(70.0);
        assertThat((Object) lire(lueInitiale, "$.factureOrigine")).isNull();
        UUID complement = UUID.fromString(lire(lueInitiale, "$.complements[0].id"));

        MvcTestResult lueComplement = get(secretaire, "/api/v1/factures/" + complement);
        assertThat((String) lire(lueComplement, "$.factureOrigine.numero")).isEqualTo(numeroInitial);
        assertThat((List<String>) lire(lueComplement, "$.complements")).isEmpty();
        assertThat((List<String>) lire(lueComplement, "$.lignes[*].code")).containsExactly(consultation);
        assertThat(nombre(lueComplement, "$.montantTotal")).isEqualTo(30.0);
        assertThat(nombre(lueComplement, "$.partPatient")).isEqualTo(16.2);
        assertThat((String) lire(lueComplement, "$.etat")).isEqualTo("EMISE");
        assertThat(audits("FACTURE_COMPLEMENTAIRE_EMISE", complement)).isOne();

        // Le lien du rendez-vous mène toujours à la facture initiale.
        assertThat((String) lire(get(secretaire, "/api/v1/rendez-vous/%s/facture".formatted(rendezVous)), "$.id"))
                .isEqualTo(initiale.toString());
        // Un rejeu des deux événements ne refacture rien.
        assertThat(facturation.emettreComplement(
                        new ActeAjouteApresSeance(acte, new RendezVousId(rendezVous), new PatientId(patient))))
                .isEmpty();
        assertThat(facturation.emettre(new RendezVousTermine(
                        new RendezVousId(rendezVous),
                        new PatientId(patient),
                        new PraticienId(praticien),
                        horloge.instant())))
                .isEmpty();
        assertThat(factures(rendezVous)).isEqualTo(2);
    }

    @Test
    void sansFactureInitialeLActeOublieEmetLaFactureDuRendezVous() {
        UUID rendezVous = insererRendezVousEnCours();
        terminer(rendezVous);

        assertThat(ajouterActeOublie(dentiste, rendezVous, obturation, 16, "Soin noté sur papier"))
                .hasStatus(HttpStatus.CREATED);

        UUID facture = attendreFactureInitiale(rendezVous);
        MvcTestResult lue = get(secretaire, "/api/v1/factures/" + facture);
        assertThat((Object) lire(lue, "$.factureOrigine")).isNull();
        assertThat((Integer) lire(lue, "$.lignes[0].numeroDent")).isEqualTo(16);
        assertThat(audits("FACTURE_EMISE", facture)).isOne();
        assertThat(factures(rendezVous)).isOne();
    }

    // Règles d'ajout

    @Test
    void lAjoutEstRefuseHorsDesConditions() {
        UUID enCours = insererRendezVousEnCours();
        refuse(
                ajouterActeOublie(dentiste, enCours, consultation, null, "Oubli"),
                HttpStatus.CONFLICT,
                "ODONTOGRAMME_RENDEZ_VOUS_NON_TERMINE");
        assertThat((Boolean) lire(ouverture(dentiste, enCours), "$.possible")).isFalse();

        UUID termine = insererRendezVousEnCours();
        terminer(termine);
        refuse(
                ajouterActeOublie(dentiste, termine, consultation, null, null),
                HttpStatus.BAD_REQUEST,
                "REQUETE_INVALIDE");
        refuse(
                ajouterActeOublie(dentiste, termine, obturation, null, "Oubli"),
                HttpStatus.UNPROCESSABLE_CONTENT,
                "ODONTOGRAMME_DENT_OBLIGATOIRE");

        Connecte confrere = sessions.ouvrir(Role.DENTISTE);
        refuse(
                ajouterActeOublie(confrere, termine, consultation, null, "Oubli"),
                HttpStatus.UNPROCESSABLE_CONTENT,
                "ODONTOGRAMME_AUTRE_PRATICIEN");
        MvcTestResult vueParConfrere = ouverture(confrere, termine);
        assertThat((Boolean) lire(vueParConfrere, "$.possible")).isFalse();
        assertThat((String) lire(vueParConfrere, "$.raison")).contains("praticien du rendez-vous");

        assertThat(ajouterActeOublie(secretaire, termine, consultation, null, "Oubli"))
                .hasStatus(HttpStatus.FORBIDDEN);
        assertThat(ouverture(secretaire, termine)).hasStatus(HttpStatus.FORBIDDEN);
    }

    @Test
    void lAjoutEstRefuseApresSeptJours() {
        UUID rendezVous = insererRendezVousEnCours();
        terminer(rendezVous);
        jdbc.sql("update rendez_vous set termine_le = ? where id = ?")
                .params(
                        Timestamp.from(
                                horloge.instant().minus(Duration.ofDays(7)).minusSeconds(1)),
                        rendezVous)
                .update();

        refuse(
                ajouterActeOublie(dentiste, rendezVous, consultation, null, "Oubli"),
                HttpStatus.CONFLICT,
                "ODONTOGRAMME_DELAI_AJOUT_DEPASSE");
        MvcTestResult vue = ouverture(dentiste, rendezVous);
        assertThat((Boolean) lire(vue, "$.possible")).isFalse();
        assertThat((String) lire(vue, "$.raison")).contains("7 jours");
    }

    // Concurrence

    @Test
    void desEmissionsSimultaneesNeFacturentChaqueActeQuUneFois() throws Exception {
        UUID rendezVous = insererRendezVousEnCours();
        enregistrerActe(rendezVous, consultation, null);
        // Rendez-vous terminé sans publier RendezVousTermine : les émissions sont lancées à la main.
        jdbc.sql("update rendez_vous set statut = 'TERMINE', termine_le = ? where id = ?")
                .params(Timestamp.from(horloge.instant()), rendezVous)
                .update();
        UUID acte = jdbc.sql("select id from acte_realise where rendez_vous_id = ?")
                .param(rendezVous)
                .query(UUID.class)
                .single();
        RendezVousTermine fin = new RendezVousTermine(
                new RendezVousId(rendezVous), new PatientId(patient), new PraticienId(praticien), horloge.instant());
        ActeAjouteApresSeance ajout =
                new ActeAjouteApresSeance(acte, new RendezVousId(rendezVous), new PatientId(patient));

        List<Callable<Boolean>> emissions = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            emissions.add(() -> facturation.emettre(fin).isPresent());
            emissions.add(() -> facturation.emettreComplement(ajout).isPresent());
        }
        List<Boolean> emises = new ArrayList<>();
        try (ExecutorService executeur = Executors.newFixedThreadPool(emissions.size())) {
            for (Future<Boolean> resultat : executeur.invokeAll(emissions)) {
                emises.add(resultat.get());
            }
        }

        assertThat(emises).containsOnlyOnce(true);
        assertThat(factures(rendezVous)).isOne();
        assertThat(jdbc.sql("select count(*) from ligne_facture where acte_realise_id = ?")
                        .param(acte)
                        .query(Long.class)
                        .single())
                .isOne();
    }
}
