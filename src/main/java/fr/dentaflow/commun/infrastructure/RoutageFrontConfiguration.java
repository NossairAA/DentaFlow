package fr.dentaflow.commun.infrastructure;

import java.io.IOException;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;

/**
 * Sert le front Angular compilé dans le JAR (ADR-0004).
 *
 * <p>Un fichier statique existant est servi tel quel. Une route du front, sans extension, renvoie
 * {@code index.html}. Les chemins techniques ({@code api}, {@code actuator}, OpenAPI) ne sont
 * jamais redirigés : une ressource absente y reste une erreur 404.
 */
@Configuration(proxyBeanMethods = false)
class RoutageFrontConfiguration implements WebMvcConfigurer {

    private static final String[] PREFIXES_TECHNIQUES = {"api/", "actuator/", "v3/", "swagger-ui/"};

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/**")
                .addResourceLocations("classpath:/static/")
                .resourceChain(true)
                .addResolver(new RoutageFrontResolver());
    }

    static final class RoutageFrontResolver extends PathResourceResolver {

        @Override
        protected Resource getResource(String cheminRessource, Resource emplacement) throws IOException {
            Resource ressource = emplacement.createRelative(cheminRessource);
            if (ressource.exists() && ressource.isReadable()) {
                return ressource;
            }
            if (estTechnique(cheminRessource) || cheminRessource.contains(".")) {
                return null;
            }
            Resource index = emplacement.createRelative("index.html");
            return index.exists() && index.isReadable() ? index : null;
        }

        private static boolean estTechnique(String cheminRessource) {
            for (String prefixe : PREFIXES_TECHNIQUES) {
                if (cheminRessource.startsWith(prefixe) || cheminRessource.equals(prefixe.replace("/", ""))) {
                    return true;
                }
            }
            return false;
        }
    }
}
