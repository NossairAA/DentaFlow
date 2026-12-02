package fr.dentaflow.facturation.domaine;

/**
 * Série de numérotation, chacune avec son compteur annuel : {@code F-2026-000001} pour une facture,
 * {@code A-2026-000001} pour un avoir (ADR-0007).
 */
public enum TypeNumero {
    FACTURE('F'),
    AVOIR('A');

    static final int NUMERO_MAXIMAL = 999_999;

    private final char prefixe;

    TypeNumero(char prefixe) {
        this.prefixe = prefixe;
    }

    /** Numéro lisible, par exemple {@code F-2026-000042}. */
    public String formater(int annee, int rang) {
        if (annee < 1000 || annee > 9999) {
            throw new IllegalArgumentException("Année de numérotation invalide : " + annee);
        }
        if (rang < 1 || rang > NUMERO_MAXIMAL) {
            throw new IllegalStateException(
                    "Numérotation épuisée ou invalide pour " + this + " " + annee + " : " + rang);
        }
        return "%c-%04d-%06d".formatted(prefixe, annee, rang);
    }
}
