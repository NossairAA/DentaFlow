package fr.dentaflow.audit.domaine;

import static org.assertj.core.api.Assertions.assertThat;

import fr.dentaflow.audit.EvenementAudit;
import fr.dentaflow.audit.domaine.VerificateurChaine.Anomalie;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class VerificateurChaineTest {

    private static final Instant DEBUT = Instant.parse("2026-12-01T08:00:00Z");

    private static List<EntreeAudit> chaine(int taille) {
        List<EntreeAudit> entrees = new ArrayList<>();
        Maillon precedent = Maillon.ORIGINE;
        for (int i = 0; i < taille; i++) {
            EntreeAudit entree = EntreeAudit.suivante(
                    precedent,
                    UUID.randomUUID(),
                    DEBUT.plusSeconds(i),
                    EvenementAudit.succes("CONNEXION_REUSSIE").sur("COMPTE", UUID.randomUUID()),
                    "10.0.0." + i);
            entrees.add(entree);
            precedent = entree.maillon();
        }
        return entrees;
    }

    private static ResultatVerification verifier(List<EntreeAudit> entrees) {
        VerificateurChaine verificateur = new VerificateurChaine();
        entrees.forEach(verificateur::verifier);
        return verificateur.resultat();
    }

    @Test
    void unJournalVideEstIntegre() {
        assertThat(new VerificateurChaine().resultat()).isEqualTo(new ResultatVerification(true, 0, null, null));
    }

    @Test
    void uneChaineIntacteEstIntegre() {
        List<EntreeAudit> entrees = chaine(5);
        VerificateurChaine verificateur = new VerificateurChaine();

        assertThat(entrees).allMatch(verificateur::verifier);
        assertThat(verificateur.resultat()).isEqualTo(new ResultatVerification(true, 5, null, null));
        assertThat(verificateur.dernier()).isEqualTo(entrees.get(4).maillon());
    }

    @Test
    void detecteUnContenuAltere() {
        List<EntreeAudit> entrees = chaine(5);
        EntreeAudit e = entrees.get(2);
        entrees.set(
                2,
                EntreeAuditTest.copie(
                        e,
                        e.numero(),
                        e.id(),
                        e.horodatage(),
                        e.utilisateurId(),
                        e.nomAffiche(),
                        e.role(),
                        "COMPTE_CREE",
                        e.typeRessource(),
                        e.ressourceId(),
                        e.patientId(),
                        e.resultat(),
                        e.motif(),
                        e.adresseIp(),
                        e.empreintePrecedente()));

        assertThat(verifier(entrees)).isEqualTo(new ResultatVerification(false, 2, 3L, Anomalie.CONTENU_ALTERE));
    }

    @Test
    void detecteUneEntreeSupprimee() {
        List<EntreeAudit> entrees = chaine(5);
        entrees.remove(1);

        assertThat(verifier(entrees)).isEqualTo(new ResultatVerification(false, 1, 3L, Anomalie.NUMERO_INATTENDU));
    }

    @Test
    void detecteUnChainageRompuMemeAvecUneEmpreinteRecalculee() {
        List<EntreeAudit> entrees = chaine(4);
        EntreeAudit remplacee = EntreeAudit.suivante(
                new Maillon(2, "a".repeat(64)), UUID.randomUUID(), DEBUT, EvenementAudit.succes("DECONNEXION"), null);
        entrees.set(2, remplacee);

        assertThat(verifier(entrees)).isEqualTo(new ResultatVerification(false, 2, 3L, Anomalie.CHAINAGE_ROMPU));
    }

    @Test
    void uneChaineQuiNeCommencePasAUnEstFautive() {
        List<EntreeAudit> entrees = chaine(3);
        entrees.removeFirst();

        assertThat(verifier(entrees)).isEqualTo(new ResultatVerification(false, 0, 2L, Anomalie.NUMERO_INATTENDU));
    }

    @Test
    void sArreteALaPremiereAnomalie() {
        List<EntreeAudit> entrees = chaine(4);
        entrees.remove(1);
        VerificateurChaine verificateur = new VerificateurChaine();

        assertThat(verificateur.verifier(entrees.get(0))).isTrue();
        assertThat(verificateur.verifier(entrees.get(1))).isFalse();
        assertThat(verificateur.verifier(entrees.get(2))).isFalse();
        assertThat(verificateur.resultat())
                .isEqualTo(new ResultatVerification(false, 1, 3L, Anomalie.NUMERO_INATTENDU));
        assertThat(verificateur.dernier()).isEqualTo(entrees.get(0).maillon());
    }
}
