# Choix techniques

Chaque décision importante du projet est écrite avec son contexte. Cette page résume les principales.

<!--
Lignes à publier quand le code correspondant existe.

| Sujet | Choix | Alternative | Raison | Compromis accepté |
| --- | --- | --- | --- | --- |
| Architecture | Monolithe modulaire Spring Modulith | Microservices | Domaines fortement liés, transactions locales, un seul déploiement | Montée en charge de l'application entière |
| Front | Angular servi dans le JAR | Front déployé à part | Une seule origine, un seul artefact | Build plus long |
| Agenda | Contrainte d'exclusion PostgreSQL et verrou optimiste | Contrôle applicatif seul | Garantie en base, même en cas d'accès concurrents | Dépendance à PostgreSQL |
-->
