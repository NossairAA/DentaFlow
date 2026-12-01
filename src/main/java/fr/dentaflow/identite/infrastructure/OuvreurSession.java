package fr.dentaflow.identite.infrastructure;

import fr.dentaflow.identite.UtilisateurConnecte;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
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
 *
 * <p>Sur un compte à double authentification, le mot de passe n'ouvre qu'une session intermédiaire,
 * avec la seule autorité {@code MFA_A_VERIFIER}. Le second facteur ouvre ensuite la vraie session,
 * avec un nouvel identifiant et un nouveau jeton CSRF (ADR-0014).
 */
public final class OuvreurSession {

    static final String ATTRIBUT_DEBUT_SESSION = "dentaflow.identite.debutSession";
    static final String ATTRIBUT_DEBUT_ETAPE_MFA = "dentaflow.identite.debutEtapeMfa";
    static final String ATTRIBUT_SECRET_PROPOSE = "dentaflow.identite.secretMfaPropose";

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
        etablir(utilisateur, autorites(utilisateur), requete, reponse);
        HttpSession session = requete.getSession();
        session.removeAttribute(ATTRIBUT_DEBUT_ETAPE_MFA);
        session.removeAttribute(ATTRIBUT_SECRET_PROPOSE);
        session.setAttribute(ATTRIBUT_DEBUT_SESSION, horloge.instant());
    }

    /**
     * Ouvre la session intermédiaire qui attend le second facteur. Elle expire après la durée de
     * l'étape, contrôlée par {@link FiltreValiditeSession}.
     */
    public void ouvrirEnAttenteMfa(
            UtilisateurConnecte utilisateur, HttpServletRequest requete, HttpServletResponse reponse) {
        etablir(
                utilisateur,
                List.of(new SimpleGrantedAuthority(EtapeConnexion.MFA_A_VERIFIER.autorite())),
                requete,
                reponse);
        HttpSession session = requete.getSession();
        session.setAttribute(ATTRIBUT_DEBUT_SESSION, horloge.instant());
        session.setAttribute(ATTRIBUT_DEBUT_ETAPE_MFA, horloge.instant());
    }

    /** Garde dans la session le secret TOTP proposé, jusqu'à sa confirmation par un code. */
    public static void garderSecretPropose(HttpServletRequest requete, byte[] secret) {
        requete.getSession().setAttribute(ATTRIBUT_SECRET_PROPOSE, secret.clone());
    }

    /** Secret TOTP proposé à cette session, ou {@code null}. */
    public static byte[] secretPropose(HttpServletRequest requete) {
        HttpSession session = requete.getSession(false);
        return session != null && session.getAttribute(ATTRIBUT_SECRET_PROPOSE) instanceof byte[] secret
                ? secret.clone()
                : null;
    }

    /**
     * Renouvelle la session après un changement de mot de passe, sans prolonger sa durée maximale.
     */
    public void renouveler(UtilisateurConnecte utilisateur, HttpServletRequest requete, HttpServletResponse reponse) {
        Object debut = requete.getSession(false) == null
                ? null
                : requete.getSession(false).getAttribute(ATTRIBUT_DEBUT_SESSION);
        etablir(utilisateur, autorites(utilisateur), requete, reponse);
        HttpSession session = requete.getSession();
        session.removeAttribute(ATTRIBUT_SECRET_PROPOSE);
        session.setAttribute(ATTRIBUT_DEBUT_SESSION, debut != null ? debut : horloge.instant());
    }

    /**
     * Autorité unique d'une session complète : le mot de passe provisoire passe avant tout, puis
     * l'enrôlement imposé par le rôle, puis le rôle.
     */
    static List<GrantedAuthority> autorites(UtilisateurConnecte utilisateur) {
        EtapeConnexion etape = EtapeConnexion.pour(utilisateur);
        String autorite = etape == EtapeConnexion.COMPLETE ? utilisateur.role().autorite() : etape.autorite();
        return List.of(new SimpleGrantedAuthority(autorite));
    }

    private void etablir(
            UtilisateurConnecte utilisateur,
            List<GrantedAuthority> autorites,
            HttpServletRequest requete,
            HttpServletResponse reponse) {
        Authentication authentification =
                UsernamePasswordAuthenticationToken.authenticated(utilisateur, null, autorites);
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
