package fr.dentaflow.catalogue.infrastructure;

import fr.dentaflow.audit.EvenementAudit;
import fr.dentaflow.audit.JournalAudit;
import fr.dentaflow.catalogue.domaine.ActeCatalogue;
import fr.dentaflow.catalogue.domaine.ActeCatalogue.Caracteristiques;
import fr.dentaflow.catalogue.domaine.ActeCatalogue.NouveauTarif;
import fr.dentaflow.catalogue.domaine.ActeCatalogueRepository;
import fr.dentaflow.commun.Montant;
import fr.dentaflow.commun.Temps;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Crée le catalogue de démonstration si aucun acte n'existe encore. Codes, libellés, montants et bases
 * de remboursement sont fictifs : ils imitent la forme de la CCAM sans en reprendre les valeurs.
 *
 * <p>Quelques actes reçoivent un second tarif au premier jour du mois suivant, pour montrer un tarif
 * à venir. Actif seulement si {@code dentaflow.demo.actif} vaut {@code true}.
 */
@Component
@ConditionalOnBooleanProperty("dentaflow.demo.actif")
class CatalogueDemonstration {

    private static final Logger LOG = LoggerFactory.getLogger(CatalogueDemonstration.class);

    /** Acte fictif et ses tarifs. Un prix futur nul signifie « pas de second tarif ». */
    record ActeFictif(
            String code,
            String libelle,
            boolean porteSurDent,
            boolean invasif,
            String montant,
            String base,
            String montantFutur) {}

    static final List<ActeFictif> ACTES = List.of(
            new ActeFictif("DFCO001", "Consultation de contrôle", false, false, "30.00", "23.00", "32.00"),
            new ActeFictif("DFCO002", "Consultation d'urgence", false, false, "45.00", "23.00", null),
            new ActeFictif("DFDT001", "Détartrage et polissage", false, false, "60.00", "28.92", null),
            new ActeFictif("DFRP001", "Radiographie panoramique", false, false, "40.00", "21.28", null),
            new ActeFictif("DFRR001", "Radiographie rétro-alvéolaire", true, false, "15.00", "7.98", null),
            new ActeFictif("DFSC001", "Scellement de sillons", true, false, "35.00", "21.69", null),
            new ActeFictif("DFOB001", "Obturation d'une face", true, true, "45.00", "26.97", null),
            new ActeFictif("DFOB002", "Obturation de deux faces", true, true, "70.00", "45.38", "75.00"),
            new ActeFictif("DFOB003", "Obturation de trois faces", true, true, "95.00", "65.60", null),
            new ActeFictif("DFEN001", "Traitement de canal d'une incisive", true, true, "120.00", "33.74", null),
            new ActeFictif("DFEN002", "Traitement de canal d'une prémolaire", true, true, "150.00", "48.20", null),
            new ActeFictif("DFEN003", "Traitement de canal d'une molaire", true, true, "200.00", "81.94", null),
            new ActeFictif("DFEX001", "Extraction d'une dent permanente", true, true, "70.00", "33.44", null),
            new ActeFictif("DFEX002", "Extraction d'une dent temporaire", true, true, "40.00", "16.72", null),
            new ActeFictif("DFCR001", "Couronne céramo-métallique", true, true, "550.00", "120.00", "580.00"),
            new ActeFictif("DFIM001", "Pose d'un implant", true, true, "1100.00", "0.00", null));

    private final ActeCatalogueRepository catalogue;
    private final JournalAudit journal;
    private final Clock horloge;

    CatalogueDemonstration(ActeCatalogueRepository catalogue, JournalAudit journal, Clock horloge) {
        this.catalogue = catalogue;
        this.journal = journal;
        this.horloge = horloge;
    }

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void creerSiVide() {
        if (catalogue.count() > 0) {
            return;
        }
        Instant maintenant = horloge.instant();
        LocalDate aujourdhui = LocalDate.ofInstant(maintenant, Temps.FUSEAU_METIER);
        LocalDate moisSuivant = aujourdhui.with(TemporalAdjusters.firstDayOfNextMonth());
        for (ActeFictif fictif : ACTES) {
            catalogue.save(creer(fictif, aujourdhui, moisSuivant, maintenant));
        }
        journal.enregistrerDansLaTransaction(EvenementAudit.succes("CATALOGUE_DEMONSTRATION_CREE"));
        LOG.info("Catalogue de démonstration créé : {} actes fictifs", ACTES.size());
    }

    static ActeCatalogue creer(ActeFictif fictif, LocalDate aujourdhui, LocalDate moisSuivant, Instant maintenant) {
        ActeCatalogue acte = ActeCatalogue.creer(
                fictif.code(),
                new Caracteristiques(fictif.libelle(), fictif.porteSurDent(), fictif.invasif()),
                new NouveauTarif(Montant.de(fictif.montant()), Montant.de(fictif.base()), aujourdhui),
                aujourdhui,
                maintenant);
        if (fictif.montantFutur() != null) {
            acte.ajouterTarif(
                    new NouveauTarif(Montant.de(fictif.montantFutur()), Montant.de(fictif.base()), moisSuivant),
                    acte.version(),
                    aujourdhui,
                    maintenant);
        }
        return acte;
    }
}
