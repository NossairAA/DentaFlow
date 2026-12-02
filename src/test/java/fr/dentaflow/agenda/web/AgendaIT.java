package fr.dentaflow.agenda.web;

import static fr.dentaflow.identite.SessionsFictives.avecCsrf;
import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import fr.dentaflow.TestIntegration;
import fr.dentaflow.agenda.RendezVousAnnule;
import fr.dentaflow.agenda.RendezVousDeplace;
import fr.dentaflow.agenda.RendezVousPlanifie;
import fr.dentaflow.agenda.RendezVousTermine;
import fr.dentaflow.commun.Temps;
import fr.dentaflow.identite.Role;
import fr.dentaflow.identite.SessionsFictives;
import fr.dentaflow.identite.SessionsFictives.Connecte;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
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
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * Agenda sur l'application complète et PostgreSQL : ressources du cabinet, anti double-réservation,
 * règles de créneau, cycle de vie, verrou optimiste, matrice des rôles, audit et événements.
 *
 * <p>Chaque test crée ses propres comptes, praticien, fauteuil et patients : les rendez-vous des
 * autres tests ne peuvent pas entrer en conflit avec les siens.
 */
@AutoConfigureMockMvc
@RecordApplicationEvents
class AgendaIT extends TestIntegration {

    @Autowired
    MockMvcTester mvc;

    @Autowired
    ApplicationContext contexte;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    Clock horloge;

    @Autowired
    ApplicationEvents evenements;

    private SessionsFictives sessions;
    private Connecte dentiste;
    private Connecte assistant;
    private Connecte secretaire;
    private Connecte admin;
    private UUID praticien;
    private UUID fauteuil;
    private LocalDate jour;

    @BeforeEach
    void preparer() {
        sessions = new SessionsFictives(mvc, contexte);
        dentiste = sessions.ouvrir(Role.DENTISTE);
        assistant = sessions.ouvrir(Role.ASSISTANT);
        secretaire = sessions.ouvrir(Role.SECRETAIRE);
        admin = sessions.ouvrir(Role.ADMIN);
        praticien = creerPraticien(dentiste.id());
        fauteuil = creerFauteuil();
        jour = prochainJourOuvre();
    }

    // Outils

