package fr.dentaflow.facturation.web;

import static fr.dentaflow.identite.SessionsFictives.avecCsrf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import com.jayway.jsonpath.JsonPath;
import fr.dentaflow.TestIntegration;
import fr.dentaflow.agenda.RendezVousTermine;
import fr.dentaflow.commun.ErreurMetier;
import fr.dentaflow.commun.Montant;
import fr.dentaflow.commun.PatientId;
import fr.dentaflow.commun.PraticienId;
import fr.dentaflow.commun.RendezVousId;
import fr.dentaflow.commun.Temps;
import fr.dentaflow.facturation.application.ServiceFacturation;
import fr.dentaflow.facturation.domaine.CompteurNumerotation;
import fr.dentaflow.facturation.domaine.ModePaiement;
import fr.dentaflow.facturation.domaine.TypeNumero;
import fr.dentaflow.identite.Role;
import fr.dentaflow.identite.SessionsFictives;
import fr.dentaflow.identite.SessionsFictives.Connecte;
import fr.dentaflow.identite.UtilisateurConnecte;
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
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Facturation sur l'application complète et PostgreSQL : émission asynchrone à la fin d'un
 * rendez-vous avec actes, montants figés, numérotation sans trou, paiements partiels idempotents,
 * avoirs, matrice des rôles, audit, ajout seul garanti par la base et règlements simultanés.
 *
 * <p>Chaque test crée ses comptes, son praticien, son fauteuil, son patient et ses actes de catalogue.
 * Le rendez-vous EN_COURS est inséré directement, puis terminé par l'API de l'agenda.
 */
@AutoConfigureMockMvc
class FacturationIT extends TestIntegration {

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

    @Autowired
    CompteurNumerotation compteur;

    @Autowired
    PlatformTransactionManager transactions;

    private Connecte dentiste;
    private Connecte assistant;
    private Connecte secretaire;
    private Connecte admin;
    private UUID praticien;
    private UUID fauteuil;
    private UUID patient;
    private String nomPatient;
    private String obturation;
    private String consultation;
    private int rendezVousCrees;

    @BeforeEach
    void preparer() {
        SessionsFictives sessions = new SessionsFictives(mvc, contexte);
        dentiste = sessions.ouvrir(Role.DENTISTE);
        assistant = sessions.ouvrir(Role.ASSISTANT);
        secretaire = sessions.ouvrir(Role.SECRETAIRE);
        admin = sessions.ouvrir(Role.ADMIN);
        praticien = creer(
                admin,
                "/api/v1/agenda/praticiens",
                "{\"utilisateurId\": \"%s\", \"specialite\": \"OMNIPRATIQUE\"}".formatted(dentiste.id()));
        fauteuil = creer(
                admin,
                "/api/v1/agenda/fauteuils",
                "{\"libelle\": \"Facturation %s\"}"
                        .formatted(UUID.randomUUID().toString().substring(0, 8)));
        nomPatient = "Facture" + lettres(6);
        patient = creer(
                secretaire,
                "/api/v1/patients",
                "{\"nom\": \"%s\", \"prenom\": \"Élodie\", \"dateNaissance\": \"1985-03-14\"}".formatted(nomPatient));
        obturation = insererActeCatalogue("Obturation fictive de deux faces", true, "70.00", "45.38");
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

    private MvcTestResult payer(Connecte qui, UUID facture, String cle, String montant, String mode) {
        return mvc.post()
                .uri("/api/v1/factures/%s/paiements".formatted(facture))
                .session(qui.session())
                .with(avecCsrf())
                .header("Idempotency-Key", cle)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"montant\": %s, \"mode\": \"%s\"}".formatted(montant, mode))
                .exchange();
    }

