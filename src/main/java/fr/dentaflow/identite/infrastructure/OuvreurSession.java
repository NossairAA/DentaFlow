package fr.dentaflow.identite.infrastructure;

import fr.dentaflow.identite.UtilisateurConnecte;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Clock;
import java.util.List;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextHolderStrategy;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;

/**
 * Ouvre ou renouvelle la session d'un utilisateur authentifié.
 *
 * <p>L'identifiant de session change à chaque ouverture, contre la fixation de session. Le jeton
 * CSRF est renouvelé et renvoyé dans la même réponse. Un mot de passe provisoire ne donne que
 * l'autorité {@code MOT_DE_PASSE_A_CHANGER} : aucune ressource métier n'est accessible avant le
 * changement.
 */
public final class OuvreurSession {

    static final String ATTRIBUT_DEBUT_SESSION = "dentaflow.identite.debutSession";

    private final SecurityContextRepository depotContexte;
    private final SessionAuthenticationStrategy strategieSession;
    private final Clock horloge;
    private final SecurityContextHolderStrategy contexte = SecurityContextHolder.getContextHolderStrategy();

    OuvreurSession(
            SecurityContextRepository depotContexte, SessionAuthenticationStrategy strategieSession, Clock horloge) {
        this.depotContexte = depotContexte;
        this.strategieSession = strategieSession;
        this.horloge = horloge;
    }

    /** Ouvre une nouvelle session après une connexion. La durée maximale part de maintenant. */
    public void ouvrir(UtilisateurConnecte utilisateur, HttpServletRequest requete, HttpServletResponse reponse) {
        etablir(utilisateur, requete, reponse);
        requete.getSession().setAttribute(ATTRIBUT_DEBUT_SESSION, horloge.instant());
    }

    /**
     * Renouvelle la session après un changement de mot de passe, sans prolonger sa durée maximale.
     */
    public void renouveler(UtilisateurConnecte utilisateur, HttpServletRequest requete, HttpServletResponse reponse) {
        Object debut = requete.getSession(false) == null
                ? null
                : requete.getSession(false).getAttribute(ATTRIBUT_DEBUT_SESSION);
        etablir(utilisateur, requete, reponse);
        requete.getSession().setAttribute(ATTRIBUT_DEBUT_SESSION, debut != null ? debut : horloge.instant());
    }

    static List<GrantedAuthority> autorites(UtilisateurConnecte utilisateur) {
        String autorite = utilisateur.motDePasseProvisoire()
                ? ReponsesSecurite.AUTORITE_MOT_DE_PASSE_A_CHANGER
                : utilisateur.role().autorite();
        return List.of(new SimpleGrantedAuthority(autorite));
    }

    private void etablir(UtilisateurConnecte utilisateur, HttpServletRequest requete, HttpServletResponse reponse) {
        Authentication authentification =
                UsernamePasswordAuthenticationToken.authenticated(utilisateur, null, autorites(utilisateur));
        strategieSession.onAuthentication(authentification, requete, reponse);
        SecurityContext nouveau = contexte.createEmptyContext();
        nouveau.setAuthentication(authentification);
        contexte.setContext(nouveau);
        depotContexte.saveContext(nouveau, requete, reponse);
        if (requete.getAttribute(CsrfToken.class.getName()) instanceof CsrfToken jeton) {
            // Charge le jeton renouvelé pour que son cookie parte avec cette réponse.
            jeton.getToken();
        }
    }
}
