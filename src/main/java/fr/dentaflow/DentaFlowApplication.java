package fr.dentaflow;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.modulith.Modulithic;

/** Point d'entrée de DentaFlow, monolithe modulaire. Données fictives uniquement. */
@SpringBootApplication
@Modulithic(systemName = "DentaFlow", sharedModules = "commun")
public class DentaFlowApplication {

    public static void main(String[] args) {
        SpringApplication.run(DentaFlowApplication.class, args);
    }
}
