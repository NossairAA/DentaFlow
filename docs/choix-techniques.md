# Choix techniques

Chaque décision importante du projet est écrite avec son contexte. Cette page résume les principales.

| Sujet | Choix | Alternative | Raison | Compromis accepté |
| --- | --- | --- | --- | --- |
| Architecture | Monolithe modulaire Spring Modulith | Microservices | Domaines fortement liés, transactions locales, un seul déploiement | Montée en charge de l'application entière |
| Front | Angular servi dans le JAR | Front déployé à part | Une seule origine, un seul artefact | Build plus long |
| Interface | Une feuille CSS avec variables, icônes SVG, police système, requêtes de conteneur pour l'adaptation aux petits écrans | Angular Material ou Tailwind | CSP stricte sans style en ligne, aucune dépendance ni ressource externe | Composants d'interface à écrire |
| Base de données | Rôle de migration et rôle applicatif séparés | Un seul compte | Moindre privilège : l'application ne peut pas modifier le schéma | Deux comptes à configurer |
| Tests | PostgreSQL réel avec Testcontainers | Base en mémoire | Mêmes contraintes et mêmes droits qu'en production | Docker requis pour les tests |
| Authentification | Session côté serveur, cookie `HttpOnly`, CSRF par cookie `XSRF-TOKEN` | Jeton JWT stocké dans le navigateur | Révocation immédiate, cookie inaccessible au JavaScript, une seule origine | État de session côté serveur |
| Mots de passe | Argon2id, paramètres OWASP, préfixe d'algorithme | bcrypt | Résistant aux attaques par GPU, algorithme remplaçable sans migration | Environ 19 Mio de mémoire par vérification |
| Double authentification | TOTP RFC 6238 implémenté dans le projet, secret chiffré en AES-256-GCM, codes de secours en HMAC-SHA256 | Bibliothèque TOTP tierce, support MFA de Spring Security 7 | Spring Security 7 ne fournit pas TOTP. Une centaine de lignes testées sur les vecteurs de la RFC, sans dépendance peu maintenue | Une clé maîtresse à fournir et à conserver |
| Révocation des sessions | Version de sécurité du compte vérifiée à chaque requête d'API | Attendre l'expiration | Un compte désactivé ou modifié perd l'accès immédiatement | Une lecture en base par requête |
| Image de conteneur | Dockerfile multi-étapes, couches Spring Boot, JRE Temurin Alpine épinglé par empreinte, utilisateur non root `10001` | Buildpacks, Jib | Lisible et standard, application en lecture seule, artefact testé de bout en bout | Correctifs Alpine appliqués à la construction, image non reproductible au bit près |
| Chaîne d'approvisionnement | Trivy bloquant sur les vulnérabilités hautes ou critiques corrigeables, SBOM CycloneDX du back, du front et de l'image | Analyse informative seule | Une dépendance vulnérable ne passe pas en silence | Une CI rouge en attendant une mise à jour |
| Traçabilité des requêtes | Micrometer Tracing et pont OpenTelemetry, sans export | Identifiant maison dans le MDC | Identifiants W3C, export activable par configuration | Pas de collecteur ni de visualisation |
| Rôles | Un seul rôle par compte | Rôles cumulables | L'administrateur ne peut pas cumuler un accès aux données de santé | Deux comptes pour une personne à deux fonctions |
| Facturation | Factures immuables en base, numérotation continue par compteur annuel, correction par avoir | Statut d'annulation et séquence PostgreSQL | Règles de facturation françaises, aucun trou de numérotation | Création des factures et des avoirs sérialisée |
| Réaction à un événement | Écouteur `@ApplicationModuleListener` asynchrone, après validation, rejoué depuis le registre Spring Modulith | Appel direct d'un module à l'autre | Le module qui publie ignore ses consommateurs, un échec ne remonte pas à l'utilisateur | La facture apparaît quelques millisecondes après la fin du rendez-vous |
| Paiement | En-tête `Idempotency-Key` unique en base, facture verrouillée pendant le règlement | Contrôle du double clic dans l'écran | Aucun double paiement, même après une coupure réseau ou entre deux postes | Une écriture sérialisée par facture |

<!--
Lignes à publier quand le code correspondant existe.

| Sujet | Choix | Alternative | Raison | Compromis accepté |
| --- | --- | --- | --- | --- |
| Agenda | Contrainte d'exclusion PostgreSQL et verrou optimiste | Contrôle applicatif seul | Garantie en base, même en cas d'accès concurrents | Dépendance à PostgreSQL |
| Audit | Appel synchrone, ajout seul garanti par PostgreSQL, chaînage SHA-256 | Événement asynchrone | Aucun accès non tracé, altération détectable | Une écriture par lecture de dossier |
-->
