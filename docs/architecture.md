# Architecture de DentaFlow

<!-- Version publique de l'architecture. Chaque affirmation doit être vérifiable dans le code. Ajouter securite.md et exploitation.md quand ces sujets existent. -->

## Vue d'ensemble

DentaFlow est un monolithe modulaire : une application Spring Boot, une base PostgreSQL, un JAR qui sert aussi le front Angular. Chaque domaine métier est un module Spring Modulith, c'est-à-dire un package de premier niveau sous `fr.dentaflow`. Le package racine d'un module est son API publique, ses sous-packages sont internes.

Chaque module déclare la liste des modules dont il peut dépendre. Le test `ArchitectureModulesTest` échoue si un module accède aux classes internes d'un autre ou dépend d'un module non autorisé. Le module `audit` ne dépend que du module partagé `commun`. Le module `patients` dépend d'`audit` et de l'API publique d'`identite`, pour connaître l'utilisateur connecté. Le module `agenda` dépend de l'API publique de `patients`, d'`audit` et d'`identite`, qui lui fournit aussi un annuaire des comptes en lecture seule. Le module `catalogue` dépend d'`audit` et d'`identite`. Le module `odontogramme` dépend des API publiques de `patients`, d'`agenda`, de `catalogue` et d'`identite`, et d'`audit`. Le module `facturation` dépend des API publiques d'`agenda`, d'`odontogramme`, de `patients` et d'`identite`, et d'`audit`. Aucun module ne dépend de `facturation`. `identite` ne dépend d'aucun module métier. La documentation des modules est générée à chaque build par Spring Modulith.

## Conventions vérifiées par test

`ReglesArchitectureTest` (ArchUnit) impose :

- l'injection par constructeur,
- la lecture de l'heure par une `Clock` injectée, jamais par `Instant.now()`,
- les contrôleurs REST dans un package `web`, sous le préfixe `/api/v1`,
- un domaine indépendant des couches web et infrastructure.

Les erreurs de l'API suivent le format `ProblemDetail` (RFC 9457) avec un champ `code` stable. Les identifiants sont des UUID version 7.

## Sécurité

Le module `identite` porte les comptes et la configuration Spring Security de toute l'application.

- **Session côté serveur.** Connexion par `POST /api/v1/session`. Le cookie de session est `HttpOnly`, `Secure` et `SameSite=Lax`. Son identifiant change à chaque connexion. La session expire après 30 minutes d'inactivité et au plus tard 10 heures après la connexion.
- **Double authentification.** TOTP (RFC 6238) obligatoire pour le dentiste et l'administrateur, facultatif pour les autres rôles. Sur un compte qui l'a activée, le mot de passe n'ouvre qu'une session intermédiaire sans rôle, valable 5 minutes, et `POST /api/v1/session/verification-mfa` ouvre la session complète avec un nouvel identifiant. Le secret est chiffré en AES-256-GCM avec une clé fournie par `DENTAFLOW_MFA_CLE`, lié au compte par donnée associée. Un pas déjà accepté est refusé. Les codes faux comptent dans le verrouillage, et le compteur n'est remis à zéro qu'après le second facteur. Dix codes de secours à usage unique, stockés en HMAC-SHA256. Le QR code d'enrôlement est un SVG produit côté serveur, compatible avec la CSP.
- **Révocation.** Chaque compte porte une version de sécurité, incrémentée à chaque changement de mot de passe, de rôle, d'activation ou de double authentification, et au verrouillage par des codes faux. Un filtre la compare à celle de la session pour chaque requête d'API, et ferme la session si elle a changé.
- **CSRF.** Toute requête qui modifie un état porte l'en-tête `X-XSRF-TOKEN`, égal au cookie `XSRF-TOKEN` lu par Angular.
- **Mots de passe.** Argon2id (19 Mio, 2 itérations), politique de 12 caractères minimum avec refus des mots de passe courants. Verrouillage de 15 minutes après 5 échecs, limitation des échecs par adresse IP, message d'échec unique et durée de réponse égalisée.
- **Autorisations.** Refus par défaut : toute route `/api/**` exige un rôle, sauf l'état de la session, la connexion et les informations publiques. Une connexion incomplète ne donne aucun rôle : second facteur attendu, mot de passe provisoire à changer ou double authentification imposée à activer. Chaque étape n'ouvre que ses propres routes. Les refus sont des `ProblemDetail` avec un code stable, jamais des redirections.
- **En-têtes.** CSP stricte sans script ni style en ligne, `frame-ancestors 'none'`, HSTS sur HTTPS, `nosniff`, `Referrer-Policy`, `Permissions-Policy`.

