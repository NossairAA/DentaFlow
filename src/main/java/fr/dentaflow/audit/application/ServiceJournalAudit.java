package fr.dentaflow.audit.application;

import fr.dentaflow.audit.EvenementAudit;
import fr.dentaflow.audit.JournalAudit;
import fr.dentaflow.audit.domaine.DepotJournal;
import fr.dentaflow.audit.domaine.EntreeAudit;
import fr.dentaflow.audit.domaine.Maillon;
import fr.dentaflow.audit.domaine.ResultatVerification;
import fr.dentaflow.audit.domaine.VerificateurChaine;
import fr.dentaflow.commun.Identifiants;
import java.time.Clock;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Écriture, consultation et vérification du journal d'audit (ADR-0005).
 *
 * <p>Chaque écriture prend un verrou consultatif PostgreSQL jusqu'à la fin de sa transaction, lit
 * le dernier maillon validé et s'y rattache. Deux écritures simultanées sont donc sérialisées et la
 * chaîne reste linéaire.
 */
@Service
public class ServiceJournalAudit implements JournalAudit {

    private static final Logger LOG = LoggerFactory.getLogger(ServiceJournalAudit.class);

    /** Entrées lues à la fois pendant une vérification, pour borner la mémoire utilisée. */
    static final int TAILLE_LOT_VERIFICATION = 500;

    private final DepotJournal depot;
    private final Clock horloge;

    ServiceJournalAudit(DepotJournal depot, Clock horloge) {
        this.depot = depot;
        this.horloge = horloge;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void enregistrer(EvenementAudit evenement) {
        ajouter(evenement);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void enregistrerDansLaTransaction(EvenementAudit evenement) {
        ajouter(evenement);
    }

    /** Entrées de la plus récente à la plus ancienne. */
    @Transactional(readOnly = true)
    public PageJournal consulter(int page, int taille) {
        return new PageJournal(depot.lirePage(page, taille), page, taille, depot.compter());
    }

    /**
     * Recalcule toute la chaîne. Lecture dans un instantané unique de la base, pour ne pas confondre
     * une écriture concurrente avec une anomalie.
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ResultatVerification verifier() {
        VerificateurChaine verificateur = new VerificateurChaine();
        List<EntreeAudit> lot = depot.lireApres(0, TAILLE_LOT_VERIFICATION);
        while (!lot.isEmpty() && lot.stream().allMatch(verificateur::verifier)) {
            lot = depot.lireApres(verificateur.dernier().numero(), TAILLE_LOT_VERIFICATION);
        }
        ResultatVerification resultat = verificateur.resultat();
        if (!resultat.integre()) {
            LOG.atError()
                    .addKeyValue("evenement", "AUDIT_CHAINE_ROMPUE")
                    .addKeyValue("numero", resultat.numeroEnDefaut())
                    .addKeyValue("anomalie", resultat.anomalie())
                    .log("Chaîne du journal d'audit rompue");
        }
        return resultat;
    }

    private void ajouter(EvenementAudit evenement) {
        depot.verrouillerLaChaine();
        Maillon precedent = depot.dernierMaillon().orElse(Maillon.ORIGINE);
        String adresseIp = evenement.adresseIp() != null ? evenement.adresseIp() : adresseDeLaRequete();
        depot.ajouter(EntreeAudit.suivante(precedent, Identifiants.nouveau(), horloge.instant(), evenement, adresseIp));
    }

    private static String adresseDeLaRequete() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributs
                ? attributs.getRequest().getRemoteAddr()
                : null;
    }

    /** Page du journal. */
    public record PageJournal(List<EntreeAudit> elements, int page, int taille, long total) {}
}
