package fr.dentaflow.odontogramme.domaine;

/**
 * Face d'une dent concernée par un acte, par exemple une obturation. L'ordre de déclaration est
 * l'ordre d'écriture usuel : « MOD » pour mésiale, occlusale et distale.
 */
public enum Face {
    /** Mésiale : vers le milieu de l'arcade. */
    M,
    /** Occlusale pour une molaire ou une prémolaire, bord incisif pour une incisive ou une canine. */
    O,
    /** Distale : vers le fond de la bouche. */
    D,
    /** Vestibulaire : côté joue ou lèvre. */
    V,
    /** Linguale ou palatine : côté langue ou palais. */
    L
}
