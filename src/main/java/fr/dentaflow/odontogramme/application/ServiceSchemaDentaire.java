package fr.dentaflow.odontogramme.application;

import fr.dentaflow.agenda.SeanceDeSoin;
import fr.dentaflow.agenda.SeancesDeSoin;
import fr.dentaflow.catalogue.CatalogueActes;
import fr.dentaflow.catalogue.TarifEnVigueur;
import fr.dentaflow.commun.ConflitMetierException;
import fr.dentaflow.commun.PatientId;
import fr.dentaflow.commun.RegleMetierException;
import fr.dentaflow.commun.RendezVousId;
import fr.dentaflow.commun.RessourceIntrouvableException;
import fr.dentaflow.commun.Temps;
import fr.dentaflow.identite.Role;
import fr.dentaflow.identite.UtilisateurConnecte;
import fr.dentaflow.odontogramme.domaine.ActeRealise;
import fr.dentaflow.odontogramme.domaine.ActeRealiseRepository;
import fr.dentaflow.odontogramme.domaine.Auteur;
import fr.dentaflow.odontogramme.domaine.Constat;
import fr.dentaflow.odontogramme.domaine.ConstatRepository;
import fr.dentaflow.odontogramme.domaine.EtatDentaire;
import fr.dentaflow.odontogramme.domaine.Faces;
import fr.dentaflow.odontogramme.domaine.NumeroDent;
import fr.dentaflow.patients.RepertoirePatients;
import fr.dentaflow.patients.ResumePatient;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Schéma dentaire : constats d'état des dents et actes réalisés à tarif figé. Chaque lecture et
 * chaque écriture est journalisée. Un dossier archivé refuse toute écriture.
 *
 * <p>Un acte ne s'enregistre, et ne s'annule, que pendant un rendez-vous EN_COURS du patient, par le
 * praticien de ce rendez-vous. Le rendez-vous est verrouillé en partage le temps de l'écriture : il
 * ne peut pas passer à TERMINE entre la vérification et la validation (ADR-0019).
 */
@Service
@Transactional
public class ServiceSchemaDentaire {

    private final ConstatRepository constats;
    private final ActeRealiseRepository actes;
    private final RepertoirePatients patients;
    private final SeancesDeSoin seances;
    private final CatalogueActes catalogue;
    private final AuditOdontogramme audit;
    private final Clock horloge;

    ServiceSchemaDentaire(
            ConstatRepository constats,
            ActeRealiseRepository actes,
            RepertoirePatients patients,
            SeancesDeSoin seances,
            CatalogueActes catalogue,
            AuditOdontogramme audit,
            Clock horloge) {
        this.constats = constats;
        this.actes = actes;
        this.patients = patients;
        this.seances = seances;
        this.catalogue = catalogue;
        this.audit = audit;
        this.horloge = horloge;
    }

    @Transactional(readOnly = true)
    public SchemaDentaire consulter(UUID patientId, UtilisateurConnecte auteur) {
        ResumePatient patient = patients.resume(new PatientId(patientId))
                .orElseThrow(
                        () -> new RessourceIntrouvableException("PATIENTS_INTROUVABLE", "Ce patient n'existe pas."));
        SchemaDentaire schema = new SchemaDentaire(
                patient,
                constats.findByPatientIdOrderBySaisiLeDescIdDesc(patientId),
                actes.findByPatientIdOrderByEnregistreLeDescIdDesc(patientId),
                seances.enCoursPour(patient.id()));
        audit.lecture(auteur, patientId);
        return schema;
    }

    /** Saisit un constat : validé d'office pour un dentiste, à valider pour un assistant. */
    public Constat saisirConstat(
            UUID patientId, int numeroDent, EtatDentaire etat, String commentaire, UtilisateurConnecte auteur) {
        patients.verifierActif(new PatientId(patientId));
        Constat constat = constats.save(Constat.saisir(
                patientId,
                new NumeroDent(numeroDent),
                etat,
                commentaire,
                auteur(auteur),
                auteur.role() == Role.DENTISTE,
                horloge.instant()));
        audit.modification("CONSTAT_SAISI", auteur, AuditOdontogramme.RESSOURCE_CONSTAT, constat.id(), patientId);
        return constat;
    }

    public Constat validerConstat(UUID patientId, UUID constatId, UtilisateurConnecte dentiste) {
        patients.verifierActif(new PatientId(patientId));
        Constat constat = trouverConstat(patientId, constatId);
        constat.valider(auteur(dentiste), horloge.instant());
        audit.modification("CONSTAT_VALIDE", dentiste, AuditOdontogramme.RESSOURCE_CONSTAT, constatId, patientId);
        return constat;
    }

    public Constat rejeterConstat(UUID patientId, UUID constatId, String motif, UtilisateurConnecte dentiste) {
        patients.verifierActif(new PatientId(patientId));
        Constat constat = trouverConstat(patientId, constatId);
        constat.rejeter(auteur(dentiste), motif, horloge.instant());
        audit.modification("CONSTAT_REJETE", dentiste, AuditOdontogramme.RESSOURCE_CONSTAT, constatId, patientId);
        return constat;
    }

