# Guide d'utilisation de DentaFlow

<!-- Guide destiné aux utilisateurs. Une section par fonctionnalité visible, avec captures dans docs/images/. Ne décrire que ce qui existe. -->

<!-- Sections à ajouter au fil des fonctionnalités : le parcours en un coup d'œil, premiers pas. -->

Toutes les données présentées dans l'application et dans ce guide sont fictives.

## Bandeau de démonstration

Un bandeau en haut de chaque page rappelle que l'application est une démonstration et qu'aucune donnée de santé réelle ne doit y être saisie. Sur un téléphone, il est raccourci à sa première phrase.

## Disposition des écrans

Avant la connexion, l'écran est partagé en deux : la présentation de l'application à gauche, le formulaire de connexion à droite.

Une fois connecté, une barre latérale à gauche porte le menu, votre nom, votre rôle et le bouton « Se déconnecter ». Sur un écran étroit, comme un téléphone, cette barre devient un bandeau fixe en haut de la page avec un bouton « Menu ». Ce bouton déplie le menu, votre nom et la déconnexion. Le menu se replie dès que vous choisissez une page.

Sur un écran étroit, les tableaux se présentent en cartes : une carte par ligne, chaque valeur précédée de son libellé.

### Formulaires

Tous les champs sont obligatoires, sauf ceux marqués « facultatif » à côté de leur libellé. Les exemples grisés dans un champ vide montrent le format attendu. Ils ne sont pas enregistrés.

Si un formulaire est incomplet, chaque champ en défaut est encadré en rouge avec un message en dessous, et le curseur se place sur le premier champ à corriger. Les dates de naissance et de signature ne peuvent pas être dans le futur.

En bas de la barre latérale, ou du panneau de présentation avant la connexion, l'application indique si elle communique avec son serveur :

- « API disponible », suivi de la version de l'application,
- « API indisponible » si le serveur ne répond pas.

## Qui fait quoi

Chaque compte a un seul rôle.

| Rôle | Accès actuel |
| --- | --- |
| Dentiste | Patients : identité, archivage, lecture et saisie du dossier médical. Schéma dentaire : constats validés d'office, validation des constats de l'assistant, actes réalisés pendant ses rendez-vous. Agenda : prise, déplacement, annulation, début et fin d'un rendez-vous, ajout d'un acte oublié dans les 7 jours. Facturation : factures, paiements et avoirs. Catalogue des actes en lecture. Mot de passe, double authentification obligatoire |
| Assistant dentaire | Patients : identité et lecture du dossier médical. Schéma dentaire : lecture et constats à faire valider par un dentiste. Agenda : prise, déplacement, annulation et début d'un rendez-vous. Catalogue des actes en lecture. Mot de passe, double authentification facultative |
| Secrétaire | Patients : identité, coordonnées et archivage, sans aucune donnée médicale. Agenda : prise, déplacement, annulation, arrivée et absence. Facturation : factures, paiements et avoirs. Catalogue des actes en lecture. Mot de passe, double authentification facultative |
| Administrateur | Gestion des comptes du cabinet, des praticiens et des fauteuils, du catalogue des actes, journal d'audit, mot de passe, double authentification obligatoire. Aucun accès aux patients, aux rendez-vous ni aux données de santé |

L'assistant n'a pas accès à la facturation.

## Se connecter

Toutes les pages demandent une connexion. Saisissez votre identifiant et votre mot de passe, puis choisissez « Se connecter ». L'identifiant ne tient pas compte des majuscules.

Si votre compte a activé la double authentification, l'écran « Vérification en deux étapes » demande ensuite le code à six chiffres affiché par votre application d'authentification. Sans votre téléphone, choisissez « Utiliser un code de secours » et saisissez l'un de vos codes de secours. Vous avez 5 minutes pour saisir le code. « Changer de compte » abandonne la connexion en cours.

En cas d'erreur, le message est volontairement le même dans tous les cas : identifiant inconnu, mot de passe incorrect ou compte verrouillé. Il ne révèle rien sur l'existence d'un compte.