    private MvcTestResult crediter(Connecte qui, UUID facture, String montant, String motif) {
        return post(
                qui,
                "/api/v1/factures/%s/avoirs".formatted(facture),
                "{\"montant\": %s, \"motif\": %s}".formatted(montant, motif == null ? "null" : "\"" + motif + "\""));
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
        String code = "Z" + lettres(3).toUpperCase()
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

    private UUID enregistrerActe(UUID rendezVous, String code, Integer dent) {
        return creer(
                dentiste,
                "/api/v1/patients/%s/actes".formatted(patient),
                "{\"rendezVousId\": \"%s\", \"code\": \"%s\", \"numeroDent\": %s}".formatted(rendezVous, code, dent));
    }

    private void terminer(UUID rendezVous) {
        assertThat(post(dentiste, "/api/v1/agenda/rendez-vous/%s/fin".formatted(rendezVous), "{\"version\": 0}"))
                .hasStatus(HttpStatus.OK);
    }

    /** Attend la facture émise par l'écouteur asynchrone et renvoie son identifiant. */
    private UUID attendreFacture(UUID rendezVous) {
        String uri = "/api/v1/rendez-vous/%s/facture".formatted(rendezVous);
        await().atMost(DELAI_EMISSION)
                .until(() -> get(secretaire, uri).getResponse().getStatus() == 200);
        return UUID.fromString(lire(get(secretaire, uri), "$.id"));
    }

    /** Rendez-vous avec une obturation sur la 36 et une consultation, terminé et facturé. */
    private UUID factureDeDeuxActes() {
        UUID rendezVous = insererRendezVousEnCours();
        enregistrerActe(rendezVous, obturation, 36);
        enregistrerActe(rendezVous, consultation, null);
        terminer(rendezVous);
        return attendreFacture(rendezVous);
    }

    private long audits(String action, UUID ressource) {
        return jdbc.sql("select count(*) from entree_audit where action = ? and ressource_id = ?")
                .params(action, ressource)
                .query(Long.class)
                .single();
    }

    private UtilisateurConnecte secretaireConnectee() {
        return new UtilisateurConnecte(
                secretaire.id(), "secretaire", secretaire.nomAffiche(), Role.SECRETAIRE, false, false, 0);
    }

    private static int anneeCourante(Clock horloge) {
        return LocalDate.ofInstant(horloge.instant(), Temps.FUSEAU_METIER).getYear();
    }

    // Émission

    @Test
    void unRendezVousTermineAvecActesEmetUneFactureAuxMontantsFiges() {
        UUID rendezVous = insererRendezVousEnCours();
        UUID acte = enregistrerActe(rendezVous, obturation, 36);
        enregistrerActe(rendezVous, consultation, null);
        // Un acte annulé n'est pas facturé.
        UUID annule = enregistrerActe(rendezVous, consultation, null);
        assertThat(post(
                        dentiste,
                        "/api/v1/patients/%s/actes/%s/annulation".formatted(patient, annule),
                        "{\"motif\": \"Saisie en double\"}"))
                .hasStatus(HttpStatus.CREATED);
        terminer(rendezVous);
        UUID facture = attendreFacture(rendezVous);

        // Un changement de tarif après l'acte n'a aucun effet sur la facture.
        jdbc.sql("update tarif_acte set montant = 99.00 where acte_id = (select id from acte_catalogue where code = ?)")
                .param(obturation)
                .update();
        MvcTestResult lue = get(secretaire, "/api/v1/factures/" + facture);
        assertThat(lue).hasStatus(HttpStatus.OK);
        assertThat((String) lire(lue, "$.numero")).matches("F-" + anneeCourante(horloge) + "-\\d{6}");
        assertThat((String) lire(lue, "$.patientNom")).isEqualTo(nomPatient);
        assertThat((String) lire(lue, "$.patientPrenom")).isEqualTo("Élodie");
        assertThat((String) lire(lue, "$.praticienNom")).isEqualTo(dentiste.nomAffiche());
        assertThat((String) lire(lue, "$.rendezVousId")).isEqualTo(rendezVous.toString());
        assertThat(nombre(lue, "$.tauxPriseEnCharge")).isEqualTo(0.6);
        assertThat(nombre(lue, "$.montantTotal")).isEqualTo(100.0);
        assertThat(nombre(lue, "$.partPriseEnCharge")).isEqualTo(41.03);
        assertThat(nombre(lue, "$.partPatient")).isEqualTo(58.97);
        assertThat(nombre(lue, "$.resteDu")).isEqualTo(58.97);
        assertThat((String) lire(lue, "$.etat")).isEqualTo("EMISE");
        assertThat((List<String>) lire(lue, "$.lignes[*].code")).containsExactly(obturation, consultation);
        assertThat((Integer) lire(lue, "$.lignes[0].numeroDent")).isEqualTo(36);
        assertThat(nombre(lue, "$.lignes[0].montant")).isEqualTo(70.0);
        assertThat(nombre(lue, "$.lignes[0].partPriseEnCharge")).isEqualTo(27.23);
        assertThat(jdbc.sql("select facture_id from ligne_facture where acte_realise_id = ?")
                        .param(acte)
                        .query(UUID.class)
                        .single())
                .isEqualTo(facture);

        assertThat(audits("FACTURE_EMISE", facture)).isOne();
        assertThat(audits("FACTURE_CONSULTEE", facture)).isGreaterThanOrEqualTo(1);
    }

    @Test
    void pasDActePasDeFactureEtUnRejeuEstSansEffet() {
        UUID sansActe = insererRendezVousEnCours();
        RendezVousTermine evenementSansActe = new RendezVousTermine(
                new RendezVousId(sansActe), new PatientId(patient), new PraticienId(praticien), horloge.instant());
        assertThat(facturation.emettre(evenementSansActe)).isEmpty();
        assertThat(get(secretaire, "/api/v1/rendez-vous/%s/facture".formatted(sansActe)))
                .hasStatus(HttpStatus.NO_CONTENT);

        UUID rendezVous = insererRendezVousEnCours();
        enregistrerActe(rendezVous, consultation, null);
        terminer(rendezVous);
        UUID facture = attendreFacture(rendezVous);
        RendezVousTermine rejeu = new RendezVousTermine(
                new RendezVousId(rendezVous), new PatientId(patient), new PraticienId(praticien), horloge.instant());
        assertThat(facturation.emettre(rejeu)).isEmpty();
        assertThat(jdbc.sql("select count(*) from facture where rendez_vous_id = ?")
                        .param(rendezVous)
                        .query(Long.class)
                        .single())
                .isOne();
        assertThat(audits("FACTURE_EMISE", facture)).isOne();
    }

    @Test
    void laNumerotationEstContinueEtUneTransactionAnnuleeNeConsommePasDeNumero() {
        int annee = anneeCourante(horloge);
        TransactionTemplate transaction = new TransactionTemplate(transactions);
        String avant = transaction.execute(statut -> compteur.suivant(TypeNumero.AVOIR, annee));
        transaction.executeWithoutResult(statut -> {
            compteur.suivant(TypeNumero.AVOIR, annee);
            statut.setRollbackOnly();
        });
        String apres = transaction.execute(statut -> compteur.suivant(TypeNumero.AVOIR, annee));
        assertThat(rang(apres)).isEqualTo(rang(avant) + 1);
        assertThatThrownBy(() -> compteur.suivant(TypeNumero.FACTURE, annee))
                .isInstanceOf(org.springframework.transaction.IllegalTransactionStateException.class);

        factureDeDeuxActes();
        List<String> numeros = jdbc.sql("select numero from facture where numero like ? order by numero")
                .param("F-" + annee + "-%")
                .query(String.class)
                .list();
        for (int i = 0; i < numeros.size(); i++) {
            assertThat(rang(numeros.get(i))).isEqualTo(i + 1);
        }
    }

    private static int rang(String numero) {
        try {
            return Integer.parseInt(numero.substring(numero.lastIndexOf('-') + 1));
        } catch (NumberFormatException e) {
            throw new AssertionError("Numéro sans rang numérique : " + numero, e);
        }
    }

    // Paiements

    @Test
    void desPaiementsPartielsIdempotentsSoldentLaFacture() {
        UUID facture = factureDeDeuxActes();

        MvcTestResult premier = payer(secretaire, facture, "paiement-" + facture, "20.00", "CARTE");
        assertThat(premier).hasStatus(HttpStatus.CREATED);
        assertThat(nombre(premier, "$.resteDu")).isEqualTo(38.97);
        assertThat((String) lire(premier, "$.etat")).isEqualTo("PARTIELLEMENT_PAYEE");
        assertThat((String) lire(premier, "$.paiements[0].mode")).isEqualTo("CARTE");

        MvcTestResult rejoue = payer(secretaire, facture, "paiement-" + facture, "20.00", "CARTE");
        assertThat(rejoue).hasStatus(HttpStatus.OK);
        assertThat(rejoue.getResponse().getHeader("Idempotent-Replayed")).isEqualTo("true");
        assertThat((List<?>) lire(rejoue, "$.paiements")).hasSize(1);
        UUID paiement = UUID.fromString(lire(premier, "$.paiements[0].id"));
        assertThat(audits("PAIEMENT_ENREGISTRE", paiement)).isOne();
        assertThat(audits("PAIEMENT_REJOUE", paiement)).isOne();

        refuse(
                payer(secretaire, facture, "paiement-" + facture, "21.00", "CARTE"),
                HttpStatus.CONFLICT,
                "FACTURATION_CLE_IDEMPOTENCE_REUTILISEE");
        refuse(
                payer(secretaire, facture, "autre-" + facture, "38.98", "ESPECES"),
                HttpStatus.UNPROCESSABLE_CONTENT,
                "FACTURATION_PAIEMENT_SUPERIEUR_AU_RESTE_DU");
        refuse(
                payer(secretaire, facture, "court", "1.00", "ESPECES"),
                HttpStatus.UNPROCESSABLE_CONTENT,
                "FACTURATION_CLE_IDEMPOTENCE_INVALIDE");
        assertThat(payer(secretaire, facture, "decimales-" + facture, "1.001", "ESPECES"))
                .hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(payer(secretaire, facture, "nul-" + facture, "0", "ESPECES")).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(mvc.post()
                        .uri("/api/v1/factures/%s/paiements".formatted(facture))
                        .session(secretaire.session())
                        .with(avecCsrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"montant\": 1.00, \"mode\": \"CARTE\"}")
                        .exchange())
                .hasStatus(HttpStatus.BAD_REQUEST);

        MvcTestResult solde = payer(dentiste, facture, "solde-" + facture, "38.97", "CHEQUE");
        assertThat(solde).hasStatus(HttpStatus.CREATED);
        assertThat(nombre(solde, "$.resteDu")).isZero();
        assertThat(nombre(solde, "$.totalPaiements")).isEqualTo(58.97);
        assertThat((String) lire(solde, "$.etat")).isEqualTo("SOLDEE");
        refuse(
                payer(secretaire, facture, "apres-" + facture, "1.00", "CARTE"),
                HttpStatus.CONFLICT,
                "FACTURATION_FACTURE_SOLDEE");
        refuse(
                payer(secretaire, UUID.randomUUID(), "inconnue-" + facture, "1.00", "CARTE"),
                HttpStatus.NOT_FOUND,
                "FACTURATION_FACTURE_INTROUVABLE");
    }

    @Test
    void deuxPaiementsSimultanesNeDepassentPasLeResteDu() throws Exception {
        UUID facture = factureDeDeuxActes();
        UtilisateurConnecte auteur = secretaireConnectee();
        List<Callable<Boolean>> paiements = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            String cle = "simultane-" + i + "-" + facture;
            paiements.add(() -> {
                try {
                    facturation.encaisser(facture, Montant.de("58.97"), ModePaiement.CARTE, cle, auteur);
                    return true;
                } catch (ErreurMetier refus) {
                    return false;
                }
            });
        }
        List<Boolean> resultats = new ArrayList<>();
        try (ExecutorService executeur = Executors.newFixedThreadPool(2)) {
            for (Future<Boolean> resultat : executeur.invokeAll(paiements)) {
                resultats.add(resultat.get());
            }
        }
        assertThat(resultats).containsExactlyInAnyOrder(true, false);
        assertThat(jdbc.sql("select sum(montant) from paiement where facture_id = ?")
                        .param(facture)
                        .query(Double.class)
                        .single())
                .isEqualTo(58.97);
    }

