package fr.dentaflow.agenda.infrastructure;

import fr.dentaflow.agenda.domaine.HorairesCabinet;
import fr.dentaflow.agenda.domaine.HorairesCabinet.Plage;
import java.time.DayOfWeek;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Horaires d'ouverture du cabinet, lus en configuration. Une plage mal écrite empêche le démarrage. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(ProprietesAgenda.class)
class ConfigurationAgenda {

    @Bean
    HorairesCabinet horairesCabinet(ProprietesAgenda proprietes) {
        if (proprietes.horaires() == null || proprietes.horaires().isEmpty()) {
            return HorairesCabinet.parDefaut();
        }
        Map<DayOfWeek, List<Plage>> plages = new EnumMap<>(DayOfWeek.class);
        proprietes
                .horaires()
                .forEach((jour, textes) ->
                        plages.put(jour, textes.stream().map(Plage::lire).toList()));
        return new HorairesCabinet(plages);
    }
}
