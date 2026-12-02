package fr.dentaflow.catalogue.application;

import fr.dentaflow.catalogue.domaine.ActeCatalogue;
import fr.dentaflow.catalogue.domaine.ActeCatalogue.Caracteristiques;
import fr.dentaflow.catalogue.domaine.ActeCatalogue.NouveauTarif;
import fr.dentaflow.catalogue.domaine.ActeCatalogueRepository;
import fr.dentaflow.commun.ConflitMetierException;
import fr.dentaflow.commun.RessourceIntrouvableException;
import fr.dentaflow.commun.Temps;
import fr.dentaflow.identite.UtilisateurConnecte;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Catalogue des actes : lu par tous les rôles, géré par l'administrateur. Rien ne se supprime, un
 * acte se désactive. Un changement de prix est un nouveau tarif daté, jamais rétroactif.
 */
@Service
@Transactional
public class ServiceCatalogue {

    private final ActeCatalogueRepository actes;
    private final AuditCatalogue audit;
    private final Clock horloge;

    ServiceCatalogue(ActeCatalogueRepository actes, AuditCatalogue audit, Clock horloge) {
        this.actes = actes;
        this.audit = audit;
        this.horloge = horloge;
    }

    /** Date du jour dans le fuseau métier, référence des règles de validité. */
    public LocalDate aujourdhui() {
        return LocalDate.ofInstant(horloge.instant(), Temps.FUSEAU_METIER);
    }

    @Transactional(readOnly = true)
    public List<ActeCatalogue> actes() {
        return actes.findAllByOrderByCodeAsc();
    }

    @Transactional(readOnly = true)
    public ActeCatalogue acte(UUID id) {
        return trouver(id);
    }

    /**
     * Ajoute un acte actif et son premier tarif.
     *
     * @throws ConflitMetierException si un acte porte déjà ce code
     */
    public ActeCatalogue creer(
            String code, Caracteristiques caracteristiques, NouveauTarif tarif, UtilisateurConnecte auteur) {
        ActeCatalogue acte = ActeCatalogue.creer(code, caracteristiques, tarif, aujourdhui(), horloge.instant());
        if (actes.existsByCode(acte.code())) {
            throw codeEnDouble();
        }
        ActeCatalogue enregistre;
        try {
            enregistre = actes.saveAndFlush(acte);
        } catch (DataIntegrityViolationException erreur) {
            throw codeEnDouble();
        }
        audit.acte("ACTE_CATALOGUE_CREE", auteur, enregistre.id());
        return enregistre;
    }

    /** Change le libellé, les caractéristiques ou l'activité d'un acte. */
    public ActeCatalogue modifier(
            UUID id, Caracteristiques caracteristiques, boolean actif, long versionLue, UtilisateurConnecte auteur) {
        ActeCatalogue acte = trouver(id);
        acte.modifier(caracteristiques, actif, versionLue, horloge.instant());
        audit.acte("ACTE_CATALOGUE_MODIFIE", auteur, id);
        return acte;
    }

    /** Ajoute un tarif qui succède au dernier, au plus tôt demain. */
    public ActeCatalogue ajouterTarif(UUID id, NouveauTarif tarif, long versionLue, UtilisateurConnecte auteur) {
        ActeCatalogue acte = trouver(id);
        Instant maintenant = horloge.instant();
        acte.ajouterTarif(tarif, versionLue, aujourdhui(), maintenant);
        audit.acte("TARIF_AJOUTE", auteur, id);
        return acte;
    }

    /** Retire le dernier tarif s'il n'a pas encore commencé. */
    public ActeCatalogue retirerTarif(UUID id, UUID tarifId, long versionLue, UtilisateurConnecte auteur) {
        ActeCatalogue acte = trouver(id);
        acte.retirerTarif(tarifId, versionLue, aujourdhui(), horloge.instant());
        audit.acte("TARIF_RETIRE", auteur, id);
        return acte;
    }

    private ActeCatalogue trouver(UUID id) {
        return actes.findById(id)
                .orElseThrow(() -> new RessourceIntrouvableException(
                        "CATALOGUE_ACTE_INTROUVABLE", "Cet acte n'existe pas dans le catalogue."));
    }

    private static ConflitMetierException codeEnDouble() {
        return new ConflitMetierException("CATALOGUE_CODE_EN_DOUBLE", "Un acte porte déjà ce code.");
    }
}
