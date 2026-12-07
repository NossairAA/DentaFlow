package fr.dentaflow.odontogramme.web;

import fr.dentaflow.identite.UtilisateurConnecte;
import fr.dentaflow.odontogramme.application.ServiceSchemaDentaire;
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
 * Schéma dentaire et actes : lecture et constats par le dentiste et l'assistant, validation des
 * constats et actes par le dentiste seul. Le secrétariat et l'administrateur n'y ont pas accès
 * (ADR-0009).
 */
@RestController
@RequestMapping("/api/v1/patients/{patientId}")
@PreAuthorize("hasRole('DENTISTE')")
class SchemaDentaireController {

    private final ServiceSchemaDentaire schemas;

    SchemaDentaireController(ServiceSchemaDentaire schemas) {
        this.schemas = schemas;
    }

    @GetMapping("/schema-dentaire")
    @PreAuthorize("hasAnyRole('DENTISTE', 'ASSISTANT')")
    SchemaDentaireVue consulter(@PathVariable UUID patientId, @AuthenticationPrincipal UtilisateurConnecte lecteur) {
        return SchemaDentaireVue.de(schemas.consulter(patientId, lecteur), lecteur);
    }

    @PostMapping("/constats")
    @PreAuthorize("hasAnyRole('DENTISTE', 'ASSISTANT')")
    @ResponseStatus(HttpStatus.CREATED)
    ConstatVue saisirConstat(
            @PathVariable UUID patientId,
            @Valid @RequestBody DemandeConstat demande,
            @AuthenticationPrincipal UtilisateurConnecte auteur) {
        return ConstatVue.de(
                schemas.saisirConstat(patientId, demande.numeroDent(), demande.etat(), demande.commentaire(), auteur));
    }

    @PostMapping("/constats/{constatId}/validation")
    ConstatVue validerConstat(
            @PathVariable UUID patientId,
            @PathVariable UUID constatId,
            @AuthenticationPrincipal UtilisateurConnecte dentiste) {
        return ConstatVue.de(schemas.validerConstat(patientId, constatId, dentiste));
    }

    @PostMapping("/constats/{constatId}/rejet")
    ConstatVue rejeterConstat(
            @PathVariable UUID patientId,
            @PathVariable UUID constatId,
            @Valid @RequestBody DemandeMotif demande,
            @AuthenticationPrincipal UtilisateurConnecte dentiste) {
        return ConstatVue.de(schemas.rejeterConstat(patientId, constatId, demande.motif(), dentiste));
    }

    @PostMapping("/actes")
    @ResponseStatus(HttpStatus.CREATED)
    ActeVue enregistrerActe(
            @PathVariable UUID patientId,
            @Valid @RequestBody DemandeActe demande,
            @AuthenticationPrincipal UtilisateurConnecte dentiste) {
        return ActeVue.de(
                schemas.enregistrerActe(
                        patientId,
                        demande.rendezVousId(),
                        demande.code(),
                        demande.numeroDent(),
                        demande.faces(),
                        dentiste),
                false);
    }

    @PostMapping("/actes/{acteId}/annulation")
    @ResponseStatus(HttpStatus.CREATED)
    ActeVue annulerActe(
            @PathVariable UUID patientId,
            @PathVariable UUID acteId,
            @Valid @RequestBody DemandeMotif demande,
            @AuthenticationPrincipal UtilisateurConnecte dentiste) {
        return ActeVue.de(schemas.annulerActe(patientId, acteId, demande.motif(), dentiste), false);
    }

    /** Dit si le dentiste connecté peut ajouter maintenant un acte oublié à ce rendez-vous terminé. */
    @GetMapping("/rendez-vous/{rendezVousId}/ajout-acte")
    OuvertureAjoutVue ouvertureAjout(
            @PathVariable UUID patientId,
            @PathVariable UUID rendezVousId,
            @AuthenticationPrincipal UtilisateurConnecte dentiste) {
        return OuvertureAjoutVue.de(schemas.ouvertureAjout(patientId, rendezVousId, dentiste));
    }

    /** Ajoute un acte oublié à un rendez-vous terminé : une facture complémentaire suivra (ADR-0021). */
    @PostMapping("/rendez-vous/{rendezVousId}/actes-oublies")
    @ResponseStatus(HttpStatus.CREATED)
    ActeVue ajouterActeOublie(
            @PathVariable UUID patientId,
            @PathVariable UUID rendezVousId,
            @Valid @RequestBody DemandeActeOublie demande,
            @AuthenticationPrincipal UtilisateurConnecte dentiste) {
        return ActeVue.de(
                schemas.ajouterActeApresSeance(
                        patientId,
                        rendezVousId,
                        demande.code(),
                        demande.numeroDent(),
                        demande.faces(),
                        demande.motif(),
                        dentiste),
                false);
    }
}
