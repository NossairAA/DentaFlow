package fr.dentaflow.facturation.domaine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.dentaflow.commun.ErreurMetier;
import fr.dentaflow.commun.Montant;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.BigRange;
import net.jqwik.api.constraints.Scale;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Émission d'une facture, prise en charge, situation de règlement, numérotation, paiement et avoir. */
class FacturationDomaineTest {

    private static final Instant MAINTENANT = Instant.parse("2027-03-01T08:00:00Z");
    private static final LocalDate JOUR = LocalDate.parse("2027-03-01");
    private static final BigDecimal SOIXANTE_POUR_CENT = new BigDecimal("0.60");
    private static final Auteur SECRETAIRE = new Auteur(UUID.randomUUID(), "Secrétaire Fictive");
    private static final Facture.Seance SEANCE = new Facture.Seance(
            UUID.randomUUID(), UUID.randomUUID(), "Lefèvre", "Élodie", UUID.randomUUID(), "Dr Fictif", JOUR);

    private static ActeAFacturer acte(String code, Integer dent, String montant, String base) {
        return new ActeAFacturer(
                UUID.randomUUID(), code, "Acte fictif " + code, dent, JOUR, Montant.de(montant), Montant.de(base));
    }

    private static Facture facture(List<ActeAFacturer> actes) {
        return Facture.emettre("F-2027-000001", SEANCE, actes, SOIXANTE_POUR_CENT, MAINTENANT);
    }

    private static void refuse(Runnable action, String code) {
        assertThatThrownBy(action::run)
                .isInstanceOf(ErreurMetier.class)
                .extracting(erreur -> ((ErreurMetier) erreur).code())
                .isEqualTo(code);
    }

    // Émission

    @Test
    void uneFactureRecopieLesActesEtCalculeLaPriseEnChargeParLigne() {
        Facture facture =
                facture(List.of(acte("DFOB002", 36, "70.00", "45.38"), acte("DFCO001", null, "30.00", "23.00")));

        assertThat(facture.numero()).isEqualTo("F-2027-000001");
        assertThat(facture.patientNom()).isEqualTo("Lefèvre");
        assertThat(facture.praticienNom()).isEqualTo("Dr Fictif");
        assertThat(facture.dateSoin()).isEqualTo(JOUR);
        assertThat(facture.tauxPriseEnCharge()).isEqualByComparingTo("0.60");
        assertThat(facture.lignes()).extracting(LigneFacture::ordre).containsExactly(1, 2);
        assertThat(facture.lignes()).extracting(LigneFacture::numeroDent).containsExactly(36, null);
        // 45,38 x 0,60 = 27,228, arrondi à 27,23. 23,00 x 0,60 = 13,80.
        assertThat(facture.lignes())
                .extracting(LigneFacture::partPriseEnCharge)
                .containsExactly(Montant.de("27.23"), Montant.de("13.80"));
        assertThat(facture.montantTotal()).isEqualTo(Montant.de("100.00"));
        assertThat(facture.partPriseEnCharge()).isEqualTo(Montant.de("41.03"));
        assertThat(facture.partPatient()).isEqualTo(Montant.de("58.97"));
        assertThat(facture.emiseLe()).isEqualTo(MAINTENANT);
        assertThat(facture.lignes().getFirst().code()).isEqualTo("DFOB002");
        assertThat(facture.lignes().getFirst().baseRemboursement()).isEqualTo(Montant.de("45.38"));
        assertThat(facture.lignes().getFirst().dateActe()).isEqualTo(JOUR);
        assertThat(facture.lignes().getFirst().libelle()).isEqualTo("Acte fictif DFOB002");
    }