- Après 5 mots de passe ou codes incorrects de suite, le compte est verrouillé pendant 15 minutes. Se reconnecter avec le mot de passe ne remet pas ce compteur à zéro : seul un code correct le fait. Un administrateur peut déverrouiller le compte plus tôt.
- Un code déjà utilisé n'est jamais accepté une seconde fois. Attendez le code suivant de l'application.
- Après de nombreux échecs depuis le même poste, les connexions sont refusées pendant quelques minutes.
- La session se ferme après 30 minutes sans activité, et au plus tard 10 heures après la connexion. Elle se ferme aussi si un administrateur désactive votre compte, change votre rôle ou réinitialise votre mot de passe ou votre double authentification. L'application vous ramène alors à la connexion avec un message.

Pour quitter, choisissez « Se déconnecter » sous votre nom, dans la barre latérale.

## Accueil

L'accueil vous salue par votre nom et rappelle votre rôle. Il présente les modules sous forme de tuiles. Le dentiste, l'assistant et la secrétaire y trouvent un accès direct aux dossiers patients, à l'agenda et au catalogue des actes. Le dentiste et la secrétaire y trouvent aussi la facturation. L'administrateur y trouve un accès direct à la gestion des comptes, aux praticiens et fauteuils, au catalogue des actes et au journal d'audit.

## Dossiers patients

Choisissez « Patients » dans le menu. Toutes les données sont fictives. La démonstration contient 80 patients de 3 à 92 ans, dont des enfants rattachés à un parent (même nom, même adresse), avec des allergies, des antécédents et des consentements cohérents avec leur âge. Chaque consultation, recherche ou modification d'un dossier est inscrite au journal d'audit, avec votre nom et votre rôle.

### Rechercher et créer un patient

La liste présente les dossiers actifs par ordre alphabétique, par pages de 20, avec l'âge du patient à côté de sa date de naissance. Cliquez n'importe où sur une ligne pour ouvrir le dossier.

La recherche se lance pendant la frappe, dès 2 lettres, sans bouton à cliquer. Le nombre de dossiers trouvés s'affiche sous le champ. La recherche porte sur le début du nom ou du prénom et ne tient compte ni des accents ni des majuscules : « elo » trouve « Élodie ». La croix dans le champ efface la recherche. Cochez « Inclure les dossiers archivés » pour les voir aussi.

« Nouveau dossier », en haut à droite, ouvre le formulaire de création au-dessus de la liste. Il est organisé en deux groupes : l'identité (nom, prénom, date de naissance, obligatoires) et les coordonnées (téléphone, courriel, adresse postale, facultatifs). « Annuler » referme le formulaire sans rien enregistrer. Le dossier s'ouvre une fois créé.

### Identité et coordonnées

L'en-tête de la fiche rappelle le nom, la date de naissance avec l'âge et l'état du dossier. Pour le dentiste et l'assistant, un encadré rouge sous l'en-tête liste les allergies en vigueur avec leur sévérité.

La fiche affiche l'identité et les coordonnées en lecture. Le téléphone et le courriel sont cliquables pour appeler ou écrire. Le dentiste, l'assistant et la secrétaire choisissent « Modifier » pour passer en édition, puis « Enregistrer » pour valider, ou « Annuler » pour revenir aux valeurs d'origine. Si un collègue a modifié le dossier entre-temps, l'enregistrement est refusé avec le message « La donnée a été modifiée entre-temps » : rechargez la page, puis refaites votre saisie.

### Dossier médical (dentiste et assistant)

Sous l'identité, le dentiste et l'assistant voient trois blocs : allergies, antécédents et consentements. Sur un grand écran, ils sont disposés sur deux colonnes. La secrétaire ne les voit pas, et le serveur refuse de les lui transmettre.

Seul le dentiste ajoute une entrée, avec le bouton « Nouvelle allergie », « Nouvel antécédent » ou « Nouveau consentement » de chaque bloc. Le formulaire s'ouvre dans le bloc et se referme une fois l'entrée ajoutée :

