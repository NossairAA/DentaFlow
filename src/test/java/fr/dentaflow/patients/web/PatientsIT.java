package fr.dentaflow.patients.web;

import static fr.dentaflow.identite.SessionsFictives.avecCsrf;
import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import fr.dentaflow.TestIntegration;
import fr.dentaflow.identite.Role;
import fr.dentaflow.identite.SessionsFictives;
import fr.dentaflow.identite.SessionsFictives.Connecte;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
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
 * Dossier patient sur l'application complète et PostgreSQL : matrice des rôles, absence de donnée
 * médicale pour le secrétariat, audit de chaque accès, archivage, verrou optimiste et recherche.
 * Chaque test crée ses propres comptes et patients, avec un nom unique.
 */
@AutoConfigureMockMvc
class PatientsIT extends TestIntegration {

    private static final List<String> CLES_MEDICALES =
            List.of("antecedent", "allergie", "consentement", "substance", "severite");

    @Autowired
    MockMvcTester mvc;

    @Autowired
    ApplicationContext contexte;

    @Autowired
    JdbcClient jdbc;

    private Connecte dentiste;
    private Connecte assistant;
    private Connecte secretaire;
    private Connecte admin;
    private String nomUnique;

    @BeforeEach
    void connecter() {
        SessionsFictives sessions = new SessionsFictives(mvc, contexte);
        dentiste = sessions.ouvrir(Role.DENTISTE);
        assistant = sessions.ouvrir(Role.ASSISTANT);
        secretaire = sessions.ouvrir(Role.SECRETAIRE);
        admin = sessions.ouvrir(Role.ADMIN);
        nomUnique = nomUnique();
    }

    // Outils

    /** Nom de famille propre au test, en lettres seulement, pour isoler ses résultats de recherche. */
    static String nomUnique() {
        StringBuilder nom = new StringBuilder("Zz");
        UUID.randomUUID()
                .toString()
                .replace("-", "")
                .chars()
                .limit(8)
                .forEach(c -> nom.append(Character.isDigit(c) ? (char) ('g' + c - '0') : (char) c));
        return nom.toString();
    }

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

