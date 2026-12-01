package fr.dentaflow.patients.domaine;

/**
 * Objet d'un consentement, dans une liste fermée.
 *
 * <p>La liste prépare la règle « un acte invasif exige un consentement » de F-005, qui associera un
 * objet à chaque acte du catalogue.
 */
public enum ObjetConsentement {
    SOINS_CONSERVATEURS,
    CHIRURGIE,
    IMPLANTOLOGIE,
    ORTHODONTIE,
    ANESTHESIE
}
