package fr.dentaflow.agenda.application;

import fr.dentaflow.agenda.domaine.Fauteuil;
import fr.dentaflow.agenda.domaine.FauteuilRepository;
import fr.dentaflow.agenda.domaine.Praticien;
import fr.dentaflow.agenda.domaine.PraticienRepository;
import fr.dentaflow.agenda.domaine.RendezVousRepository;
import fr.dentaflow.agenda.domaine.Specialite;
import fr.dentaflow.agenda.domaine.StatutRendezVous;
import fr.dentaflow.commun.ConflitMetierException;
import fr.dentaflow.commun.RegleMetierException;
import fr.dentaflow.commun.RessourceIntrouvableException;
import fr.dentaflow.identite.AnnuaireComptes;
import fr.dentaflow.identite.FicheCompte;
import fr.dentaflow.identite.Role;
import fr.dentaflow.identite.UtilisateurConnecte;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Praticiens et fauteuils du cabinet, gérés par l'administrateur. Aucune suppression : une ressource
 * se désactive, une fois ses rendez-vous à venir déplacés ou annulés.
 */
@Service
@Transactional
public class ServiceRessourcesCabinet {

    private final PraticienRepository praticiens;
    private final FauteuilRepository fauteuils;
    private final RendezVousRepository rendezVous;
    private final AnnuaireComptes annuaire;
    private final AuditAgenda audit;
    private final Clock horloge;

    ServiceRessourcesCabinet(
            PraticienRepository praticiens,
            FauteuilRepository fauteuils,
            RendezVousRepository rendezVous,
            AnnuaireComptes annuaire,
            AuditAgenda audit,
            Clock horloge) {
        this.praticiens = praticiens;
        this.fauteuils = fauteuils;
        this.rendezVous = rendezVous;
        this.annuaire = annuaire;
        this.audit = audit;
        this.horloge = horloge;
    }

    @Transactional(readOnly = true)
    public List<Praticien> praticiens() {
        return praticiens.findAllByOrderByNomAsc();
    }

    @Transactional(readOnly = true)
    public List<Fauteuil> fauteuils() {
        return fauteuils.findAllByOrderByLibelleAsc();
    }

    /** Comptes dentistes actifs qui ne sont pas encore rattachés à un praticien. */
    @Transactional(readOnly = true)
    public List<FicheCompte> comptesDisponibles() {
        Set<UUID> rattaches = praticiens.findAllByOrderByNomAsc().stream()
                .map(Praticien::utilisateurId)
                .collect(Collectors.toSet());
        return annuaire.comptesActifs(Role.DENTISTE).stream()
                .filter(compte -> !rattaches.contains(compte.id()))
                .toList();
    }

    /**
     * Rattache un praticien à un compte dentiste actif (ADR-0017). Le nom affiché du compte est figé.
     *
     * @throws RegleMetierException si le compte n'existe pas, n'est pas dentiste ou est désactivé
     * @throws ConflitMetierException si le compte est déjà rattaché à un praticien
     */
    public Praticien creerPraticien(UUID utilisateurId, Specialite specialite, UtilisateurConnecte auteur) {
        FicheCompte compte = annuaire.compte(utilisateurId)
                .filter(fiche -> fiche.role() == Role.DENTISTE && fiche.actif())
                .orElseThrow(() -> new RegleMetierException(
                        "AGENDA_COMPTE_NON_DENTISTE", "Un praticien est rattaché à un compte dentiste actif."));
        if (praticiens.existsByUtilisateurId(compte.id())) {
            throw new ConflitMetierException(
                    "AGENDA_PRATICIEN_EN_DOUBLE", "Ce compte est déjà rattaché à un praticien.");
        }
        Praticien praticien = Contraintes.ecrire(() ->
                praticiens.save(Praticien.creer(compte.id(), compte.nomAffiche(), specialite, horloge.instant())));
        audit.ressource("PRATICIEN_CREE", auteur, AuditAgenda.RESSOURCE_PRATICIEN, praticien.id());
        return praticien;
    }

