package fr.dentaflow.odontogramme.domaine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.dentaflow.commun.ErreurMetier;
import fr.dentaflow.commun.Montant;
import fr.dentaflow.odontogramme.domaine.ActeRealise.Seance;
import fr.dentaflow.odontogramme.domaine.ActeRealise.TarifFige;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Notation FDI, faces, cycle de vie d'un constat et actes réalisés en ajout seul. */
class SchemaDentaireDomaineTest {

    private static final Instant MAINTENANT = Instant.parse("2027-03-01T08:00:00Z");
    private static final Instant PLUS_TARD = Instant.parse("2027-03-01T09:00:00Z");
    private static final LocalDate AUJOURDHUI = LocalDate.parse("2027-03-01");
    private static final UUID PATIENT = UUID.randomUUID();
    private static final Auteur DENTISTE = new Auteur(UUID.randomUUID(), "Dr Fictif");
    private static final Auteur ASSISTANT = new Auteur(UUID.randomUUID(), "Assistant Fictif");
    private static final Seance SEANCE = new Seance(PATIENT, UUID.randomUUID(), UUID.randomUUID());
    private static final TarifFige OBTURATION =
            new TarifFige("DFOB002", "Obturation de deux faces", true, true, Montant.de("70.00"), Montant.de("45.38"));
    private static final TarifFige CONSULTATION = new TarifFige(
            "DFCO001", "Consultation de contrôle", false, false, Montant.de("30.00"), Montant.de("23.00"));

    private static void refuse(Runnable action, String code) {
        assertThatThrownBy(action::run)
                .isInstanceOf(ErreurMetier.class)
                .extracting(erreur -> ((ErreurMetier) erreur).code())
                .isEqualTo(code);
    }

    // Notation FDI

