# Architecture de DentaFlow

<!-- Version publique de l'architecture. Chaque affirmation doit être vérifiable dans le code. Ajouter securite.md et exploitation.md quand ces sujets existent. -->

## Vue d'ensemble

DentaFlow est un monolithe modulaire : une application Spring Boot, une base PostgreSQL, un JAR qui sert aussi le front Angular. Chaque domaine métier est un module Spring Modulith, c'est-à-dire un package de premier niveau sous `fr.dentaflow`. Le package racine d'un module est son API publique, ses sous-packages sont internes.

Chaque module déclare la liste des modules dont il peut dépendre. Le test `ArchitectureModulesTest` échoue si un module accède aux classes internes d'un autre ou dépend d'un module non autorisé. Le module `audit` ne dépend que du module partagé `commun`. La documentation des modules est générée à chaque build par Spring Modulith.

## Conventions vérifiées par test

`ReglesArchitectureTest` (ArchUnit) impose :

- l'injection par constructeur,
- la lecture de l'heure par une `Clock` injectée, jamais par `Instant.now()`,
- les contrôleurs REST dans un package `web`, sous le préfixe `/api/v1`,
- un domaine indépendant des couches web et infrastructure.

Les erreurs de l'API suivent le format `ProblemDetail` (RFC 9457) avec un champ `code` stable. Les identifiants sont des UUID version 7.

## Base de données

Deux rôles PostgreSQL : un propriétaire qui exécute les migrations Flyway, un rôle applicatif sans droit de modifier le schéma. Un test d'intégration vérifie que l'application ne peut ni créer ni modifier une table.

<!--
Brouillon à publier quand les modules contiennent leur code métier.

## Composants

| Module | Responsabilité |
| --- | --- |
| patients | Dossier, antécédents, allergies, consentements |
| agenda | Praticiens, fauteuils, rendez-vous, anti double-réservation |
| catalogue | Nomenclature fictive des actes et tarifs datés |
| odontogramme | Schéma dentaire en notation FDI, actes réalisés avec tarif figé |
| traitements | Plans de traitement et devis |
| facturation | Factures immuables, avoirs, paiements partiels, reste à charge |
| rappels | Rappels de rendez-vous planifiés |
| documents | Radios, ordonnances et devis en PDF |
| identite | Comptes, rôles, authentification, double authentification |
| audit | Journal des accès en ajout seul, chaîné par empreinte |
| commun | Module partagé : objets valeur sans logique métier |

Les modules communiquent par API publique ou par événements internes, par exemple un rendez-vous terminé qui déclenche la création d'une facture. L'audit est toujours un appel synchrone : une lecture de dossier est refusée si elle ne peut pas être journalisée.
-->
