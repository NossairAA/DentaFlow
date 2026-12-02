package fr.dentaflow.catalogue.web;

import fr.dentaflow.catalogue.application.ServiceCatalogue;
import fr.dentaflow.catalogue.domaine.ActeCatalogue;
import fr.dentaflow.commun.RegleMetierException;
import fr.dentaflow.identite.UtilisateurConnecte;
import jakarta.validation.Valid;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Catalogue des actes. Tous les rôles le lisent pour saisir un acte ou préparer un devis, seul
 * l'administrateur le gère. Il ne contient aucune donnée de patient.
 */
@RestController
@RequestMapping("/api/v1/catalogue/actes")
@PreAuthorize("hasRole('ADMIN')")
class CatalogueController {

    private final ServiceCatalogue catalogue;

    CatalogueController(ServiceCatalogue catalogue) {
        this.catalogue = catalogue;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('DENTISTE', 'ASSISTANT', 'SECRETAIRE', 'ADMIN')")
    List<ActeVue> actes() {
        LocalDate aujourdhui = catalogue.aujourdhui();
        return catalogue.actes().stream()
                .map(acte -> ActeVue.de(acte, aujourdhui))
                .toList();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('DENTISTE', 'ASSISTANT', 'SECRETAIRE', 'ADMIN')")
    ActeVue acte(@PathVariable UUID id) {
        return vue(catalogue.acte(id));
    }

    @PostMapping
    ResponseEntity<ActeVue> creer(
            @Valid @RequestBody DemandeActe demande, @AuthenticationPrincipal UtilisateurConnecte auteur) {
        ActeCatalogue acte = catalogue.creer(
                demande.code(), demande.caracteristiques(), demande.tarif().enTarif(), auteur);
        return ResponseEntity.created(URI.create("/api/v1/catalogue/actes/" + acte.id()))
                .body(vue(acte));
    }

    @PutMapping("/{id}")
    ActeVue modifier(
            @PathVariable UUID id,
            @Valid @RequestBody DemandeModificationActe demande,
            @AuthenticationPrincipal UtilisateurConnecte auteur) {
        return vue(catalogue.modifier(id, demande.caracteristiques(), demande.actif(), demande.version(), auteur));
    }

    @PostMapping("/{id}/tarifs")
    ActeVue ajouterTarif(
            @PathVariable UUID id,
            @Valid @RequestBody DemandeTarif demande,
            @AuthenticationPrincipal UtilisateurConnecte auteur) {
        if (demande.version() == null) {
            throw new RegleMetierException(
                    "CATALOGUE_VERSION_OBLIGATOIRE", "La version lue de l'acte est obligatoire pour ajouter un tarif.");
        }
        return vue(catalogue.ajouterTarif(id, demande.enTarif(), demande.version(), auteur));
    }

    /** Retire le dernier tarif prévu. La version lue de l'acte passe en paramètre, faute de corps. */
    @DeleteMapping("/{id}/tarifs/{tarifId}")
    ActeVue retirerTarif(
            @PathVariable UUID id,
            @PathVariable UUID tarifId,
            @RequestParam long version,
            @AuthenticationPrincipal UtilisateurConnecte auteur) {
        return vue(catalogue.retirerTarif(id, tarifId, version, auteur));
    }

    private ActeVue vue(ActeCatalogue acte) {
        return ActeVue.de(acte, catalogue.aujourdhui());
    }
}
