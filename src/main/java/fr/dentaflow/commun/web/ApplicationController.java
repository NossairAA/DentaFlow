package fr.dentaflow.commun.web;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.info.BuildProperties;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Expose le nom et la version de l'application, et rappelle que les données sont fictives. */
@RestController
@RequestMapping("/api/v1/application")
class ApplicationController {

    private static final String VERSION_INCONNUE = "inconnue";

    private final ObjectProvider<BuildProperties> proprietesBuild;

    ApplicationController(ObjectProvider<BuildProperties> proprietesBuild) {
        this.proprietesBuild = proprietesBuild;
    }

    @GetMapping
    InformationsApplication informations() {
        BuildProperties build = proprietesBuild.getIfAvailable();
        String version = build != null ? build.getVersion() : VERSION_INCONNUE;
        return new InformationsApplication("DentaFlow", version, true);
    }
}
