# DentaFlow

[![CI](https://github.com/NossairAA/DentaFlow/actions/workflows/ci.yml/badge.svg)](https://github.com/NossairAA/DentaFlow/actions/workflows/ci.yml)
[![CodeQL](https://github.com/NossairAA/DentaFlow/actions/workflows/codeql.yml/badge.svg)](https://github.com/NossairAA/DentaFlow/actions/workflows/codeql.yml)
<!-- Badges SonarQube Cloud à décommenter une fois l'analyse configurée.
[![Quality Gate](https://sonarcloud.io/api/project_badges/measure?project=NossairAA_DentaFlow&metric=alert_status)](https://sonarcloud.io/summary/new_code?id=NossairAA_DentaFlow)
[![Coverage](https://sonarcloud.io/api/project_badges/measure?project=NossairAA_DentaFlow&metric=coverage)](https://sonarcloud.io/summary/new_code?id=NossairAA_DentaFlow)
-->

**Application de gestion de cabinet dentaire (patients, agenda, schéma dentaire, plans de traitement, facturation) construite comme un monolithe modulaire.**

<!-- Page publique : portfolio pour les recruteurs. Ne décrire que ce qui existe dans le code. Ni avancement, ni backlog, ni identifiant de serveur privé. -->

## En bref

| | |
| --- | --- |
| **Backend** | Java 25, Spring Boot 4, Spring Modulith 2, Spring Data JPA, Flyway |
| **Base de données** | PostgreSQL 19, rôle de migration et rôle applicatif séparés |
| **Frontend** | Angular 22, TypeScript strict, servi par Spring Boot |
| **Tests** | JUnit 6, jqwik, Testcontainers, Spring Modulith, ArchUnit, PIT, Vitest, Playwright, axe-core |
| **Qualité** | Seuils de couverture (JaCoCo) et de mutation (PIT), Spotless, ESLint, Prettier, SonarQube Cloud |
| **Sécurité applicative** | Spring Security 7, session `HttpOnly`, CSRF, Argon2id, double authentification TOTP avec secret chiffré en AES-GCM et codes de secours, verrouillage, limitation par IP, révocation des sessions, CSP stricte |
| **Sécurité de la chaîne** | CodeQL, gitleaks, Dependabot, Trivy sur l'image et les dépendances, SBOM CycloneDX, scripts d'installation npm refusés |
| **Livraison** | Un seul JAR exécutable, image de conteneur non root sur un JRE seul, testée de bout en bout |
| **Observabilité** | Logs JSON au format ECS avec identifiant de trace par requête (Micrometer Tracing, OpenTelemetry), Actuator |

## Le problème traité

Un cabinet dentaire relie en permanence le dossier du patient, l'agenda des praticiens et des fauteuils, l'état de chaque dent, les plans de traitement, les devis et la facturation. DentaFlow réunit ces sujets dans une seule application, découpée en modules métier aux frontières explicites.

## Données fictives uniquement

DentaFlow est un projet de démonstration. Il ne doit contenir aucune donnée de santé réelle. Il n'est ni conforme au RGPD pour des données de santé, ni hébergé chez un hébergeur certifié HDS (Hébergeur de Données de Santé).

En mode démonstration, l'application crée au premier démarrage 80 patients fictifs mais réalistes, générés de façon reproductible par [`GenerateurPatientsDemonstration`](src/main/java/fr/dentaflow/patients/infrastructure/GenerateurPatientsDemonstration.java). Les noms associent au hasard des noms et prénoms courants. Les courriels utilisent le domaine réservé `example.test` et les téléphones la tranche `01 99 00`, réservée à la fiction. Le dossier médical suit l'âge du patient. Le catalogue de démonstration compte 16 actes aux codes, libellés et montants fictifs, créés par [`CatalogueDemonstration`](src/main/java/fr/dentaflow/catalogue/infrastructure/CatalogueDemonstration.java).

## Démarrage local

Prérequis : JDK 25 et Docker. Node est téléchargé par le build.

```bash
cp .env.exemple .env   # puis remplacer chaque valeur a-remplacer
docker compose up -d --wait
./mvnw -B package
java -jar target/dentaflow-0.1.0-SNAPSHOT.jar --spring.profiles.active=local
```

L'application est disponible sur `http://localhost:8080`. Le profil `local` crée quatre comptes fictifs, un par rôle (`dentiste.demo`, `assistant.demo`, `secretaire.demo`, `admin.demo`), avec le mot de passe choisi dans `DENTAFLOW_DEMO_MOT_DE_PASSE`. Le dentiste et l'administrateur doivent activer la double authentification : avec `DENTAFLOW_DEMO_SECRET_TOTP`, ils la reçoivent au démarrage avec ce secret, à enregistrer dans une application d'authentification. `DENTAFLOW_MFA_CLE` est obligatoire, voir `.env.exemple`. Il expose aussi la documentation de l'API sur `/swagger-ui.html`.

Construire et lancer l'image de conteneur, après `./mvnw -B package` :

```bash
docker build -t dentaflow .
docker run --rm -p 8080:8080 --env-file .env \
  -e DENTAFLOW_DB_URL="jdbc:postgresql://host.docker.internal:5432/dentaflow?currentSchema=dentaflow" \
  dentaflow
```

Lancer les tests, comme l'intégration continue. Le détail est dans la [stratégie de test](docs/strategie-de-test.md).

```bash
./mvnw -B verify
```

## Documentation

- [Guide d'utilisation](docs/guide-utilisateur.md)
- [Architecture](docs/architecture.md)
- [Choix techniques](docs/choix-techniques.md)
- [Stratégie de test](docs/strategie-de-test.md)
