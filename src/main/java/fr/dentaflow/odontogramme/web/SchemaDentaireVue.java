package fr.dentaflow.odontogramme.web;

import fr.dentaflow.agenda.SeanceDeSoin;
import fr.dentaflow.identite.UtilisateurConnecte;
import fr.dentaflow.odontogramme.application.SchemaDentaire;
import fr.dentaflow.odontogramme.domaine.EtatDentaire;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Schéma dentaire d'un patient, lu en une seule consultation journalisée.
 *
 * @param patient identité courte, pour l'en-tête de l'écran
 * @param archive vrai si le dossier est archivé : tout est en lecture seule
 * @param dents état courant des dents qui ont au moins un constat validé, par numéro croissant
 * @param seanceEnCours rendez-vous EN_COURS du patient, absent s'il n'y en a pas
 */
record SchemaDentaireVue(
        PatientVue patient,
        boolean archive,
        List<EtatDentVue> dents,
        List<ConstatVue> constats,
        List<ActeVue> actes,
        SeanceVue seanceEnCours) {

    record PatientVue(String nom, String prenom, LocalDate dateNaissance) {}

    record EtatDentVue(int numero, EtatDentaire etat) {}

    /**
     * @param praticienConnecte vrai si l'utilisateur connecté est le praticien du rendez-vous, seul
     *     autorisé à y enregistrer des actes
     */
    record SeanceVue(UUID rendezVousId, String nomPraticien, Instant debut, boolean praticienConnecte) {

        static SeanceVue de(SeanceDeSoin seance, UtilisateurConnecte lecteur) {
            return new SeanceVue(
                    seance.rendezVousId().valeur(),
                    seance.nomPraticien(),
                    seance.debut(),
                    seance.comptePraticien().equals(lecteur.id()));
        }
    }

    static SchemaDentaireVue de(SchemaDentaire schema, UtilisateurConnecte lecteur) {
        Set<UUID> annules = schema.actesAnnules();
        return new SchemaDentaireVue(
                new PatientVue(
                        schema.patient().nom(),
                        schema.patient().prenom(),
                        schema.patient().dateNaissance()),
                schema.archive(),
                schema.etats().entrySet().stream()
                        .map(etat -> new EtatDentVue(etat.getKey(), etat.getValue()))
                        .toList(),
                schema.constats().stream().map(ConstatVue::de).toList(),
                schema.actes().stream()
                        .map(acte -> ActeVue.de(acte, annules.contains(acte.id())))
                        .toList(),
                schema.seanceEnCours()
                        .map(seance -> SeanceVue.de(seance, lecteur))
                        .orElse(null));
    }
}