- une allergie : substance et sévérité, légère, modérée ou sévère, choisie d'un clic. Le champ substance propose des substances courantes, mais la saisie reste libre. Une substance déjà présente est refusée,
- un antécédent : type (médical, chirurgical, traitement en cours, autre), description de 500 caractères au plus avec un compteur, et date facultative,
- un consentement signé par le patient : objet (soins conservateurs, chirurgie, implantologie, orthodontie, anesthésie) et date de signature, préremplie avec la date du jour.

Rien n'est supprimé du dossier. Une allergie ou un antécédent saisi par erreur se retire avec « Retirer » : le motif est demandé juste sous l'entrée concernée, et l'entrée reste visible, barrée, avec la date, le motif et le nom de son auteur. Un consentement se révoque avec « Révoquer », puis « Confirmer la révocation ». Il reste affiché comme « Révoqué ».

### Archiver un dossier (dentiste et secrétaire)

« Archiver le dossier », sous l'identité, demande une confirmation. Un dossier archivé reste consultable, mais il passe définitivement en lecture seule : identité, coordonnées et dossier médical ne peuvent plus être modifiés. Il n'apparaît plus dans la liste, sauf si « Inclure les dossiers archivés » est coché.

## Agenda

Choisissez « Agenda » dans le menu. L'agenda se présente comme un agenda en ligne, en deux vues :

- **Jour** : une colonne par praticien, pour voir tout le cabinet. La liste des praticiens peut n'en afficher qu'un.
- **Semaine** : une colonne par jour ouvert du lundi au samedi, pour le praticien choisi dans la liste. Le numéro du jour courant est entouré.

Une ligne correspond à un quart d'heure, avec une ligne marquée à chaque heure. Chaque rendez-vous est placé à son heure, à la hauteur de sa durée. Un rendez-vous court affiche le patient et l'horaire, un rendez-vous plus long ajoute le motif et le fauteuil. Sa couleur indique son état : bleu pour planifié, orange pour arrivé, violet pour en cours, vert pour terminé. Les rendez-vous passés sont estompés. Pour aujourd'hui, une ligne rouge marque l'heure courante. Les heures où le cabinet est fermé, par exemple le samedi après-midi, sont hachurées.

La barre du haut regroupe la navigation :

- « Aujourd'hui » revient au jour courant, les flèches passent au jour ou à la semaine précédente ou suivante,
- un clic sur le titre de la période ouvre un mini-calendrier pour choisir n'importe quel jour,
- « Jour » et « Semaine » changent de vue, « Nouveau rendez-vous » ouvre la prise.

Raccourcis clavier, hors des champs de saisie : `T` aujourd'hui, `J` vue jour, `S` vue semaine, flèches gauche et droite pour la période, `Échap` pour fermer le mini-calendrier ou le panneau. Ils sont rappelés sous la grille.

Chaque consultation de l'agenda est inscrite au journal d'audit, sans le nom des patients affichés. La démonstration contient un praticien, trois fauteuils et des rendez-vous fictifs sur deux semaines.

### Prendre un rendez-vous

Cliquez sur un créneau libre de la grille : l'heure s'affiche au survol. Le panneau « Nouveau rendez-vous » s'ouvre à côté de la grille, avec le praticien, la date, l'heure, une durée de 30 minutes et un fauteuil libre déjà remplis. Pour choisir aussi la durée, maintenez le bouton de la souris sur le premier créneau et glissez vers le bas ou vers le haut : le rendez-vous en préparation suit la souris et s'arrête au rendez-vous suivant. Un rendez-vous fantôme montre sa place dans la grille. Le bouton « Nouveau rendez-vous » ouvre le même panneau sans heure choisie. Depuis la fiche d'un patient, « Nouveau rendez-vous » l'ouvre avec le patient déjà choisi.

Cherchez le patient par les premières lettres de son nom ou de son prénom, choisissez-le dans la liste, puis vérifiez le motif, l'heure, la durée, le praticien et le fauteuil.

