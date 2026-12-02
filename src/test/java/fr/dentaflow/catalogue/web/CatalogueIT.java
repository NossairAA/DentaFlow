package fr.dentaflow.catalogue.web;

import static fr.dentaflow.identite.SessionsFictives.avecCsrf;
import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import fr.dentaflow.TestIntegration;
import fr.dentaflow.catalogue.CatalogueActes;
import fr.dentaflow.catalogue.TarifEnVigueur;
import fr.dentaflow.commun.Montant;
import fr.dentaflow.commun.Temps;
import fr.dentaflow.identite.Role;
import fr.dentaflow.identite.SessionsFictives;
import fr.dentaflow.identite.SessionsFictives.Connecte;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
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
 * Catalogue sur l'application complète et PostgreSQL : gestion par l'administrateur, lecture par tous
 * les rôles, tarifs datés sans effet rétroactif, verrou optimiste, audit et API publique.
 *
 * <p>Chaque test crée ses actes avec un code tiré au hasard : la base est partagée par toute la suite.
 */
@AutoConfigureMockMvc
class CatalogueIT extends TestIntegration {

    private static final String URL = "/api/v1/catalogue/actes";

    @Autowired
    MockMvcTester mvc;

    @Autowired
    ApplicationContext contexte;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    Clock horloge;

    @Autowired
    CatalogueActes catalogue;

    private Connecte dentiste;
    private Connecte assistant;
    private Connecte secretaire;
    private Connecte admin;
    private LocalDate aujourdhui;

    @BeforeEach
    void preparer() {
        SessionsFictives sessions = new SessionsFictives(mvc, contexte);
        dentiste = sessions.ouvrir(Role.DENTISTE);
        assistant = sessions.ouvrir(Role.ASSISTANT);
        secretaire = sessions.ouvrir(Role.SECRETAIRE);
        admin = sessions.ouvrir(Role.ADMIN);
        aujourdhui = LocalDate.ofInstant(horloge.instant(), Temps.FUSEAU_METIER);
    }

    // Outils

