package fr.dentaflow.identite.domaine;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Limite le nombre d'échecs de connexion par clé, en général une adresse IP, sur une fenêtre
 * glissante.
 *
 * <p>Complète le verrouillage par compte : il freine un essai d'un même mot de passe sur de nombreux
 * comptes. Les compteurs sont en mémoire, ils ne valent que pour une instance (ADR-0009). Le nombre
 * de clés suivies est borné pour qu'un attaquant ne puisse pas saturer la mémoire.
 */
public final class LimiteurTentatives {

    static final int CLES_MAXIMUM = 10_000;

    private final int maximum;
    private final Duration fenetre;
    private final Map<String, Deque<Instant>> echecs = new HashMap<>();

    public LimiteurTentatives(int maximum, Duration fenetre) {
        if (maximum < 1) {
            throw new IllegalArgumentException("Le maximum doit être positif");
        }
        if (fenetre.isNegative() || fenetre.isZero()) {
            throw new IllegalArgumentException("La fenêtre doit être positive");
        }
        this.maximum = maximum;
        this.fenetre = fenetre;
    }

    /** Délai avant un nouvel essai si la clé a atteint le maximum, vide sinon. */
    public synchronized Optional<Duration> attenteAvantNouvelEssai(String cle, Instant maintenant) {
        Deque<Instant> liste = echecs.get(cle);
        if (liste == null) {
            return Optional.empty();
        }
        purger(liste, maintenant);
        if (liste.isEmpty()) {
            echecs.remove(cle);
            return Optional.empty();
        }
        if (liste.size() < maximum) {
            return Optional.empty();
        }
        return Optional.of(Duration.between(maintenant, liste.peekFirst().plus(fenetre)));
    }

    public synchronized void enregistrerEchec(String cle, Instant maintenant) {
        if (!echecs.containsKey(cle) && echecs.size() >= CLES_MAXIMUM) {
            echecs.values().forEach(liste -> purger(liste, maintenant));
            echecs.values().removeIf(Deque::isEmpty);
        }
        Deque<Instant> liste = echecs.computeIfAbsent(cle, _ -> new ArrayDeque<>());
        purger(liste, maintenant);
        liste.addLast(maintenant);
        while (liste.size() > maximum) {
            liste.removeFirst();
        }
    }

    synchronized int clesSuivies() {
        return echecs.size();
    }

    private void purger(Deque<Instant> liste, Instant maintenant) {
        Instant limite = maintenant.minus(fenetre);
        while (!liste.isEmpty() && !liste.peekFirst().isAfter(limite)) {
            liste.removeFirst();
        }
    }
}
