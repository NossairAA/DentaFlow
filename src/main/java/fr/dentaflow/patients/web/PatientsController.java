package fr.dentaflow.patients.web;

import fr.dentaflow.commun.RegleMetierException;
import fr.dentaflow.identite.UtilisateurConnecte;
import fr.dentaflow.patients.application.ServicePatients;
import fr.dentaflow.patients.domaine.Patient;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.net.URI;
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

/**
 * Identité, coordonnées et archivage des patients, pour le dentiste, l'assistant et le secrétariat.
 * L'administrateur n'a accès à aucune donnée de patient.
 */
@RestController
@RequestMapping("/api/v1/patients")
@PreAuthorize("hasAnyRole('DENTISTE', 'ASSISTANT', 'SECRETAIRE')")
class PatientsController {

    private final ServicePatients patients;

    PatientsController(ServicePatients patients) {
        this.patients = patients;
    }

    @GetMapping
    PagePatients rechercher(
            @RequestParam(required = false) @Size(max = 100) String recherche,
            @RequestParam(defaultValue = "false") boolean inclureArchives,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int taille,
            @AuthenticationPrincipal UtilisateurConnecte auteur) {
        Page<Patient> resultat = patients.rechercher(recherche, inclureArchives, page, taille, auteur);
        return new PagePatients(resultat.map(LignePatient::de).getContent(), page, taille, resultat.getTotalElements());
    }

    @PostMapping
    ResponseEntity<FichePatient> creer(
            @Valid @RequestBody DemandePatient demande, @AuthenticationPrincipal UtilisateurConnecte auteur) {
        Patient patient = patients.creer(demande.donnees(), auteur);
        return ResponseEntity.created(URI.create("/api/v1/patients/" + patient.id()))
                .body(FichePatient.de(patient));
    }

    @GetMapping("/{id}")
    FichePatient consulter(@PathVariable UUID id, @AuthenticationPrincipal UtilisateurConnecte auteur) {
        return FichePatient.de(patients.consulter(id, auteur));
    }

    @PutMapping("/{id}")
    FichePatient modifier(
            @PathVariable UUID id,
            @Valid @RequestBody DemandePatient demande,
            @AuthenticationPrincipal UtilisateurConnecte auteur) {
        if (demande.version() == null) {
            throw new RegleMetierException(
                    "PATIENTS_VERSION_OBLIGATOIRE", "La version lue est obligatoire pour modifier un dossier.");
        }
        return FichePatient.de(patients.modifier(id, demande.donnees(), demande.version(), auteur));
    }

    @PostMapping("/{id}/archivage")
    @PreAuthorize("hasAnyRole('DENTISTE', 'SECRETAIRE')")
    FichePatient archiver(@PathVariable UUID id, @AuthenticationPrincipal UtilisateurConnecte auteur) {
        return FichePatient.de(patients.archiver(id, auteur));
    }
}