Les tests `IdentiteIT` et `MfaIT` vérifient ces comportements sur l'application complète et PostgreSQL, et `IdentiteModuleIT` démarre le module avec sa seule dépendance métier, `audit`, grâce à `@ApplicationModuleTest`.

## Journal d'audit

Le module `audit` tient un journal en ajout seul, appelé de façon synchrone par les autres modules à travers son interface publique `JournalAudit`.

- **Deux modes d'écriture.** Une modification écrit son entrée dans sa propre transaction (propagation `MANDATORY`) : les deux réussissent ou échouent ensemble. Une lecture ou un événement de connexion l'écrit dans une transaction propre (`REQUIRES_NEW`), validée avant de continuer.
- **Ajout seul garanti par PostgreSQL.** Le rôle applicatif n'a que `INSERT` et `SELECT` sur la table `entree_audit`. Des déclencheurs refusent `UPDATE`, `DELETE` et `TRUNCATE` à tous les rôles, propriétaire compris. L'accès passe par `JdbcClient`, sans entité JPA.
- **Chaînage SHA-256.** Chaque entrée porte l'empreinte de son contenu canonique, qui inclut l'empreinte de l'entrée précédente, et un numéro sans trou. Les écritures sont sérialisées par un verrou consultatif PostgreSQL. L'administrateur lance une vérification qui recalcule toute la chaîne et signale la première entrée altérée, supprimée ou insérée.
- **Contenu.** Acteur avec son nom et son rôle figés au moment de l'action, action, ressource, résultat, motif d'échec et adresse IP. Le module `audit` ne dépend que de `commun` : il ne lit jamais les comptes.

Le test `JournalAuditIT` vérifie ces garanties sur PostgreSQL, y compris la détection d'une modification faite par le propriétaire après désactivation du déclencheur. `AuditModuleIT` démarre le module seul.

Limite : le chaînage détecte une altération mais ne l'empêche pas. Un administrateur de la base peut réécrire toute la chaîne, ce qu'un ancrage externe des empreintes empêcherait.

## Dossier patient

Le module `patients` porte l'identité, les coordonnées et le dossier médical : antécédents, allergies et consentements.

- **Deux ressources pour deux publics.** `GET /api/v1/patients/{id}` renvoie l'identité et les coordonnées au dentiste, à l'assistant et à la secrétaire. `GET /api/v1/patients/{id}/dossier-medical` renvoie le dossier médical au dentiste et à l'assistant seulement. La réponse destinée au secrétariat ne contient aucun champ médical : elle n'est pas filtrée, elle n'en a pas. L'administrateur reçoit 403 sur toutes les routes du module.
- **Écriture médicale.** Seul le dentiste ajoute un antécédent, une allergie ou un consentement, contrôlé par `@PreAuthorize` sur chaque route.
- **Audit de chaque accès.** Chaque lecture, recherche ou modification écrit une entrée dans le journal avec l'identifiant du patient. Une lecture est refusée si son entrée ne peut pas être écrite. Une modification est annulée avec elle. La recherche est journalisée sans le texte saisi.
- **Rien n'est supprimé.** Un dossier s'archive et passe en lecture seule. Une allergie ou un antécédent se retire avec un motif, un consentement se révoque. L'entrée reste en base avec son auteur.
- **Concurrence.** La modification de l'identité porte la version lue. Une version périmée est refusée avec le code `MODIFICATION_CONCURRENTE`. Un index unique partiel interdit deux allergies actives à la même substance.
- **Recherche.** Par préfixe du nom ou du prénom, sur des colonnes normalisées par l'application, en minuscules et sans accents.

