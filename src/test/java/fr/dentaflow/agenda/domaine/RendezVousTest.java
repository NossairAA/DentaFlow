package fr.dentaflow.agenda.domaine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.dentaflow.commun.ConflitMetierException;
import fr.dentaflow.commun.ErreurMetier;
import fr.dentaflow.commun.PatientId;
import fr.dentaflow.commun.PraticienId;
import fr.dentaflow.commun.RegleMetierException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RendezVousTest {

    private static final Instant MAINTENANT = Instant.parse("2027-03-01T08:00:00Z");
    private static final Creneau CRENEAU = Creneau.de(LocalDateTime.of(2027, 3, 2, 10, 0), 30);
    private static final PatientId PATIENT = PatientId.nouveau();
    private static final PraticienId PRATICIEN = PraticienId.nouveau();
    private static final UUID FAUTEUIL = UUID.randomUUID();
    private static final Auteur SECRETAIRE = new Auteur(UUID.randomUUID(), "Secrétaire fictive");

    private static Reservation reservation(Creneau creneau) {
        return new Reservation(PATIENT, PRATICIEN, FAUTEUIL, creneau, MotifRendezVous.CONSULTATION);
    }

    private static RendezVous planifie() {
        return RendezVous.planifier(reservation(CRENEAU), SECRETAIRE, MAINTENANT);
    }

    private static void refuse(Runnable action, Class<? extends ErreurMetier> type, String code) {
        assertThatThrownBy(action::run)
                .isInstanceOf(type)
                .extracting(erreur -> ((ErreurMetier) erreur).code())
                .isEqualTo(code);
    }

    @Test
    void planifieUnRendezVous() {
        RendezVous rdv = planifie();
        assertThat(rdv.id()).isNotNull();
        assertThat(rdv.rendezVousId().valeur()).isEqualTo(rdv.id());
        assertThat(rdv.statut()).isEqualTo(StatutRendezVous.PLANIFIE);
        assertThat(rdv.patientId()).isEqualTo(PATIENT);
        assertThat(rdv.praticienId()).isEqualTo(PRATICIEN);
        assertThat(rdv.fauteuilId()).isEqualTo(FAUTEUIL);
        assertThat(rdv.creneau()).isEqualTo(CRENEAU);
        assertThat(rdv.debut()).isEqualTo(CRENEAU.debut());
        assertThat(rdv.fin()).isEqualTo(CRENEAU.fin());
        assertThat(rdv.motif()).isEqualTo(MotifRendezVous.CONSULTATION);
        assertThat(rdv.causeAnnulation()).isNull();
        assertThat(rdv.annuleParNom()).isNull();
        assertThat(rdv.termineLe()).isNull();
        assertThat(rdv.version()).isZero();
    }

    @Test
    void refuseUnePriseDansLePasseOuSansMotif() {
        refuse(
                () -> RendezVous.planifier(
                        reservation(CRENEAU), SECRETAIRE, CRENEAU.debut().plusSeconds(60)),
                RegleMetierException.class,
                "AGENDA_DATE_INVALIDE");
        refuse(
                () -> RendezVous.planifier(
                        new Reservation(PATIENT, PRATICIEN, FAUTEUIL, CRENEAU, null), SECRETAIRE, MAINTENANT),
                RegleMetierException.class,
                "AGENDA_MOTIF_INVALIDE");
        assertThatThrownBy(() -> RendezVous.planifier(null, SECRETAIRE, MAINTENANT))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> RendezVous.planifier(reservation(CRENEAU), null, MAINTENANT))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void deplaceUnRendezVousPlanifie() {
        RendezVous rdv = planifie();
        Creneau nouveau = Creneau.de(LocalDateTime.of(2027, 3, 3, 14, 0), 45);
        PraticienId autrePraticien = PraticienId.nouveau();
        UUID autreFauteuil = UUID.randomUUID();

        rdv.deplacer(
                new Reservation(PATIENT, autrePraticien, autreFauteuil, nouveau, MotifRendezVous.SOIN), 0, MAINTENANT);

        assertThat(rdv.creneau()).isEqualTo(nouveau);
        assertThat(rdv.praticienId()).isEqualTo(autrePraticien);
        assertThat(rdv.fauteuilId()).isEqualTo(autreFauteuil);
        assertThat(rdv.motif()).isEqualTo(MotifRendezVous.SOIN);
        assertThat(rdv.statut()).isEqualTo(StatutRendezVous.PLANIFIE);
    }

    @Test
    void refuseUnDeplacementInvalide() {
        RendezVous rdv = planifie();
        refuse(
                () -> rdv.deplacer(reservation(CRENEAU), 3, MAINTENANT),
                ConflitMetierException.class,
                "MODIFICATION_CONCURRENTE");
        refuse(
                () -> rdv.deplacer(
                        new Reservation(PatientId.nouveau(), PRATICIEN, FAUTEUIL, CRENEAU, MotifRendezVous.SOIN),
                        0,
                        MAINTENANT),
                RegleMetierException.class,
                "AGENDA_PATIENT_INCHANGEABLE");
        refuse(
                () -> rdv.deplacer(reservation(CRENEAU), 0, CRENEAU.fin()),
                RegleMetierException.class,
                "AGENDA_DATE_INVALIDE");

        rdv.annuler(CauseAnnulation.PATIENT, SECRETAIRE, 0, MAINTENANT);
        refuse(
                () -> rdv.deplacer(reservation(CRENEAU), 0, MAINTENANT),
                ConflitMetierException.class,
                "AGENDA_TRANSITION_INTERDITE");
    }

    @Test
    void annuleUnRendezVousPlanifieEtLibereLeCreneau() {
        RendezVous rdv = planifie();
        rdv.annuler(CauseAnnulation.CABINET, SECRETAIRE, 0, MAINTENANT);

        assertThat(rdv.statut()).isEqualTo(StatutRendezVous.ANNULE);
        assertThat(rdv.statut().occupeLeCreneau()).isFalse();
        assertThat(rdv.causeAnnulation()).isEqualTo(CauseAnnulation.CABINET);
        assertThat(rdv.annuleParNom()).isEqualTo("Secrétaire fictive");
        refuse(
                () -> rdv.annuler(CauseAnnulation.CABINET, SECRETAIRE, 0, MAINTENANT),
                ConflitMetierException.class,
                "AGENDA_TRANSITION_INTERDITE");
    }

    @Test
    void exigeUneCauseEtUnAuteurIdentifiePourAnnuler() {
        RendezVous rdv = planifie();
        refuse(() -> rdv.annuler(null, SECRETAIRE, 0, MAINTENANT), RegleMetierException.class, "AGENDA_CAUSE_INVALIDE");
        assertThatThrownBy(() -> rdv.annuler(CauseAnnulation.PATIENT, Auteur.demonstration(), 0, MAINTENANT))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> rdv.annuler(CauseAnnulation.PATIENT, null, 0, MAINTENANT))
                .isInstanceOf(NullPointerException.class);
        assertThat(rdv.statut()).isEqualTo(StatutRendezVous.PLANIFIE);
    }

    @Test
    void suitLeCycleJusquATermine() {
        RendezVous rdv = planifie();
        Instant arrivee = CRENEAU.debut().minus(RendezVous.AVANCE_ARRIVEE);

        rdv.marquerArrive(0, arrivee);
        assertThat(rdv.statut()).isEqualTo(StatutRendezVous.ARRIVE);
        assertThat(rdv.statut().occupeLeCreneau()).isTrue();

        rdv.commencer(0, CRENEAU.debut());
        assertThat(rdv.statut()).isEqualTo(StatutRendezVous.EN_COURS);

        Instant fin = CRENEAU.fin();
        rdv.terminer(0, fin);
        assertThat(rdv.statut()).isEqualTo(StatutRendezVous.TERMINE);
        assertThat(rdv.termineLe()).isEqualTo(fin);
        assertThat(rdv.statut().occupeLeCreneau()).isTrue();
    }

    @Test
    void refuseUneArriveePremature() {
        RendezVous rdv = planifie();
        Instant tropTot = CRENEAU.debut().minus(RendezVous.AVANCE_ARRIVEE).minusSeconds(1);
        refuse(() -> rdv.marquerArrive(0, tropTot), ConflitMetierException.class, "AGENDA_ARRIVEE_PREMATUREE");
        assertThat(RendezVous.AVANCE_ARRIVEE).isEqualTo(Duration.ofHours(2));
        assertThat(rdv.statut()).isEqualTo(StatutRendezVous.PLANIFIE);
    }

    @Test
    void marqueAbsentUneFoisLHeurePassee() {
        RendezVous rdv = planifie();
        refuse(
                () -> rdv.marquerAbsent(0, CRENEAU.debut().minusSeconds(1)),
                ConflitMetierException.class,
                "AGENDA_ABSENCE_PREMATUREE");

        rdv.marquerAbsent(0, CRENEAU.debut());
        assertThat(rdv.statut()).isEqualTo(StatutRendezVous.ABSENT);
        assertThat(rdv.statut().occupeLeCreneau()).isFalse();
    }

    @Test
    void refuseLesTransitionsHorsDuCycle() {
        RendezVous rdv = planifie();
        Instant apres = CRENEAU.fin();
        refuse(() -> rdv.commencer(0, apres), ConflitMetierException.class, "AGENDA_TRANSITION_INTERDITE");
        refuse(() -> rdv.terminer(0, apres), ConflitMetierException.class, "AGENDA_TRANSITION_INTERDITE");

        rdv.marquerArrive(0, apres);
        refuse(() -> rdv.marquerArrive(0, apres), ConflitMetierException.class, "AGENDA_TRANSITION_INTERDITE");
        refuse(() -> rdv.marquerAbsent(0, apres), ConflitMetierException.class, "AGENDA_TRANSITION_INTERDITE");
        refuse(
                () -> rdv.annuler(CauseAnnulation.PATIENT, SECRETAIRE, 0, apres),
                ConflitMetierException.class,
                "AGENDA_TRANSITION_INTERDITE");
        refuse(() -> rdv.terminer(0, apres), ConflitMetierException.class, "AGENDA_TRANSITION_INTERDITE");

        rdv.commencer(0, apres);
        refuse(() -> rdv.commencer(0, apres), ConflitMetierException.class, "AGENDA_TRANSITION_INTERDITE");
        rdv.terminer(0, apres);
        refuse(() -> rdv.terminer(0, apres), ConflitMetierException.class, "AGENDA_TRANSITION_INTERDITE");
    }

    @Test
    void refuseUneVersionPerimeeAChaqueTransition() {
        RendezVous rdv = planifie();
        Instant apres = CRENEAU.fin();
        refuse(() -> rdv.marquerArrive(1, apres), ConflitMetierException.class, "MODIFICATION_CONCURRENTE");
        refuse(() -> rdv.marquerAbsent(1, apres), ConflitMetierException.class, "MODIFICATION_CONCURRENTE");
        refuse(
                () -> rdv.annuler(CauseAnnulation.PATIENT, SECRETAIRE, 1, apres),
                ConflitMetierException.class,
                "MODIFICATION_CONCURRENTE");
        refuse(() -> rdv.commencer(1, apres), ConflitMetierException.class, "MODIFICATION_CONCURRENTE");
        refuse(() -> rdv.terminer(1, apres), ConflitMetierException.class, "MODIFICATION_CONCURRENTE");
    }

    @Test
    void decritLeStatutDansLeMessageDeRefus() {
        RendezVous rdv = planifie();
        rdv.marquerAbsent(0, CRENEAU.fin());
        assertThatThrownBy(() -> rdv.commencer(0, CRENEAU.fin())).hasMessageContaining("manqué");
        RendezVous annule = planifie();
        annule.annuler(CauseAnnulation.PATIENT, SECRETAIRE, 0, MAINTENANT);
        assertThatThrownBy(() -> annule.commencer(0, MAINTENANT)).hasMessageContaining("annulé");
        RendezVous enCours = planifie();
        assertThatThrownBy(() -> enCours.terminer(0, MAINTENANT)).hasMessageContaining("planifié");
        enCours.marquerArrive(0, CRENEAU.fin());
        assertThatThrownBy(() -> enCours.terminer(0, MAINTENANT)).hasMessageContaining("dont le patient est arrivé");
        enCours.commencer(0, CRENEAU.fin());
        assertThatThrownBy(() -> enCours.commencer(0, MAINTENANT)).hasMessageContaining("en cours");
        enCours.terminer(0, CRENEAU.fin());
        assertThatThrownBy(() -> enCours.commencer(0, MAINTENANT)).hasMessageContaining("terminé");
    }

    @Test
    void definitLesStatutsQuiOccupentLeCreneau() {
        assertThat(StatutRendezVous.values())
                .filteredOn(StatutRendezVous::occupeLeCreneau)
                .containsExactly(
                        StatutRendezVous.PLANIFIE,
                        StatutRendezVous.ARRIVE,
                        StatutRendezVous.EN_COURS,
                        StatutRendezVous.TERMINE);
    }
}
