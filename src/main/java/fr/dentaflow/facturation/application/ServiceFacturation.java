package fr.dentaflow.facturation.application;

import fr.dentaflow.agenda.RendezVousTermine;
import fr.dentaflow.agenda.SeanceDeSoin;
import fr.dentaflow.agenda.SeancesDeSoin;
import fr.dentaflow.commun.ConflitMetierException;
import fr.dentaflow.commun.Montant;
import fr.dentaflow.commun.PatientId;
import fr.dentaflow.commun.RegleMetierException;
import fr.dentaflow.commun.RendezVousId;
import fr.dentaflow.commun.RessourceIntrouvableException;
import fr.dentaflow.commun.Temps;
import fr.dentaflow.facturation.domaine.ActeAFacturer;
import fr.dentaflow.facturation.domaine.Auteur;
import fr.dentaflow.facturation.domaine.Avoir;
import fr.dentaflow.facturation.domaine.AvoirRepository;
import fr.dentaflow.facturation.domaine.CompteurNumerotation;
import fr.dentaflow.facturation.domaine.Facture;
import fr.dentaflow.facturation.domaine.FactureRepository;
import fr.dentaflow.facturation.domaine.ModePaiement;
import fr.dentaflow.facturation.domaine.Normalisation;
import fr.dentaflow.facturation.domaine.Paiement;
import fr.dentaflow.facturation.domaine.PaiementRepository;
import fr.dentaflow.facturation.domaine.Reglement;
import fr.dentaflow.facturation.domaine.TypeNumero;
import fr.dentaflow.identite.UtilisateurConnecte;
import fr.dentaflow.odontogramme.ActeAjouteApresSeance;
import fr.dentaflow.odontogramme.ActeFacturable;
import fr.dentaflow.odontogramme.ActesRealises;
import fr.dentaflow.patients.RepertoirePatients;
import fr.dentaflow.patients.ResumePatient;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Factures : émission à la fin d'un rendez-vous, consultation, paiements partiels idempotents et
 * avoirs (ADR-0006, ADR-0007, ADR-0020), factures complémentaires des actes oubliés (ADR-0021).
 * Chaque lecture et chaque écriture est journalisée.
 *
 * <p>Un paiement ou un avoir verrouille la facture avant de lire le reste dû : deux règlements
 * simultanés ne peuvent pas le dépasser ensemble.
 */
@Service
@Transactional
public class ServiceFacturation {

    private static final Logger LOG = LoggerFactory.getLogger(ServiceFacturation.class);

    private final FactureRepository factures;
    private final PaiementRepository paiements;
    private final AvoirRepository avoirs;
    private final CompteurNumerotation compteur;
    private final ActesRealises actesRealises;
    private final SeancesDeSoin seances;
    private final RepertoirePatients patients;
    private final ProprietesFacturation proprietes;
    private final AuditFacturation audit;
    private final Clock horloge;

    @SuppressWarnings("java:S107") // Dépendances d'un service d'application, toutes injectées.
    ServiceFacturation(
            FactureRepository factures,
            PaiementRepository paiements,
            AvoirRepository avoirs,
            CompteurNumerotation compteur,
            ActesRealises actesRealises,
            SeancesDeSoin seances,
            RepertoirePatients patients,
            ProprietesFacturation proprietes,
            AuditFacturation audit,
            Clock horloge) {
        this.factures = factures;
        this.paiements = paiements;
        this.avoirs = avoirs;
        this.compteur = compteur;
        this.actesRealises = actesRealises;
        this.seances = seances;
        this.patients = patients;
        this.proprietes = proprietes;
        this.audit = audit;
        this.horloge = horloge;
    }

    /**
     * Émet la facture du rendez-vous terminé à partir de ses actes. Sans effet si ses actes sont déjà
     * facturés (rejeu de l'événement) ou si aucun acte n'a été enregistré : pas d'acte, pas de facture.
     *
     * @return la facture émise, vide si aucune facture n'a été créée par cet appel
     */
    public Optional<Facture> emettre(RendezVousTermine evenement) {
        return facturerActesRestants(evenement.rendezVousId(), evenement.patientId());
    }