    private static String codeAuHasard() {
        ThreadLocalRandom hasard = ThreadLocalRandom.current();
        StringBuilder code = new StringBuilder("Z");
        for (int i = 0; i < 3; i++) {
            code.append((char) ('A' + hasard.nextInt(26)));
        }
        return code.append("%03d".formatted(hasard.nextInt(1000))).toString();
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

    private MvcTestResult delete(Connecte qui, String uri) {
        return mvc.delete().uri(uri).session(qui.session()).with(avecCsrf()).exchange();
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

    private static String acte(String code, String montant, String base, LocalDate debut) {
        return """
                {"code": "%s", "libelle": "Acte fictif %s", "porteSurDent": true, "invasif": false,
                 "tarif": {"montant": %s, "baseRemboursement": %s, "debutValidite": "%s"}}""".formatted(code, code, montant, base, debut);
    }

    private static String tarif(String montant, String base, LocalDate debut, Integer version) {
        return """
                {"montant": %s, "baseRemboursement": %s, "debutValidite": "%s", "version": %s}""".formatted(montant, base, debut, version);
    }

    private MvcTestResult creer(String code) {
        MvcTestResult resultat = post(admin, URL, acte(code, "30.00", "23.00", aujourdhui));
        assertThat(resultat).hasStatus(HttpStatus.CREATED);
        return resultat;
    }

    private long auditsDe(UUID utilisateur, String action, String acte) {
        return jdbc.sql(
                        "select count(*) from entree_audit where utilisateur_id = ? and action = ? and ressource_id = ?::uuid")
                .params(utilisateur, action, acte)
                .query(Long.class)
                .single();
    }

    // Gestion par l'administrateur

    @Test
    void lAdministrateurCreeUnActeQueTousLesRolesLisent() {
        String code = codeAuHasard();
        MvcTestResult cree = post(admin, URL, acte(code.toLowerCase(), "30.00", "23.00", aujourdhui));

        assertThat(cree).hasStatus(HttpStatus.CREATED);
        String id = lire(cree, "$.id");
        assertThat(cree.getResponse().getHeader("Location")).isEqualTo(URL + "/" + id);
        assertThat(cree).bodyJson().extractingPath("$.code").isEqualTo(code);
        assertThat(cree).bodyJson().extractingPath("$.actif").isEqualTo(true);
        assertThat(cree).bodyJson().extractingPath("$.porteSurDent").isEqualTo(true);
        assertThat(cree).bodyJson().extractingPath("$.tarifEnVigueur.montant").isEqualTo(30.0);
        assertThat(cree).bodyJson().extractingPath("$.tarifEnVigueur.periode").isEqualTo("EN_VIGUEUR");
        assertThat(cree).bodyJson().extractingPath("$.tarifs.length()").isEqualTo(1);
        assertThat(auditsDe(admin.id(), "ACTE_CATALOGUE_CREE", id)).isEqualTo(1);

        for (Connecte qui : List.of(dentiste, assistant, secretaire, admin)) {
            assertThat(get(qui, URL + "/" + id)).hasStatus(HttpStatus.OK);
            List<String> codes = lire(get(qui, URL), "$[*].code");
            assertThat(codes).contains(code);
        }
    }

    @Test
    void seulLAdministrateurGereLeCatalogue() {
        String id = lire(creer(codeAuHasard()), "$.id");
        for (Connecte qui : List.of(dentiste, assistant, secretaire)) {
            assertThat(post(qui, URL, acte(codeAuHasard(), "30.00", "23.00", aujourdhui)))
                    .hasStatus(HttpStatus.FORBIDDEN);
            assertThat(put(qui, URL + "/" + id, """
                            {"libelle": "Refusé", "porteSurDent": true, "invasif": false, "actif": true, "version": 0}""")).hasStatus(HttpStatus.FORBIDDEN);
            assertThat(post(qui, URL + "/" + id + "/tarifs", tarif("1.00", "1.00", aujourdhui.plusDays(1), 0)))
                    .hasStatus(HttpStatus.FORBIDDEN);
            assertThat(delete(qui, URL + "/" + id + "/tarifs/" + UUID.randomUUID() + "?version=0"))
                    .hasStatus(HttpStatus.FORBIDDEN);
        }
        assertThat(mvc.get().uri(URL).exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void refuseUnCodeEnDoubleOuMalFormeEtUnTarifIncoherent() {
        String code = codeAuHasard();
        creer(code);

        probleme(
                post(admin, URL, acte(code, "30.00", "23.00", aujourdhui)),
                HttpStatus.CONFLICT,
                "CATALOGUE_CODE_EN_DOUBLE");
        probleme(
                post(admin, URL, acte("ZZ12345", "30.00", "23.00", aujourdhui)),
                HttpStatus.UNPROCESSABLE_CONTENT,
                "CATALOGUE_CODE_INVALIDE");
        probleme(
                post(admin, URL, acte(codeAuHasard(), "20.00", "23.00", aujourdhui)),
                HttpStatus.UNPROCESSABLE_CONTENT,
                "CATALOGUE_BASE_SUPERIEURE");
        probleme(
                post(admin, URL, acte(codeAuHasard(), "30.00", "23.00", aujourdhui.minusDays(1))),
                HttpStatus.UNPROCESSABLE_CONTENT,
                "CATALOGUE_TARIF_RETROACTIF");
        assertThat(post(admin, URL, acte(codeAuHasard(), "-1.00", "0.00", aujourdhui)))
                .hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(post(admin, URL, acte(codeAuHasard(), "30.001", "0.00", aujourdhui)))
                .hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void modifieUnActeAvecLaVersionLue() {
        MvcTestResult cree = creer(codeAuHasard());
        String id = lire(cree, "$.id");
        String modification = """
                {"libelle": "Libellé corrigé", "porteSurDent": false, "invasif": true, "actif": false, "version": %d}""";

        int lue = version(cree);

        MvcTestResult modifie = put(admin, URL + "/" + id, modification.formatted(lue));

        assertThat(modifie).hasStatus(HttpStatus.OK);
        assertThat(modifie).bodyJson().extractingPath("$.libelle").isEqualTo("Libellé corrigé");
        assertThat(modifie).bodyJson().extractingPath("$.actif").isEqualTo(false);
        assertThat(modifie).bodyJson().extractingPath("$.version").isEqualTo(lue + 1);
        probleme(
                put(admin, URL + "/" + id, modification.formatted(lue)),
                HttpStatus.CONFLICT,
                "MODIFICATION_CONCURRENTE");
        probleme(
                put(admin, URL + "/" + UUID.randomUUID(), modification.formatted(0)),
                HttpStatus.NOT_FOUND,
                "CATALOGUE_ACTE_INTROUVABLE");
        assertThat(auditsDe(admin.id(), "ACTE_CATALOGUE_MODIFIE", id)).isEqualTo(1);
    }

    // Tarifs datés

    @Test
    void unNouveauTarifCommenceAuPlusTotDemainEtTermineLePrecedent() {
        MvcTestResult cree = creer(codeAuHasard());
        String id = lire(cree, "$.id");
        int lue = version(cree);
        LocalDate demain = aujourdhui.plusDays(1);

        probleme(
                post(admin, URL + "/" + id + "/tarifs", tarif("32.00", "23.00", aujourdhui, lue)),
                HttpStatus.UNPROCESSABLE_CONTENT,
                "CATALOGUE_TARIF_RETROACTIF");
        probleme(
                post(admin, URL + "/" + id + "/tarifs", tarif("32.00", "23.00", demain, null)),
                HttpStatus.UNPROCESSABLE_CONTENT,
                "CATALOGUE_VERSION_OBLIGATOIRE");

        MvcTestResult ajoute = post(admin, URL + "/" + id + "/tarifs", tarif("32.00", "23.00", demain, lue));

        assertThat(ajoute).hasStatus(HttpStatus.OK);
        assertThat(ajoute).bodyJson().extractingPath("$.version").isEqualTo(lue + 1);
        assertThat(ajoute).bodyJson().extractingPath("$.tarifEnVigueur.montant").isEqualTo(30.0);
        assertThat(ajoute).bodyJson().extractingPath("$.tarifs[0].finValidite").isEqualTo(aujourdhui.toString());
        assertThat(ajoute).bodyJson().extractingPath("$.tarifs[1].periode").isEqualTo("A_VENIR");
        assertThat(ajoute).bodyJson().extractingPath("$.tarifs[1].finValidite").isNull();
        probleme(
                post(admin, URL + "/" + id + "/tarifs", tarif("33.00", "23.00", demain.plusDays(1), lue)),
                HttpStatus.CONFLICT,
                "MODIFICATION_CONCURRENTE");
        assertThat(auditsDe(admin.id(), "TARIF_AJOUTE", id)).isEqualTo(1);
    }

    @Test
    void retireLeDernierTarifPrevuMaisJamaisUnTarifEnVigueur() {
        MvcTestResult cree = creer(codeAuHasard());
        String id = lire(cree, "$.id");
        String enVigueur = lire(cree, "$.tarifs[0].id");
        MvcTestResult ajoute =
                post(admin, URL + "/" + id + "/tarifs", tarif("32.00", "23.00", aujourdhui.plusDays(7), version(cree)));
        String prevu = lire(ajoute, "$.tarifs[1].id");
        int lue = version(ajoute);

        probleme(
                delete(admin, URL + "/" + id + "/tarifs/" + enVigueur + "?version=" + lue),
                HttpStatus.UNPROCESSABLE_CONTENT,
                "CATALOGUE_TARIF_COMMENCE");
        MvcTestResult retire = delete(admin, URL + "/" + id + "/tarifs/" + prevu + "?version=" + lue);

        assertThat(retire).hasStatus(HttpStatus.OK);
        assertThat(retire).bodyJson().extractingPath("$.tarifs.length()").isEqualTo(1);
        assertThat(retire).bodyJson().extractingPath("$.tarifs[0].finValidite").isNull();
        assertThat(jdbc.sql("select count(*) from tarif_acte where acte_id = ?::uuid")
                        .param(id)
                        .query(Long.class)
                        .single())
                .isEqualTo(1);
        assertThat(auditsDe(admin.id(), "TARIF_RETIRE", id)).isEqualTo(1);
    }

    @Test
    void laBaseRefuseDeuxTarifsQuiSeChevauchent() {
        String id = lire(creer(codeAuHasard()), "$.id");

        assertThat(insererTarifChevauchant(id)).isFalse();
    }

    private boolean insererTarifChevauchant(String acte) {
        try {
            jdbc.sql("""
                    insert into tarif_acte (id, acte_id, montant, base_remboursement, debut_validite, cree_le)
                    values (gen_random_uuid(), ?::uuid, 10, 5, ?, now())""").params(acte, aujourdhui.plusDays(30)).update();
            return true;
        } catch (org.springframework.dao.DataAccessException erreur) {
            return false;
        }
    }

    // API publique

    @Test
    void lApiPubliqueDonneLeTarifApplicableAUneDate() {
        String code = codeAuHasard();
        MvcTestResult cree = creer(code);
        String id = lire(cree, "$.id");
        LocalDate demain = aujourdhui.plusDays(1);
        MvcTestResult ajoute = post(admin, URL + "/" + id + "/tarifs", tarif("32.50", "23.00", demain, version(cree)));
        assertThat(ajoute).hasStatus(HttpStatus.OK);

        assertThat(catalogue.tarifEnVigueur(code.toLowerCase(), aujourdhui))
                .contains(new TarifEnVigueur(
                        code, "Acte fictif " + code, true, false, Montant.de("30.00"), Montant.de("23.00")));
        assertThat(catalogue.tarifEnVigueur(code, demain).orElseThrow().montant())
                .isEqualTo(Montant.de("32.50"));
        assertThat(catalogue.tarifEnVigueur(code, aujourdhui.minusDays(1))).isEmpty();
        assertThat(catalogue.tarifEnVigueur("ZZZZ999", aujourdhui)).isEmpty();
        assertThat(catalogue.tarifEnVigueur(null, aujourdhui)).isEmpty();

        assertThat(put(admin, URL + "/" + id, """
                        {"libelle": "Désactivé", "porteSurDent": true, "invasif": false, "actif": false, "version": %d}""".formatted(version(ajoute)))).hasStatus(HttpStatus.OK);
        assertThat(catalogue.tarifEnVigueur(code, aujourdhui)).isEmpty();
    }
}