- Le cabinet est ouvert du lundi au vendredi de 8 h 30 à 19 h et le samedi de 9 h à 13 h. Le rendez-vous doit tenir entièrement dans ces horaires. La liste des heures ne propose que les heures d'ouverture.
- L'heure tombe sur un quart d'heure, la durée va de 15 minutes à 4 heures.
- Un rendez-vous se prend à partir de maintenant et jusqu'à 12 mois à l'avance.
- Le motif se choisit dans une liste : consultation, contrôle, détartrage, soin, urgence, chirurgie, autre. Aucun texte libre, car la secrétaire voit l'agenda.
- Un praticien, un fauteuil ou un patient déjà occupé sur ce créneau est refusé, avec un message qui indique lequel. Le panneau reste ouvert pour choisir un autre créneau. Deux rendez-vous qui se suivent, par exemple 9 h à 9 h 30 puis 9 h 30 à 10 h, sont acceptés.
- Un patient dont le dossier est archivé ne peut plus recevoir de rendez-vous.

### Suivre un rendez-vous

Cliquez sur un rendez-vous : le panneau présente le patient, l'horaire, le praticien, le fauteuil, le motif, un lien vers le dossier, et les actions possibles selon son état et votre rôle :

| État | Actions | Rôles |
| --- | --- | --- |
| Planifié | « Patient arrivé », au plus tôt deux heures avant l'heure prévue | Dentiste, assistant, secrétaire |
| Planifié | « Déplacer » | Dentiste, assistant, secrétaire |
| Planifié | « Annuler le rendez-vous », en précisant s'il s'agit d'une demande du patient ou d'une décision du cabinet | Dentiste, assistant, secrétaire |
| Planifié | « Patient absent », une fois l'heure passée | Dentiste, assistant, secrétaire |
| Arrivé | « Commencer le soin » | Dentiste, assistant |
| En cours | « Schéma dentaire et actes de la séance », pour enregistrer les actes avant de terminer | Dentiste, assistant |
| En cours | « Terminer le rendez-vous » | Dentiste |
| Terminé | Lien vers la facture, avec son état et son reste dû | Dentiste, secrétaire |

Un rendez-vous annulé ou manqué libère son créneau et quitte la grille. Il reste consultable sous la grille, avec « Afficher les rendez-vous annulés ou manqués ». Aucun rendez-vous n'est supprimé. Si un collègue a modifié le rendez-vous entre-temps, l'action est refusée avec le message « La donnée a été modifiée entre-temps » : la journée se recharge après chaque action réussie.

« Échap » ou la croix ferme le panneau.

### Déplacer un rendez-vous

Choisissez « Déplacer » dans le panneau, ou faites glisser le rendez-vous planifié dans la grille avec la souris. En vue semaine, les places vertes apparaissent sur tous les jours affichés : un rendez-vous se déplace d'un jour à l'autre d'un seul geste. Un bandeau vert rappelle le rendez-vous déplacé, et la grille change d'aspect :

- en vert, les places où le rendez-vous tient entièrement, avec sa durée actuelle : le praticien est libre, le patient n'a pas d'autre rendez-vous au même moment, et au moins un fauteuil est libre,
- hachurées, les places impossibles. Les autres rendez-vous restent visibles, atténués.

Survolez une place verte pour voir le rendez-vous en aperçu, puis cliquez dessus ou déposez-y le rendez-vous. Le panneau récapitule la nouvelle place et propose le fauteuil actuel s'il est libre, sinon un autre. Choisissez « Confirmer le déplacement ». Pour une autre période, changez de jour ou de semaine pendant le déplacement : ses places vertes s'affichent. Au clavier, le panneau propose les mêmes places dans les listes « Jour » et « Nouvelle heure ».

« Abandonner le déplacement » ou « Échap » annule le déplacement sans rien modifier. Si un collègue a réservé la place entre-temps, le déplacement est refusé avec un message, et le rendez-vous reste à sa place d'origine.

