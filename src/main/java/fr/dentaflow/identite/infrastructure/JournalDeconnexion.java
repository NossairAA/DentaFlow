package fr.dentaflow.identite.infrastructure;

import fr.dentaflow.audit.EvenementAudit;
import fr.dentaflow.audit.JournalAudit;
import fr.dentaflow.identite.UtilisateurConnecte;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.logout.LogoutHandler;

/**
 * Écrit la déconnexion dans le journal d'audit, avant que la session soit invalidée. Une
 * déconnexion sans session ouverte n'est pas journalisée.
 */
final class JournalDeconnexion implements LogoutHandler {

    private final JournalAudit journal;

    JournalDeconnexion(JournalAudit journal) {
        this.journal = journal;
    }

    @Override
    public void logout(HttpServletRequest requete, HttpServletResponse reponse, Authentication authentification) {
        if (authentification != null && authentification.getPrincipal() instanceof UtilisateurConnecte utilisateur) {
            journal.enregistrer(EvenementAudit.succes("DECONNEXION")
                    .par(utilisateur.commeActeur())
                    .sur("COMPTE", utilisateur.id())
                    .depuis(requete.getRemoteAddr()));
        }
    }
}
