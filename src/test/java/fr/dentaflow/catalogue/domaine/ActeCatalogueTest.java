package fr.dentaflow.catalogue.domaine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.dentaflow.catalogue.domaine.ActeCatalogue.Caracteristiques;
import fr.dentaflow.catalogue.domaine.ActeCatalogue.NouveauTarif;
import fr.dentaflow.commun.ConflitMetierException;
import fr.dentaflow.commun.ErreurMetier;
import fr.dentaflow.commun.Montant;
import fr.dentaflow.commun.RessourceIntrouvableException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/** Actes du catalogue et succession de leurs tarifs datés, sans effet rétroactif. */
class ActeCatalogueTest {

    private static final Instant MAINTENANT = Instant.parse("2027-03-01T08:00:00Z");
    private static final LocalDate AUJOURDHUI = LocalDate.parse("2027-03-01");
    private static final Caracteristiques CONSULTATION = new Caracteristiques("Consultation", false, false);

    private static void refuse(Runnable action, String code) {
        assertThatThrownBy(action::run)
                .isInstanceOf(ErreurMetier.class)
                .extracting(erreur -> ((ErreurMetier) erreur).code())
                .isEqualTo(code);
    }

    private static NouveauTarif tarif(String montant, String base, LocalDate debut) {
        return new NouveauTarif(Montant.de(montant), Montant.de(base), debut);
    }

    private static ActeCatalogue acte() {
        return ActeCatalogue.creer(
                "DFCO001", CONSULTATION, tarif("30.00", "23.00", AUJOURDHUI), AUJOURDHUI, MAINTENANT);
    }

    @Test
    void creeUnActeActifAvecSonPremierTarif() {
        ActeCatalogue acte = ActeCatalogue.creer(
                " dfob002 ",
                new Caracteristiques("  Obturation   de deux faces ", true, true),
                tarif("70.00", "45.38", AUJOURDHUI),
                AUJOURDHUI,
                MAINTENANT);

        assertThat(acte.id()).isNotNull();
        assertThat(acte.code()).isEqualTo("DFOB002");
        assertThat(acte.libelle()).isEqualTo("Obturation de deux faces");
        assertThat(acte.porteSurDent()).isTrue();
        assertThat(acte.invasif()).isTrue();
        assertThat(acte.actif()).isTrue();
        assertThat(acte.version()).isZero();
        assertThat(acte.tarifs()).singleElement().satisfies(premier -> {
            assertThat(premier.id()).isNotNull();
            assertThat(premier.montant()).isEqualTo(Montant.de("70.00"));
            assertThat(premier.baseRemboursement()).isEqualTo(Montant.de("45.38"));
            assertThat(premier.debutValidite()).isEqualTo(AUJOURDHUI);
            assertThat(premier.finValidite()).isNull();
        });
    }

