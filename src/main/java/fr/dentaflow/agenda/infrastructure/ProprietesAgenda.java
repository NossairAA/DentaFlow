package fr.dentaflow.agenda.infrastructure;

import java.time.DayOfWeek;
import java.util.List;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Réglages de l'agenda, préfixe {@code dentaflow.agenda}.
 *
 * @param horaires plages d'ouverture par jour de la semaine, en heure de Paris, écrites {@code
 *     HH:mm-HH:mm}. Un jour absent est fermé. Sans réglage, les horaires par défaut s'appliquent
 */
@ConfigurationProperties("dentaflow.agenda")
record ProprietesAgenda(Map<DayOfWeek, List<String>> horaires) {}