    /**
     * Change la spécialité ou l'activité d'un praticien.
     *
     * @throws ConflitMetierException si la désactivation laisse des rendez-vous à venir
     */
    public Praticien modifierPraticien(
            UUID id, Specialite specialite, boolean actif, long versionLue, UtilisateurConnecte auteur) {
        Praticien praticien = praticien(id);
        Instant maintenant = horloge.instant();
        if (praticien.actif()
                && !actif
                && rendezVous.existsByPraticienIdAndStatutAndDebutAfter(id, StatutRendezVous.PLANIFIE, maintenant)) {
            throw rendezVousAVenir("ce praticien");
        }
        praticien.modifier(specialite, actif, versionLue, maintenant);
        audit.ressource("PRATICIEN_MODIFIE", auteur, AuditAgenda.RESSOURCE_PRATICIEN, id);
        return praticien;
    }

    /**
     * Ajoute un fauteuil actif.
     *
     * @throws ConflitMetierException si un fauteuil porte déjà ce libellé
     */
    public Fauteuil creerFauteuil(String libelle, UtilisateurConnecte auteur) {
        Fauteuil fauteuil = Fauteuil.creer(libelle, horloge.instant());
        if (fauteuils.existsByLibelleNormalise(fauteuil.libelleNormalise())) {
            throw fauteuilEnDouble();
        }
        Fauteuil enregistre = Contraintes.ecrire(() -> fauteuils.save(fauteuil));
        audit.ressource("FAUTEUIL_CREE", auteur, AuditAgenda.RESSOURCE_FAUTEUIL, enregistre.id());
        return enregistre;
    }

    /**
     * Change le libellé ou l'activité d'un fauteuil.
     *
     * @throws ConflitMetierException si le libellé est pris, ou si la désactivation laisse des
     *     rendez-vous à venir
     */
    public Fauteuil modifierFauteuil(
            UUID id, String libelle, boolean actif, long versionLue, UtilisateurConnecte auteur) {
        Fauteuil fauteuil = fauteuil(id);
        Instant maintenant = horloge.instant();
        if (fauteuil.actif()
                && !actif
                && rendezVous.existsByFauteuilIdAndStatutAndDebutAfter(id, StatutRendezVous.PLANIFIE, maintenant)) {
            throw rendezVousAVenir("ce fauteuil");
        }
        if (libelle != null && fauteuils.existsByLibelleNormaliseAndIdNot(Fauteuil.normaliser(libelle), id)) {
            throw fauteuilEnDouble();
        }
        fauteuil.modifier(libelle, actif, versionLue, maintenant);
        audit.ressource("FAUTEUIL_MODIFIE", auteur, AuditAgenda.RESSOURCE_FAUTEUIL, id);
        return fauteuil;
    }

    Praticien praticien(UUID id) {
        return praticiens
                .findById(id)
                .orElseThrow(() -> new RessourceIntrouvableException(
                        "AGENDA_PRATICIEN_INTROUVABLE", "Ce praticien n'existe pas."));
    }

    Fauteuil fauteuil(UUID id) {
        return fauteuils
                .findById(id)
                .orElseThrow(() ->
                        new RessourceIntrouvableException("AGENDA_FAUTEUIL_INTROUVABLE", "Ce fauteuil n'existe pas."));
    }

    private static ConflitMetierException rendezVousAVenir(String ressource) {
        return new ConflitMetierException(
                "AGENDA_RENDEZ_VOUS_A_VENIR",
                "Déplacez ou annulez d'abord les rendez-vous à venir de " + ressource + ".");
    }

    private static ConflitMetierException fauteuilEnDouble() {
        return new ConflitMetierException("AGENDA_FAUTEUIL_EN_DOUBLE", "Un fauteuil porte déjà ce libellé.");
    }
}
