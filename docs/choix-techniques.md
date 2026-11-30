# Choix techniques

Chaque décision importante du projet est écrite avec son contexte. Cette page résume les principales.

| Sujet | Choix | Alternative | Raison | Compromis accepté |
| --- | --- | --- | --- | --- |
| Architecture | Monolithe modulaire Spring Modulith | Microservices | Domaines fortement liés, transactions locales, un seul déploiement | Montée en charge de l'application entière |
| Front | Angular servi dans le JAR | Front déployé à part | Une seule origine, un seul artefact | Build plus long |
| Base de données | Rôle de migration et rôle applicatif séparés | Un seul compte | Moindre privilège : l'application ne peut pas modifier le schéma | Deux comptes à configurer |
| Tests | PostgreSQL réel avec Testcontainers | Base en mémoire | Mêmes contraintes et mêmes droits qu'en production | Docker requis pour les tests |

<!--
Lignes à publier quand le code correspondant existe.

| Sujet | Choix | Alternative | Raison | Compromis accepté |
| --- | --- | --- | --- | --- |
| Agenda | Contrainte d'exclusion PostgreSQL et verrou optimiste | Contrôle applicatif seul | Garantie en base, même en cas d'accès concurrents | Dépendance à PostgreSQL |
| Audit | Appel synchrone, ajout seul garanti par PostgreSQL, chaînage SHA-256 | Événement asynchrone | Aucun accès non tracé, altération détectable | Une écriture par lecture de dossier |
| Facturation | Factures immuables, numérotation continue, avoirs | Statut d'annulation | Règles de facturation françaises | Création des factures sérialisée |
| Authentification | Session `HttpOnly`, CSRF, Argon2id, MFA TOTP | Jeton JWT dans le navigateur | Révocation immédiate, cookie inaccessible au JavaScript | État de session côté serveur |
-->