    @ParameterizedTest
    @ValueSource(ints = {11, 18, 21, 28, 31, 38, 41, 48, 51, 55, 61, 65, 71, 75, 81, 85})
    void accepteLesDentsPermanentesEtTemporaires(int numero) {
        assertThat(new NumeroDent(numero).valeur()).isEqualTo(numero);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 9, 10, 19, 20, 49, 50, 56, 66, 76, 86, 90, 91, 100, -11})
    void refuseUnNumeroHorsNotationFdi(int numero) {
        refuse(() -> new NumeroDent(numero), "ODONTOGRAMME_DENT_INVALIDE");
    }

    @Test
    void distingueLaDentureTemporaire() {
        assertThat(new NumeroDent(48).temporaire()).isFalse();
        assertThat(new NumeroDent(51).temporaire()).isTrue();
        assertThat(NumeroDent.ou(null)).isNull();
        assertThat(NumeroDent.ou(36)).isEqualTo(new NumeroDent(36));
    }

    // Faces

    @Test
    void ecritLesFacesDansLOrdreUsuelSansDoublon() {
        assertThat(Faces.normaliser(List.of("d", " o ", "M", "D"))).isEqualTo("MOD");
        assertThat(Faces.normaliser(List.of("L", "V"))).isEqualTo("VL");
        assertThat(Faces.normaliser(List.of())).isNull();
        assertThat(Faces.normaliser(null)).isNull();
    }

    @Test
    void refuseUneFaceInconnue() {
        refuse(() -> Faces.normaliser(List.of("M", "X")), "ODONTOGRAMME_FACE_INVALIDE");
        refuse(() -> Faces.normaliser(Arrays.asList("M", null)), "ODONTOGRAMME_FACE_INVALIDE");
    }

    // Constats

    @Test
    void unConstatDAssistantAttendLaValidationDUnDentiste() {
        Constat constat = Constat.saisir(
                PATIENT, new NumeroDent(36), EtatDentaire.CARIEE, "  Face occlusale  ", ASSISTANT, false, MAINTENANT);

        assertThat(constat.statut()).isEqualTo(StatutConstat.A_VALIDER);
        assertThat(constat.commentaire()).isEqualTo("Face occlusale");
        assertThat(constat.auteurNom()).isEqualTo("Assistant Fictif");
        assertThat(constat.traiteLe()).isNull();

        constat.valider(DENTISTE, PLUS_TARD);

        assertThat(constat.statut()).isEqualTo(StatutConstat.VALIDE);
        assertThat(constat.traiteParNom()).isEqualTo("Dr Fictif");
        assertThat(constat.traiteLe()).isEqualTo(PLUS_TARD);
    }

    @Test
    void unConstatDeDentisteEstValideDOffice() {
        Constat constat =
                Constat.saisir(PATIENT, new NumeroDent(11), EtatDentaire.SAINE, " ", DENTISTE, true, MAINTENANT);

        assertThat(constat.statut()).isEqualTo(StatutConstat.VALIDE);
        assertThat(constat.commentaire()).isNull();
        assertThat(constat.traiteLe()).isEqualTo(MAINTENANT);
        refuse(() -> constat.valider(DENTISTE, PLUS_TARD), "ODONTOGRAMME_CONSTAT_DEJA_TRAITE");
    }

    @Test
    void unConstatRejeteGardeSonMotifEtNeSeTraitePlus() {
        Constat constat =
                Constat.saisir(PATIENT, new NumeroDent(46), EtatDentaire.FRACTUREE, null, ASSISTANT, false, MAINTENANT);

        refuse(() -> constat.rejeter(DENTISTE, " x ", PLUS_TARD), "ODONTOGRAMME_MOTIF_INVALIDE");
        constat.rejeter(DENTISTE, " Dent saine à la radio ", PLUS_TARD);

        assertThat(constat.statut()).isEqualTo(StatutConstat.REJETE);
        assertThat(constat.motifRejet()).isEqualTo("Dent saine à la radio");
        refuse(() -> constat.valider(DENTISTE, PLUS_TARD), "ODONTOGRAMME_CONSTAT_DEJA_TRAITE");
        refuse(() -> constat.rejeter(DENTISTE, "Autre motif", PLUS_TARD), "ODONTOGRAMME_CONSTAT_DEJA_TRAITE");
    }

    @Test
    void refuseUnCommentaireTropLong() {
        refuse(
                () -> Constat.saisir(
                        PATIENT, new NumeroDent(11), EtatDentaire.SAINE, "a".repeat(301), DENTISTE, true, MAINTENANT),
                "ODONTOGRAMME_COMMENTAIRE_TROP_LONG");
        Constat aValider = Constat.saisir(
                PATIENT, new NumeroDent(11), EtatDentaire.SAINE, "a".repeat(300), ASSISTANT, false, MAINTENANT);
        refuse(() -> aValider.rejeter(DENTISTE, "a".repeat(301), MAINTENANT), "ODONTOGRAMME_MOTIF_INVALIDE");
    }

    // Actes réalisés

    @Test
    void unActeFigeLeTarifEtRecopieLaSeance() {
        ActeRealise acte =
                ActeRealise.realiser(SEANCE, OBTURATION, new NumeroDent(36), "MO", DENTISTE, AUJOURDHUI, MAINTENANT);

        assertThat(acte.nature()).isEqualTo(NatureActe.REALISE);
        assertThat(acte.patientId()).isEqualTo(PATIENT);
        assertThat(acte.rendezVousId()).isEqualTo(SEANCE.rendezVousId());
        assertThat(acte.praticienId()).isEqualTo(SEANCE.praticienId());
        assertThat(acte.dent()).isEqualTo(new NumeroDent(36));
        assertThat(acte.faces()).isEqualTo("MO");
        assertThat(acte.code()).isEqualTo("DFOB002");
        assertThat(acte.libelle()).isEqualTo("Obturation de deux faces");
        assertThat(acte.invasif()).isTrue();
        assertThat(acte.montant()).isEqualTo(Montant.de("70.00"));
        assertThat(acte.baseRemboursement()).isEqualTo(Montant.de("45.38"));
        assertThat(acte.dateActe()).isEqualTo(AUJOURDHUI);
        assertThat(acte.auteurId()).isEqualTo(DENTISTE.id());
        assertThat(acte.auteurNom()).isEqualTo("Dr Fictif");
        assertThat(acte.enregistreLe()).isEqualTo(MAINTENANT);
        assertThat(acte.acteAnnuleId()).isNull();
        assertThat(acte.motifAnnulation()).isNull();
    }

    @Test
    void unActeSansDentNIndiqueNiDentNiFace() {
        ActeRealise consultation =
                ActeRealise.realiser(SEANCE, CONSULTATION, null, null, DENTISTE, AUJOURDHUI, MAINTENANT);

        assertThat(consultation.dent()).isNull();
        assertThat(consultation.invasif()).isFalse();
        refuse(
                () -> ActeRealise.realiser(
                        SEANCE, CONSULTATION, new NumeroDent(11), null, DENTISTE, AUJOURDHUI, MAINTENANT),
                "ODONTOGRAMME_DENT_INATTENDUE");
        refuse(
                () -> ActeRealise.realiser(SEANCE, CONSULTATION, null, "M", DENTISTE, AUJOURDHUI, MAINTENANT),
                "ODONTOGRAMME_DENT_INATTENDUE");
        refuse(
                () -> ActeRealise.realiser(SEANCE, OBTURATION, null, null, DENTISTE, AUJOURDHUI, MAINTENANT),
                "ODONTOGRAMME_DENT_OBLIGATOIRE");
    }

    @Test
    void unActeOublieGardeSonMotifEtLaDateDuSoin() {
        LocalDate jourDuSoin = AUJOURDHUI.minusDays(3);
        ActeRealise acte = ActeRealise.ajouterApresSeance(
                SEANCE, OBTURATION, new NumeroDent(36), "O", "  Oubli de saisie  ", DENTISTE, jourDuSoin, MAINTENANT);

        assertThat(acte.nature()).isEqualTo(NatureActe.REALISE);
        assertThat(acte.motifAjout()).isEqualTo("Oubli de saisie");
        assertThat(acte.ajouteApresSeance()).isTrue();
        assertThat(acte.dateActe()).isEqualTo(jourDuSoin);
        assertThat(ActeRealise.realiser(SEANCE, CONSULTATION, null, null, DENTISTE, AUJOURDHUI, MAINTENANT)
                        .ajouteApresSeance())
                .isFalse();
        refuse(
                () -> ActeRealise.ajouterApresSeance(
                        SEANCE, CONSULTATION, null, null, " ", DENTISTE, jourDuSoin, MAINTENANT),
                "ODONTOGRAMME_MOTIF_INVALIDE");
        // Une annulation ne recopie pas le motif d'ajout : la base le réserve aux actes réalisés.
        assertThat(acte.annuler(DENTISTE, "Erreur", AUJOURDHUI, PLUS_TARD).motifAjout())
                .isNull();
    }

    @Test
    void uneAnnulationRecopieLActeSansLeModifier() {
        ActeRealise acte =
                ActeRealise.realiser(SEANCE, OBTURATION, new NumeroDent(36), "MO", DENTISTE, AUJOURDHUI, MAINTENANT);

        ActeRealise annulation = acte.annuler(DENTISTE, "  Erreur de dent  ", AUJOURDHUI, PLUS_TARD);

        assertThat(annulation.id()).isNotEqualTo(acte.id());
        assertThat(annulation.nature()).isEqualTo(NatureActe.ANNULATION);
        assertThat(annulation.acteAnnuleId()).isEqualTo(acte.id());
        assertThat(annulation.motifAnnulation()).isEqualTo("Erreur de dent");
        assertThat(annulation.rendezVousId()).isEqualTo(acte.rendezVousId());
        assertThat(annulation.praticienId()).isEqualTo(acte.praticienId());
        assertThat(annulation.patientId()).isEqualTo(acte.patientId());
        assertThat(annulation.dent()).isEqualTo(acte.dent());
        assertThat(annulation.faces()).isEqualTo("MO");
        assertThat(annulation.code()).isEqualTo("DFOB002");
        assertThat(annulation.libelle()).isEqualTo(acte.libelle());
        assertThat(annulation.invasif()).isTrue();
        assertThat(annulation.montant()).isEqualTo(acte.montant());
        assertThat(annulation.baseRemboursement()).isEqualTo(acte.baseRemboursement());
        assertThat(annulation.dateActe()).isEqualTo(AUJOURDHUI);
        assertThat(annulation.enregistreLe()).isEqualTo(PLUS_TARD);
        assertThat(acte.nature()).isEqualTo(NatureActe.REALISE);
        assertThat(acte.acteAnnuleId()).isNull();
    }

    @Test
    void seulLAuteurAnnuleEtUneAnnulationNeSAnnulePas() {
        ActeRealise acte = ActeRealise.realiser(SEANCE, CONSULTATION, null, null, DENTISTE, AUJOURDHUI, MAINTENANT);
        Auteur autreDentiste = new Auteur(UUID.randomUUID(), "Dr Autre");

        refuse(
                () -> acte.annuler(autreDentiste, "Erreur", AUJOURDHUI, PLUS_TARD),
                "ODONTOGRAMME_ANNULATION_AUTRE_AUTEUR");
        refuse(() -> acte.annuler(DENTISTE, "", AUJOURDHUI, PLUS_TARD), "ODONTOGRAMME_MOTIF_INVALIDE");
        ActeRealise annulation = acte.annuler(DENTISTE, "Erreur", AUJOURDHUI, PLUS_TARD);
        refuse(
                () -> annulation.annuler(DENTISTE, "Erreur", AUJOURDHUI, PLUS_TARD),
                "ODONTOGRAMME_ANNULATION_NON_ANNULABLE");
    }

    @Test
    void unAuteurAUnNomValide() {
        assertThatThrownBy(() -> new Auteur(UUID.randomUUID(), " ")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Auteur(UUID.randomUUID(), "a".repeat(101)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(new Auteur(UUID.randomUUID(), "a".repeat(100)).nom()).hasSize(100);
    }
}
