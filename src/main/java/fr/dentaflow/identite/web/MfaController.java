package fr.dentaflow.identite.web;

import fr.dentaflow.identite.UtilisateurConnecte;
import fr.dentaflow.identite.application.ServiceDoubleAuthentification;
import fr.dentaflow.identite.application.ServiceDoubleAuthentification.Activation;
import fr.dentaflow.identite.application.ServiceDoubleAuthentification.Proposition;
import fr.dentaflow.identite.infrastructure.GenerateurQrCode;
import fr.dentaflow.identite.infrastructure.OuvreurSession;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Double authentification du titulaire de la session (ADR-0014) : état, enrôlement, désactivation,
 * codes de secours. Le contrôle d'accès est dans la configuration de sécurité : l'état et
 * l'enrôlement restent ouverts à un rôle qui doit encore activer la double authentification.
 */
@RestController
@RequestMapping("/api/v1/mfa")
class MfaController {

    record EtatMfa(boolean active, boolean obligatoire, long codesSecoursRestants) {}

    /** Secret à saisir à la main, URI {@code otpauth} et QR code de la même URI. */
    record PropositionMfa(String secret, String uri, String qrCode) {}

    record ActivationMfa(EtatSession session, List<String> codesSecours) {}

    record CodesSecours(List<String> codesSecours) {}

    private final ServiceDoubleAuthentification doubleAuthentification;
    private final OuvreurSession ouvreurSession;

    MfaController(ServiceDoubleAuthentification doubleAuthentification, OuvreurSession ouvreurSession) {
        this.doubleAuthentification = doubleAuthentification;
        this.ouvreurSession = ouvreurSession;
    }

    @GetMapping
    EtatMfa etat(@AuthenticationPrincipal UtilisateurConnecte utilisateur) {
        ServiceDoubleAuthentification.Etat etat = doubleAuthentification.etat(utilisateur);
        return new EtatMfa(etat.active(), etat.obligatoire(), etat.codesSecoursRestants());
    }

    /** Propose un nouveau secret. Il remplace une proposition précédente non confirmée. */
    @PostMapping("/enrolement")
    PropositionMfa proposer(@AuthenticationPrincipal UtilisateurConnecte utilisateur, HttpServletRequest requete) {
        Proposition proposition = doubleAuthentification.proposer(utilisateur);
        OuvreurSession.garderSecretPropose(requete, proposition.secret());
        return new PropositionMfa(
                proposition.secretBase32().replaceAll("(.{4})(?!$)", "$1 "),
                proposition.uri(),
                GenerateurQrCode.enUriData(proposition.uri()));
    }

    /** Confirme le secret proposé par un code. Les codes de secours ne sont montrés qu'ici. */
    @PostMapping("/activation")
    ActivationMfa activer(
            @AuthenticationPrincipal UtilisateurConnecte utilisateur,
            @Valid @RequestBody DemandeCodeMfa demande,
            HttpServletRequest requete,
            HttpServletResponse reponse) {
        Activation activation =
                doubleAuthentification.activer(utilisateur, OuvreurSession.secretPropose(requete), demande.code());
        ouvreurSession.renouveler(activation.utilisateur(), requete, reponse);
        return new ActivationMfa(EtatSession.de(activation.utilisateur()), activation.codesSecours());
    }

    @PostMapping("/desactivation")
    EtatSession desactiver(
            @AuthenticationPrincipal UtilisateurConnecte utilisateur,
            @Valid @RequestBody DemandeCodeMfa demande,
            HttpServletRequest requete,
            HttpServletResponse reponse) {
        UtilisateurConnecte renouvele = doubleAuthentification.desactiver(utilisateur, demande.code());
        ouvreurSession.renouveler(renouvele, requete, reponse);
        return EtatSession.de(renouvele);
    }

    @PostMapping("/codes-de-secours")
    CodesSecours regenererCodesDeSecours(
            @AuthenticationPrincipal UtilisateurConnecte utilisateur, @Valid @RequestBody DemandeCodeMfa demande) {
        return new CodesSecours(doubleAuthentification.regenererCodesDeSecours(utilisateur, demande.code()));
    }
}
