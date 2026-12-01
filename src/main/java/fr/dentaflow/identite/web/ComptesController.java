package fr.dentaflow.identite.web;

import fr.dentaflow.identite.UtilisateurConnecte;
import fr.dentaflow.identite.application.ServiceComptes;
import fr.dentaflow.identite.domaine.Utilisateur;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.net.URI;
import java.time.Clock;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Gestion des comptes, réservée à l'administrateur. */
@RestController
@RequestMapping("/api/v1/comptes")
@PreAuthorize("hasRole('ADMIN')")
class ComptesController {

    private final ServiceComptes comptes;
    private final Clock horloge;

    ComptesController(ServiceComptes comptes, Clock horloge) {
        this.comptes = comptes;
        this.horloge = horloge;
    }

    @GetMapping
    PageComptes lister(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int taille) {
        Page<Utilisateur> resultat = comptes.lister(page, taille);
        return new PageComptes(resultat.map(this::resume).getContent(), page, taille, resultat.getTotalElements());
    }

    @PostMapping
    ResponseEntity<CompteResume> creer(
            @Valid @RequestBody DemandeCreationCompte demande, @AuthenticationPrincipal UtilisateurConnecte auteur) {
        Utilisateur compte = comptes.creer(
                demande.identifiant(), demande.nomAffiche(), demande.role(), demande.motDePasseProvisoire(), auteur);
        return ResponseEntity.created(URI.create("/api/v1/comptes/" + compte.id()))
                .body(resume(compte));
    }

    @PutMapping("/{id}/role")
    CompteResume changerRole(
            @PathVariable UUID id,
            @Valid @RequestBody DemandeRole demande,
            @AuthenticationPrincipal UtilisateurConnecte auteur) {
        return resume(comptes.changerRole(id, demande.role(), auteur));
    }

    @PostMapping("/{id}/desactivation")
    CompteResume desactiver(@PathVariable UUID id, @AuthenticationPrincipal UtilisateurConnecte auteur) {
        return resume(comptes.desactiver(id, auteur));
    }

    @PostMapping("/{id}/reactivation")
    CompteResume reactiver(@PathVariable UUID id, @AuthenticationPrincipal UtilisateurConnecte auteur) {
        return resume(comptes.reactiver(id, auteur));
    }

    @PostMapping("/{id}/deverrouillage")
    CompteResume deverrouiller(@PathVariable UUID id, @AuthenticationPrincipal UtilisateurConnecte auteur) {
        return resume(comptes.deverrouiller(id, auteur));
    }

    @PostMapping("/{id}/reinitialisation-mfa")
    CompteResume reinitialiserDoubleAuthentification(
            @PathVariable UUID id, @AuthenticationPrincipal UtilisateurConnecte auteur) {
        return resume(comptes.reinitialiserDoubleAuthentification(id, auteur));
    }

    @PutMapping("/{id}/mot-de-passe-provisoire")
    CompteResume reinitialiserMotDePasse(
            @PathVariable UUID id,
            @Valid @RequestBody DemandeMotDePasseProvisoire demande,
            @AuthenticationPrincipal UtilisateurConnecte auteur) {
        return resume(comptes.reinitialiserMotDePasse(id, demande.motDePasseProvisoire(), auteur));
    }

    private CompteResume resume(Utilisateur compte) {
        return CompteResume.de(compte, horloge.instant());
    }
}