    @Test
    void laRechercheUtiliseUneFormeSansAccent() {
        assertThat(Normalisation.normaliser("  Lefèvre ")).isEqualTo("lefevre");
        assertThat(Normalisation.normaliser("Élodie")).isEqualTo("elodie");
        assertThat(Normalisation.normaliser("  ")).isEmpty();
        assertThatThrownBy(() -> Normalisation.normaliser(null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void pasDActePasDeFacture() {
        assertThatThrownBy(() -> facture(List.of())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> facture(null)).isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"-0.01", "1.01", "0.605"})
    void refuseUnTauxHorsBornesOuTropPrecis(String taux) {
        List<ActeAFacturer> actes = List.of(acte("DFCO001", null, "30.00", "23.00"));
        assertThatThrownBy(() -> Facture.emettre("F-2027-000001", SEANCE, actes, new BigDecimal(taux), MAINTENANT))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void acceptLesTauxExtremes() {
        List<ActeAFacturer> actes = List.of(acte("DFCO001", null, "30.00", "23.00"));
        assertThat(Facture.emettre("F-2027-000001", SEANCE, actes, BigDecimal.ZERO, MAINTENANT)
                        .partPatient())
                .isEqualTo(Montant.de("30.00"));
        assertThat(Facture.emettre("F-2027-000001", SEANCE, actes, BigDecimal.ONE, MAINTENANT)
                        .partPatient())
                .isEqualTo(Montant.de("7.00"));
    }

    @Test
    void refuseUnActeDontLaBaseDepasseLeMontant() {
        assertThatThrownBy(() -> acte("DFCO001", null, "20.00", "23.00")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> acte("DFCO001", null, "-1.00", "0.00")).isInstanceOf(IllegalArgumentException.class);
    }

    /** La part patient n'est jamais négative et la prise en charge ne dépasse jamais la base. */
    @Property
    void lesPartsRestentCoherentes(
            @ForAll @BigRange(min = "0", max = "5000") @Scale(2) BigDecimal montant,
            @ForAll @BigRange(min = "0", max = "1") @Scale(2) BigDecimal proportionBase,
            @ForAll @BigRange(min = "0", max = "1") @Scale(2) BigDecimal taux) {
        BigDecimal base = montant.multiply(proportionBase).setScale(2, java.math.RoundingMode.DOWN);
        Facture facture = Facture.emettre(
                "F-2027-000001",
                SEANCE,
                List.of(acte("DFCO001", null, montant.toPlainString(), base.toPlainString())),
                taux,
                MAINTENANT);
        assertThat(facture.partPriseEnCharge().depasse(Montant.de(base))).isFalse();
        assertThat(facture.partPatient().estNegatif()).isFalse();
        assertThat(facture.partPatient().plus(facture.partPriseEnCharge())).isEqualTo(facture.montantTotal());
    }

    // Règlement

    @Test
    void lEtatDeReglementSeCalculeAPartirDesPaiementsEtDesAvoirs() {
        Montant part = Montant.de("58.97");
        Reglement aucun = new Reglement(part, Montant.ZERO, Montant.ZERO);
        assertThat(aucun.resteDu()).isEqualTo(part);
        assertThat(aucun.etat()).isEqualTo(EtatReglement.EMISE);

        Reglement avecAvoir = new Reglement(part, Montant.ZERO, Montant.de("8.97"));
        assertThat(avecAvoir.resteDu()).isEqualTo(Montant.de("50.00"));
        assertThat(avecAvoir.etat()).isEqualTo(EtatReglement.EMISE);

        Reglement partiel = new Reglement(part, Montant.de("20.00"), Montant.ZERO);
        assertThat(partiel.resteDu()).isEqualTo(Montant.de("38.97"));
        assertThat(partiel.etat()).isEqualTo(EtatReglement.PARTIELLEMENT_PAYEE);

        Reglement solde = new Reglement(part, Montant.de("50.00"), Montant.de("8.97"));
        assertThat(solde.resteDu()).isEqualTo(Montant.ZERO);
        assertThat(solde.etat()).isEqualTo(EtatReglement.SOLDEE);

        assertThat(new Reglement(Montant.ZERO, Montant.ZERO, Montant.ZERO).etat())
                .isEqualTo(EtatReglement.SOLDEE);
    }

    @Test
    void unReglementNeDepasseJamaisLaPartPatient() {
        Montant part = Montant.de("10.00");
        assertThatThrownBy(() -> new Reglement(part, Montant.de("6.00"), Montant.de("4.01")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Reglement(part, Montant.de("-1.00"), Montant.ZERO))
                .isInstanceOf(IllegalArgumentException.class);
        Facture facture = facture(List.of(acte("DFCO001", null, "30.00", "23.00")));
        assertThat(facture.reglement(Montant.de("16.20"), Montant.ZERO).etat()).isEqualTo(EtatReglement.SOLDEE);
    }

    // Numérotation

    @Test
    void unNumeroSuitLeFormatDeSaSerie() {
        assertThat(TypeNumero.FACTURE.formater(2026, 1)).isEqualTo("F-2026-000001");
        assertThat(TypeNumero.AVOIR.formater(2027, 42)).isEqualTo("A-2027-000042");
        assertThat(TypeNumero.FACTURE.formater(2026, 999_999)).isEqualTo("F-2026-999999");
        assertThatThrownBy(() -> TypeNumero.FACTURE.formater(2026, 0)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> TypeNumero.FACTURE.formater(2026, 1_000_000))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> TypeNumero.FACTURE.formater(999, 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> TypeNumero.FACTURE.formater(10_000, 1)).isInstanceOf(IllegalArgumentException.class);
    }

    // Paiement

    @Test
    void unPaiementExigeUneCleDIdempotenceBienFormee() {
        UUID facture = UUID.randomUUID();
        Paiement paiement = Paiement.recevoir(
                facture, Montant.de("20.00"), ModePaiement.CARTE, "cle-paiement_0001", SECRETAIRE, MAINTENANT);
        assertThat(paiement.factureId()).isEqualTo(facture);
        assertThat(paiement.cleIdempotence()).isEqualTo("cle-paiement_0001");
        assertThat(paiement.auteurNom()).isEqualTo("Secrétaire Fictive");
        assertThat(paiement.auteurId()).isEqualTo(SECRETAIRE.id());
        assertThat(paiement.recuLe()).isEqualTo(MAINTENANT);

        for (String cle : new String[] {null, "", "court", "a".repeat(65), "cle avec espace", "clé-accentuée"}) {
            refuse(
                    () -> Paiement.recevoir(
                            facture, Montant.de("1.00"), ModePaiement.CARTE, cle, SECRETAIRE, MAINTENANT),
                    "FACTURATION_CLE_IDEMPOTENCE_INVALIDE");
        }
        Paiement.verifierCle("a".repeat(64));
        Paiement.verifierCle("12345678");
    }

    @Test
    void unPaiementRejoueDoitEtreLaMemeDemande() {
        UUID facture = UUID.randomUUID();
        Paiement paiement = Paiement.recevoir(
                facture, Montant.de("20.00"), ModePaiement.CHEQUE, "cle-0000001", SECRETAIRE, MAINTENANT);
        assertThat(paiement.correspondA(facture, Montant.de("20.00"), ModePaiement.CHEQUE))
                .isTrue();
        assertThat(paiement.correspondA(facture, Montant.de("20.01"), ModePaiement.CHEQUE))
                .isFalse();
        assertThat(paiement.correspondA(facture, Montant.de("20.00"), ModePaiement.ESPECES))
                .isFalse();
        assertThat(paiement.correspondA(UUID.randomUUID(), Montant.de("20.00"), ModePaiement.CHEQUE))
                .isFalse();
    }

    // Avoir

    @Test
    void unAvoirExigeUnMotif() {
        UUID facture = UUID.randomUUID();
        Avoir avoir = Avoir.emettre(
                "A-2027-000001", facture, Montant.de("5.00"), "  Acte saisi en double  ", SECRETAIRE, MAINTENANT);
        assertThat(avoir.motif()).isEqualTo("Acte saisi en double");
        assertThat(avoir.numero()).isEqualTo("A-2027-000001");
        assertThat(avoir.factureId()).isEqualTo(facture);
        assertThat(avoir.montant()).isEqualTo(Montant.de("5.00"));
        assertThat(avoir.auteurNom()).isEqualTo("Secrétaire Fictive");
        assertThat(avoir.emisLe()).isEqualTo(MAINTENANT);

        for (String motif : new String[] {null, "  ", "ab", "x".repeat(301)}) {
            refuse(
                    () -> Avoir.emettre("A-2027-000001", facture, Montant.de("5.00"), motif, SECRETAIRE, MAINTENANT),
                    "FACTURATION_MOTIF_INVALIDE");
        }
        assertThat(Avoir.motif("abc")).isEqualTo("abc");
        assertThat(Avoir.motif("x".repeat(300))).hasSize(300);
    }

    @Test
    void uneFactureComplementaireReprendLaSeanceEtReferenceLaFactureInitiale() {
        Facture initiale = facture(List.of(acte("HBMD038", 36, "70.00", "45.38")));
        Facture complement = Facture.emettreComplement(
                "F-2027-000002",
                initiale,
                List.of(acte("HBQK002", null, "30.00", "23.00")),
                SOIXANTE_POUR_CENT,
                MAINTENANT);

        assertThat(initiale.estComplementaire()).isFalse();
        assertThat(complement.estComplementaire()).isTrue();
        assertThat(complement.factureOrigineId()).isEqualTo(initiale.id());
        assertThat(complement.rendezVousId()).isEqualTo(initiale.rendezVousId());
        assertThat(complement.patientNom()).isEqualTo("Lefèvre");
        assertThat(complement.dateSoin()).isEqualTo(JOUR);
        assertThat(complement.lignes()).hasSize(1);
        assertThat(complement.partPatient()).isEqualTo(Montant.de("16.20"));
        assertThatThrownBy(() -> Facture.emettreComplement(
                        "F-2027-000003",
                        complement,
                        List.of(acte("HBQK002", null, "30.00", "23.00")),
                        SOIXANTE_POUR_CENT,
                        MAINTENANT))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