La fiche d'un patient présente ses rendez-vous à venir et ses cinq derniers passages. Un clic sur la date ouvre l'agenda de ce jour.

## Schéma dentaire (dentiste et assistant)

Depuis la fiche d'un patient, choisissez « Schéma dentaire ». Pendant un rendez-vous en cours, le panneau de l'agenda propose aussi « Schéma dentaire et actes de la séance ». La secrétaire et l'administrateur n'y ont pas accès. Chaque consultation et chaque saisie est inscrite au journal d'audit. Les allergies en vigueur sont rappelées en tête de page.

### Lire l'odontogramme

Les dents sont numérotées en notation FDI : 11 à 48 pour la denture permanente, 51 à 85 pour la denture temporaire. Les boutons « Permanente » et « Temporaire » passent d'une denture à l'autre. Le schéma est vu du praticien face au patient : la droite du patient est à gauche de l'écran, comme le rappellent les repères en haut du schéma.

Le schéma dessine les deux mâchoires : le maxillaire en haut, racines vers le haut, la mandibule en bas, racines vers le bas. Une ligne pointillée marque le milieu, entre les incisives centrales. Chaque dent est dessinée selon son type, incisive, canine, prémolaire ou molaire, avec sa largeur réelle : une molaire est plus large qu'une incisive, une dent temporaire plus petite qu'une dent permanente. Elle apparaît deux fois : de profil, avec sa couronne, ses racines et la gencive, puis vue de dessus, du côté de la mastication.

L'état de chaque dent se lit de trois façons, pour ne jamais dépendre de la seule couleur :

| État | Abréviation | Dessin |
| --- | --- | --- |
| Saine | S | Dent sans marque |
| Cariée | Ca | Tache sombre sur la couronne |
| Obturée | Ob | Obturation bleutée près de la face de mastication |
| Dévitalisée | Dv | Canaux tracés en rouge dans les racines |
| Couronnée | Co | Couronne dorée |
| Fracturée | Fr | Trait de fracture en zigzag |
| Absente | Ab | Contour en pointillés, sans racine |
| Implant | Im | Vis grise à la place des racines |

La légende sous le schéma reprend ces états. Une dent sans état n'a pas encore de constat validé.

Sur un écran étroit, chaque quadrant passe sur sa propre ligne, avec son nom : « Quadrant 1, haut droit », puis « Quadrant 2, haut gauche », et ainsi de suite.

Cliquez sur une dent, ou atteignez-la avec la touche Tab puis appuyez sur Entrée, pour l'afficher dans le panneau « Dent » : son nom, son dessin, son état actuel, le formulaire de constat et son historique, constats et actes. Sur un grand écran, ce panneau reste à droite du schéma pendant le défilement. Un nouveau clic sur la dent ou « Fermer » la désélectionne.

### Saisir et valider un constat

Après avoir choisi une dent, remplissez « Nouveau constat » : état constaté et commentaire facultatif. Le constat d'un dentiste met aussitôt la dent à jour. Celui d'un assistant apparaît dans « Constats à valider » et ne change l'état de la dent qu'après validation par un dentiste. Le dentiste choisit « Valider », ou « Rejeter » puis indique un motif et choisit « Confirmer le rejet ». Un constat rejeté reste visible dans l'historique de la dent.

### Enregistrer un acte (dentiste)

Les actes s'enregistrent pendant un rendez-vous commencé dans l'agenda, jusqu'à ce qu'il soit terminé, par le praticien de ce rendez-vous. Dans « Actes de la séance », choisissez l'acte du catalogue. Pour un acte qui porte sur une dent, indiquez son numéro ou cliquez sur la dent dans le schéma, puis cochez les faces concernées si besoin. Chaque case affiche la lettre et le nom de la face : M mésiale, O occlusale, D distale, V vestibulaire, L linguale. Le montant est celui du catalogue le jour de l'acte. Il ne changera plus, même si le tarif change ensuite.

Pour un acte invasif, un message signale si aucun consentement en vigueur n'est enregistré dans le dossier. L'enregistrement reste possible.

