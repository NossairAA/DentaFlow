package fr.dentaflow.commun;

import java.time.ZoneId;

/** Conventions de temps : instants stockés en UTC, fuseau métier Europe/Paris (ADR-0008). */
public final class Temps {

    public static final ZoneId FUSEAU_METIER = ZoneId.of("Europe/Paris");

    private Temps() {}
}
