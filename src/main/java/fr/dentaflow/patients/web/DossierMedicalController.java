package fr.dentaflow.patients.web;

import fr.dentaflow.identite.UtilisateurConnecte;
import fr.dentaflow.patients.application.ServiceDossierMedical;
import fr.dentaflow.patients.web.DossierMedicalVue.AllergieVue;
import fr.dentaflow.patients.web.DossierMedicalVue.AntecedentVue;
import fr.dentaflow.patients.web.DossierMedicalVue.ConsentementVue;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Dossier médical : lecture par le dentiste et l'assistant, écriture par le dentiste seul. Le
 * secrétariat et l'administrateur n'y ont pas accès (ADR-0009).
 */
@RestController
@RequestMapping("/api/v1/patients/{patientId}")
@PreAuthorize("hasRole('DENTISTE')")
class DossierMedicalController {

    private final ServiceDossierMedical dossiers;

    DossierMedicalController(ServiceDossierMedical dossiers) {
        this.dossiers = dossiers;
    }

    @GetMapping("/dossier-medical")
    @PreAuthorize("hasAnyRole('DENTISTE', 'ASSISTANT')")
    DossierMedicalVue consulter(@PathVariable UUID patientId, @AuthenticationPrincipal UtilisateurConnecte auteur) {
        return DossierMedicalVue.de(dossiers.consulter(patientId, auteur));
    }

    @PostMapping("/antecedents")
    @ResponseStatus(HttpStatus.CREATED)
    AntecedentVue ajouterAntecedent(
            @PathVariable UUID patientId,
            @Valid @RequestBody DemandeAntecedent demande,
            @AuthenticationPrincipal UtilisateurConnecte auteur) {
        return AntecedentVue.de(dossiers.ajouterAntecedent(
                patientId, demande.type(), demande.description(), demande.dateSurvenue(), auteur));
    }

    @PostMapping("/antecedents/{antecedentId}/retrait")
    AntecedentVue retirerAntecedent(
            @PathVariable UUID patientId,
            @PathVariable UUID antecedentId,
            @Valid @RequestBody DemandeRetrait demande,
            @AuthenticationPrincipal UtilisateurConnecte auteur) {
        return AntecedentVue.de(dossiers.retirerAntecedent(patientId, antecedentId, demande.motif(), auteur));
    }

    @PostMapping("/allergies")
    @ResponseStatus(HttpStatus.CREATED)
    AllergieVue ajouterAllergie(
            @PathVariable UUID patientId,
            @Valid @RequestBody DemandeAllergie demande,
            @AuthenticationPrincipal UtilisateurConnecte auteur) {
        return AllergieVue.de(dossiers.ajouterAllergie(patientId, demande.substance(), demande.severite(), auteur));
    }

    @PostMapping("/allergies/{allergieId}/retrait")
    AllergieVue retirerAllergie(
            @PathVariable UUID patientId,
            @PathVariable UUID allergieId,
            @Valid @RequestBody DemandeRetrait demande,
            @AuthenticationPrincipal UtilisateurConnecte auteur) {
        return AllergieVue.de(dossiers.retirerAllergie(patientId, allergieId, demande.motif(), auteur));
    }

    @PostMapping("/consentements")
    @ResponseStatus(HttpStatus.CREATED)
    ConsentementVue enregistrerConsentement(
            @PathVariable UUID patientId,
            @Valid @RequestBody DemandeConsentement demande,
            @AuthenticationPrincipal UtilisateurConnecte auteur) {
        return ConsentementVue.de(
                dossiers.enregistrerConsentement(patientId, demande.objet(), demande.dateSignature(), auteur));
    }

    @PostMapping("/consentements/{consentementId}/revocation")
    ConsentementVue revoquerConsentement(
            @PathVariable UUID patientId,
            @PathVariable UUID consentementId,
            @AuthenticationPrincipal UtilisateurConnecte auteur) {
        return ConsentementVue.de(dossiers.revoquerConsentement(patientId, consentementId, auteur));
    }
}
