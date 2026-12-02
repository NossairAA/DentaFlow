package fr.dentaflow.facturation.web;

import fr.dentaflow.commun.Montant;
import fr.dentaflow.facturation.application.Encaissement;
import fr.dentaflow.facturation.application.FactureResumee;
import fr.dentaflow.facturation.application.ServiceFacturation;
import fr.dentaflow.identite.UtilisateurConnecte;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Factures, paiements et avoirs, pour le dentiste et le secrétariat (ADR-0009). L'assistant et
 * l'administrateur n'y ont pas accès. Une facture n'est jamais créée par l'API : elle est émise à la
 * fin d'un rendez-vous avec actes.
 */
@RestController
@RequestMapping("/api/v1")
@PreAuthorize("hasAnyRole('DENTISTE', 'SECRETAIRE')")
class FacturationController {

    static final String EN_TETE_IDEMPOTENCE = "Idempotency-Key";
    static final String EN_TETE_REJEU = "Idempotent-Replayed";

    private final ServiceFacturation facturation;

    FacturationController(ServiceFacturation facturation) {
        this.facturation = facturation;
    }

    @GetMapping("/factures")
    PageFactures rechercher(
            @RequestParam(required = false) @Size(max = 100) String recherche,
            @RequestParam(defaultValue = "false") boolean aRegler,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int taille,
            @AuthenticationPrincipal UtilisateurConnecte auteur) {
        Page<FactureResumee> resultat = facturation.rechercher(recherche, aRegler, page, taille, auteur);
        return new PageFactures(
                resultat.map(ResumeFactureVue::de).getContent(), page, taille, resultat.getTotalElements());
    }

    @GetMapping("/factures/{id}")
    FactureVue consulter(@PathVariable UUID id, @AuthenticationPrincipal UtilisateurConnecte auteur) {
        return FactureVue.de(facturation.consulter(id, auteur));
    }

    @GetMapping("/patients/{patientId}/factures")
    List<ResumeFactureVue> duPatient(
            @PathVariable UUID patientId, @AuthenticationPrincipal UtilisateurConnecte auteur) {
        return facturation.duPatient(patientId, auteur).stream()
                .map(ResumeFactureVue::de)
                .toList();
    }

    /** Facture du rendez-vous, ou 204 si elle n'est pas émise : pas d'acte, ou émission en cours. */
    @GetMapping("/rendez-vous/{rendezVousId}/facture")
    ResponseEntity<ResumeFactureVue> duRendezVous(
            @PathVariable UUID rendezVousId, @AuthenticationPrincipal UtilisateurConnecte auteur) {
        return facturation
                .duRendezVous(rendezVousId, auteur)
                .map(ResumeFactureVue::de)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    /**
     * Enregistre un paiement. Statut 201 pour un nouveau paiement, 200 avec l'en-tête {@code
     * Idempotent-Replayed} quand la clé était déjà connue pour la même demande.
     */
    @PostMapping("/factures/{id}/paiements")
    ResponseEntity<FactureVue> encaisser(
            @PathVariable UUID id,
            @RequestHeader(EN_TETE_IDEMPOTENCE) String cle,
            @Valid @RequestBody DemandePaiement demande,
            @AuthenticationPrincipal UtilisateurConnecte auteur) {
        Encaissement encaissement =
                facturation.encaisser(id, Montant.de(demande.montant()), demande.mode(), cle, auteur);
        FactureVue vue = FactureVue.de(encaissement.facture());
        if (encaissement.rejoue()) {
            return ResponseEntity.ok().header(EN_TETE_REJEU, "true").body(vue);
        }
        return ResponseEntity.created(URI.create("/api/v1/factures/" + id)).body(vue);
    }

    @PostMapping("/factures/{id}/avoirs")
    @ResponseStatus(HttpStatus.CREATED)
    FactureVue emettreAvoir(
            @PathVariable UUID id,
            @Valid @RequestBody DemandeAvoir demande,
            @AuthenticationPrincipal UtilisateurConnecte auteur) {
        return FactureVue.de(facturation.emettreAvoir(id, Montant.de(demande.montant()), demande.motif(), auteur));
    }
}