Enregistrer un acte ne change pas l'état de la dent : saisissez un constat pour cela.

### Annuler un acte (dentiste)

Un acte n'est jamais modifié ni supprimé. Tant que le rendez-vous est en cours, son auteur choisit « Annuler » sur la ligne de l'acte, indique un motif puis choisit « Confirmer l'annulation ». L'acte reste visible avec la mention « Annulé », suivi d'une ligne « Annulation » qui porte le motif. Un acte annulé ne sera pas facturé. Une fois le rendez-vous terminé, l'annulation n'est plus possible : une erreur se corrige alors par un avoir sur la facture.

### Ajouter un acte oublié (dentiste)

Un soin oublié pendant la séance s'ajoute après la fin du rendez-vous, par le praticien de ce rendez-vous, pendant 7 jours. Choisissez « Ajouter un acte oublié » dans le panneau du rendez-vous terminé de l'agenda, ou sur sa facture. Choisissez l'acte, la dent et les faces si l'acte porte sur une dent, puis indiquez le motif de l'ajout. Le tarif et la date de l'acte sont ceux du jour du soin.

La facture déjà émise ne change pas. Une facture complémentaire, avec son propre numéro, est émise pour l'acte ajouté. Chacune mentionne l'autre. Si le rendez-vous n'avait aucune facture, l'acte ajouté crée la facture du rendez-vous. Passé 7 jours, ou pour le rendez-vous d'un confrère, le bouton est remplacé par la raison du refus. Un acte ajouté ne s'annule pas : une erreur se corrige par un avoir.

Un dossier archivé affiche le schéma en lecture seule.

## Facturation (dentiste et secrétaire)

Choisissez « Facturation » dans le menu. Toutes les factures sont fictives. Chaque consultation, paiement ou avoir est inscrit au journal d'audit, avec votre nom et votre rôle.

### Émission d'une facture

Une facture est émise automatiquement quand le dentiste termine un rendez-vous au cours duquel des actes ont été enregistrés. Sans acte, aucune facture n'est émise. La facture reprend chaque acte au tarif figé le jour de l'acte, ainsi que le nom du patient, le praticien et la date du soin. Elle reçoit un numéro de la forme F-2026-000001, sans trou dans la numérotation.

Une facture n'est jamais modifiée ni supprimée. Une erreur se corrige par un avoir. Un soin oublié se facture par une facture complémentaire, voir « Ajouter un acte oublié ».

### Prise en charge et reste dû

La prise en charge est fictive : un taux unique de 60 % est appliqué à la base de remboursement de chaque acte. Il est recopié dans la facture et ne change plus. La part patient est le total des actes moins cette prise en charge. Le reste dû est la part patient moins les paiements et les avoirs.

| État | Signification |
| --- | --- |
| À régler | Aucun paiement reçu, un reste dû |
| Partiellement payée | Au moins un paiement reçu, un reste dû |
| Soldée | Reste dû nul |

### Trouver une facture

La liste présente les factures de la plus récente à la plus ancienne. Elle ne montre d'abord que les factures à régler : décochez « Seulement les factures à régler » pour tout voir. La recherche porte sur le nom ou le prénom du patient, sans tenir compte des accents, ou sur le numéro de facture. Les factures d'un patient apparaissent aussi sur sa fiche, même si son dossier est archivé, et le panneau d'un rendez-vous terminé de l'agenda mène à sa facture. Juste après la fin du rendez-vous, la facture peut mettre un instant à apparaître : le panneau affiche « Recherche de la facture… » pendant quelques secondes au plus. « Pas de facture » signifie qu'aucun acte n'a été enregistré pendant le rendez-vous.

### Enregistrer un paiement

Sur la facture, choisissez « Enregistrer un paiement ». Le montant proposé est le reste dû : vous pouvez le réduire pour un paiement partiel. Choisissez le mode : carte bancaire, espèces, chèque ou virement. Un paiement ne dépasse jamais le reste dû. Si la connexion échoue pendant l'envoi, renvoyez simplement le formulaire : le paiement n'est jamais enregistré deux fois.

