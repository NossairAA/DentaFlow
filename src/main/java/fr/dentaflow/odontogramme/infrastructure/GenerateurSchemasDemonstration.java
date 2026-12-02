package fr.dentaflow.odontogramme.infrastructure;

import fr.dentaflow.odontogramme.domaine.EtatDentaire;
import java.time.LocalDate;
import java.time.Period;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Constats fictifs et reproductibles d'un patient de démonstration : quelques dents seulement, avec
 * des états plausibles pour l'âge. Un enfant de moins de 12 ans a des dents temporaires.
 */
final class GenerateurSchemasDemonstration {

    static final int AGE_DENTURE_PERMANENTE = 12;

    /** Constat généré. {@code aValider} signifie saisi par l'assistant, en attente du dentiste. */
    record ConstatGenere(int numeroDent, EtatDentaire etat, boolean aValider) {}

    private static final int[] MOLAIRES = {16, 17, 26, 27, 36, 37, 46, 47};
    private static final int[] PREMOLAIRES = {14, 15, 24, 25, 34, 35, 44, 45};
    private static final int[] TEMPORAIRES = {54, 55, 64, 65, 74, 75, 84, 85};
    private static final int[] SAGESSE = {18, 28, 38, 48};

    private GenerateurSchemasDemonstration() {}

    /**
     * @param rang rang du patient dans le jeu de démonstration, graine du tirage
     * @param dateNaissance date de naissance du patient
     * @param aujourdhui date de référence pour l'âge
     */
    static List<ConstatGenere> generer(int rang, LocalDate dateNaissance, LocalDate aujourdhui) {
        Random tirage = new Random(7919L * (rang + 1));
        int age = Period.between(dateNaissance, aujourdhui).getYears();
        List<ConstatGenere> constats = new ArrayList<>();
        if (age < AGE_DENTURE_PERMANENTE) {
            for (int numero : choisir(tirage, TEMPORAIRES, 1 + tirage.nextInt(3))) {
                constats.add(new ConstatGenere(
                        numero, tirage.nextBoolean() ? EtatDentaire.CARIEE : EtatDentaire.OBTUREE, false));
            }
            return constats;
        }
        int nombreMolaires = Math.min(1 + age / 15, MOLAIRES.length);
        for (int numero : choisir(tirage, MOLAIRES, nombreMolaires)) {
            constats.add(new ConstatGenere(numero, etatMolaire(tirage, age), false));
        }
        for (int numero : choisir(tirage, PREMOLAIRES, tirage.nextInt(3))) {
            constats.add(new ConstatGenere(
                    numero, tirage.nextInt(4) == 0 ? EtatDentaire.CARIEE : EtatDentaire.OBTUREE, false));
        }
        if (age >= 25) {
            for (int numero : choisir(tirage, SAGESSE, tirage.nextInt(3))) {
                constats.add(new ConstatGenere(numero, EtatDentaire.ABSENTE, false));
            }
        }
        if (rang % 5 == 0) {
            constats.add(new ConstatGenere(11, EtatDentaire.FRACTUREE, true));
        }
        return constats;
    }

    private static EtatDentaire etatMolaire(Random tirage, int age) {
        int valeur = tirage.nextInt(100);
        if (age >= 50 && valeur < 15) {
            return EtatDentaire.IMPLANT;
        }
        if (age >= 40 && valeur < 35) {
            return EtatDentaire.COURONNEE;
        }
        if (valeur < 45) {
            return EtatDentaire.OBTUREE;
        }
        if (valeur < 60) {
            return EtatDentaire.DEVITALISEE;
        }
        if (valeur < 80) {
            return EtatDentaire.CARIEE;
        }
        return EtatDentaire.SAINE;
    }

    private static Set<Integer> choisir(Random tirage, int[] candidats, int nombre) {
        Set<Integer> choisis = new LinkedHashSet<>();
        while (choisis.size() < Math.min(nombre, candidats.length)) {
            choisis.add(candidats[tirage.nextInt(candidats.length)]);
        }
        return choisis;
    }
}
