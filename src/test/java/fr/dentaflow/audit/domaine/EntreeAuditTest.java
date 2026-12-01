package fr.dentaflow.audit.domaine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.dentaflow.audit.Acteur;
import fr.dentaflow.audit.EvenementAudit;
import fr.dentaflow.audit.ResultatAudit;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class EntreeAuditTest {

    static final Instant MAINTENANT = Instant.parse("2026-12-01T09:15:30.123456789Z");
    static final Acteur ADMIN =
            new Acteur(UUID.fromString("01900000-0000-7000-8000-000000000001"), "Admin Fictif", "ADMIN");
    static final UUID COMPTE = UUID.fromString("01900000-0000-7000-8000-000000000002");
    static final UUID ID = UUID.fromString("01900000-0000-7000-8000-000000000003");

    static EntreeAudit premiere() {
        return EntreeAudit.suivante(
                Maillon.ORIGINE,
                ID,
                MAINTENANT,
                EvenementAudit.succes("COMPTE_CREE").par(ADMIN).sur("COMPTE", COMPTE),
                "10.0.0.1");
    }

    @Test
    void laPremiereEntreeSeRattacheALOrigine() {
        EntreeAudit entree = premiere();

        assertThat(entree.numero()).isEqualTo(1);
        assertThat(entree.empreintePrecedente()).isEqualTo("0".repeat(64));
        assertThat(entree.empreinte()).matches("[0-9a-f]{64}").isEqualTo(entree.empreinteRecalculee());
        assertThat(entree.maillon()).isEqualTo(new Maillon(1, entree.empreinte()));
    }

    @Test
    void recopieLEvenementEtFigeLActeur() {
        EntreeAudit entree = premiere();

        assertThat(entree.id()).isEqualTo(ID);
        assertThat(entree.utilisateurId()).isEqualTo(ADMIN.id());
        assertThat(entree.nomAffiche()).isEqualTo("Admin Fictif");
        assertThat(entree.role()).isEqualTo("ADMIN");
        assertThat(entree.action()).isEqualTo("COMPTE_CREE");
        assertThat(entree.typeRessource()).isEqualTo("COMPTE");
        assertThat(entree.ressourceId()).isEqualTo(COMPTE);
        assertThat(entree.patientId()).isNull();
        assertThat(entree.resultat()).isEqualTo(ResultatAudit.SUCCES);
        assertThat(entree.motif()).isNull();
        assertThat(entree.adresseIp()).isEqualTo("10.0.0.1");
    }

    @Test
    void tronqueLHorodatageALaMicrosecondeCommePostgresql() {
        assertThat(premiere().horodatage()).isEqualTo(Instant.parse("2026-12-01T09:15:30.123456Z"));
    }

    @Test
    void uneEntreeAnonymeNAPasDActeur() {
        EntreeAudit entree = EntreeAudit.suivante(
                Maillon.ORIGINE, ID, MAINTENANT, EvenementAudit.echec("CONNEXION_ECHOUEE", "COMPTE_INCONNU"), null);

        assertThat(entree.utilisateurId()).isNull();
        assertThat(entree.nomAffiche()).isNull();
        assertThat(entree.role()).isNull();
        assertThat(entree.resultat()).isEqualTo(ResultatAudit.ECHEC);
        assertThat(entree.motif()).isEqualTo("COMPTE_INCONNU");
        assertThat(entree.empreinte()).isEqualTo(entree.empreinteRecalculee());
    }

    @Test
    void laSuivanteSeRattacheAuMaillonPrecedent() {
        EntreeAudit premiere = premiere();
        EntreeAudit seconde = EntreeAudit.suivante(
                premiere.maillon(), UUID.randomUUID(), MAINTENANT, EvenementAudit.succes("DECONNEXION"), null);

        assertThat(seconde.numero()).isEqualTo(2);
        assertThat(seconde.empreintePrecedente()).isEqualTo(premiere.empreinte());
        assertThat(seconde.empreinte()).isNotEqualTo(premiere.empreinte());
    }

    @Test
    void lEmpreinteEstDeterministe() {
        assertThat(premiere().empreinte()).isEqualTo(premiere().empreinte());
    }

    @Test
    void chaqueChampChangeLEmpreinte() {
        EntreeAudit e = premiere();
        String origine = e.empreinte();
        UUID autre = UUID.randomUUID();

        assertThat(java.util.List.of(
                        copie(
                                e,
                                2,
                                e.id(),
                                e.horodatage(),
                                e.utilisateurId(),
                                e.nomAffiche(),
                                e.role(),
                                e.action(),
                                e.typeRessource(),
                                e.ressourceId(),
                                e.patientId(),
                                e.resultat(),
                                e.motif(),
                                e.adresseIp(),
                                e.empreintePrecedente()),
                        copie(
                                e,
                                1,
                                autre,
                                e.horodatage(),
                                e.utilisateurId(),
                                e.nomAffiche(),
                                e.role(),
                                e.action(),
                                e.typeRessource(),
                                e.ressourceId(),
                                e.patientId(),
                                e.resultat(),
                                e.motif(),
                                e.adresseIp(),
                                e.empreintePrecedente()),
                        copie(
                                e,
                                1,
                                e.id(),
                                e.horodatage().plusNanos(1000),
                                e.utilisateurId(),
                                e.nomAffiche(),
                                e.role(),
                                e.action(),
                                e.typeRessource(),
                                e.ressourceId(),
                                e.patientId(),
                                e.resultat(),
                                e.motif(),
                                e.adresseIp(),
                                e.empreintePrecedente()),
                        copie(
                                e,
                                1,
                                e.id(),
                                e.horodatage(),
                                autre,
                                e.nomAffiche(),
                                e.role(),
                                e.action(),
                                e.typeRessource(),
                                e.ressourceId(),
                                e.patientId(),
                                e.resultat(),
                                e.motif(),
                                e.adresseIp(),
                                e.empreintePrecedente()),
                        copie(
                                e,
                                1,
                                e.id(),
                                e.horodatage(),
                                e.utilisateurId(),
                                "Autre Nom",
                                e.role(),
                                e.action(),
                                e.typeRessource(),
                                e.ressourceId(),
                                e.patientId(),
                                e.resultat(),
                                e.motif(),
                                e.adresseIp(),
                                e.empreintePrecedente()),
                        copie(
                                e,
                                1,
                                e.id(),
                                e.horodatage(),
                                e.utilisateurId(),
                                e.nomAffiche(),
                                "DENTISTE",
                                e.action(),
                                e.typeRessource(),
                                e.ressourceId(),
                                e.patientId(),
                                e.resultat(),
                                e.motif(),
                                e.adresseIp(),
                                e.empreintePrecedente()),
                        copie(
                                e,
                                1,
                                e.id(),
                                e.horodatage(),
                                e.utilisateurId(),
                                e.nomAffiche(),
                                e.role(),
                                "ROLE_CHANGE",
                                e.typeRessource(),
                                e.ressourceId(),
                                e.patientId(),
                                e.resultat(),
                                e.motif(),
                                e.adresseIp(),
                                e.empreintePrecedente()),
                        copie(
                                e,
                                1,
                                e.id(),
                                e.horodatage(),
                                e.utilisateurId(),
                                e.nomAffiche(),
                                e.role(),
                                e.action(),
                                "PATIENT",
                                e.ressourceId(),
                                e.patientId(),
                                e.resultat(),
                                e.motif(),
                                e.adresseIp(),
                                e.empreintePrecedente()),
                        copie(
                                e,
                                1,
                                e.id(),
                                e.horodatage(),
                                e.utilisateurId(),
                                e.nomAffiche(),
                                e.role(),
                                e.action(),
                                e.typeRessource(),
                                autre,
                                e.patientId(),
                                e.resultat(),
                                e.motif(),
                                e.adresseIp(),
                                e.empreintePrecedente()),
                        copie(
                                e,
                                1,
                                e.id(),
                                e.horodatage(),
                                e.utilisateurId(),
                                e.nomAffiche(),
                                e.role(),
                                e.action(),
                                e.typeRessource(),
                                e.ressourceId(),
                                autre,
                                e.resultat(),
                                e.motif(),
                                e.adresseIp(),
                                e.empreintePrecedente()),
                        copie(
                                e,
                                1,
                                e.id(),
                                e.horodatage(),
                                e.utilisateurId(),
                                e.nomAffiche(),
                                e.role(),
                                e.action(),
                                e.typeRessource(),
                                e.ressourceId(),
                                e.patientId(),
                                ResultatAudit.ECHEC,
                                e.motif(),
                                e.adresseIp(),
                                e.empreintePrecedente()),
                        copie(
                                e,
                                1,
                                e.id(),
                                e.horodatage(),
                                e.utilisateurId(),
                                e.nomAffiche(),
                                e.role(),
                                e.action(),
                                e.typeRessource(),
                                e.ressourceId(),
                                e.patientId(),
                                e.resultat(),
                                "MOTIF",
                                e.adresseIp(),
                                e.empreintePrecedente()),
                        copie(
                                e,
                                1,
                                e.id(),
                                e.horodatage(),
                                e.utilisateurId(),
                                e.nomAffiche(),
                                e.role(),
                                e.action(),
                                e.typeRessource(),
                                e.ressourceId(),
                                e.patientId(),
                                e.resultat(),
                                e.motif(),
                                "10.0.0.2",
                                e.empreintePrecedente()),
                        copie(
                                e,
                                1,
                                e.id(),
                                e.horodatage(),
                                e.utilisateurId(),
                                e.nomAffiche(),
                                e.role(),
                                e.action(),
                                e.typeRessource(),
                                e.ressourceId(),
                                e.patientId(),
                                e.resultat(),
                                e.motif(),
                                e.adresseIp(),
                                "f".repeat(64))))
                .extracting(EntreeAudit::empreinteRecalculee)
                .doesNotContain(origine)
                .doesNotHaveDuplicates();
    }

    @Test
    void leContenuCanoniqueEstSansAmbiguite() {
        assertThat(EntreeAudit.canonique("a|b", null)).isEqualTo("3:a|b|-");
        assertThat(EntreeAudit.canonique("a", "|b", null)).isEqualTo("1:a|2:|b|-");
        assertThat(EntreeAudit.canonique("-")).isEqualTo("1:-");
        assertThat(EntreeAudit.canonique((Object) null)).isEqualTo("-");
        assertThat(EntreeAudit.canonique("", 12L)).isEqualTo("0:|2:12");
    }

    @Test
    void unChampAbsentEtUnChampVideDonnentDesEmpreintesDifferentes() {
        EntreeAudit e = premiere();
        EntreeAudit motifVide = copie(
                e,
                1,
                e.id(),
                e.horodatage(),
                e.utilisateurId(),
                e.nomAffiche(),
                e.role(),
                e.action(),
                e.typeRessource(),
                e.ressourceId(),
                e.patientId(),
                e.resultat(),
                "",
                e.adresseIp(),
                e.empreintePrecedente());

        assertThat(motifVide.empreinteRecalculee()).isNotEqualTo(e.empreinte());
    }

    @Test
    void refuseUneEntreeIncomplete() {
        EntreeAudit e = premiere();

        assertThatThrownBy(() -> copie(
                        e,
                        0,
                        e.id(),
                        e.horodatage(),
                        null,
                        null,
                        null,
                        e.action(),
                        null,
                        null,
                        null,
                        e.resultat(),
                        null,
                        null,
                        e.empreintePrecedente()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> copie(
                        e,
                        1,
                        null,
                        e.horodatage(),
                        null,
                        null,
                        null,
                        e.action(),
                        null,
                        null,
                        null,
                        e.resultat(),
                        null,
                        null,
                        e.empreintePrecedente()))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> copie(
                        e,
                        1,
                        e.id(),
                        null,
                        null,
                        null,
                        null,
                        e.action(),
                        null,
                        null,
                        null,
                        e.resultat(),
                        null,
                        null,
                        e.empreintePrecedente()))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> copie(
                        e,
                        1,
                        e.id(),
                        e.horodatage(),
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        e.resultat(),
                        null,
                        null,
                        e.empreintePrecedente()))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> copie(
                        e,
                        1,
                        e.id(),
                        e.horodatage(),
                        null,
                        null,
                        null,
                        e.action(),
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        e.empreintePrecedente()))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> copie(
                        e,
                        1,
                        e.id(),
                        e.horodatage(),
                        null,
                        null,
                        null,
                        e.action(),
                        null,
                        null,
                        null,
                        e.resultat(),
                        null,
                        null,
                        null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new EntreeAudit(
                        1,
                        e.id(),
                        e.horodatage(),
                        null,
                        null,
                        null,
                        e.action(),
                        null,
                        null,
                        null,
                        e.resultat(),
                        null,
                        null,
                        e.empreintePrecedente(),
                        null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> EntreeAudit.suivante(null, ID, MAINTENANT, EvenementAudit.succes("DECONNEXION"), null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> EntreeAudit.suivante(Maillon.ORIGINE, ID, MAINTENANT, null, null))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void unMaillonANumeroPositifEtEmpreinte() {
        assertThat(Maillon.ORIGINE).isEqualTo(new Maillon(0, "0".repeat(64)));
        assertThatThrownBy(() -> new Maillon(-1, "a")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Maillon(1, null)).isInstanceOf(NullPointerException.class);
    }

    /** Entrée au contenu donné, gardant l'empreinte stockée de {@code modele}. */
    @SuppressWarnings("java:S107")
    static EntreeAudit copie(
            EntreeAudit modele,
            long numero,
            UUID id,
            Instant horodatage,
            UUID utilisateurId,
            String nomAffiche,
            String role,
            String action,
            String typeRessource,
            UUID ressourceId,
            UUID patientId,
            ResultatAudit resultat,
            String motif,
            String adresseIp,
            String empreintePrecedente) {
        return new EntreeAudit(
                numero,
                id,
                horodatage,
                utilisateurId,
                nomAffiche,
                role,
                action,
                typeRessource,
                ressourceId,
                patientId,
                resultat,
                motif,
                adresseIp,
                empreintePrecedente,
                modele.empreinte());
    }
}