### Émettre un avoir

Choisissez « Émettre un avoir », indiquez le montant et le motif. L'avoir reçoit son propre numéro, de la forme A-2026-000001, et réduit le reste dû sans le dépasser. Un avoir égal au reste dû solde la facture. Le remboursement d'un montant déjà payé n'est pas proposé.

## Choisir et changer son mot de passe

Un compte créé ou réinitialisé par un administrateur reçoit un mot de passe provisoire. À la première connexion, l'application demande d'en choisir un nouveau avant tout autre écran.

Pour changer votre mot de passe à tout moment, choisissez « Mot de passe » dans le menu. Saisissez le mot de passe actuel, puis deux fois le nouveau.

Règles d'un mot de passe :

- de 12 à 128 caractères, tous les caractères sont acceptés, une phrase de passe est idéale,
- pas de mot de passe courant, même complété par des chiffres ou des symboles,
- pas de mot de passe trop répétitif,
- pas votre identifiant.

Changer de mot de passe ferme vos autres sessions ouvertes.

## Double authentification

Choisissez « Double authentification » dans le menu. Elle est obligatoire pour le dentiste et l'administrateur : à leur première connexion, l'application ouvre directement cette page et ne donne accès à rien d'autre avant l'activation. Elle est facultative pour l'assistant dentaire et la secrétaire.

Pour l'activer :

1. Choisissez « Activer la double authentification ».
2. Scannez le QR code avec une application d'authentification, par exemple Google Authenticator, Microsoft Authenticator ou FreeOTP. Vous pouvez aussi saisir la clé affichée sous le QR code.
3. Saisissez le code à six chiffres affiché par l'application, puis choisissez « Confirmer l'activation ».
4. Notez les dix codes de secours affichés, hors de votre téléphone. Chacun permet une seule connexion sans l'application. Ils ne seront plus jamais affichés. Choisissez « J'ai conservé mes codes ».

Une fois la double authentification active, la page indique le nombre de codes de secours restants. Avec un code de l'application, vous pouvez :

- **Régénérer les codes de secours** : dix nouveaux codes remplacent les anciens, qui ne fonctionnent plus.
- **Désactiver** la double authentification, seulement si votre rôle ne l'impose pas.

Activer ou désactiver la double authentification ferme vos autres sessions ouvertes. Si vous perdez votre téléphone et vos codes de secours, demandez à un administrateur de réinitialiser votre double authentification.

## Gérer les comptes (administrateur)

Choisissez « Comptes » dans le menu. Le tableau liste les comptes du cabinet, triés par identifiant, avec leur état sous forme de pastilles de couleur : actif en vert, désactivé en gris, verrouillé en rouge, mot de passe provisoire en orange.

- **Créer un compte** : identifiant (3 à 50 caractères : lettres, chiffres, point, tiret, tiret bas), nom affiché, rôle et mot de passe provisoire. Transmettez ce mot de passe à son titulaire par un canal sûr.
- **Changer le rôle** : choisissez le nouveau rôle dans la liste de la ligne. Les sessions ouvertes du compte sont fermées.
- **Désactiver ou réactiver** : un compte désactivé ne peut plus se connecter et ses sessions sont fermées. Aucun compte n'est supprimé.
- **Déverrouiller** : lève un verrouillage après des échecs de connexion.
- **Réinitialiser le mot de passe** : fixe un nouveau mot de passe provisoire, par exemple après un oubli.
- **Réinitialiser la double authentification** : retire la double authentification d'un compte, par exemple après la perte d'un téléphone. Ses sessions sont fermées. Si son rôle l'impose, le titulaire l'active de nouveau à sa prochaine connexion.

La colonne « État » indique aussi « Double authentification » en vert quand elle est active, ou « Double authentification à activer » en orange pour un dentiste ou un administrateur qui ne l'a pas encore activée.

Un administrateur ne peut ni changer son propre rôle, ni désactiver son propre compte, ni réinitialiser sa propre double authentification.

