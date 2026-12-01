# Stratégie de test

DentaFlow teste chaque niveau avec l'outil adapté, et mesure la qualité des tests eux-mêmes, pas seulement ce qu'ils exécutent. Toutes les commandes ci-dessous tournent dans l'intégration continue.

## Pyramide

| Niveau | Outil | Ce qui est vérifié | Exemple |
| --- | --- | --- | --- |
| Unitaire | JUnit 6, AssertJ | Objets valeur et règles métier, sans Spring | [`MontantTest`](../src/test/java/fr/dentaflow/commun/MontantTest.java) |
| Par propriétés | jqwik | Lois mathématiques vérifiées sur des milliers de valeurs générées | [`MontantProprietesTest`](../src/test/java/fr/dentaflow/commun/MontantProprietesTest.java) |
| Tranche web | `@WebMvcTest`, `MockMvcTester` | Format des erreurs `ProblemDetail`, sans base de données | [`GestionnaireErreursApiTest`](../src/test/java/fr/dentaflow/commun/web/GestionnaireErreursApiTest.java) |
| Traces | Application complète, capture de la sortie | Un log produit par une requête porte son identifiant de trace | [`TraceDansLesLogsIT`](../src/test/java/fr/dentaflow/TraceDansLesLogsIT.java) |
| Architecture | Spring Modulith, ArchUnit | Frontières entre modules, dépendances autorisées, conventions de code | [`ArchitectureModulesTest`](../src/test/java/fr/dentaflow/architecture/ArchitectureModulesTest.java), [`ReglesArchitectureTest`](../src/test/java/fr/dentaflow/architecture/ReglesArchitectureTest.java) |
| Module isolé | `@ApplicationModuleTest` | Un module démarre seul, sans les autres modules métier | [`AuditModuleIT`](../src/test/java/fr/dentaflow/audit/AuditModuleIT.java), [`IdentiteModuleIT`](../src/test/java/fr/dentaflow/identite/IdentiteModuleIT.java) |
| Inviolabilité | PostgreSQL, connexion directe du propriétaire | Le journal d'audit refuse toute modification, et une altération faite en contournant le déclencheur est détectée par la vérification de la chaîne | [`JournalAuditIT`](../src/test/java/fr/dentaflow/audit/JournalAuditIT.java) |
| Intégration | Spring Boot Test, Testcontainers | Application complète sur un vrai PostgreSQL, avec les droits réels | [`RolesBaseDeDonneesIT`](../src/test/java/fr/dentaflow/RolesBaseDeDonneesIT.java) |
| Sécurité | `MockMvcTester`, PostgreSQL | Chaque refus, pas seulement les accès permis : CSRF, session, verrouillage, rôles, révocation, en-têtes | [`IdentiteIT`](../src/test/java/fr/dentaflow/identite/web/IdentiteIT.java) |
| Double authentification | `MockMvcTester`, PostgreSQL, vecteurs des RFC 6238 et 4648 | Connexion en deux étapes, anti-rejeu, verrouillage par codes faux, codes de secours, chiffrement du secret, réinitialisation | [`MfaIT`](../src/test/java/fr/dentaflow/identite/web/MfaIT.java), [`TotpTest`](../src/test/java/fr/dentaflow/identite/domaine/TotpTest.java) |
| Mutation | PIT | Force des tests : chaque mutation du code doit faire échouer un test | configuration dans [`pom.xml`](../pom.xml) |
| Front unitaire | Vitest | Composants Angular et appels HTTP simulés | [`app.spec.ts`](../frontend/src/app/app.spec.ts) |
| Bout en bout | Playwright | Le JAR réel, son front et PostgreSQL, dans un navigateur | [`connexion.e2e.ts`](../frontend/e2e/connexion.e2e.ts), [`double-authentification.e2e.ts`](../frontend/e2e/double-authentification.e2e.ts) |
| Accessibilité | axe-core | Aucune violation WCAG 2.1 A et AA détectable automatiquement | [`accessibilite.e2e.ts`](../frontend/e2e/accessibilite.e2e.ts) |
| Ergonomie sur grand et petit écran | Playwright et axe-core | Écrans patients à 1280 et 375 pixels de large : recherche pendant la frappe, erreurs par champ, menu replié, fiche en lecture et en édition, sans violation WCAG 2.1 AA détectable | [`ergonomie.e2e.ts`](../frontend/e2e/ergonomie.e2e.ts) |

## Seuils bloquants

| Mesure | Seuil | Périmètre |
| --- | --- | --- |
| Couverture de lignes (JaCoCo) | 80 % | Domaine des modules et objets valeur partagés |
| Score de mutation (PIT, mutateurs `STRONGER`) | 85 % | Même périmètre |
| Violations d'accessibilité (axe) | 0 | Pages testées de bout en bout |
| Formatage | Aucun écart | Java (Spotless), TypeScript et HTML (Prettier, ESLint) |

La couverture dit quelles lignes sont exécutées. Le score de mutation dit si les tests détectent une erreur dans ces lignes. Exemple réel : PIT a montré qu'un test exécutait `Montant.estNul()` sans jamais vérifier le cas d'un montant non nul. La couverture était pourtant complète.

## Base de données réelle

Les tests d'intégration démarrent PostgreSQL avec Testcontainers et le même script d'initialisation que Docker Compose. Les migrations s'exécutent avec le rôle propriétaire, l'application avec un rôle restreint, comme en production. Un test vérifie que l'application ne peut ni créer ni modifier une table.

## Sécurité testée comme un navigateur

Les tests d'intégration envoient le jeton CSRF comme Angular : un cookie `XSRF-TOKEN` et l'en-tête `X-XSRF-TOKEN`. Le raccourci `csrf()` de Spring Security Test n'est pas utilisé, car il remplace durablement le dépôt de jetons du contexte partagé et masquerait un cookie absent. Les tests de bout en bout tournent sur le JAR sans profil de développement, avec des cookies `Secure`, et des comptes de démonstration dont le mot de passe est généré à chaque exécution de la CI.

## Intégration continue

| Job | Contenu |
| --- | --- |
| Build et tests | Front (ESLint, Prettier, Vitest, build), tests unitaires et d'intégration, Modulith, ArchUnit, Spotless, JaCoCo. Rapport des tests publié sur la pull request |
| Tests de mutation | PIT avec seuil, rapport HTML publié |
| Image et chaîne d'approvisionnement | Image construite, utilisateur non root vérifié, Trivy bloquant sur l'image et le front, rapport SARIF, SBOM CycloneDX publiés |
| Tests de bout en bout | Image de l'application et PostgreSQL démarrés avec des comptes de démonstration, une clé de double authentification et un secret TOTP éphémères, Playwright et axe, rapport publié. Les tests calculent les codes TOTP et ne réutilisent jamais un pas déjà accepté pour un compte |
| SonarQube Cloud | Analyse statique et porte qualité, active dès que le jeton d'analyse est configuré |
| Recherche de secrets | gitleaks sur tout l'historique |
| CodeQL | Analyse de sécurité du Java, du TypeScript et des workflows |

Dependabot propose chaque semaine les mises à jour Maven, npm, GitHub Actions et Docker Compose.

## Lancer les tests

```bash
./mvnw verify                                      # tout sauf mutation et bout en bout
./mvnw -Dskip.frontend=true test-compile pitest:mutationCoverage   # mutation
```

Bout en bout, l'application tournant sur le port 8080 avec les comptes de démonstration (variable `DENTAFLOW_DEMO_MOT_DE_PASSE`) :

```bash
cd frontend && npm run e2e
```
