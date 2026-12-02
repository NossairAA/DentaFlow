package fr.dentaflow.agenda.application;

import fr.dentaflow.agenda.RendezVousAnnule;
import fr.dentaflow.agenda.RendezVousDeplace;
import fr.dentaflow.agenda.RendezVousPlanifie;
import fr.dentaflow.agenda.RendezVousTermine;
import fr.dentaflow.agenda.domaine.Auteur;
import fr.dentaflow.agenda.domaine.CauseAnnulation;
import fr.dentaflow.agenda.domaine.Creneau;
import fr.dentaflow.agenda.domaine.HorairesCabinet;
import fr.dentaflow.agenda.domaine.MotifRendezVous;
import fr.dentaflow.agenda.domaine.RendezVous;
import fr.dentaflow.agenda.domaine.RendezVousRepository;
import fr.dentaflow.agenda.domaine.Reservation;
import fr.dentaflow.commun.ConflitMetierException;
import fr.dentaflow.commun.PatientId;
import fr.dentaflow.commun.PraticienId;
import fr.dentaflow.commun.RegleMetierException;
import fr.dentaflow.commun.RessourceIntrouvableException;
import fr.dentaflow.commun.Temps;
import fr.dentaflow.identite.UtilisateurConnecte;
import fr.dentaflow.patients.RepertoirePatients;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Prise, déplacement, annulation et suivi des rendez-vous.
 *
 * <p>Le contrôle du rôle est fait à l'entrée de l'API. Le chevauchement est contrôlé par PostgreSQL à
 * l'écriture, forcée dans la transaction pour traduire la violation en erreur métier. Chaque
 * modification est journalisée dans la même transaction et publie son événement, remis aux autres
 * modules après validation.
 */
@Service
@Transactional
public class ServiceRendezVous {

    /** Durée maximale d'une période consultée : une semaine. */
    public static final int DUREE_MAXIMALE_PERIODE_JOURS = 7;

    private final RendezVousRepository rendezVous;
    private final ServiceRessourcesCabinet ressources;
    private final RepertoirePatients repertoire;
    private final HorairesCabinet horaires;
    private final AuditAgenda audit;
    private final ApplicationEventPublisher evenements;
    private final Clock horloge;

    ServiceRendezVous(
            RendezVousRepository rendezVous,
            ServiceRessourcesCabinet ressources,
            RepertoirePatients repertoire,
            HorairesCabinet horaires,
            AuditAgenda audit,
            ApplicationEventPublisher evenements,
            Clock horloge) {
        this.rendezVous = rendezVous;
        this.ressources = ressources;
        this.repertoire = repertoire;
        this.horaires = horaires;
        this.audit = audit;
        this.evenements = evenements;
        this.horloge = horloge;
    }

    /** Rendez-vous qui commencent le jour donné, pour tous les praticiens ou pour un seul. */
    @Transactional(readOnly = true)
    public PeriodeAgenda jour(LocalDate jour, Optional<UUID> praticienId, UtilisateurConnecte auteur) {
        return periode(jour, jour, praticienId, auteur);
    }

    /**
     * Rendez-vous qui commencent entre deux jours inclus, par exemple une semaine, en une seule
     * lecture journalisée.
     *
     * @throws RegleMetierException si la période est inversée ou dépasse {@value
     *     #DUREE_MAXIMALE_PERIODE_JOURS} jours
     */
    @Transactional(readOnly = true)
    public PeriodeAgenda periode(LocalDate du, LocalDate au, Optional<UUID> praticienId, UtilisateurConnecte auteur) {
        if (au.isBefore(du) || ChronoUnit.DAYS.between(du, au) >= DUREE_MAXIMALE_PERIODE_JOURS) {
            throw new RegleMetierException(
                    "AGENDA_PERIODE_INVALIDE",
                    "La période consultée va de 1 à " + DUREE_MAXIMALE_PERIODE_JOURS + " jours.");
        }
        Instant debut = du.atStartOfDay(Temps.FUSEAU_METIER).toInstant();
        Instant fin = au.plusDays(1).atStartOfDay(Temps.FUSEAU_METIER).toInstant();
        List<RendezVous> liste = rendezVous.commencantEntre(debut, fin).stream()
                .filter(rdv -> praticienId
                        .map(id -> id.equals(rdv.praticienId().valeur()))
                        .orElse(true))
                .toList();
        PeriodeAgenda resultat = new PeriodeAgenda(
                du,
                au,
                liste,
                repertoire.resumes(
                        liste.stream().map(RendezVous::patientId).distinct().toList()));
        audit.agendaConsulte(auteur);
        return resultat;
    }

    /** Tous les rendez-vous d'un patient, du plus récent au plus ancien. */
    @Transactional(readOnly = true)
    public List<RendezVous> duPatient(PatientId patientId, UtilisateurConnecte auteur) {
        if (repertoire.resume(patientId).isEmpty()) {
            throw new RessourceIntrouvableException("PATIENTS_INTROUVABLE", "Ce patient n'existe pas.");
        }
        List<RendezVous> liste = rendezVous.findByPatientIdOrderByDebutDesc(patientId.valeur());
        audit.rendezVousDuPatientConsultes(auteur, patientId.valeur());
        return liste;
    }

