# syntax=docker/dockerfile:1
#
# Image de DentaFlow (F-013, ADR-0015).
# Le JAR est construit par Maven avant l'image (./mvnw -B package), comme en CI.
# Étape 1 : extraction du JAR en couches Spring Boot, pour un cache Docker efficace.
# Étape 2 : JRE seul, fichiers de l'application en lecture seule, utilisateur non root.
#
# Image de base épinglée par empreinte : Dependabot propose les mises à jour.
ARG IMAGE_JRE=eclipse-temurin:25-jre-alpine@sha256:69c2a26e9894016e274c880fa542956d005b3755f84db765145185e87405bd89

FROM ${IMAGE_JRE} AS extraction
WORKDIR /extraction
COPY target/dentaflow-*.jar application.jar
RUN java -Djarmode=tools -jar application.jar extract --layers --launcher --destination couches

FROM ${IMAGE_JRE}
LABEL org.opencontainers.image.title="DentaFlow" \
      org.opencontainers.image.description="Gestion de cabinet dentaire, monolithe modulaire Spring Boot. Données fictives uniquement." \
      org.opencontainers.image.source="https://github.com/NossairAA/DentaFlow"

# Correctifs de sécurité Alpine publiés après l'image de base, puis utilisateur système sans shell
# ni répertoire personnel, avec un identifiant numérique fixe.
RUN apk upgrade --no-cache \
    && addgroup -S -g 10001 dentaflow \
    && adduser -S -D -H -u 10001 -G dentaflow -s /sbin/nologin dentaflow

WORKDIR /application
# Couches de la moins à la plus souvent modifiée. Propriété root : l'application ne peut pas se modifier.
COPY --from=extraction /extraction/couches/dependencies/ ./
COPY --from=extraction /extraction/couches/spring-boot-loader/ ./
COPY --from=extraction /extraction/couches/snapshot-dependencies/ ./
COPY --from=extraction /extraction/couches/application/ ./

USER 10001:10001
EXPOSE 8080

# Mémoire calée sur la limite du conteneur. Arrêt net sur manque de mémoire, pour être relancé proprement.
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"

HEALTHCHECK --interval=30s --timeout=3s --start-period=60s --retries=3 \
    CMD wget -q -O /dev/null http://127.0.0.1:8080/actuator/health/liveness || exit 1

ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]