Le module expose aux autres modules l'interface `RepertoirePatients`, qui ne renvoie qu'une identité courte. Les tests `PatientsIT` et `AuditPatientsIndisponibleIT` vérifient la matrice des rôles, l'absence de donnée médicale pour le secrétariat, l'audit de chaque accès et le refus d'une lecture quand le journal est indisponible.

## Agenda

Le module `agenda` porte les praticiens, les fauteuils et les rendez-vous.

- **Anti double-réservation en base.** Trois contraintes d'exclusion PostgreSQL (`btree_gist`) interdisent deux rendez-vous actifs qui se chevauchent pour un même praticien, un même fauteuil ou un même patient, sur l'intervalle semi-ouvert `[début, fin)`. Un rendez-vous annulé ou manqué libère son créneau. Le service force l'écriture dans la transaction et traduit la contrainte violée en erreur `AGENDA_CRENEAU_INDISPONIBLE` qui nomme la ressource occupée. Aucune vérification préalable en Java : seule la base tient face à deux réservations concurrentes, ce que vérifie `ConcurrenceReservationIT` avec deux transactions parallèles.
- **Verrou optimiste.** Chaque modification porte la version lue. Une version périmée est refusée avec `MODIFICATION_CONCURRENTE`.
- **Cycle de vie.** PLANIFIE vers ARRIVE, ANNULE ou ABSENT, ARRIVE vers EN_COURS, EN_COURS vers TERMINE. Toute autre transition est refusée. Commencer est réservé au dentiste et à l'assistant, terminer au dentiste. L'administrateur n'a accès à aucun rendez-vous.
- **Règles de créneau.** Début au quart d'heure, durée de 15 minutes à 4 heures, dans les horaires d'ouverture du cabinet lus en configuration (`dentaflow.agenda.horaires`), en heure de Paris, ni dans le passé ni au-delà de 12 mois.
- **Audit.** Un rendez-vous révèle qu'une personne est patiente du cabinet : chaque lecture et chaque modification est journalisée, et une lecture est refusée si le journal est indisponible. La consultation d'une journée est journalisée sans nom de patient.
- **Événements.** `RendezVousPlanifie`, `RendezVousDeplace`, `RendezVousAnnule` et `RendezVousTermine` sont publiés dans la transaction de la commande, pour les rappels à venir et pour la facturation, qui réagit à `RendezVousTermine`.
- **Grille de l'agenda.** `GET /api/v1/agenda/horaires` expose les plages d'ouverture et les règles de durée. `GET /api/v1/agenda/rendez-vous?du=&au=` lit une période d'une semaine au plus en une seule consultation journalisée, pour la vue semaine. Le front en déduit la grille horaire et calcule, dans des fonctions pures testées à part, les places possibles d'un déplacement : praticien, patient et au moins un fauteuil libres. Ce calcul n'est qu'une aide à la saisie : la base reste seule juge à l'écriture.
- **Praticien rattaché à un compte.** Un praticien est lié à un compte dentiste actif, vérifié par l'interface `AnnuaireComptes` d'`identite`. Le motif d'un rendez-vous est choisi dans une liste fermée, sans texte libre.

Les tests `AgendaIT`, `ConcurrenceReservationIT` et `AuditAgendaIndisponibleIT` vérifient ces garanties sur PostgreSQL.

## Catalogue des actes

Le module `catalogue` porte une nomenclature fictive inspirée de la CCAM et des tarifs datés.

