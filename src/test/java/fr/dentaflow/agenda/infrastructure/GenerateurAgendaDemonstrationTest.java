package fr.dentaflow.agenda.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.dentaflow.agenda.domaine.Creneau;
import fr.dentaflow.agenda.domaine.HorairesCabinet;
import fr.dentaflow.agenda.domaine.MotifRendezVous;
import fr.dentaflow.agenda.infrastructure.GenerateurAgendaDemonstration.RendezVousGenere;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class GenerateurAgendaDemonstrationTest {

    private static final LocalDate LUNDI = LocalDate.of(2027, 3, 1);
    private static final List<RendezVousGenere> JEU = GenerateurAgendaDemonstration.generer(LUNDI, 80, 3);

    @Test
    void estReproductible() {
        assertThat(GenerateurAgendaDemonstration.generer(LUNDI, 80, 3)).isEqualTo(JEU);
        assertThat(JEU).hasSizeGreaterThan(50);
    }

    @Test
    void respecteLesHorairesEtLesDureesDuCabinet() {
        HorairesCabinet horaires = HorairesCabinet.parDefaut();
        assertThat(JEU)
                .allSatisfy(rdv -> assertThatCode(() -> horaires.verifier(Creneau.de(rdv.debut(), rdv.dureeMinutes())))
                        .doesNotThrowAnyException());
        assertThat(JEU).noneMatch(rdv -> rdv.debut().getDayOfWeek() == DayOfWeek.SUNDAY);
        assertThat(JEU)
                .allSatisfy(rdv -> assertThat(rdv.debut().toLocalDate())
                        .isBetween(LUNDI, LUNDI.plusDays(GenerateurAgendaDemonstration.NOMBRE_JOURS - 1)));
    }

    @Test
    void neFaitJamaisSeChevaucherDeuxRendezVous() {
        for (int i = 1; i < JEU.size(); i++) {
            RendezVousGenere precedent = JEU.get(i - 1);
            RendezVousGenere courant = JEU.get(i);
            assertThat(courant.debut()).isAfterOrEqualTo(precedent.debut().plusMinutes(precedent.dureeMinutes()));
        }
    }

    @Test
    void recoitChaquePatientAuPlusUneFoisParJour() {
        Map<LocalDate, List<Integer>> parJour = JEU.stream()
                .collect(Collectors.groupingBy(
                        rdv -> rdv.debut().toLocalDate(),
                        Collectors.mapping(RendezVousGenere::indicePatient, Collectors.toList())));
        assertThat(parJour.values()).allSatisfy(patients -> assertThat(patients).doesNotHaveDuplicates());
        assertThat(JEU).allSatisfy(rdv -> assertThat(rdv.indicePatient()).isBetween(0, 79));
    }

    @Test
    void placeLaChirurgieSurLeDernierFauteuil() {
        assertThat(JEU).anyMatch(rdv -> rdv.motif() == MotifRendezVous.CHIRURGIE);
        assertThat(JEU)
                .allSatisfy(rdv ->
                        assertThat(rdv.indiceFauteuil()).isEqualTo(rdv.motif() == MotifRendezVous.CHIRURGIE ? 2 : 0));
    }

    @Test
    void sAdapteAUnPetitNombreDePatients() {
        List<RendezVousGenere> petit = GenerateurAgendaDemonstration.generer(LUNDI, 2, 1);
        assertThat(petit).allSatisfy(rdv -> assertThat(rdv.indiceFauteuil()).isZero());
        Map<LocalDate, Long> parJour =
                petit.stream().collect(Collectors.groupingBy(rdv -> rdv.debut().toLocalDate(), Collectors.counting()));
        assertThat(parJour.values()).allSatisfy(nombre -> assertThat(nombre).isLessThanOrEqualTo(2));
        assertThatThrownBy(() -> GenerateurAgendaDemonstration.generer(LUNDI, 0, 1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> GenerateurAgendaDemonstration.generer(LUNDI, 1, 0))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
