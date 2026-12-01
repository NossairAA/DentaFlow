package fr.dentaflow.identite.infrastructure;

import fr.dentaflow.audit.EvenementAudit;
import fr.dentaflow.audit.JournalAudit;
import fr.dentaflow.identite.UtilisateurConnecte;
import fr.dentaflow.identite.domaine.UtilisateurRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextHolderStrategy;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Ferme une session devenue invalide avant tout contrôle d'accès, pour chaque requête d'API.
 *
 * <ul>
 *   <li>Durée maximale dépassée depuis la connexion, même si l'utilisateur est resté actif.
 *   <li>Compte désactivé, ou version de sécurité changée : nouveau mot de passe, nouveau rôle,
 *       double authentification modifiée, verrouillage par des codes faux.
 *   <li>Session intermédiaire qui attend le second facteur depuis plus que la durée de l'étape.
 * </ul>
 *
 * <p>La requête continue alors comme anonyme et reçoit un 401 si elle demande une ressource
 * protégée. L'expiration après inactivité est gérée par le conteneur de servlets, sans entrée
 * d'audit. Une fermeture par ce filtre est écrite dans le journal d'audit avant la fermeture : si
 * l'écriture échoue, la requête échoue et la session n'est pas utilisée.
 */
final class FiltreValiditeSession extends OncePerRequestFilter {

    private static final Logger LOG = LoggerFactory.getLogger(FiltreValiditeSession.class);

    private final UtilisateurRepository utilisateurs;
    private final Clock horloge;
    private final Duration dureeMaximale;
    private final Duration dureeEtapeMfa;
    private final JournalAudit journal;
    private final SecurityContextHolderStrategy contexte = SecurityContextHolder.getContextHolderStrategy();

    FiltreValiditeSession(
            UtilisateurRepository utilisateurs,
            Clock horloge,
            Duration dureeMaximale,
            Duration dureeEtapeMfa,
            JournalAudit journal) {
        this.utilisateurs = utilisateurs;
        this.horloge = horloge;
        this.dureeMaximale = dureeMaximale;
        this.dureeEtapeMfa = dureeEtapeMfa;
        this.journal = journal;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest requete) {
        return !requete.getRequestURI().startsWith(requete.getContextPath() + "/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest requete, HttpServletResponse reponse, FilterChain chaine)
            throws ServletException, IOException {
        Authentication authentification = contexte.getContext().getAuthentication();
        if (authentification != null && authentification.getPrincipal() instanceof UtilisateurConnecte utilisateur) {
            HttpSession session = requete.getSession(false);
            String motif = motifDeFermeture(utilisateur, session);
            if (motif != null) {
                LOG.atInfo()
                        .addKeyValue("evenement", "SESSION_FERMEE")
                        .addKeyValue("utilisateurId", utilisateur.id())
                        .addKeyValue("motif", motif)
                        .log("Session fermée par le serveur");
                journal.enregistrer(EvenementAudit.succes("SESSION_FERMEE")
                        .avecMotif(motif)
                        .par(utilisateur.commeActeur())
                        .sur("COMPTE", utilisateur.id())
                        .depuis(requete.getRemoteAddr()));
                if (session != null) {
                    session.invalidate();
                }
                contexte.clearContext();
            }
        }
        chaine.doFilter(requete, reponse);
    }

    private String motifDeFermeture(UtilisateurConnecte utilisateur, HttpSession session) {
        Object debut = session == null ? null : session.getAttribute(OuvreurSession.ATTRIBUT_DEBUT_SESSION);
        if (!(debut instanceof Instant instantDebut) || !horloge.instant().isBefore(instantDebut.plus(dureeMaximale))) {
            return "DUREE_MAXIMALE";
        }
        Object debutEtapeMfa = session.getAttribute(OuvreurSession.ATTRIBUT_DEBUT_ETAPE_MFA);
        if (debutEtapeMfa instanceof Instant instantEtape
                && !horloge.instant().isBefore(instantEtape.plus(dureeEtapeMfa))) {
            return "ETAPE_MFA_EXPIREE";
        }
        boolean valide = utilisateurs
                .etatSecurite(utilisateur.id())
                .map(etat -> etat.autorise(utilisateur.versionSecurite()))
                .orElse(false);
        return valide ? null : "COMPTE_MODIFIE";
    }
}