- **Acte.** Code au format de la CCAM, quatre lettres puis trois chiffres, unique et jamais modifié. Un acte porte ou non sur une dent, est invasif ou non, et se désactive sans être supprimé.
- **Tarifs sans rétroactivité.** Un tarif ne change jamais : un nouveau prix est un nouveau tarif, qui commence au plus tôt le lendemain et termine le précédent la veille. Le tarif du jour reste ainsi stable toute la journée. Seul le dernier tarif, s'il n'a pas commencé, peut être retiré. La base de remboursement ne dépasse pas le montant.
- **Garantie en base.** Une contrainte d'exclusion PostgreSQL sur `daterange(debut, fin, '[]')` interdit deux tarifs d'un même acte valables le même jour. Elle est différée à la validation de la transaction, car le nouveau tarif est inséré avant que la fin du précédent soit posée.
- **Rôles.** Les quatre rôles lisent le catalogue. Seul l'administrateur le gère, avec la version lue de l'acte pour chaque modification. Chaque modification est journalisée. La lecture ne l'est pas : le catalogue ne contient aucune donnée de patient.
- **API publique.** `CatalogueActes.tarifEnVigueur(code, date)` renvoie le code, le libellé, les caractéristiques, le montant et la base applicables à une date, ou rien si l'acte est inconnu ou désactivé. Le schéma dentaire s'en sert pour figer le tarif d'un acte réalisé.

Les tests `ActeCatalogueTest` et `CatalogueIT` vérifient ces règles, la matrice des rôles, l'audit et la contrainte d'exclusion sur PostgreSQL.

## Schéma dentaire et actes

Le module `odontogramme` porte les constats d'état des dents et les actes réalisés.

- **Notation FDI.** Dents 11 à 48 pour la denture permanente, 51 à 85 pour la denture temporaire, contrôlées par le domaine et par une contrainte `CHECK` en base.
- **Constats.** Le constat d'un assistant attend la validation d'un dentiste, celui d'un dentiste est validé d'office. L'état courant d'une dent n'est pas stocké : c'est celui de son dernier constat validé.
- **Tarif figé.** Le client n'envoie jamais de prix. À l'enregistrement, le service lit `CatalogueActes.tarifEnVigueur(code, aujourd'hui)` et recopie code, libellé, montant et base de remboursement dans l'acte.
- **Acte pendant une séance en cours.** L'agenda expose l'interface `SeancesDeSoin`. Un acte ne s'enregistre que si le rendez-vous concerne le patient, est EN_COURS et que l'utilisateur est le praticien de ce rendez-vous. `verrouiller` lit le rendez-vous avec un verrou partagé (`FOR SHARE`) jusqu'à la fin de la transaction : le rendez-vous ne peut pas passer à TERMINE entre la vérification et l'écriture de l'acte, et la facture le verra. Pour éviter un cycle, `agenda` ne dépend d'aucun module qui dépend du schéma dentaire.
- **Ajout seul garanti par PostgreSQL.** Un acte n'est jamais modifié. Des déclencheurs refusent `UPDATE`, `DELETE` et `TRUNCATE` sur `acte_realise`, et le rôle applicatif n'a pas ces droits. Une erreur se corrige par un acte d'annulation, enregistré par l'auteur de l'acte tant que le rendez-vous est en cours. Un index unique partiel interdit deux annulations du même acte.
- **Rôles et audit.** Lecture et constats : dentiste et assistant. Validation des constats, actes et annulations : dentiste. Chaque lecture et chaque écriture est journalisée, et une lecture est refusée si le journal est indisponible.
- **Acte oublié.** Après la fin du rendez-vous, son praticien peut ajouter un acte oublié pendant 7 jours, avec un motif obligatoire. L'acte prend le tarif et la date du jour du soin. `SeanceDeSoin.termineLe` donne la fin du rendez-vous. L'ajout publie l'événement `ActeAjouteApresSeance`.
- **API publique.** `ActesRealises.facturables(rendezVousId)` renvoie les actes non annulés d'un rendez-vous à leur tarif figé, pour la facturation.

Les tests `SchemaDentaireDomaineTest` et `SchemaDentaireIT` vérifient ces règles sur PostgreSQL, dont le verrou partagé, observé depuis une seconde connexion.

## Facturation

Le module `facturation` émet les factures, enregistre les paiements et les avoirs, et calcule le reste dû.