    // Avoirs

    @Test
    void unAvoirNumeroteReduitLeResteDuSansLeDepasser() {
        UUID facture = factureDeDeuxActes();
        assertThat(payer(secretaire, facture, "avant-avoir-" + facture, "8.97", "ESPECES"))
                .hasStatus(HttpStatus.CREATED);

        MvcTestResult partiel = crediter(secretaire, facture, "20.00", "Consultation facturée à tort");
        assertThat(partiel).hasStatus(HttpStatus.CREATED);
        assertThat((String) lire(partiel, "$.avoirs[0].numero")).matches("A-" + anneeCourante(horloge) + "-\\d{6}");
        assertThat((String) lire(partiel, "$.avoirs[0].motif")).isEqualTo("Consultation facturée à tort");
        assertThat(nombre(partiel, "$.resteDu")).isEqualTo(30.0);
        assertThat((String) lire(partiel, "$.etat")).isEqualTo("PARTIELLEMENT_PAYEE");
        assertThat(audits("AVOIR_EMIS", UUID.fromString(lire(partiel, "$.avoirs[0].id"))))
                .isOne();

        refuse(
                crediter(secretaire, facture, "30.01", "Trop élevé"),
                HttpStatus.UNPROCESSABLE_CONTENT,
                "FACTURATION_AVOIR_SUPERIEUR_AU_RESTE_DU");
        refuse(
                crediter(secretaire, facture, "1.00", "ab"),
                HttpStatus.UNPROCESSABLE_CONTENT,
                "FACTURATION_MOTIF_INVALIDE");
        refuse(
                crediter(secretaire, facture, "1.00", null),
                HttpStatus.UNPROCESSABLE_CONTENT,
                "FACTURATION_MOTIF_INVALIDE");

        MvcTestResult total = crediter(dentiste, facture, "30.00", "Geste commercial fictif");
        assertThat(total).hasStatus(HttpStatus.CREATED);
        assertThat(nombre(total, "$.resteDu")).isZero();
        assertThat(nombre(total, "$.totalAvoirs")).isEqualTo(50.0);
        assertThat((String) lire(total, "$.etat")).isEqualTo("SOLDEE");
        refuse(crediter(secretaire, facture, "1.00", "Encore"), HttpStatus.CONFLICT, "FACTURATION_FACTURE_SOLDEE");
        // La facture elle-même n'a pas changé.
        assertThat(nombre(total, "$.montantTotal")).isEqualTo(100.0);
    }