    private MvcTestResult put(Connecte qui, String uri, String corps) {
        return mvc.put()
                .uri(uri)
                .session(qui.session())
                .with(avecCsrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(corps)
                .exchange();
    }

    private static String patientJson(String nom, String prenom, Long version) {
        return """
                {"nom": "%s", "prenom": "%s", "dateNaissance": "1990-05-12",
                 "telephone": "01 99 00 20 00", "courriel": "fictif@example.test", "adresse": null,
                 "version": %s}""".formatted(nom, prenom, version);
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

    private UUID creerPatient(Connecte qui, String prenom) {
        MvcTestResult resultat = post(qui, "/api/v1/patients", patientJson(nomUnique, prenom, null));
        assertThat(resultat).hasStatus(HttpStatus.CREATED);
        return UUID.fromString(lire(resultat, "$.id"));
    }

    private UUID ajouterAllergie(UUID patient, String substance) {
        MvcTestResult resultat = post(
                dentiste,
                "/api/v1/patients/" + patient + "/allergies",
                "{\"substance\": \"%s\", \"severite\": \"SEVERE\"}".formatted(substance));
        assertThat(resultat).hasStatus(HttpStatus.CREATED);
        return UUID.fromString(lire(resultat, "$.id"));
    }

    private List<String> actionsAuditees(UUID patient) {
        return jdbc.sql("select action from entree_audit where patient_id = ? order by numero")
                .param(patient)
                .query(String.class)
                .list();
    }

    private static void probleme(MvcTestResult resultat, HttpStatus statut, String code) {
        assertThat(resultat)
                .hasStatus(statut)
                .bodyJson()
                .extractingPath("$.code")
                .isEqualTo(code);
    }

    private static void sansDonneeMedicale(MvcTestResult resultat) {
        String texte = corps(resultat).toLowerCase();
        assertThat(CLES_MEDICALES).noneMatch(texte::contains);
    }

    // Secrétariat

    @Test
    void laSecretaireGereLIdentiteSansJamaisRecevoirDeDonneeMedicale() {
        UUID patient = creerPatient(secretaire, "Élodie");
        ajouterAllergie(patient, "Pénicilline");

        MvcTestResult fiche = get(secretaire, "/api/v1/patients/" + patient);
        assertThat(fiche).hasStatusOk();
        assertThat(lire(fiche, "$.prenom").toString()).isEqualTo("Élodie");
        sansDonneeMedicale(fiche);

        MvcTestResult recherche = get(secretaire, "/api/v1/patients?recherche=" + nomUnique);
        assertThat(recherche).hasStatusOk();
        assertThat((Integer) lire(recherche, "$.total")).isEqualTo(1);
        sansDonneeMedicale(recherche);

        MvcTestResult modifiee =
                put(secretaire, "/api/v1/patients/" + patient, patientJson(nomUnique, "Élodie Marie", 0L));
        assertThat(modifiee).hasStatusOk();
        assertThat(lire(modifiee, "$.prenom").toString()).isEqualTo("Élodie Marie");
        assertThat((Integer) lire(modifiee, "$.version")).isEqualTo(1);
        sansDonneeMedicale(modifiee);

        assertThat(get(secretaire, "/api/v1/patients/" + patient + "/dossier-medical"))
                .hasStatus(HttpStatus.FORBIDDEN);
    }

    // Matrice des rôles

    @Test
    void appliqueLaMatriceDesRoles() {
        UUID patient = creerPatient(dentiste, "Jean");
        UUID allergie = ajouterAllergie(patient, "Latex");
        String base = "/api/v1/patients/" + patient;
        String antecedent = "{\"type\": \"MEDICAL\", \"description\": \"Asthme fictif\"}";
        String consentement = "{\"objet\": \"CHIRURGIE\", \"dateSignature\": \"2026-01-15\"}";
        String retrait = "{\"motif\": \"Saisie d'essai\"}";

        // L'administrateur n'accède à aucune donnée de patient.
        assertThat(get(admin, "/api/v1/patients")).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(get(admin, base)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(get(admin, base + "/dossier-medical")).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(post(admin, "/api/v1/patients", patientJson(nomUnique, "Admin", null)))
                .hasStatus(HttpStatus.FORBIDDEN);

        // L'assistant lit tout, gère l'identité, mais n'écrit rien de médical et n'archive pas.
        assertThat(get(assistant, base)).hasStatusOk();
        assertThat(get(assistant, base + "/dossier-medical")).hasStatusOk();
        assertThat(post(assistant, base + "/antecedents", antecedent)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(post(assistant, base + "/allergies", "{\"substance\": \"Iode\", \"severite\": \"LEGERE\"}"))
                .hasStatus(HttpStatus.FORBIDDEN);
        assertThat(post(assistant, base + "/allergies/" + allergie + "/retrait", retrait))
                .hasStatus(HttpStatus.FORBIDDEN);
        assertThat(post(assistant, base + "/consentements", consentement)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(post(assistant, base + "/archivage", "{}")).hasStatus(HttpStatus.FORBIDDEN);

        // La secrétaire n'écrit rien de médical non plus.
        assertThat(post(secretaire, base + "/antecedents", antecedent)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(post(secretaire, base + "/consentements", consentement)).hasStatus(HttpStatus.FORBIDDEN);

        // Le dentiste écrit le dossier médical.
        assertThat(post(dentiste, base + "/antecedents", antecedent)).hasStatus(HttpStatus.CREATED);
        assertThat(post(dentiste, base + "/consentements", consentement)).hasStatus(HttpStatus.CREATED);
        assertThat(post(dentiste, base + "/allergies/" + allergie + "/retrait", retrait))
                .hasStatusOk();
    }

    @Test
    void unPatientInconnuRenvoie404AuxRolesAutorises() {
        probleme(get(dentiste, "/api/v1/patients/" + UUID.randomUUID()), HttpStatus.NOT_FOUND, "PATIENTS_INTROUVABLE");
        assertThat(get(admin, "/api/v1/patients/" + UUID.randomUUID())).hasStatus(HttpStatus.FORBIDDEN);
    }

    // Dossier médical

    @Test
    void leDentisteTientLeDossierEtLAssistantLeLit() {
        UUID patient = creerPatient(secretaire, "Inès");
        String base = "/api/v1/patients/" + patient;
        UUID allergie = ajouterAllergie(patient, "Pénicilline");
        assertThat(post(
                        dentiste,
                        base + "/antecedents",
                        "{\"type\": \"CHIRURGICAL\", \"description\": \"Appendicectomie fictive\","
                                + " \"dateSurvenue\": \"2010-03-01\"}"))
                .hasStatus(HttpStatus.CREATED);
        MvcTestResult consentement = post(
                dentiste, base + "/consentements", "{\"objet\": \"ANESTHESIE\", \"dateSignature\": \"2026-02-01\"}");
        assertThat(consentement).hasStatus(HttpStatus.CREATED);
        assertThat(lire(consentement, "$.recueilliPar").toString()).isEqualTo(dentiste.nomAffiche());
        String consentementId = lire(consentement, "$.id");

        probleme(
                post(dentiste, base + "/allergies", "{\"substance\": \"penicilline\", \"severite\": \"LEGERE\"}"),
                HttpStatus.CONFLICT,
                "PATIENTS_ALLERGIE_EN_DOUBLE");

        MvcTestResult retrait =
                post(dentiste, base + "/allergies/" + allergie + "/retrait", "{\"motif\": \"Erreur de saisie\"}");
        assertThat(retrait).hasStatusOk();
        assertThat(lire(retrait, "$.retrait.motif").toString()).isEqualTo("Erreur de saisie");
        probleme(
                post(dentiste, base + "/allergies/" + allergie + "/retrait", "{\"motif\": \"Encore\"}"),
                HttpStatus.CONFLICT,
                "PATIENTS_ENTREE_DEJA_RETIREE");
        // Une allergie retirée peut être saisie de nouveau.
        ajouterAllergie(patient, "Pénicilline");

        assertThat(post(dentiste, base + "/consentements/" + consentementId + "/revocation", "{}"))
                .hasStatusOk();

        MvcTestResult dossier = get(assistant, base + "/dossier-medical");
        assertThat(dossier).hasStatusOk();
        assertThat((List<?>) lire(dossier, "$.allergies")).hasSize(2);
        assertThat((List<?>) lire(dossier, "$.antecedents")).hasSize(1);
        assertThat(lire(dossier, "$.consentements[0].revoquePar").toString()).isEqualTo(dentiste.nomAffiche());
    }

    @Test
    void refuseUneDateFutureEtUneEntreeDUnAutrePatient() {
        UUID patient = creerPatient(dentiste, "Marc");
        UUID autre = creerPatient(dentiste, "Sophie");
        UUID allergie = ajouterAllergie(autre, "Iode");

        probleme(
                post(
                        dentiste,
                        "/api/v1/patients/" + patient + "/consentements",
                        "{\"objet\": \"CHIRURGIE\", \"dateSignature\": \"2999-01-01\"}"),
                HttpStatus.UNPROCESSABLE_CONTENT,
                "PATIENTS_DATE_SIGNATURE_INVALIDE");
        probleme(
                post(
                        dentiste,
                        "/api/v1/patients/" + patient + "/allergies/" + allergie + "/retrait",
                        "{\"motif\": \"Essai\"}"),
                HttpStatus.NOT_FOUND,
                "PATIENTS_ENTREE_INTROUVABLE");
    }

    // Audit

    @Test
    void journaliseChaqueLectureEtChaqueModification() {
        UUID patient = creerPatient(secretaire, "Karim");
        get(secretaire, "/api/v1/patients/" + patient);
        ajouterAllergie(patient, "Arachide");
        get(assistant, "/api/v1/patients/" + patient + "/dossier-medical");
        put(secretaire, "/api/v1/patients/" + patient, patientJson(nomUnique, "Karim", 0L));

        assertThat(actionsAuditees(patient))
                .containsExactly(
                        "PATIENT_CREE",
                        "PATIENT_CONSULTE",
                        "ALLERGIE_AJOUTEE",
                        "DOSSIER_MEDICAL_CONSULTE",
                        "PATIENT_MODIFIE");
        assertThat(jdbc.sql("select nom_affiche from entree_audit where patient_id = ? and action = ?")
                        .param(patient)
                        .param("DOSSIER_MEDICAL_CONSULTE")
                        .query(String.class)
                        .single())
                .isEqualTo(assistant.nomAffiche());
    }

    @Test
    void journaliseLaRechercheSansLeCritere() {
        long avant = jdbc.sql("select count(*) from entree_audit where action = 'PATIENTS_RECHERCHES'"
                        + " and utilisateur_id = ?")
                .param(secretaire.id())
                .query(Long.class)
                .single();

        assertThat(get(secretaire, "/api/v1/patients?recherche=" + nomUnique)).hasStatusOk();

        assertThat(jdbc.sql("select count(*) from entree_audit where action = 'PATIENTS_RECHERCHES'"
                                + " and utilisateur_id = ? and patient_id is null")
                        .param(secretaire.id())
                        .query(Long.class)
                        .single())
                .isEqualTo(avant + 1);
        assertThat(jdbc.sql("select count(*) from entree_audit where motif ilike ?")
                        .param("%" + nomUnique + "%")
                        .query(Long.class)
                        .single())
                .isZero();
    }

    // Archivage et concurrence

    @Test
    void unDossierArchiveEstEnLectureSeule() {
        UUID patient = creerPatient(secretaire, "Louise");
        UUID allergie = ajouterAllergie(patient, "Aspirine");
        String base = "/api/v1/patients/" + patient;

        MvcTestResult archive = post(secretaire, base + "/archivage", "{}");
        assertThat(archive).hasStatusOk();
        assertThat(lire(archive, "$.statut").toString()).isEqualTo("ARCHIVE");

        probleme(
                put(secretaire, base, patientJson(nomUnique, "Louise", 1L)),
                HttpStatus.CONFLICT,
                "PATIENTS_DOSSIER_ARCHIVE");
        probleme(post(dentiste, base + "/archivage", "{}"), HttpStatus.CONFLICT, "PATIENTS_DOSSIER_ARCHIVE");
        probleme(
                post(dentiste, base + "/allergies", "{\"substance\": \"Iode\", \"severite\": \"LEGERE\"}"),
                HttpStatus.CONFLICT,
                "PATIENTS_DOSSIER_ARCHIVE");
        probleme(
                post(dentiste, base + "/allergies/" + allergie + "/retrait", "{\"motif\": \"Essai\"}"),
                HttpStatus.CONFLICT,
                "PATIENTS_DOSSIER_ARCHIVE");
        assertThat(get(secretaire, base)).hasStatusOk();
        assertThat(get(dentiste, base + "/dossier-medical")).hasStatusOk();
        assertThat(actionsAuditees(patient))
                .endsWith("PATIENT_ARCHIVE", "PATIENT_CONSULTE", "DOSSIER_MEDICAL_CONSULTE");
    }

    @Test
    void refuseUneModificationFaiteSurUneVersionPerimee() {
        UUID patient = creerPatient(secretaire, "Noé");
        assertThat(put(secretaire, "/api/v1/patients/" + patient, patientJson(nomUnique, "Noé", 0L)))
                .hasStatusOk();

        probleme(
                put(assistant, "/api/v1/patients/" + patient, patientJson(nomUnique, "Noé Paul", 0L)),
                HttpStatus.CONFLICT,
                "MODIFICATION_CONCURRENTE");
        probleme(
                put(assistant, "/api/v1/patients/" + patient, patientJson(nomUnique, "Noé Paul", null)),
                HttpStatus.UNPROCESSABLE_CONTENT,
                "PATIENTS_VERSION_OBLIGATOIRE");
    }

    // Recherche

    @Test
    void rechercheParPrefixeSansAccentsEtSansLesArchives() {
        UUID elodie = creerPatient(secretaire, "Élodie");
        creerPatient(secretaire, "Eloïse");
        assertThat(post(secretaire, "/api/v1/patients/" + elodie + "/archivage", "{}"))
                .hasStatusOk();

        MvcTestResult parNom = get(secretaire, "/api/v1/patients?recherche=" + nomUnique.toUpperCase());
        assertThat((Integer) lire(parNom, "$.total")).isEqualTo(1);
        List<String> actifs = lire(parNom, "$.elements[*].prenom");
        assertThat(actifs).containsExactly("Eloïse");

        MvcTestResult avecArchives = get(secretaire, "/api/v1/patients?inclureArchives=true&recherche=" + nomUnique);
        List<String> tous = lire(avecArchives, "$.elements[*].prenom");
        assertThat(tous).containsExactly("Élodie", "Eloïse");

        MvcTestResult parPrenomSansAccent = get(secretaire, "/api/v1/patients?recherche=ELOI");
        List<String> trouves = lire(parPrenomSansAccent, "$.elements[?(@.nom == '" + nomUnique + "')].prenom");
        assertThat(trouves).containsExactly("Eloïse");

        probleme(
                get(secretaire, "/api/v1/patients?recherche=é"),
                HttpStatus.UNPROCESSABLE_CONTENT,
                "PATIENTS_RECHERCHE_TROP_COURTE");
    }
}
