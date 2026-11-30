package fr.dentaflow.commun;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * Montant en euros, toujours à deux décimales.
 *
 * <p>Un montant fourni avec plus de deux décimales est refusé, jamais arrondi en silence. Seule une
 * multiplication par un taux arrondit, au centime le plus proche.
 */
public record Montant(BigDecimal valeur) implements Comparable<Montant> {

    public static final Montant ZERO = new Montant(BigDecimal.ZERO);

    private static final int DECIMALES = 2;

    public Montant {
        Objects.requireNonNull(valeur, "La valeur d'un montant est obligatoire");
        try {
            valeur = valeur.setScale(DECIMALES, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException e) {
            throw new IllegalArgumentException("Un montant a au plus deux décimales : " + valeur, e);
        }
    }

    public static Montant de(String valeur) {
        return new Montant(new BigDecimal(valeur));
    }

    public static Montant de(BigDecimal valeur) {
        return new Montant(valeur);
    }

    public Montant plus(Montant autre) {
        return new Montant(valeur.add(autre.valeur));
    }

    public Montant moins(Montant autre) {
        return new Montant(valeur.subtract(autre.valeur));
    }

    /** Applique un taux, par exemple 0.70 pour 70 %, avec un arrondi au centime le plus proche. */
    public Montant multiplierPar(BigDecimal taux) {
        Objects.requireNonNull(taux, "Le taux est obligatoire");
        return new Montant(valeur.multiply(taux).setScale(DECIMALES, RoundingMode.HALF_UP));
    }

    public boolean estNegatif() {
        return valeur.signum() < 0;
    }

    public boolean estNul() {
        return valeur.signum() == 0;
    }

    public boolean depasse(Montant autre) {
        return compareTo(autre) > 0;
    }

    @Override
    public int compareTo(Montant autre) {
        return valeur.compareTo(autre.valeur);
    }

    @Override
    public String toString() {
        return valeur.toPlainString() + " EUR";
    }
}
