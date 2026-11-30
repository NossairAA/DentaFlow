# Architecture de DentaFlow

<!-- Version publique de l'architecture. Chaque affirmation doit être vérifiable dans le code. Ajouter securite.md et exploitation.md quand ces sujets existent. -->

<!--
Brouillon à publier quand les modules existent dans le code.

## Vue d'ensemble

DentaFlow est un monolithe modulaire : une application Spring Boot, une base PostgreSQL, un JAR. Chaque domaine métier est un module Spring Modulith. Un test d'architecture vérifie qu'aucun module n'accède aux classes internes d'un autre.

## Composants

| Module | Responsabilité |
| --- | --- |
| patients | Dossier, antécédents, allergies, consentements |
| agenda | Praticiens, fauteuils, rendez-vous, anti double-réservation |
| odontogramme | Schéma dentaire en notation FDI, historique des actes par dent |
| traitements | Plans de traitement et devis |
| facturation | Factures, paiements partiels, reste à charge |
| rappels | Rappels de rendez-vous planifiés |
| documents | Radios, ordonnances et devis en PDF |
| securite | Rôles et journal des accès aux dossiers |

Les modules communiquent par API publique ou par événements internes, par exemple un rendez-vous terminé qui déclenche la création d'une facture.
-->
