package fr.dentaflow.audit.web;

import fr.dentaflow.audit.application.ServiceJournalAudit;
import fr.dentaflow.audit.application.ServiceJournalAudit.PageJournal;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.Clock;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Consultation du journal d'audit et vérification de sa chaîne, réservées à l'administrateur. */
@RestController
@RequestMapping("/api/v1/audit")
@PreAuthorize("hasRole('ADMIN')")
class JournalAuditController {

    private final ServiceJournalAudit journal;
    private final Clock horloge;

    JournalAuditController(ServiceJournalAudit journal, Clock horloge) {
        this.journal = journal;
        this.horloge = horloge;
    }

    @GetMapping("/entrees")
    PageEntreesAudit lister(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "50") @Min(1) @Max(200) int taille) {
        PageJournal resultat = journal.consulter(page, taille);
        return new PageEntreesAudit(
                resultat.elements().stream().map(EntreeAuditVue::de).toList(),
                resultat.page(),
                resultat.taille(),
                resultat.total());
    }

    @GetMapping("/verification")
    VerificationChaine verifier() {
        return VerificationChaine.de(journal.verifier(), horloge.instant());
    }
}