    /**
     * Facture un acte oublié, ajouté après la fin du rendez-vous : facture complémentaire si la
     * facture initiale existe, facture initiale sinon. Sans effet si l'acte est déjà facturé (ADR-0021).
     *
     * @return la facture émise, vide si aucune facture n'a été créée par cet appel
     */
    public Optional<Facture> emettreComplement(ActeAjouteApresSeance evenement) {
        return facturerActesRestants(evenement.rendezVousId(), evenement.patientId());
    }

    /**
     * Facture les actes du rendez-vous qui ne figurent encore sur aucune facture. Les émissions d'un
     * même rendez-vous sont sérialisées par un verrou : un acte n'est jamais facturé deux fois, et
     * aucun acte n'est oublié quand la fin du rendez-vous et un ajout arrivent ensemble.
     */
    private Optional<Facture> facturerActesRestants(RendezVousId rendezVousId, PatientId patientId) {
        UUID rendezVous = rendezVousId.valeur();
        factures.verrouillerEmission(rendezVous);
        Set<UUID> dejaFactures = factures.actesFactures(rendezVous);
        List<ActeFacturable> actes = actesRealises.facturables(rendezVousId).stream()
                .filter(acte -> !dejaFactures.contains(acte.acteRealiseId()))
                .toList();
        if (actes.isEmpty()) {
            LOG.info("Rendez-vous {} : aucun acte à facturer, événement sans effet", rendezVous);
            return Optional.empty();
        }
        List<ActeAFacturer> aFacturer =
                actes.stream().map(ServiceFacturation::aFacturer).toList();
        Instant maintenant = horloge.instant();
        Optional<Facture> initiale = factures.findByRendezVousIdAndFactureOrigineIdIsNull(rendezVous);
        String numero = compteur.suivant(TypeNumero.FACTURE, annee(maintenant));
        Facture facture = factures.saveAndFlush(
                initiale.isPresent()
                        ? Facture.emettreComplement(
                                numero, initiale.get(), aFacturer, proprietes.tauxPriseEnCharge(), maintenant)
                        : Facture.emettre(
                                numero,
                                seance(rendezVousId, patientId),
                                aFacturer,
                                proprietes.tauxPriseEnCharge(),
                                maintenant));
        audit.emission(facture.id(), facture.patientId(), facture.estComplementaire());
        LOG.info("Facture {} émise pour le rendez-vous {}", facture.numero(), rendezVous);
        return Optional.of(facture);
    }

    private Facture.Seance seance(RendezVousId rendezVousId, PatientId patientId) {
        ResumePatient patient = patients.resume(patientId)
                .orElseThrow(() -> new IllegalStateException("Patient absent pour le rendez-vous " + rendezVousId));
        SeanceDeSoin seance = seances.lire(rendezVousId)
                .orElseThrow(() -> new IllegalStateException("Rendez-vous absent : " + rendezVousId));
        return new Facture.Seance(
                rendezVousId.valeur(),
                patient.id().valeur(),
                patient.nom(),
                patient.prenom(),
                seance.praticienId().valeur(),
                seance.nomPraticien(),
                LocalDate.ofInstant(seance.debut(), Temps.FUSEAU_METIER));
    }

    /**
     * Factures de la plus récente à la plus ancienne.
     *
     * @param recherche début du nom ou du prénom du patient, ou début du numéro, facultatif
     * @param aRegler vrai pour ne garder que les factures qui ont un reste dû
     */
    @Transactional(readOnly = true)
    public Page<FactureResumee> rechercher(
            String recherche, boolean aRegler, int page, int taille, UtilisateurConnecte auteur) {
        String terme = recherche == null ? "" : recherche.strip();
        String prefixe = sansJoker(Normalisation.normaliser(terme)) + "%";
        String numero = sansJoker(terme.toUpperCase(Locale.ROOT)) + "%";
        Page<Facture> resultat = factures.rechercher(prefixe, numero, aRegler, PageRequest.of(page, taille));
        Map<UUID, Reglement> reglements = reglements(resultat.getContent());
        audit.recherche(auteur);
        return resultat.map(facture -> new FactureResumee(facture, reglements.get(facture.id())));
    }

