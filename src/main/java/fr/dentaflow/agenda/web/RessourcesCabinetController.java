package fr.dentaflow.agenda.web;

import fr.dentaflow.agenda.application.ServiceRessourcesCabinet;
import fr.dentaflow.agenda.domaine.Fauteuil;
import fr.dentaflow.agenda.domaine.HorairesCabinet;
import fr.dentaflow.agenda.domaine.Praticien;
import fr.dentaflow.commun.RegleMetierException;
import fr.dentaflow.identite.UtilisateurConnecte;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Praticiens et fauteuils du cabinet. Tous les rôles les lisent pour composer l'agenda, seul
 * l'administrateur les gère. Ils ne contiennent aucune donnée de patient.
 */
@RestController
@RequestMapping("/api/v1/agenda")
@PreAuthorize("hasRole('ADMIN')")
class RessourcesCabinetController {

    private final ServiceRessourcesCabinet ressources;
    private final HorairesCabinet horaires;

    RessourcesCabinetController(ServiceRessourcesCabinet ressources, HorairesCabinet horaires) {
        this.ressources = ressources;
        this.horaires = horaires;
    }

    /** Horaires d'ouverture et règles de durée, sans donnée de patient. */
    @GetMapping("/horaires")
    @PreAuthorize("hasAnyRole('DENTISTE', 'ASSISTANT', 'SECRETAIRE', 'ADMIN')")
    HorairesVue horaires() {
        return HorairesVue.de(horaires);
    }

    @GetMapping("/praticiens")
    @PreAuthorize("hasAnyRole('DENTISTE', 'ASSISTANT', 'SECRETAIRE', 'ADMIN')")
    List<PraticienVue> praticiens() {
        return ressources.praticiens().stream().map(PraticienVue::de).toList();
    }

    @GetMapping("/praticiens/comptes-disponibles")
    List<CompteDisponible> comptesDisponibles() {
        return ressources.comptesDisponibles().stream()
                .map(CompteDisponible::de)
                .toList();
    }

    @PostMapping("/praticiens")
    ResponseEntity<PraticienVue> creerPraticien(
            @Valid @RequestBody DemandePraticien demande, @AuthenticationPrincipal UtilisateurConnecte auteur) {
        Praticien praticien = ressources.creerPraticien(demande.utilisateurId(), demande.specialite(), auteur);
        return ResponseEntity.created(URI.create("/api/v1/agenda/praticiens/" + praticien.id()))
                .body(PraticienVue.de(praticien));
    }

    @PutMapping("/praticiens/{id}")
    PraticienVue modifierPraticien(
            @PathVariable UUID id,
            @Valid @RequestBody DemandeModificationPraticien demande,
            @AuthenticationPrincipal UtilisateurConnecte auteur) {
        return PraticienVue.de(
                ressources.modifierPraticien(id, demande.specialite(), demande.actif(), demande.version(), auteur));
    }

    @GetMapping("/fauteuils")
    @PreAuthorize("hasAnyRole('DENTISTE', 'ASSISTANT', 'SECRETAIRE', 'ADMIN')")
    List<FauteuilVue> fauteuils() {
        return ressources.fauteuils().stream().map(FauteuilVue::de).toList();
    }

    @PostMapping("/fauteuils")
    ResponseEntity<FauteuilVue> creerFauteuil(
            @Valid @RequestBody DemandeFauteuil demande, @AuthenticationPrincipal UtilisateurConnecte auteur) {
        Fauteuil fauteuil = ressources.creerFauteuil(demande.libelle(), auteur);
        return ResponseEntity.created(URI.create("/api/v1/agenda/fauteuils/" + fauteuil.id()))
                .body(FauteuilVue.de(fauteuil));
    }

    @PutMapping("/fauteuils/{id}")
    FauteuilVue modifierFauteuil(
            @PathVariable UUID id,
            @Valid @RequestBody DemandeFauteuil demande,
            @AuthenticationPrincipal UtilisateurConnecte auteur) {
        if (demande.version() == null || demande.actif() == null) {
            throw new RegleMetierException(
                    "AGENDA_VERSION_OBLIGATOIRE",
                    "La version lue et l'activité sont obligatoires pour modifier un fauteuil.");
        }
        return FauteuilVue.de(
                ressources.modifierFauteuil(id, demande.libelle(), demande.actif(), demande.version(), auteur));
    }
}
