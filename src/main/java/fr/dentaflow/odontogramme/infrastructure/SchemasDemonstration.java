package fr.dentaflow.odontogramme.infrastructure;

import fr.dentaflow.audit.EvenementAudit;
import fr.dentaflow.audit.JournalAudit;
import fr.dentaflow.commun.Temps;
import fr.dentaflow.identite.AnnuaireComptes;
import fr.dentaflow.identite.FicheCompte;
import fr.dentaflow.identite.Role;
import fr.dentaflow.odontogramme.domaine.Auteur;
import fr.dentaflow.odontogramme.domaine.Constat;
import fr.dentaflow.odontogramme.domaine.ConstatRepository;
import fr.dentaflow.odontogramme.domaine.NumeroDent;
import fr.dentaflow.patients.RepertoirePatients;
import fr.dentaflow.patients.ResumePatient;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Crée des constats fictifs pour les premiers patients de démonstration, si aucun constat n'existe
 * encore. Ils sont saisis au nom des comptes dentiste et assistant de démonstration. Aucun acte n'est
 * créé : un acte n'existe que pendant un rendez-vous EN_COURS. Actif seulement si {@code
 * dentaflow.demo.actif} vaut {@code true}.
 */
@Component
@ConditionalOnBooleanProperty("dentaflow.demo.actif")
class SchemasDemonstration {

    static final int NOMBRE_PATIENTS = 40;

    private static final Logger LOG = LoggerFactory.getLogger(SchemasDemonstration.class);

    private final ConstatRepository constats;
    private final RepertoirePatients repertoire;
    private final AnnuaireComptes annuaire;
    private final JournalAudit journal;
    private final Clock horloge;

    SchemasDemonstration(
            ConstatRepository constats,
            RepertoirePatients repertoire,
            AnnuaireComptes annuaire,
            JournalAudit journal,
            Clock horloge) {
        this.constats = constats;
        this.repertoire = repertoire;
        this.annuaire = annuaire;
        this.journal = journal;
        this.horloge = horloge;
    }

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void creerSiVide() {
        if (constats.count() > 0) {
            return;
        }
        Optional<Auteur> dentiste = auteur(Role.DENTISTE);
        Optional<Auteur> assistant = auteur(Role.ASSISTANT);
        List<ResumePatient> patients = repertoire.premiersActifs(NOMBRE_PATIENTS);
        if (dentiste.isEmpty() || assistant.isEmpty() || patients.isEmpty()) {
            LOG.info("Schémas dentaires de démonstration non créés : comptes ou patients absents.");
            return;
        }
        Instant maintenant = horloge.instant();
        LocalDate aujourdhui = LocalDate.ofInstant(maintenant, Temps.FUSEAU_METIER);
        int crees = 0;
        for (int rang = 0; rang < patients.size(); rang++) {
            ResumePatient patient = patients.get(rang);
            for (GenerateurSchemasDemonstration.ConstatGenere genere :
                    GenerateurSchemasDemonstration.generer(rang, patient.dateNaissance(), aujourdhui)) {
                constats.save(Constat.saisir(
                        patient.id().valeur(),
                        new NumeroDent(genere.numeroDent()),
                        genere.etat(),
                        null,
                        genere.aValider() ? assistant.get() : dentiste.get(),
                        !genere.aValider(),
                        maintenant));
                crees++;
            }
        }
        journal.enregistrerDansLaTransaction(EvenementAudit.succes("SCHEMAS_DEMONSTRATION_CREES"));
        LOG.info("Schémas dentaires de démonstration créés : {} constats fictifs", crees);
    }

    private Optional<Auteur> auteur(Role role) {
        return annuaire.comptesActifs(role).stream()
                .findFirst()
                .map((FicheCompte compte) -> new Auteur(compte.id(), compte.nomAffiche()));
    }
}