    // Consultation

    @Test
    void laListeSeFiltreParPatientNumeroEtResteDu() {
        UUID payee = factureDeDeuxActes();
        UUID aRegler = factureDeDeuxActes();
        assertThat(payer(secretaire, payee, "liste-" + payee, "58.97", "VIREMENT"))
                .hasStatus(HttpStatus.CREATED);

        MvcTestResult parNom = get(secretaire, "/api/v1/factures?recherche=" + nomPatient.toUpperCase());
        assertThat(parNom).hasStatus(HttpStatus.OK);
        assertThat((List<String>) lire(parNom, "$.elements[*].id"))
                .containsExactly(aRegler.toString(), payee.toString());
        assertThat((Integer) lire(parNom, "$.total")).isEqualTo(2);

        MvcTestResult filtree = get(secretaire, "/api/v1/factures?aRegler=true&recherche=" + nomPatient);
        assertThat((List<String>) lire(filtree, "$.elements[*].id")).containsExactly(aRegler.toString());
        assertThat((String) lire(filtree, "$.elements[0].etat")).isEqualTo("EMISE");
        assertThat(nombre(filtree, "$.elements[0].resteDu")).isEqualTo(58.97);

        String numero = lire(get(secretaire, "/api/v1/factures/" + payee), "$.numero");
        assertThat((List<String>) lire(get(secretaire, "/api/v1/factures?recherche=" + numero), "$.elements[*].id"))
                .containsExactly(payee.toString());
        // Un joker saisi est retiré : il ne sert pas à élargir la recherche.
        MvcTestResult joker = mvc.get()
                .uri("/api/v1/factures")
                .param("recherche", "%_" + nomPatient)
                .session(secretaire.session())
                .exchange();
        assertThat((Integer) lire(joker, "$.total")).isEqualTo(2);

        MvcTestResult duPatient = get(dentiste, "/api/v1/patients/%s/factures".formatted(patient));
        assertThat((List<String>) lire(duPatient, "$[*].etat")).containsExactly("EMISE", "SOLDEE");
        assertThat(jdbc.sql("select count(*) from entree_audit where action = 'FACTURES_PATIENT_CONSULTEES'"
                                + " and patient_id = ?")
                        .param(patient)
                        .query(Long.class)
                        .single())
                .isOne();
        refuse(
                get(dentiste, "/api/v1/patients/%s/factures".formatted(UUID.randomUUID())),
                HttpStatus.NOT_FOUND,
                "PATIENTS_INTROUVABLE");
        refuse(
                get(dentiste, "/api/v1/factures/" + UUID.randomUUID()),
                HttpStatus.NOT_FOUND,
                "FACTURATION_FACTURE_INTROUVABLE");
        assertThat(get(secretaire, "/api/v1/factures?taille=51")).hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void appliqueLaMatriceDesRoles() {
        UUID facture = factureDeDeuxActes();
        for (Connecte interdit : List.of(assistant, admin)) {
            assertThat(get(interdit, "/api/v1/factures")).hasStatus(HttpStatus.FORBIDDEN);
            assertThat(get(interdit, "/api/v1/factures/" + facture)).hasStatus(HttpStatus.FORBIDDEN);
            assertThat(get(interdit, "/api/v1/patients/%s/factures".formatted(patient)))
                    .hasStatus(HttpStatus.FORBIDDEN);
            assertThat(payer(interdit, facture, "interdit-" + facture, "1.00", "CARTE"))
                    .hasStatus(HttpStatus.FORBIDDEN);
            assertThat(crediter(interdit, facture, "1.00", "Interdit")).hasStatus(HttpStatus.FORBIDDEN);
        }
        assertThat(mvc.get().uri("/api/v1/factures").exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(get(dentiste, "/api/v1/factures")).hasStatus(HttpStatus.OK);
        assertThat(get(secretaire, "/api/v1/factures")).hasStatus(HttpStatus.OK);
    }

    @Test
    void laBaseRefuseToutVidageModificationOuSuppressionDUneFacture() {
        UUID facture = factureDeDeuxActes();
        assertThat(payer(secretaire, facture, "immuable-" + facture, "1.00", "CARTE"))
                .hasStatus(HttpStatus.CREATED);
        assertThat(crediter(secretaire, facture, "1.00", "Avoir fictif")).hasStatus(HttpStatus.CREATED);

        for (String requete : List.of(
                "update facture set montant_total = 0 where id = ?",
                "delete from facture where id = ?",
                "update ligne_facture set montant = 0 where facture_id = ?",
                "delete from ligne_facture where facture_id = ?",
                "update paiement set montant = 0.01 where facture_id = ?",
                "delete from paiement where facture_id = ?",
                "update avoir set montant = 0.01 where facture_id = ?",
                "delete from avoir where facture_id = ?")) {
            assertThatThrownBy(() -> jdbc.sql(requete).param(facture).update())
                    .as(requete)
                    .isInstanceOf(DataAccessException.class);
        }
        assertThatThrownBy(() -> jdbc.sql("delete from compteur_numerotation").update())
                .isInstanceOf(DataAccessException.class);
    }
}
