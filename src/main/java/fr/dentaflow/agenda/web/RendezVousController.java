package fr.dentaflow.agenda.web;

import fr.dentaflow.agenda.application.PeriodeAgenda;
import fr.dentaflow.agenda.application.ServiceRendezVous;
import fr.dentaflow.agenda.domaine.Creneau;
import fr.dentaflow.agenda.domaine.RendezVous;
import fr.dentaflow.agenda.domaine.Reservation;
import fr.dentaflow.commun.PatientId;
import fr.dentaflow.commun.PraticienId;
import fr.dentaflow.commun.RegleMetierException;
import fr.dentaflow.identite.UtilisateurConnecte;
import jakarta.validation.Valid;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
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
 * Rendez-vous du cabinet, pour le dentiste, l'assistant et le secrétariat. L'administrateur n'y a pas
 * accès : un rendez-vous révèle qu'une personne est patiente du cabinet.
 *
 * <p>Les transitions sont des {@code POST} vers une sous-ressource d'action, avec la version lue.
 * Commencer un rendez-vous est réservé au dentiste et à l'assistant, le terminer au dentiste, puisque
 * la fin déclenchera la facture.
 */
@RestController
@RequestMapping("/api/v1/agenda")
@PreAuthorize("hasAnyRole('DENTISTE', 'ASSISTANT', 'SECRETAIRE')")
class RendezVousController {

    private final ServiceRendezVous rendezVous;

    RendezVousController(ServiceRendezVous rendezVous) {
        this.rendezVous = rendezVous;
    }

    @GetMapping(value = "/rendez-vous", params = "jour")
    AgendaJourVue jour(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate jour,
            @RequestParam Optional<UUID> praticienId,
            @AuthenticationPrincipal UtilisateurConnecte auteur) {
        PeriodeAgenda agenda = rendezVous.jour(jour, praticienId, auteur);
        return new AgendaJourVue(jour, vues(agenda));
    }

    /** Rendez-vous d'une période d'une semaine au plus, par exemple pour la vue semaine. */
    @GetMapping(
            value = "/rendez-vous",
            params = {"du", "au"})
    AgendaPeriodeVue periode(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate du,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate au,
            @RequestParam Optional<UUID> praticienId,
            @AuthenticationPrincipal UtilisateurConnecte auteur) {
        PeriodeAgenda agenda = rendezVous.periode(du, au, praticienId, auteur);
        return new AgendaPeriodeVue(agenda.du(), agenda.au(), vues(agenda));
    }

    private static List<RendezVousVue> vues(PeriodeAgenda agenda) {
        return agenda.rendezVous().stream()
                .map(rdv -> RendezVousVue.de(rdv, agenda.patients().get(rdv.patientId())))
                .toList();
    }

    @GetMapping("/patients/{patientId}/rendez-vous")
    List<RendezVousVue> duPatient(@PathVariable UUID patientId, @AuthenticationPrincipal UtilisateurConnecte auteur) {
        return rendezVous.duPatient(new PatientId(patientId), auteur).stream()
                .map(rdv -> RendezVousVue.de(rdv, null))
                .toList();
    }

    @PostMapping("/rendez-vous")
    ResponseEntity<RendezVousVue> planifier(
            @Valid @RequestBody DemandeRendezVous demande, @AuthenticationPrincipal UtilisateurConnecte auteur) {
        if (demande.patientId() == null) {
            throw new RegleMetierException("AGENDA_PATIENT_OBLIGATOIRE", "Le patient est obligatoire.");
        }
        RendezVous rdv = rendezVous.planifier(
                new Reservation(
                        new PatientId(demande.patientId()),
                        new PraticienId(demande.praticienId()),
                        demande.fauteuilId(),
                        Creneau.de(demande.debut(), demande.dureeMinutes()),
                        demande.motif()),
                auteur);
        return ResponseEntity.created(URI.create("/api/v1/agenda/rendez-vous/" + rdv.id()))
                .body(RendezVousVue.de(rdv, null));
    }

    @PutMapping("/rendez-vous/{id}")
    RendezVousVue deplacer(
            @PathVariable UUID id,
            @Valid @RequestBody DemandeRendezVous demande,
            @AuthenticationPrincipal UtilisateurConnecte auteur) {
        if (demande.version() == null) {
            throw new RegleMetierException(
                    "AGENDA_VERSION_OBLIGATOIRE", "La version lue est obligatoire pour déplacer un rendez-vous.");
        }
        return RendezVousVue.de(
                rendezVous.deplacer(
                        id,
                        new PraticienId(demande.praticienId()),
                        demande.fauteuilId(),
                        Creneau.de(demande.debut(), demande.dureeMinutes()),
                        demande.motif(),
                        demande.version(),
                        auteur),
                null);
    }

    @PostMapping("/rendez-vous/{id}/annulation")
    RendezVousVue annuler(
            @PathVariable UUID id,
            @Valid @RequestBody DemandeAnnulation demande,
            @AuthenticationPrincipal UtilisateurConnecte auteur) {
        return RendezVousVue.de(rendezVous.annuler(id, demande.cause(), demande.version(), auteur), null);
    }

    @PostMapping("/rendez-vous/{id}/arrivee")
    RendezVousVue marquerArrive(
            @PathVariable UUID id,
            @Valid @RequestBody DemandeTransition demande,
            @AuthenticationPrincipal UtilisateurConnecte auteur) {
        return RendezVousVue.de(rendezVous.marquerArrive(id, demande.version(), auteur), null);
    }

    @PostMapping("/rendez-vous/{id}/absence")
    RendezVousVue marquerAbsent(
            @PathVariable UUID id,
            @Valid @RequestBody DemandeTransition demande,
            @AuthenticationPrincipal UtilisateurConnecte auteur) {
        return RendezVousVue.de(rendezVous.marquerAbsent(id, demande.version(), auteur), null);
    }

    @PostMapping("/rendez-vous/{id}/debut")
    @PreAuthorize("hasAnyRole('DENTISTE', 'ASSISTANT')")
    RendezVousVue commencer(
            @PathVariable UUID id,
            @Valid @RequestBody DemandeTransition demande,
            @AuthenticationPrincipal UtilisateurConnecte auteur) {
        return RendezVousVue.de(rendezVous.commencer(id, demande.version(), auteur), null);
    }

    @PostMapping("/rendez-vous/{id}/fin")
    @PreAuthorize("hasRole('DENTISTE')")
    RendezVousVue terminer(
            @PathVariable UUID id,
            @Valid @RequestBody DemandeTransition demande,
            @AuthenticationPrincipal UtilisateurConnecte auteur) {
        return RendezVousVue.de(rendezVous.terminer(id, demande.version(), auteur), null);
    }
}
