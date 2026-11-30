package fr.dentaflow.commun.infrastructure;

import fr.dentaflow.commun.Temps;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Fournit l'unique horloge de l'application. Le code lit l'heure par cette {@link Clock}, jamais directement. */
@Configuration(proxyBeanMethods = false)
class HorlogeConfiguration {

    @Bean
    Clock horloge() {
        return Clock.system(Temps.FUSEAU_METIER);
    }
}