    /** Factures d'un patient, de la plus récente à la plus ancienne. */
    @Transactional(readOnly = true)
    public List<FactureResumee> duPatient(UUID patientId, UtilisateurConnecte auteur) {
        if (patients.resume(new PatientId(patientId)).isEmpty()) {
            throw new RessourceIntrouvableException("PATIENTS_INTROUVABLE", "Ce patient n'existe pas.");
        }
        List<Facture> trouvees = factures.findByPatientIdOrderByEmiseLeDescIdDesc(patientId);
        Map<UUID, Reglement> reglements = reglements(trouvees);
        audit.lecture("FACTURES_PATIENT_CONSULTEES", auteur, AuditFacturation.RESSOURCE_PATIENT, patientId, patientId);
        return trouvees.stream()
                .map(facture -> new FactureResumee(facture, reglements.get(facture.id())))
                .toList();
    }

    /** Facture initiale d'un rendez-vous, vide si elle n'est pas (encore) émise. */
    @Transactional(readOnly = true)
    public Optional<FactureResumee> duRendezVous(UUID rendezVousId, UtilisateurConnecte auteur) {
        Optional<Facture> trouvee = factures.findByRendezVousIdAndFactureOrigineIdIsNull(rendezVousId);
        trouvee.ifPresent(facture -> audit.lecture(
                "FACTURE_CONSULTEE", auteur, AuditFacturation.RESSOURCE_FACTURE, facture.id(), facture.patientId()));
        return trouvee.map(facture ->
                new FactureResumee(facture, reglements(List.of(facture)).get(facture.id())));
    }

    @Transactional(readOnly = true)
    public FactureDetaillee consulter(UUID factureId, UtilisateurConnecte auteur) {
        Facture facture = factures.findById(factureId).orElseThrow(ServiceFacturation::introuvable);
        FactureDetaillee detail = detail(facture);
        audit.lecture("FACTURE_CONSULTEE", auteur, AuditFacturation.RESSOURCE_FACTURE, factureId, facture.patientId());
        return detail;
    }

    /**
     * Enregistre un paiement, au plus égal au reste dû. Une clé d'idempotence déjà connue pour la même
     * demande renvoie le premier paiement sans en créer un second.
     */
    public Encaissement encaisser(
            UUID factureId, Montant montant, ModePaiement mode, String cle, UtilisateurConnecte auteur) {
        Paiement.verifierCle(cle);
        Facture facture = factures.verrouiller(factureId).orElseThrow(ServiceFacturation::introuvable);
        Optional<Paiement> existant = paiements.findByCleIdempotence(cle);
        if (existant.isPresent()) {
            return rejouer(existant.get(), facture, montant, mode, auteur);
        }
        Reglement reglement = detail(facture).reglement();
        verifierReglement(reglement, montant, "FACTURATION_PAIEMENT_SUPERIEUR_AU_RESTE_DU", "Le paiement");
        Paiement paiement;
        try {
            paiement = paiements.saveAndFlush(
                    Paiement.recevoir(factureId, montant, mode, cle, auteur(auteur), horloge.instant()));
        } catch (DataIntegrityViolationException erreur) {
            throw cleDejaUtilisee();
        }
        audit.modification(
                "PAIEMENT_ENREGISTRE", auteur, AuditFacturation.RESSOURCE_PAIEMENT, paiement.id(), facture.patientId());
        return new Encaissement(detail(facture), paiement, false);
    }

    /** Émet un avoir, au plus égal au reste dû, avec un motif, et renvoie la facture à jour. */
    public FactureDetaillee emettreAvoir(UUID factureId, Montant montant, String motif, UtilisateurConnecte auteur) {
        String motifVerifie = Avoir.motif(motif);
        Facture facture = factures.verrouiller(factureId).orElseThrow(ServiceFacturation::introuvable);
        Reglement reglement = detail(facture).reglement();
        verifierReglement(reglement, montant, "FACTURATION_AVOIR_SUPERIEUR_AU_RESTE_DU", "L'avoir");
        Instant maintenant = horloge.instant();
        String numero = compteur.suivant(TypeNumero.AVOIR, annee(maintenant));
        Avoir avoir = avoirs.saveAndFlush(
                Avoir.emettre(numero, factureId, montant, motifVerifie, auteur(auteur), maintenant));
        audit.modification("AVOIR_EMIS", auteur, AuditFacturation.RESSOURCE_AVOIR, avoir.id(), facture.patientId());
        return detail(facture);
    }

    private Encaissement rejouer(
            Paiement existant, Facture facture, Montant montant, ModePaiement mode, UtilisateurConnecte auteur) {
        if (!existant.correspondA(facture.id(), montant, mode)) {
            throw cleDejaUtilisee();
        }
        audit.lecture(
                "PAIEMENT_REJOUE", auteur, AuditFacturation.RESSOURCE_PAIEMENT, existant.id(), facture.patientId());
        return new Encaissement(detail(facture), existant, true);
    }