    /** Un mardi, mercredi ou jeudi d'au moins une semaine plus tard : ouvert de 8 h 30 à 19 h. */
    private LocalDate prochainJourOuvre() {
        LocalDate candidat =
                LocalDate.ofInstant(horloge.instant(), Temps.FUSEAU_METIER).plusDays(7);
        while (candidat.getDayOfWeek().getValue() < DayOfWeek.TUESDAY.getValue()
                || candidat.getDayOfWeek().getValue() > DayOfWeek.THURSDAY.getValue()) {
            candidat = candidat.plusDays(1);
        }
        return candidat;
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

    private static int version(MvcTestResult resultat) {
        return lire(resultat, "$.version");
    }

    private static void probleme(MvcTestResult resultat, HttpStatus statut, String code) {
        assertThat(resultat)
                .hasStatus(statut)
                .bodyJson()
                .extractingPath("$.code")
                .isEqualTo(code);
    }

    private UUID creerPraticien(UUID compte) {
        MvcTestResult resultat = post(
                admin,
                "/api/v1/agenda/praticiens",
                "{\"utilisateurId\": \"%s\", \"specialite\": \"OMNIPRATIQUE\"}".formatted(compte));
        assertThat(resultat).hasStatus(HttpStatus.CREATED);
        return id(resultat);
    }

    private UUID creerFauteuil() {
        MvcTestResult resultat = post(
                admin,
                "/api/v1/agenda/fauteuils",
                "{\"libelle\": \"Essai %s\"}"
                        .formatted(UUID.randomUUID().toString().substring(0, 8)));
        assertThat(resultat).hasStatus(HttpStatus.CREATED);
        return id(resultat);
    }

    private UUID creerPatient() {
        MvcTestResult resultat = post(
                secretaire,
                "/api/v1/patients",
                "{\"nom\": \"Agenda\", \"prenom\": \"Fictif\", \"dateNaissance\": \"1985-04-03\"}");
        assertThat(resultat).hasStatus(HttpStatus.CREATED);
        return id(resultat);
    }

    private static String rendezVous(
            UUID patient, UUID praticien, UUID fauteuil, LocalDateTime debut, int duree, Long version) {
        return """
                {"patientId": %s, "praticienId": "%s", "fauteuilId": "%s", "debut": "%s",
                 "dureeMinutes": %d, "motif": "CONSULTATION", "version": %s}""".formatted(
                        patient == null ? "null" : "\"" + patient + "\"", praticien, fauteuil, debut, duree, version);
    }

    private MvcTestResult planifier(Connecte qui, UUID patient, UUID praticien, UUID fauteuil, int heure, int minute) {
        return post(
                qui,
                "/api/v1/agenda/rendez-vous",
                rendezVous(patient, praticien, fauteuil, jour.atTime(heure, minute), 30, null));
    }

    private MvcTestResult transition(Connecte qui, UUID rdv, String action, int version) {
        return post(qui, "/api/v1/agenda/rendez-vous/" + rdv + "/" + action, "{\"version\": %d}".formatted(version));
    }

    /** Ramène un rendez-vous à l'heure présente, pour éprouver les règles qui dépendent du temps. */
    private void ramenerAMaintenant(UUID rdv, long minutesAvant) {
        Instant debut = horloge.instant().truncatedTo(ChronoUnit.MINUTES).minus(minutesAvant, ChronoUnit.MINUTES);
        jdbc.sql("update rendez_vous set debut = ?, fin = ? where id = ?")
                .param(Timestamp.from(debut))
                .param(Timestamp.from(debut.plus(30, ChronoUnit.MINUTES)))
                .param(rdv)
                .update();
    }

    private List<String> actionsAuditees(UUID patient) {
        return jdbc.sql("select action from entree_audit where patient_id = ? order by numero")
                .param(patient)
                .query(String.class)
                .list();
    }

    private long auditsDe(UUID utilisateur, String action) {
        return jdbc.sql("select count(*) from entree_audit where utilisateur_id = ? and action = ?")
                .param(utilisateur)
                .param(action)
                .query(Long.class)
                .single();
    }

    // Ressources du cabinet

    @Test
    void lAdministrateurGereLesPraticiensEtLesFauteuils() {
        MvcTestResult liste = get(secretaire, "/api/v1/agenda/praticiens");
        assertThat(liste).hasStatusOk();
        assertThat(corps(liste)).contains(praticien.toString()).contains("Compte fictif dentiste");
        assertThat(get(assistant, "/api/v1/agenda/fauteuils")).hasStatusOk();

        probleme(
                post(
                        admin,
                        "/api/v1/agenda/praticiens",
                        "{\"utilisateurId\": \"%s\", \"specialite\": \"OMNIPRATIQUE\"}".formatted(dentiste.id())),
                HttpStatus.CONFLICT,
                "AGENDA_PRATICIEN_EN_DOUBLE");
        probleme(
                post(
                        admin,
                        "/api/v1/agenda/praticiens",
                        "{\"utilisateurId\": \"%s\", \"specialite\": \"OMNIPRATIQUE\"}".formatted(assistant.id())),
                HttpStatus.UNPROCESSABLE_CONTENT,
                "AGENDA_COMPTE_NON_DENTISTE");
        probleme(
                post(
                        admin,
                        "/api/v1/agenda/praticiens",
                        "{\"utilisateurId\": \"%s\", \"specialite\": \"OMNIPRATIQUE\"}".formatted(UUID.randomUUID())),
                HttpStatus.UNPROCESSABLE_CONTENT,
                "AGENDA_COMPTE_NON_DENTISTE");

        Connecte autreDentiste = sessions.ouvrir(Role.DENTISTE);
        MvcTestResult disponibles = get(admin, "/api/v1/agenda/praticiens/comptes-disponibles");
        assertThat(disponibles).hasStatusOk();
        assertThat(corps(disponibles))
                .contains(autreDentiste.id().toString())
                .doesNotContain(dentiste.id().toString());

        MvcTestResult modifie = put(
                admin,
                "/api/v1/agenda/praticiens/" + praticien,
                "{\"specialite\": \"ORTHODONTIE\", \"actif\": true, \"version\": 0}");
        assertThat(modifie).hasStatusOk();
        assertThat(lire(modifie, "$.specialite").toString()).isEqualTo("ORTHODONTIE");
        probleme(
                put(
                        admin,
                        "/api/v1/agenda/praticiens/" + praticien,
                        "{\"specialite\": \"ORTHODONTIE\", \"actif\": true, \"version\": 0}"),
                HttpStatus.CONFLICT,
                "MODIFICATION_CONCURRENTE");
        probleme(
                put(
                        admin,
                        "/api/v1/agenda/praticiens/" + UUID.randomUUID(),
                        "{\"specialite\": \"ORTHODONTIE\", \"actif\": true, \"version\": 0}"),
                HttpStatus.NOT_FOUND,
                "AGENDA_PRATICIEN_INTROUVABLE");

        String libelle = jdbc.sql("select libelle from fauteuil where id = ?")
                .param(fauteuil)
                .query(String.class)
                .single();
        probleme(
                post(admin, "/api/v1/agenda/fauteuils", "{\"libelle\": \"  %s \"}".formatted(libelle.toUpperCase())),
                HttpStatus.CONFLICT,
                "AGENDA_FAUTEUIL_EN_DOUBLE");
        MvcTestResult renomme = put(
                admin,
                "/api/v1/agenda/fauteuils/" + fauteuil,
                "{\"libelle\": \"%s bis\", \"actif\": true, \"version\": 0}".formatted(libelle));
        assertThat(renomme).hasStatusOk();
        probleme(
                put(admin, "/api/v1/agenda/fauteuils/" + fauteuil, "{\"libelle\": \"Sans version\"}"),
                HttpStatus.UNPROCESSABLE_CONTENT,
                "AGENDA_VERSION_OBLIGATOIRE");
        probleme(
                put(
                        admin,
                        "/api/v1/agenda/fauteuils/" + UUID.randomUUID(),
                        "{\"libelle\": \"Inconnu\", \"actif\": true, \"version\": 0}"),
                HttpStatus.NOT_FOUND,
                "AGENDA_FAUTEUIL_INTROUVABLE");

        assertThat(auditsDe(admin.id(), "PRATICIEN_CREE")).isEqualTo(1);
        assertThat(auditsDe(admin.id(), "PRATICIEN_MODIFIE")).isEqualTo(1);
        assertThat(auditsDe(admin.id(), "FAUTEUIL_CREE")).isEqualTo(1);
        assertThat(auditsDe(admin.id(), "FAUTEUIL_MODIFIE")).isEqualTo(1);
    }

    @Test
    void seulLAdministrateurGereLesRessources() {
        for (Connecte qui : List.of(dentiste, assistant, secretaire)) {
            assertThat(post(qui, "/api/v1/agenda/fauteuils", "{\"libelle\": \"Interdit\"}"))
                    .hasStatus(HttpStatus.FORBIDDEN);
            assertThat(get(qui, "/api/v1/agenda/praticiens/comptes-disponibles"))
                    .hasStatus(HttpStatus.FORBIDDEN);
            assertThat(put(
                            qui,
                            "/api/v1/agenda/praticiens/" + praticien,
                            "{\"specialite\": \"ORTHODONTIE\", \"actif\": false, \"version\": 0}"))
                    .hasStatus(HttpStatus.FORBIDDEN);
        }
    }

    @Test
    void refuseDeDesactiverUneRessourceQuiADesRendezVousAVenir() {
        UUID patient = creerPatient();
        MvcTestResult rdv = planifier(secretaire, patient, praticien, fauteuil, 10, 0);
        assertThat(rdv).hasStatus(HttpStatus.CREATED);

        probleme(
                put(
                        admin,
                        "/api/v1/agenda/praticiens/" + praticien,
                        "{\"specialite\": \"OMNIPRATIQUE\", \"actif\": false, \"version\": 0}"),
                HttpStatus.CONFLICT,
                "AGENDA_RENDEZ_VOUS_A_VENIR");
        probleme(
                put(
                        admin,
                        "/api/v1/agenda/fauteuils/" + fauteuil,
                        "{\"libelle\": \"Désactivé %s\", \"actif\": false, \"version\": 0}"
                                .formatted(UUID.randomUUID().toString().substring(0, 8))),
                HttpStatus.CONFLICT,
                "AGENDA_RENDEZ_VOUS_A_VENIR");

        assertThat(post(
                        secretaire,
                        "/api/v1/agenda/rendez-vous/" + id(rdv) + "/annulation",
                        "{\"cause\": \"CABINET\", \"version\": 0}"))
                .hasStatusOk();
        MvcTestResult desactive = put(
                admin,
                "/api/v1/agenda/praticiens/" + praticien,
                "{\"specialite\": \"OMNIPRATIQUE\", \"actif\": false, \"version\": 0}");
        assertThat(desactive).hasStatusOk();
        assertThat((Boolean) lire(desactive, "$.actif")).isFalse();

        probleme(
                planifier(secretaire, patient, praticien, fauteuil, 11, 0),
                HttpStatus.CONFLICT,
                "AGENDA_PRATICIEN_INACTIF");
    }

    @Test
    void refuseUnFauteuilInactif() {
        assertThat(put(
                        admin,
                        "/api/v1/agenda/fauteuils/" + fauteuil,
                        "{\"libelle\": \"Inactif %s\", \"actif\": false, \"version\": 0}"
                                .formatted(UUID.randomUUID().toString().substring(0, 8))))
                .hasStatusOk();
        probleme(
                planifier(secretaire, creerPatient(), praticien, fauteuil, 10, 0),
                HttpStatus.CONFLICT,
                "AGENDA_FAUTEUIL_INACTIF");
        probleme(
                planifier(secretaire, creerPatient(), praticien, UUID.randomUUID(), 10, 0),
                HttpStatus.NOT_FOUND,
                "AGENDA_FAUTEUIL_INTROUVABLE");
        probleme(
                planifier(secretaire, creerPatient(), UUID.randomUUID(), fauteuil, 10, 0),
                HttpStatus.NOT_FOUND,
                "AGENDA_PRATICIEN_INTROUVABLE");
    }

    // Anti double-réservation

    @Test
    void refuseLaDoubleReservationDuPraticienDuFauteuilEtDuPatient() {
        UUID patient = creerPatient();
        UUID autrePatient = creerPatient();
        UUID autreFauteuil = creerFauteuil();
        UUID autrePraticien = creerPraticien(sessions.ouvrir(Role.DENTISTE).id());

        MvcTestResult premier = planifier(secretaire, patient, praticien, fauteuil, 10, 0);
        assertThat(premier).hasStatus(HttpStatus.CREATED);
        assertThat(lire(premier, "$.statut").toString()).isEqualTo("PLANIFIE");
        assertThat(lire(premier, "$.debutLocal").toString()).isEqualTo(jour.atTime(10, 0) + ":00");

        MvcTestResult memePraticien = post(
                secretaire,
                "/api/v1/agenda/rendez-vous",
                rendezVous(autrePatient, praticien, autreFauteuil, jour.atTime(10, 15), 30, null));
        probleme(memePraticien, HttpStatus.CONFLICT, "AGENDA_CRENEAU_INDISPONIBLE");
        assertThat(lire(memePraticien, "$.detail").toString()).contains("praticien");

        MvcTestResult memeFauteuil = post(
                secretaire,
                "/api/v1/agenda/rendez-vous",
                rendezVous(autrePatient, autrePraticien, fauteuil, jour.atTime(9, 45), 30, null));
        probleme(memeFauteuil, HttpStatus.CONFLICT, "AGENDA_CRENEAU_INDISPONIBLE");
        assertThat(lire(memeFauteuil, "$.detail").toString()).contains("fauteuil");

        MvcTestResult memePatient = post(
                secretaire,
                "/api/v1/agenda/rendez-vous",
                rendezVous(patient, autrePraticien, autreFauteuil, jour.atTime(10, 0), 60, null));
        probleme(memePatient, HttpStatus.CONFLICT, "AGENDA_CRENEAU_INDISPONIBLE");
        assertThat(lire(memePatient, "$.detail").toString()).contains("patient");

        // Deux rendez-vous qui se touchent ne se chevauchent pas.
        assertThat(planifier(secretaire, autrePatient, praticien, fauteuil, 10, 30))
                .hasStatus(HttpStatus.CREATED);
        assertThat(planifier(secretaire, creerPatient(), praticien, fauteuil, 9, 30))
                .hasStatus(HttpStatus.CREATED);
    }

    @Test
    void uneAnnulationLibereLeCreneau() {
        UUID patient = creerPatient();
        MvcTestResult rdv = planifier(secretaire, patient, praticien, fauteuil, 14, 0);
        assertThat(rdv).hasStatus(HttpStatus.CREATED);

        MvcTestResult annule = post(
                secretaire,
                "/api/v1/agenda/rendez-vous/" + id(rdv) + "/annulation",
                "{\"cause\": \"PATIENT\", \"version\": 0}");
        assertThat(annule).hasStatusOk();
        assertThat(lire(annule, "$.statut").toString()).isEqualTo("ANNULE");
        assertThat(lire(annule, "$.causeAnnulation").toString()).isEqualTo("PATIENT");
        assertThat(lire(annule, "$.annuleParNom").toString()).isEqualTo(secretaire.nomAffiche());

        assertThat(planifier(secretaire, creerPatient(), praticien, fauteuil, 14, 0))
                .hasStatus(HttpStatus.CREATED);
        assertThat(evenements.stream(RendezVousAnnule.class))
                .anyMatch(evenement -> evenement.rendezVousId().valeur().equals(id(rdv)));
    }

    // Règles de créneau

    @Test
    void appliqueLesReglesDeCreneau() {
        UUID patient = creerPatient();
        String uri = "/api/v1/agenda/rendez-vous";
        LocalDate dimanche = jour.with(TemporalAdjusters.next(DayOfWeek.SUNDAY));

        probleme(
                post(secretaire, uri, rendezVous(patient, praticien, fauteuil, dimanche.atTime(10, 0), 30, null)),
                HttpStatus.UNPROCESSABLE_CONTENT,
                "AGENDA_HORS_HORAIRES");
        probleme(
                post(secretaire, uri, rendezVous(patient, praticien, fauteuil, jour.atTime(18, 45), 30, null)),
                HttpStatus.UNPROCESSABLE_CONTENT,
                "AGENDA_HORS_HORAIRES");
        probleme(
                post(secretaire, uri, rendezVous(patient, praticien, fauteuil, jour.atTime(10, 0), 20, null)),
                HttpStatus.UNPROCESSABLE_CONTENT,
                "AGENDA_DUREE_INVALIDE");
        probleme(
                post(secretaire, uri, rendezVous(patient, praticien, fauteuil, jour.atTime(10, 10), 30, null)),
                HttpStatus.UNPROCESSABLE_CONTENT,
                "AGENDA_DEBUT_INVALIDE");
        probleme(
                post(
                        secretaire,
                        uri,
                        rendezVous(
                                patient, praticien, fauteuil, jour.minusYears(1).atTime(10, 0), 30, null)),
                HttpStatus.UNPROCESSABLE_CONTENT,
                "AGENDA_DATE_INVALIDE");
        probleme(
                post(
                        secretaire,
                        uri,
                        rendezVous(
                                patient,
                                praticien,
                                fauteuil,
                                jour.plusMonths(13).atTime(10, 0),
                                30,
                                null)),
                HttpStatus.UNPROCESSABLE_CONTENT,
                "AGENDA_DATE_INVALIDE");
        probleme(
                post(secretaire, uri, rendezVous(null, praticien, fauteuil, jour.atTime(10, 0), 30, null)),
                HttpStatus.UNPROCESSABLE_CONTENT,
                "AGENDA_PATIENT_OBLIGATOIRE");
        probleme(
                post(secretaire, uri, rendezVous(UUID.randomUUID(), praticien, fauteuil, jour.atTime(10, 0), 30, null)),
                HttpStatus.NOT_FOUND,
                "PATIENTS_INTROUVABLE");
        assertThat(post(secretaire, uri, "{\"patientId\": \"%s\"}".formatted(patient)))
                .hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void refuseUnRendezVousPourUnPatientArchive() {
        UUID patient = creerPatient();
        MvcTestResult rdv = planifier(secretaire, patient, praticien, fauteuil, 16, 0);
        assertThat(rdv).hasStatus(HttpStatus.CREATED);
        assertThat(post(secretaire, "/api/v1/patients/" + patient + "/archivage", "{}"))
                .hasStatusOk();

        probleme(
                planifier(secretaire, patient, praticien, fauteuil, 17, 0),
                HttpStatus.CONFLICT,
                "PATIENTS_DOSSIER_ARCHIVE");
        // Ses rendez-vous existants restent lisibles et annulables.
        assertThat(get(secretaire, "/api/v1/agenda/patients/" + patient + "/rendez-vous"))
                .hasStatusOk();
        assertThat(post(
                        secretaire,
                        "/api/v1/agenda/rendez-vous/" + id(rdv) + "/annulation",
                        "{\"cause\": \"CABINET\", \"version\": 0}"))
                .hasStatusOk();
    }

    // Déplacement et verrou optimiste

    @Test
    void deplaceUnRendezVousAvecLaVersionLue() {
        UUID patient = creerPatient();
        MvcTestResult rdv = planifier(secretaire, patient, praticien, fauteuil, 10, 0);
        UUID id = id(rdv);
        String uri = "/api/v1/agenda/rendez-vous/" + id;

        MvcTestResult deplace = put(assistant, uri, rendezVous(null, praticien, fauteuil, jour.atTime(11, 0), 45, 0L));
        assertThat(deplace).hasStatusOk();
        assertThat(lire(deplace, "$.debutLocal").toString()).isEqualTo(jour.atTime(11, 0) + ":00");
        assertThat((Integer) lire(deplace, "$.dureeMinutes")).isEqualTo(45);
        assertThat(version(deplace)).isEqualTo(1);

        probleme(
                put(secretaire, uri, rendezVous(null, praticien, fauteuil, jour.atTime(12, 0), 30, 0L)),
                HttpStatus.CONFLICT,
                "MODIFICATION_CONCURRENTE");
        probleme(
                put(secretaire, uri, rendezVous(null, praticien, fauteuil, jour.atTime(12, 0), 30, null)),
                HttpStatus.UNPROCESSABLE_CONTENT,
                "AGENDA_VERSION_OBLIGATOIRE");
        probleme(
                post(secretaire, uri + "/annulation", "{\"cause\": \"PATIENT\", \"version\": 0}"),
                HttpStatus.CONFLICT,
                "MODIFICATION_CONCURRENTE");
        probleme(
                put(
                        secretaire,
                        "/api/v1/agenda/rendez-vous/" + UUID.randomUUID(),
                        rendezVous(null, praticien, fauteuil, jour.atTime(12, 0), 30, 0L)),
                HttpStatus.NOT_FOUND,
                "AGENDA_RENDEZ_VOUS_INTROUVABLE");

        // Un déplacement sur un créneau occupé est refusé par la base, le rendez-vous reste en place.
        assertThat(planifier(secretaire, creerPatient(), praticien, fauteuil, 15, 0))
                .hasStatus(HttpStatus.CREATED);
        probleme(
                put(secretaire, uri, rendezVous(null, praticien, fauteuil, jour.atTime(15, 0), 30, 1L)),
                HttpStatus.CONFLICT,
                "AGENDA_CRENEAU_INDISPONIBLE");
        assertThat(jdbc.sql("select version from rendez_vous where id = ?")
                        .param(id)
                        .query(Long.class)
                        .single())
                .isEqualTo(1);

        assertThat(evenements.stream(RendezVousDeplace.class))
                .anyMatch(evenement -> evenement.rendezVousId().valeur().equals(id)
                        && evenement
                                .ancienDebut()
                                .equals(jour.atTime(10, 0)
                                        .atZone(Temps.FUSEAU_METIER)
                                        .toInstant()));
    }

    // Cycle de vie et rôles

    @Test
    void meneUnRendezVousJusquATermineSelonLesRoles() {
        UUID patient = creerPatient();
        MvcTestResult rdv = planifier(secretaire, patient, praticien, fauteuil, 9, 0);
        UUID id = id(rdv);

        probleme(transition(secretaire, id, "arrivee", 0), HttpStatus.CONFLICT, "AGENDA_ARRIVEE_PREMATUREE");
        ramenerAMaintenant(id, 10);

        MvcTestResult arrive = transition(secretaire, id, "arrivee", 0);
        assertThat(arrive).hasStatusOk();
        assertThat(lire(arrive, "$.statut").toString()).isEqualTo("ARRIVE");

        assertThat(transition(secretaire, id, "debut", 1)).hasStatus(HttpStatus.FORBIDDEN);
        MvcTestResult enCours = transition(assistant, id, "debut", 1);
        assertThat(enCours).hasStatusOk();
        assertThat(lire(enCours, "$.statut").toString()).isEqualTo("EN_COURS");

        assertThat(transition(assistant, id, "fin", 2)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(transition(secretaire, id, "fin", 2)).hasStatus(HttpStatus.FORBIDDEN);
        MvcTestResult termine = transition(dentiste, id, "fin", 2);
        assertThat(termine).hasStatusOk();
        assertThat(lire(termine, "$.statut").toString()).isEqualTo("TERMINE");

        probleme(
                post(
                        secretaire,
                        "/api/v1/agenda/rendez-vous/" + id + "/annulation",
                        "{\"cause\": \"PATIENT\", \"version\": 3}"),
                HttpStatus.CONFLICT,
                "AGENDA_TRANSITION_INTERDITE");

        assertThat(actionsAuditees(patient))
                .containsSubsequence(
                        "RENDEZ_VOUS_PLANIFIE", "RENDEZ_VOUS_ARRIVE", "RENDEZ_VOUS_COMMENCE", "RENDEZ_VOUS_TERMINE");
        assertThat(evenements.stream(RendezVousPlanifie.class))
                .anyMatch(evenement -> evenement.rendezVousId().valeur().equals(id)
                        && evenement.patientId().valeur().equals(patient)
                        && evenement.praticienId().valeur().equals(praticien));
        assertThat(evenements.stream(RendezVousTermine.class))
                .anyMatch(evenement -> evenement.rendezVousId().valeur().equals(id)
                        && evenement.praticienId().valeur().equals(praticien));
    }

    @Test
    void marqueUneAbsenceQuiLibereLeCreneau() {
        UUID patient = creerPatient();
        UUID id = id(planifier(secretaire, patient, praticien, fauteuil, 9, 0));

        probleme(transition(secretaire, id, "absence", 0), HttpStatus.CONFLICT, "AGENDA_ABSENCE_PREMATUREE");
        ramenerAMaintenant(id, 10);
        MvcTestResult absent = transition(secretaire, id, "absence", 0);
        assertThat(absent).hasStatusOk();
        assertThat(lire(absent, "$.statut").toString()).isEqualTo("ABSENT");
        probleme(transition(secretaire, id, "arrivee", 1), HttpStatus.CONFLICT, "AGENDA_TRANSITION_INTERDITE");
        assertThat(actionsAuditees(patient)).contains("RENDEZ_VOUS_ABSENT");
    }

    @Test
    void lAdministrateurNAccedeAAucunRendezVous() {
        UUID patient = creerPatient();
        UUID id = id(planifier(secretaire, patient, praticien, fauteuil, 10, 0));

        assertThat(get(admin, "/api/v1/agenda/rendez-vous?jour=" + jour)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(get(admin, "/api/v1/agenda/patients/" + patient + "/rendez-vous"))
                .hasStatus(HttpStatus.FORBIDDEN);
        assertThat(planifier(admin, patient, praticien, fauteuil, 11, 0)).hasStatus(HttpStatus.FORBIDDEN);
        for (String action : List.of("annulation", "arrivee", "absence", "debut", "fin")) {
            assertThat(post(
                            admin,
                            "/api/v1/agenda/rendez-vous/" + id + "/" + action,
                            "{\"cause\": \"PATIENT\", \"version\": 0}"))
                    .hasStatus(HttpStatus.FORBIDDEN);
        }
    }

    // Lecture et audit

    @Test
    void afficheLeJourEtLesRendezVousDUnPatientEnJournalisantChaqueLecture() {
        UUID patient = creerPatient();
        UUID id = id(planifier(secretaire, patient, praticien, fauteuil, 10, 0));
        UUID autrePraticien = creerPraticien(sessions.ouvrir(Role.DENTISTE).id());
        assertThat(planifier(secretaire, creerPatient(), autrePraticien, creerFauteuil(), 10, 0))
                .hasStatus(HttpStatus.CREATED);

        long avant = auditsDe(assistant.id(), "AGENDA_CONSULTE");
        MvcTestResult journee = get(assistant, "/api/v1/agenda/rendez-vous?jour=" + jour + "&praticienId=" + praticien);
        assertThat(journee).hasStatusOk();
        assertThat(lire(journee, "$.jour").toString()).isEqualTo(jour.toString());
        List<String> ids = lire(journee, "$.rendezVous[*].id");
        assertThat(ids).containsExactly(id.toString());
        assertThat(lire(journee, "$.rendezVous[0].patient.nom").toString()).isEqualTo("Agenda");
        assertThat(corps(journee)).doesNotContain("allergie", "antecedent");
        assertThat(auditsDe(assistant.id(), "AGENDA_CONSULTE")).isEqualTo(avant + 1);

        MvcTestResult toutLeCabinet = get(secretaire, "/api/v1/agenda/rendez-vous?jour=" + jour);
        List<String> praticiens = lire(toutLeCabinet, "$.rendezVous[*].praticienId");
        assertThat(praticiens).contains(praticien.toString(), autrePraticien.toString());

        MvcTestResult duPatient = get(dentiste, "/api/v1/agenda/patients/" + patient + "/rendez-vous");
        assertThat(duPatient).hasStatusOk();
        List<String> duPatientIds = lire(duPatient, "$[*].id");
        assertThat(duPatientIds).containsExactly(id.toString());
        probleme(
                get(dentiste, "/api/v1/agenda/patients/" + UUID.randomUUID() + "/rendez-vous"),
                HttpStatus.NOT_FOUND,
                "PATIENTS_INTROUVABLE");

        assertThat(actionsAuditees(patient))
                .containsSubsequence("RENDEZ_VOUS_PLANIFIE", "RENDEZ_VOUS_PATIENT_CONSULTES");
        Long sansNom = jdbc.sql("select count(*) from entree_audit where action = 'AGENDA_CONSULTE'"
                        + " and (patient_id is not null or ressource_id is not null)")
                .query(Long.class)
                .single();
        assertThat(sansNom).isZero();
    }

    @Test
    void exposeLesHorairesDOuvertureATousLesRoles() {
        for (Connecte qui : List.of(dentiste, assistant, secretaire, admin)) {
            assertThat(get(qui, "/api/v1/agenda/horaires")).hasStatusOk();
        }
        MvcTestResult horaires = get(secretaire, "/api/v1/agenda/horaires");
        assertThat(lire(horaires, "$.jours[0].jour").toString()).isEqualTo("MONDAY");
        assertThat(lire(horaires, "$.jours[0].plages[0].debut").toString()).isEqualTo("08:30:00");
        assertThat(lire(horaires, "$.jours[0].plages[0].fin").toString()).isEqualTo("19:00:00");
        List<String> jours = lire(horaires, "$.jours[*].jour");
        assertThat(jours).hasSize(6).doesNotContain("SUNDAY");
        assertThat((Integer) lire(horaires, "$.pasMinutes")).isEqualTo(15);
        assertThat((Integer) lire(horaires, "$.dureeMaximaleMinutes")).isEqualTo(240);
    }

    @Test
    void litUneSemaineEnUneSeuleConsultationJournalisee() {
        UUID patient = creerPatient();
        UUID premier = id(planifier(secretaire, patient, praticien, fauteuil, 10, 0));
        LocalDate lendemain = jour.plusDays(1);
        UUID second = id(post(
                secretaire,
                "/api/v1/agenda/rendez-vous",
                rendezVous(patient, praticien, fauteuil, lendemain.atTime(11, 0), 30, null)));

        long avant = auditsDe(dentiste.id(), "AGENDA_CONSULTE");
        MvcTestResult semaine = get(
                dentiste,
                "/api/v1/agenda/rendez-vous?du=" + jour + "&au=" + jour.plusDays(6) + "&praticienId=" + praticien);
        assertThat(semaine).hasStatusOk();
        assertThat(lire(semaine, "$.du").toString()).isEqualTo(jour.toString());
        assertThat(lire(semaine, "$.au").toString()).isEqualTo(jour.plusDays(6).toString());
        List<String> ids = lire(semaine, "$.rendezVous[*].id");
        assertThat(ids).containsExactly(premier.toString(), second.toString());
        assertThat(lire(semaine, "$.rendezVous[1].patient.nom").toString()).isEqualTo("Agenda");
        assertThat(auditsDe(dentiste.id(), "AGENDA_CONSULTE")).isEqualTo(avant + 1);

        MvcTestResult unJour = get(
                dentiste,
                "/api/v1/agenda/rendez-vous?du=" + lendemain + "&au=" + lendemain + "&praticienId=" + praticien);
        List<String> idsDuJour = lire(unJour, "$.rendezVous[*].id");
        assertThat(idsDuJour).containsExactly(second.toString());

        probleme(
                get(dentiste, "/api/v1/agenda/rendez-vous?du=" + jour + "&au=" + jour.plusDays(7)),
                HttpStatus.UNPROCESSABLE_CONTENT,
                "AGENDA_PERIODE_INVALIDE");
        probleme(
                get(dentiste, "/api/v1/agenda/rendez-vous?du=" + jour + "&au=" + jour.minusDays(1)),
                HttpStatus.UNPROCESSABLE_CONTENT,
                "AGENDA_PERIODE_INVALIDE");
        assertThat(get(admin, "/api/v1/agenda/rendez-vous?du=" + jour + "&au=" + jour))
                .hasStatus(HttpStatus.FORBIDDEN);
    }
}