    @Test
    void lePremierTarifPeutCommencerPlusTardMaisPasAvantAujourdhui() {
        ActeCatalogue acte = ActeCatalogue.creer(
                "DFCO001", CONSULTATION, tarif("30.00", "23.00", AUJOURDHUI.plusDays(10)), AUJOURDHUI, MAINTENANT);
        assertThat(acte.tarifValableLe(AUJOURDHUI)).isEmpty();
        assertThat(acte.tarifValableLe(AUJOURDHUI.plusDays(10))).isPresent();

        refuse(
                () -> ActeCatalogue.creer(
                        "DFCO001",
                        CONSULTATION,
                        tarif("30.00", "23.00", AUJOURDHUI.minusDays(1)),
                        AUJOURDHUI,
                        MAINTENANT),
                "CATALOGUE_TARIF_RETROACTIF");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"DFCO01", "DFCO0011", "DFC0001", "1FCO001", "DF-O001", "DFCOABC"})
    void refuseUnCodeMalForme(String code) {
        refuse(() -> ActeCatalogue.normaliserCode(code), "CATALOGUE_CODE_INVALIDE");
    }

    @Test
    void normaliseUnCodeSaisiEnMinuscules() {
        assertThat(ActeCatalogue.normaliserCode("  hbjd001 ")).isEqualTo("HBJD001");
    }

    @Test
    void refuseUnLibelleVideOuTropLong() {
        refuse(
                () -> ActeCatalogue.creer(
                        "DFCO001",
                        new Caracteristiques("   ", false, false),
                        tarif("1.00", "1.00", AUJOURDHUI),
                        AUJOURDHUI,
                        MAINTENANT),
                "CATALOGUE_LIBELLE_INVALIDE");
        refuse(
                () -> ActeCatalogue.creer(
                        "DFCO001",
                        new Caracteristiques(null, false, false),
                        tarif("1.00", "1.00", AUJOURDHUI),
                        AUJOURDHUI,
                        MAINTENANT),
                "CATALOGUE_LIBELLE_INVALIDE");
        String limite = "a".repeat(ActeCatalogue.LONGUEUR_MAXIMALE_LIBELLE);
        assertThat(ActeCatalogue.creer(
                                "DFCO001",
                                new Caracteristiques(limite, false, false),
                                tarif("1.00", "1.00", AUJOURDHUI),
                                AUJOURDHUI,
                                MAINTENANT)
                        .libelle())
                .isEqualTo(limite);
        refuse(
                () -> ActeCatalogue.creer(
                        "DFCO001",
                        new Caracteristiques(limite + "a", false, false),
                        tarif("1.00", "1.00", AUJOURDHUI),
                        AUJOURDHUI,
                        MAINTENANT),
                "CATALOGUE_LIBELLE_INVALIDE");
    }

    @Test
    void refuseUnTarifIncompletNegatifOuDontLaBaseDepasseLeMontant() {
        refuse(() -> new NouveauTarif(null, Montant.ZERO, AUJOURDHUI), "CATALOGUE_TARIF_INCOMPLET");
        refuse(() -> new NouveauTarif(Montant.ZERO, null, AUJOURDHUI), "CATALOGUE_TARIF_INCOMPLET");
        refuse(() -> new NouveauTarif(Montant.ZERO, Montant.ZERO, null), "CATALOGUE_TARIF_INCOMPLET");
        refuse(() -> tarif("-1.00", "0.00", AUJOURDHUI), "CATALOGUE_MONTANT_INVALIDE");
        refuse(() -> tarif("10.00", "-0.01", AUJOURDHUI), "CATALOGUE_MONTANT_INVALIDE");
        refuse(() -> tarif("10.00", "10.01", AUJOURDHUI), "CATALOGUE_BASE_SUPERIEURE");

        assertThat(tarif("10.00", "10.00", AUJOURDHUI).baseRemboursement()).isEqualTo(Montant.de("10.00"));
        assertThat(tarif("0.00", "0.00", AUJOURDHUI).montant()).isEqualTo(Montant.ZERO);
    }

    @Test
    void modifieLesCaracteristiquesSansToucherAuCodeNiAuxTarifs() {
        ActeCatalogue acte = acte();

        acte.modifier(new Caracteristiques("Consultation longue", true, true), false, 0, MAINTENANT);

        assertThat(acte.code()).isEqualTo("DFCO001");
        assertThat(acte.libelle()).isEqualTo("Consultation longue");
        assertThat(acte.porteSurDent()).isTrue();
        assertThat(acte.invasif()).isTrue();
        assertThat(acte.actif()).isFalse();
        assertThat(acte.tarifs()).hasSize(1);
        assertThatThrownBy(() -> acte.modifier(CONSULTATION, true, 3, MAINTENANT))
                .isInstanceOf(ConflitMetierException.class);
    }

    @Test
    void unNouveauTarifTermineLePrecedentLaVeille() {
        ActeCatalogue acte = acte();
        LocalDate debut = AUJOURDHUI.plusDays(1);

        TarifActe nouveau = acte.ajouterTarif(tarif("32.00", "23.00", debut), 0, AUJOURDHUI, MAINTENANT);

        assertThat(acte.tarifs()).hasSize(2);
        assertThat(acte.tarifs().getFirst().finValidite()).isEqualTo(AUJOURDHUI);
        assertThat(acte.tarifs().getLast()).isSameAs(nouveau);
        assertThat(nouveau.finValidite()).isNull();
        assertThat(acte.tarifValableLe(AUJOURDHUI).orElseThrow().montant()).isEqualTo(Montant.de("30.00"));
        assertThat(acte.tarifValableLe(debut).orElseThrow().montant()).isEqualTo(Montant.de("32.00"));
        assertThat(acte.tarifValableLe(debut.plusYears(5)).orElseThrow()).isSameAs(nouveau);
        assertThat(acte.tarifValableLe(AUJOURDHUI.minusDays(1))).isEmpty();
    }

    @Test
    void unNouveauTarifNeCommencePasAujourdhuiNiAvantLeDernier() {
        ActeCatalogue acte = acte();

        refuse(
                () -> acte.ajouterTarif(tarif("32.00", "23.00", AUJOURDHUI), 0, AUJOURDHUI, MAINTENANT),
                "CATALOGUE_TARIF_RETROACTIF");
        refuse(
                () -> acte.ajouterTarif(tarif("32.00", "23.00", AUJOURDHUI.minusDays(3)), 0, AUJOURDHUI, MAINTENANT),
                "CATALOGUE_TARIF_RETROACTIF");

        acte.ajouterTarif(tarif("32.00", "23.00", AUJOURDHUI.plusDays(30)), 0, AUJOURDHUI, MAINTENANT);
        refuse(
                () -> acte.ajouterTarif(tarif("31.00", "23.00", AUJOURDHUI.plusDays(30)), 0, AUJOURDHUI, MAINTENANT),
                "CATALOGUE_TARIF_ANTERIEUR");
        refuse(
                () -> acte.ajouterTarif(tarif("31.00", "23.00", AUJOURDHUI.plusDays(10)), 0, AUJOURDHUI, MAINTENANT),
                "CATALOGUE_TARIF_ANTERIEUR");
        assertThat(acte.tarifs()).hasSize(2);
        assertThat(acte.tarifs().getFirst().finValidite()).isEqualTo(AUJOURDHUI.plusDays(29));
    }

    @Test
    void unAjoutDeTarifExigeLaVersionCourante() {
        ActeCatalogue acte = acte();
        assertThatThrownBy(() ->
                        acte.ajouterTarif(tarif("32.00", "23.00", AUJOURDHUI.plusDays(1)), 1, AUJOURDHUI, MAINTENANT))
                .isInstanceOf(ConflitMetierException.class);
        assertThat(acte.tarifs()).hasSize(1);
    }

    @Test
    void retireLeDernierTarifPrevuEtRouvreLePrecedent() {
        ActeCatalogue acte = acte();
        TarifActe prevu = acte.ajouterTarif(tarif("32.00", "23.00", AUJOURDHUI.plusDays(1)), 0, AUJOURDHUI, MAINTENANT);

        acte.retirerTarif(prevu.id(), 0, AUJOURDHUI, MAINTENANT);

        assertThat(acte.tarifs())
                .singleElement()
                .satisfies(reste -> assertThat(reste.finValidite()).isNull());
    }

    @Test
    void neRetirePasUnTarifCommenceNiUnTarifIntermediaireNiLeSeulTarif() {
        ActeCatalogue acte = acte();
        UUID enVigueur = acte.tarifs().getFirst().id();
        refuse(() -> acte.retirerTarif(enVigueur, 0, AUJOURDHUI, MAINTENANT), "CATALOGUE_TARIF_COMMENCE");
        refuse(() -> acte.retirerTarif(UUID.randomUUID(), 0, AUJOURDHUI, MAINTENANT), "CATALOGUE_TARIF_INTROUVABLE");
        assertThatThrownBy(() -> acte.retirerTarif(UUID.randomUUID(), 0, AUJOURDHUI, MAINTENANT))
                .isInstanceOf(RessourceIntrouvableException.class);

        TarifActe intermediaire =
                acte.ajouterTarif(tarif("32.00", "23.00", AUJOURDHUI.plusDays(5)), 0, AUJOURDHUI, MAINTENANT);
        acte.ajouterTarif(tarif("34.00", "23.00", AUJOURDHUI.plusDays(9)), 0, AUJOURDHUI, MAINTENANT);
        refuse(() -> acte.retirerTarif(intermediaire.id(), 0, AUJOURDHUI, MAINTENANT), "CATALOGUE_TARIF_NON_DERNIER");

        ActeCatalogue futur = ActeCatalogue.creer(
                "DFCO002", CONSULTATION, tarif("30.00", "23.00", AUJOURDHUI.plusDays(3)), AUJOURDHUI, MAINTENANT);
        UUID seul = futur.tarifs().getFirst().id();
        refuse(() -> futur.retirerTarif(seul, 0, AUJOURDHUI, MAINTENANT), "CATALOGUE_TARIF_UNIQUE");
        assertThatThrownBy(() -> futur.retirerTarif(seul, 2, AUJOURDHUI, MAINTENANT))
                .isInstanceOf(ConflitMetierException.class);
    }

    @Test
    void situeUnTarifParRapportAUneDate() {
        ActeCatalogue acte = acte();
        acte.ajouterTarif(tarif("32.00", "23.00", AUJOURDHUI.plusDays(10)), 0, AUJOURDHUI, MAINTENANT);
        TarifActe premier = acte.tarifs().getFirst();
        TarifActe second = acte.tarifs().getLast();

        assertThat(premier.periodeAu(AUJOURDHUI)).isEqualTo(PeriodeTarif.EN_VIGUEUR);
        assertThat(premier.periodeAu(AUJOURDHUI.plusDays(9))).isEqualTo(PeriodeTarif.EN_VIGUEUR);
        assertThat(premier.periodeAu(AUJOURDHUI.plusDays(10))).isEqualTo(PeriodeTarif.PASSE);
        assertThat(premier.periodeAu(AUJOURDHUI.minusDays(1))).isEqualTo(PeriodeTarif.A_VENIR);
        assertThat(second.periodeAu(AUJOURDHUI.plusDays(9))).isEqualTo(PeriodeTarif.A_VENIR);
        assertThat(second.periodeAu(AUJOURDHUI.plusDays(10))).isEqualTo(PeriodeTarif.EN_VIGUEUR);
    }
}