    private static void verifierReglement(Reglement reglement, Montant montant, String codeDepassement, String nature) {
        if (reglement.resteDu().estNul()) {
            throw new ConflitMetierException("FACTURATION_FACTURE_SOLDEE", "Cette facture est soldée.");
        }
        if (montant.estNegatif() || montant.estNul()) {
            throw new RegleMetierException("FACTURATION_MONTANT_INVALIDE", "Le montant doit être positif.");
        }
        if (montant.depasse(reglement.resteDu())) {
            throw new RegleMetierException(
                    codeDepassement,
                    nature + " dépasse le reste dû de " + reglement.resteDu().valeur() + " €.");
        }
    }

    private FactureDetaillee detail(Facture facture) {
        List<Paiement> recus = paiements.findByFactureIdOrderByRecuLeAscIdAsc(facture.id());
        List<Avoir> emis = avoirs.findByFactureIdOrderByEmisLeAscIdAsc(facture.id());
        Reglement reglement = facture.reglement(
                somme(recus.stream().map(Paiement::montant).toList()),
                somme(emis.stream().map(Avoir::montant).toList()));
        Optional<Facture> origine =
                facture.estComplementaire() ? factures.findById(facture.factureOrigineId()) : Optional.empty();
        List<Facture> complements = facture.estComplementaire()
                ? List.of()
                : factures.findByFactureOrigineIdOrderByEmiseLeAscIdAsc(facture.id());
        return new FactureDetaillee(
                facture,
                List.copyOf(facture.lignes()),
                recus,
                emis,
                reglement,
                origine.map(FactureDetaillee.Reference::de).orElse(null),
                complements.stream().map(FactureDetaillee.Reference::de).toList());
    }

    /** Situations de règlement de plusieurs factures, en deux lectures. */
    private Map<UUID, Reglement> reglements(List<Facture> liste) {
        List<UUID> ids = liste.stream().map(Facture::id).toList();
        Map<UUID, Montant> payes = paiements.findByFactureIdIn(ids).stream()
                .collect(Collectors.groupingBy(Paiement::factureId, sommeDes(Paiement::montant)));
        Map<UUID, Montant> credites = avoirs.findByFactureIdIn(ids).stream()
                .collect(Collectors.groupingBy(Avoir::factureId, sommeDes(Avoir::montant)));
        return liste.stream()
                .collect(Collectors.toMap(
                        Facture::id,
                        facture -> facture.reglement(
                                payes.getOrDefault(facture.id(), Montant.ZERO),
                                credites.getOrDefault(facture.id(), Montant.ZERO))));
    }

    private static <T> java.util.stream.Collector<T, ?, Montant> sommeDes(Function<T, Montant> montant) {
        return Collectors.reducing(Montant.ZERO, montant, Montant::plus);
    }

    private static Montant somme(List<Montant> montants) {
        return montants.stream().reduce(Montant.ZERO, Montant::plus);
    }

    private static ActeAFacturer aFacturer(ActeFacturable acte) {
        return new ActeAFacturer(
                acte.acteRealiseId(),
                acte.code(),
                acte.libelle(),
                acte.numeroDent(),
                acte.dateActe(),
                acte.montant(),
                acte.baseRemboursement());
    }

    private static int annee(Instant instant) {
        return LocalDate.ofInstant(instant, Temps.FUSEAU_METIER).getYear();
    }

    /** Retire les jokers de {@code like} : une saisie n'est lue que comme du texte. */
    private static String sansJoker(String texte) {
        return texte.replace("%", "").replace("_", "").replace("\\", "");
    }

    private static Auteur auteur(UtilisateurConnecte utilisateur) {
        return new Auteur(utilisateur.id(), utilisateur.nomAffiche());
    }

    private static RessourceIntrouvableException introuvable() {
        return new RessourceIntrouvableException("FACTURATION_FACTURE_INTROUVABLE", "Cette facture n'existe pas.");
    }

    private static ConflitMetierException cleDejaUtilisee() {
        return new ConflitMetierException(
                "FACTURATION_CLE_IDEMPOTENCE_REUTILISEE",
                "Cette clé d'idempotence a déjà servi pour un autre paiement.");
    }
}
