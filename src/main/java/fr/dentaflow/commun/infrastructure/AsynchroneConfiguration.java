package fr.dentaflow.commun.infrastructure;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * Active l'exécution asynchrone des écouteurs {@code @ApplicationModuleListener}. Une réaction à un
 * événement s'exécute après la validation de la transaction qui l'a publié, dans un fil virtuel et
 * dans sa propre transaction : son échec ne remonte pas à l'utilisateur qui a déclenché le fait, et
 * la publication reste à rejouer dans le registre Spring Modulith (ADR-0020).
 */
@Configuration(proxyBeanMethods = false)
@EnableAsync
class AsynchroneConfiguration {}