## Gérer les praticiens et les fauteuils (administrateur)

Choisissez « Praticiens et fauteuils » dans le menu.

- **Ajouter un praticien** : choisissez un compte dentiste actif qui n'est pas encore praticien, puis sa spécialité. Le praticien prend le nom affiché du compte. Si la liste est vide, créez d'abord un compte avec le rôle Dentiste.
- **Changer la spécialité** : choisissez-la dans la liste de la ligne.
- **Ajouter ou renommer un fauteuil** : son libellé est unique, sans tenir compte des accents ni des majuscules.
- **Désactiver ou réactiver** : un praticien ou un fauteuil désactivé ne reçoit plus de rendez-vous. La désactivation est refusée tant qu'il lui reste des rendez-vous planifiés à venir : déplacez-les ou annulez-les d'abord. Rien n'est supprimé.

L'administrateur ne voit aucun rendez-vous.

## Catalogue des actes

Choisissez « Catalogue » dans le menu. Le catalogue liste les actes du cabinet avec leur code, leur tarif en vigueur aujourd'hui, leur base de remboursement et le prochain tarif programmé. Les codes, les libellés et les montants sont fictifs. L'étiquette « Sur une dent » signale un acte qui porte sur une dent précise, « Invasif » un acte invasif.

- **Rechercher** : saisissez une partie du code ou du libellé, sans tenir compte des accents.
- **Voir l'historique des tarifs** : choisissez « Tarifs » sur la ligne. Chaque tarif indique sa période de validité et son statut : passé, en vigueur ou à venir.

### Gérer le catalogue (administrateur)

- **Ajouter un acte** : choisissez « Nouvel acte ». Le code compte quatre lettres puis trois chiffres et ne pourra plus être modifié. Le premier tarif commence aujourd'hui ou plus tard.
- **Programmer un nouveau prix** : dans le détail de l'acte, remplissez « Programmer un nouveau tarif ». Il commence au plus tôt demain, et le tarif précédent se termine la veille. Un prix déjà appliqué n'est jamais modifié.
- **Retirer un tarif prévu** : seul le dernier tarif, tant qu'il n'a pas commencé, peut être retiré. Le tarif précédent redevient sans date de fin.
- **Modifier ou désactiver un acte** : changez son libellé ou ses caractéristiques, ou désactivez-le. Un acte désactivé reste visible dans le catalogue avec l'état « Désactivé ». Rien n'est supprimé.

La base de remboursement ne peut pas dépasser le montant de l'acte. Si un autre administrateur a modifié l'acte entre-temps, l'enregistrement est refusé : rechargez la page puis recommencez.

## Consulter le journal d'audit (administrateur)

Choisissez « Journal d'audit » dans le menu. Le journal trace les connexions et les actions sensibles : mots de passe vérifiés, connexions réussies ou refusées, verrouillages, déconnexions, changements de mot de passe, activation, désactivation et réinitialisation de la double authentification, régénération des codes de secours et toutes les actions sur les comptes. Une connexion réussie précise si le second facteur était un code de l'application ou un code de secours. Il ne contient jamais de mot de passe.

Le tableau présente les entrées de la plus récente à la plus ancienne, par pages de 50 :

- le numéro de l'entrée et la date, à l'heure de Paris,
- l'utilisateur et son rôle au moment de l'action, ou « Anonyme » pour une tentative de connexion,
- l'action et le compte concerné, désigné par la fin de son identifiant technique,
- le résultat, « Succès » en vert ou « Échec » en rouge, avec sa cause : compte inconnu, mot de passe incorrect, code de vérification incorrect, compte verrouillé ou désactivé,
- l'adresse IP du poste.

Personne ne peut modifier ni effacer une entrée depuis l'application. Le bouton « Vérifier l'intégrité » recalcule l'empreinte de chaque entrée et contrôle qu'elle est bien reliée à la précédente. Le bilan indique soit un journal intègre et le nombre d'entrées vérifiées, soit le numéro de la première entrée altérée.