- **Émission par événement.** L'agenda publie `RendezVousTermine` dans la transaction qui termine le rendez-vous. Un écouteur `@ApplicationModuleListener` de `facturation` s'exécute après la validation de cette transaction, dans un autre fil et dans sa propre transaction (`@EnableAsync`). Il lit les actes par `ActesRealises`, le patient par `RepertoirePatients` et le praticien par `SeancesDeSoin.lire`. Pas d'acte, pas de facture. Seuls les actes absents de toute facture sont facturés : le rejeu est sans effet. Si l'émission échoue, la publication reste incomplète dans le registre Spring Modulith et elle est rejouée au redémarrage.
- **Facture complémentaire.** `facturation` écoute aussi `ActeAjouteApresSeance`. Les deux écouteurs appellent la même routine. Elle facture les actes du rendez-vous qui ne figurent sur aucune facture, dans une facture complémentaire qui référence la facture initiale et la laisse intacte. Un verrou consultatif PostgreSQL par rendez-vous (`pg_advisory_xact_lock`) sérialise les émissions simultanées. Un index unique partiel garantit une seule facture initiale par rendez-vous.
- **Facture immuable.** Lignes, montants, patient, praticien, taux de prise en charge et numéro sont figés à l'émission. Des déclencheurs PostgreSQL refusent `UPDATE`, `DELETE` et `TRUNCATE` sur les factures, les lignes, les paiements et les avoirs. L'état de règlement n'est jamais stocké : il se calcule à partir des paiements et des avoirs.
- **Numérotation sans trou.** Un compteur par série (`F` pour les factures, `A` pour les avoirs) et par année, incrémenté par une seule instruction `INSERT … ON CONFLICT DO UPDATE … RETURNING` dans la transaction qui émet. Une transaction annulée rend son numéro.
- **Prise en charge fictive.** Taux unique et configurable, recopié dans chaque facture. La part prise en charge est calculée par ligne et arrondie au centime.
- **Paiements idempotents.** L'en-tête `Idempotency-Key` est obligatoire et unique en base. Un renvoi avec la même clé renvoie le premier paiement, sans en créer un second. Un paiement ou un avoir verrouille la facture (`SELECT … FOR UPDATE`) avant de lire le reste dû : deux règlements simultanés ne peuvent pas le dépasser ensemble.
- **Rôles et audit.** Dentiste et secrétariat. Chaque lecture et chaque écriture est journalisée.

`FacturationDomaineTest`, `FacturationIT` et `FactureComplementaireIT` vérifient ces règles sur PostgreSQL, dont l'émission asynchrone, le rejeu, une transaction annulée sans trou de numérotation, deux paiements simultanés et des émissions simultanées sur un même rendez-vous.

## Base de données

Deux rôles PostgreSQL : un propriétaire qui exécute les migrations Flyway, un rôle applicatif sans droit de modifier le schéma. Un test d'intégration vérifie que l'application ne peut ni créer ni modifier une table, ni supprimer un compte, une ligne du dossier patient ou de l'agenda : un compte se désactive, un dossier s'archive, un rendez-vous s'annule. `SchemaDentaireIT` vérifie qu'un acte réalisé ne peut être ni modifié ni supprimé, `FacturationIT` qu'une facture, un paiement ou un avoir ne peut être ni modifié ni supprimé.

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

## Livraison et exploitation

- **Image de conteneur.** Le [`Dockerfile`](../Dockerfile) reprend le JAR construit par Maven, l'extrait en couches Spring Boot, puis le copie sur un JRE Temurin 25 Alpine épinglé par empreinte. L'application s'exécute avec l'utilisateur `10001`, sans shell, et ses fichiers appartiennent à root. Une sonde de santé interroge `/actuator/health/liveness`.
- **Chaîne d'approvisionnement.** La CI analyse l'image et les dépendances du front avec Trivy, publie le rapport dans l'onglet Sécurité de GitHub et échoue sur toute vulnérabilité haute ou critique qui a un correctif. Les SBOM CycloneDX du back, du front et de l'image sont publiés à chaque build. Le SBOM du back est aussi embarqué dans le JAR.
- **Traces.** Chaque requête reçoit un identifiant de trace W3C par Micrometer Tracing et le pont OpenTelemetry. Les logs JSON au format ECS portent `traceId` et `spanId`. Une erreur interne renvoie son `traceId` au client, sans aucun détail technique. Aucune trace n'est exportée.
- **Bout en bout.** Les tests Playwright de la CI s'exécutent contre l'image construite.