    /**
     * Enregistre un acte réalisé pendant le rendez-vous EN_COURS, au tarif du catalogue du jour.
     *
     * @param numeroDent dent en notation FDI, absente pour un acte qui ne porte pas sur une dent
     * @param faces faces concernées, facultatives
     */
    public ActeRealise enregistrerActe(
            UUID patientId,
            UUID rendezVousId,
            String code,
            Integer numeroDent,
            List<String> faces,
            UtilisateurConnecte dentiste) {
        patients.verifierActif(new PatientId(patientId));
        SeanceDeSoin seance = seanceOuverte(patientId, rendezVousId, dentiste);
        LocalDate aujourdhui = aujourdhui();
        TarifEnVigueur tarif = catalogue
                .tarifEnVigueur(code, aujourdhui)
                .orElseThrow(() -> new RegleMetierException(
                        "ODONTOGRAMME_ACTE_INCONNU",
                        "Cet acte n'existe pas dans le catalogue, est désactivé ou n'a pas de tarif aujourd'hui."));
        ActeRealise acte = actes.saveAndFlush(ActeRealise.realiser(
                new ActeRealise.Seance(
                        patientId, rendezVousId, seance.praticienId().valeur()),
                new ActeRealise.TarifFige(
                        tarif.code(),
                        tarif.libelle(),
                        tarif.porteSurDent(),
                        tarif.invasif(),
                        tarif.montant(),
                        tarif.baseRemboursement()),
                NumeroDent.ou(numeroDent),
                Faces.normaliser(faces),
                auteur(dentiste),
                aujourdhui,
                horloge.instant()));
        audit.modification("ACTE_ENREGISTRE", dentiste, AuditOdontogramme.RESSOURCE_ACTE, acte.id(), patientId);
        return acte;
    }

    /**
     * Annule un acte par un acte d'annulation, tant que le rendez-vous est EN_COURS. Après TERMINE,
     * l'acte est facturé : une erreur se corrigera par un avoir (F-007).
     */
    public ActeRealise annulerActe(UUID patientId, UUID acteId, String motif, UtilisateurConnecte dentiste) {
        patients.verifierActif(new PatientId(patientId));
        ActeRealise acte = actes.findByIdAndPatientId(acteId, patientId)
                .orElseThrow(() ->
                        new RessourceIntrouvableException("ODONTOGRAMME_ACTE_INTROUVABLE", "Cet acte n'existe pas."));
        seanceOuverte(patientId, acte.rendezVousId(), dentiste);
        if (actes.existsByActeAnnuleId(acteId)) {
            throw dejaAnnule();
        }
        ActeRealise annulation = acte.annuler(auteur(dentiste), motif, aujourdhui(), horloge.instant());
        try {
            actes.saveAndFlush(annulation);
        } catch (DataIntegrityViolationException erreur) {
            throw dejaAnnule();
        }
        audit.modification("ACTE_ANNULE", dentiste, AuditOdontogramme.RESSOURCE_ACTE, acteId, patientId);
        return annulation;
    }

    private SeanceDeSoin seanceOuverte(UUID patientId, UUID rendezVousId, UtilisateurConnecte dentiste) {
        SeanceDeSoin seance = seances.verrouiller(new RendezVousId(rendezVousId))
                .orElseThrow(() -> new RessourceIntrouvableException(
                        "ODONTOGRAMME_RENDEZ_VOUS_INTROUVABLE", "Ce rendez-vous n'existe pas."));
        if (!seance.patientId().valeur().equals(patientId)) {
            throw new RegleMetierException(
                    "ODONTOGRAMME_RENDEZ_VOUS_AUTRE_PATIENT", "Ce rendez-vous concerne un autre patient.");
        }
        if (!seance.enCours()) {
            throw new ConflitMetierException(
                    "ODONTOGRAMME_RENDEZ_VOUS_NON_EN_COURS",
                    "Les actes s'enregistrent et s'annulent pendant le rendez-vous, une fois commencé et avant"
                            + " qu'il soit terminé.");
        }
        if (!seance.comptePraticien().equals(dentiste.id())) {
            throw new RegleMetierException(
                    "ODONTOGRAMME_AUTRE_PRATICIEN", "Seul le praticien du rendez-vous enregistre ses actes.");
        }
        return seance;
    }

    private Constat trouverConstat(UUID patientId, UUID constatId) {
        return constats.findByIdAndPatientId(constatId, patientId)
                .orElseThrow(() -> new RessourceIntrouvableException(
                        "ODONTOGRAMME_CONSTAT_INTROUVABLE", "Ce constat n'existe pas."));
    }

    private static ConflitMetierException dejaAnnule() {
        return new ConflitMetierException("ODONTOGRAMME_ACTE_DEJA_ANNULE", "Cet acte est déjà annulé.");
    }

    private static Auteur auteur(UtilisateurConnecte utilisateur) {
        return new Auteur(utilisateur.id(), utilisateur.nomAffiche());
    }

    private LocalDate aujourdhui() {
        return LocalDate.ofInstant(horloge.instant(), Temps.FUSEAU_METIER);
    }
}