    /**
     * Pose un rendez-vous PLANIFIE pour un patient actif, avec un praticien et un fauteuil actifs.
     *
     * @throws ConflitMetierException si le créneau est déjà occupé par le praticien, le fauteuil ou le
     *     patient
     */
    public RendezVous planifier(Reservation reservation, UtilisateurConnecte auteur) {
        repertoire.verifierActif(reservation.patientId());
        verifierRessources(reservation);
        Instant maintenant = horloge.instant();
        RendezVous rdv = RendezVous.planifier(reservation, auteurDe(auteur), maintenant);
        horaires.verifier(reservation.creneau());
        RendezVous enregistre = Contraintes.ecrire(() -> rendezVous.saveAndFlush(rdv));
        audit.rendezVous(
                "RENDEZ_VOUS_PLANIFIE",
                auteur,
                enregistre.id(),
                enregistre.patientId().valeur());
        evenements.publishEvent(new RendezVousPlanifie(
                enregistre.rendezVousId(),
                enregistre.patientId(),
                enregistre.praticienId(),
                enregistre.debut(),
                enregistre.fin()));
        return enregistre;
    }

    /**
     * Change le créneau, le praticien, le fauteuil ou le motif d'un rendez-vous PLANIFIE.
     *
     * @throws ConflitMetierException si le nouveau créneau est occupé ou si la version est périmée
     */
    public RendezVous deplacer(
            UUID id,
            PraticienId praticienId,
            UUID fauteuilId,
            Creneau creneau,
            MotifRendezVous motif,
            long versionLue,
            UtilisateurConnecte auteur) {
        RendezVous rdv = trouver(id);
        Reservation reservation = new Reservation(rdv.patientId(), praticienId, fauteuilId, creneau, motif);
        repertoire.verifierActif(rdv.patientId());
        verifierRessources(reservation);
        Instant ancienDebut = rdv.debut();
        rdv.deplacer(reservation, versionLue, horloge.instant());
        horaires.verifier(creneau);
        Contraintes.ecrire(() -> {
            rendezVous.flush();
            return rdv;
        });
        audit.rendezVous("RENDEZ_VOUS_DEPLACE", auteur, id, rdv.patientId().valeur());
        evenements.publishEvent(new RendezVousDeplace(
                rdv.rendezVousId(), rdv.patientId(), rdv.praticienId(), ancienDebut, rdv.debut(), rdv.fin()));
        return rdv;
    }

    /** PLANIFIE vers ANNULE. Le créneau est libéré. */
    public RendezVous annuler(UUID id, CauseAnnulation cause, long versionLue, UtilisateurConnecte auteur) {
        RendezVous rdv = trouver(id);
        rdv.annuler(cause, auteurDe(auteur), versionLue, horloge.instant());
        audit.rendezVous("RENDEZ_VOUS_ANNULE", auteur, id, rdv.patientId().valeur());
        evenements.publishEvent(new RendezVousAnnule(rdv.rendezVousId(), rdv.patientId()));
        return rdv;
    }

    /** PLANIFIE vers ARRIVE. */
    public RendezVous marquerArrive(UUID id, long versionLue, UtilisateurConnecte auteur) {
        RendezVous rdv = trouver(id);
        rdv.marquerArrive(versionLue, horloge.instant());
        audit.rendezVous("RENDEZ_VOUS_ARRIVE", auteur, id, rdv.patientId().valeur());
        return rdv;
    }

    /** PLANIFIE vers ABSENT. Le créneau est libéré. */
    public RendezVous marquerAbsent(UUID id, long versionLue, UtilisateurConnecte auteur) {
        RendezVous rdv = trouver(id);
        rdv.marquerAbsent(versionLue, horloge.instant());
        audit.rendezVous("RENDEZ_VOUS_ABSENT", auteur, id, rdv.patientId().valeur());
        return rdv;
    }

    /** ARRIVE vers EN_COURS. */
    public RendezVous commencer(UUID id, long versionLue, UtilisateurConnecte auteur) {
        RendezVous rdv = trouver(id);
        rdv.commencer(versionLue, horloge.instant());
        audit.rendezVous("RENDEZ_VOUS_COMMENCE", auteur, id, rdv.patientId().valeur());
        return rdv;
    }

    /** EN_COURS vers TERMINE. Publie {@link RendezVousTermine}, qui déclenchera la facture. */
    public RendezVous terminer(UUID id, long versionLue, UtilisateurConnecte auteur) {
        RendezVous rdv = trouver(id);
        rdv.terminer(versionLue, horloge.instant());
        audit.rendezVous("RENDEZ_VOUS_TERMINE", auteur, id, rdv.patientId().valeur());
        evenements.publishEvent(
                new RendezVousTermine(rdv.rendezVousId(), rdv.patientId(), rdv.praticienId(), rdv.termineLe()));
        return rdv;
    }

    private void verifierRessources(Reservation reservation) {
        if (!ressources.praticien(reservation.praticienId().valeur()).actif()) {
            throw new ConflitMetierException(
                    "AGENDA_PRATICIEN_INACTIF", "Ce praticien est désactivé. Il ne reçoit plus de rendez-vous.");
        }
        if (!ressources.fauteuil(reservation.fauteuilId()).actif()) {
            throw new ConflitMetierException(
                    "AGENDA_FAUTEUIL_INACTIF", "Ce fauteuil est désactivé. Il ne reçoit plus de rendez-vous.");
        }
    }

    private RendezVous trouver(UUID id) {
        return rendezVous
                .findById(id)
                .orElseThrow(() -> new RessourceIntrouvableException(
                        "AGENDA_RENDEZ_VOUS_INTROUVABLE", "Ce rendez-vous n'existe pas."));
    }

    private static Auteur auteurDe(UtilisateurConnecte utilisateur) {
        return new Auteur(utilisateur.id(), utilisateur.nomAffiche());
    }
}
