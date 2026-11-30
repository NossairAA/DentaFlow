package fr.dentaflow.identite.web;

import fr.dentaflow.identite.UtilisateurConnecte;
import fr.dentaflow.identite.application.ServiceAuthentification;
import fr.dentaflow.identite.application.ServiceMotDePasse;
import fr.dentaflow.identite.infrastructure.OuvreurSession;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Session de l'utilisateur : état, connexion, changement de mot de passe.
 *
 * <p>La déconnexion ({@code DELETE /api/v1/session}) est traitée par le filtre de déconnexion de
 * Spring Security, qui invalide la session et efface les cookies.
 */
@RestController
@RequestMapping("/api/v1/session")
class SessionController {

    private final ServiceAuthentification authentification;
    private final ServiceMotDePasse motsDePasse;
    private final OuvreurSession ouvreurSession;

    SessionController(
            ServiceAuthentification authentification, ServiceMotDePasse motsDePasse, OuvreurSession ouvreurSession) {
        this.authentification = authentification;
        this.motsDePasse = motsDePasse;
        this.ouvreurSession = ouvreurSession;
    }

    /** État de la session. Dépose aussi le cookie {@code XSRF-TOKEN} nécessaire à la connexion. */
    @GetMapping
    EtatSession etat(@AuthenticationPrincipal UtilisateurConnecte utilisateur, CsrfToken jeton) {
        jeton.getToken();
        return utilisateur == null ? EtatSession.anonyme() : EtatSession.de(utilisateur);
    }

    @PostMapping
    EtatSession connecter(
            @Valid @RequestBody DemandeConnexion demande, HttpServletRequest requete, HttpServletResponse reponse) {
        UtilisateurConnecte utilisateur =
                authentification.authentifier(demande.identifiant(), demande.motDePasse(), requete.getRemoteAddr());
        ouvreurSession.ouvrir(utilisateur, requete, reponse);
        return EtatSession.de(utilisateur);
    }

    @PutMapping("/mot-de-passe")
    EtatSession changerMotDePasse(
            @AuthenticationPrincipal UtilisateurConnecte utilisateur,
            @Valid @RequestBody DemandeChangementMotDePasse demande,
            HttpServletRequest requete,
            HttpServletResponse reponse) {
        UtilisateurConnecte renouvele =
                motsDePasse.changer(utilisateur, demande.motDePasseActuel(), demande.nouveauMotDePasse());
        ouvreurSession.renouveler(renouvele, requete, reponse);
        return EtatSession.de(renouvele);
    }
}
