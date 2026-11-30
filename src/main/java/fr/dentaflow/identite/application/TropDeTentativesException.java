package fr.dentaflow.identite.application;

import java.time.Duration;
import java.util.Objects;

/** Trop d'échecs de connexion depuis la même adresse IP. Réponse HTTP 429. */
public final class TropDeTentativesException extends RuntimeException {

    public static final String CODE = "IDENTITE_TROP_DE_TENTATIVES";

    private final transient Duration attente;

    public TropDeTentativesException(Duration attente) {
        super("Trop de tentatives de connexion. Réessayez plus tard.", null, false, false);
        this.attente = Objects.requireNonNull(attente);
    }

    /** Délai avant un nouvel essai, arrondi à la seconde supérieure. */
    public long attenteEnSecondes() {
        long secondes = attente.toSeconds();
        return attente.toNanosPart() > 0 || secondes == 0 ? secondes + 1 : secondes;
    }
}
