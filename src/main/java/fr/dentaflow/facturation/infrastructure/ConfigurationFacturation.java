package fr.dentaflow.facturation.infrastructure;

import fr.dentaflow.facturation.application.ProprietesFacturation;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/** Lit les réglages de la facturation. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(ProprietesFacturation.class)
class ConfigurationFacturation {}
