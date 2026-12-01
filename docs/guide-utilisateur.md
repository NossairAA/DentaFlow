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
| Dentiste | Patients : identité, archivage, lecture et saisie du dossier médical. Mot de passe, double authentification obligatoire |
| Assistant dentaire | Patients : identité et lecture du dossier médical. Mot de passe, double authentification facultative |
| Secrétaire | Patients : identité, coordonnées et archivage, sans aucune donnée médicale. Mot de passe, double authentification facultative |
| Administrateur | Gestion des comptes du cabinet, journal d'audit, mot de passe, double authentification obligatoire. Aucun accès aux patients ni aux données de santé |

Les autres écrans métier (agenda, soins, facturation) seront ajoutés au fil des versions.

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

L'accueil vous salue par votre nom et rappelle votre rôle. Il présente les modules sous forme de tuiles. Le dentiste, l'assistant et la secrétaire y trouvent un accès direct aux dossiers patients. L'administrateur y trouve un accès direct à la gestion des comptes et au journal d'audit. Les modules prévus mais pas encore livrés (agenda, soins et facturation) portent la mention « Prochaine version » et ne sont pas cliquables.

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

## Consulter le journal d'audit (administrateur)

Choisissez « Journal d'audit » dans le menu. Le journal trace les connexions et les actions sensibles : mots de passe vérifiés, connexions réussies ou refusées, verrouillages, déconnexions, changements de mot de passe, activation, désactivation et réinitialisation de la double authentification, régénération des codes de secours et toutes les actions sur les comptes. Une connexion réussie précise si le second facteur était un code de l'application ou un code de secours. Il ne contient jamais de mot de passe.

Le tableau présente les entrées de la plus récente à la plus ancienne, par pages de 50 :

- le numéro de l'entrée et la date, à l'heure de Paris,
- l'utilisateur et son rôle au moment de l'action, ou « Anonyme » pour une tentative de connexion,
- l'action et le compte concerné, désigné par la fin de son identifiant technique,
- le résultat, « Succès » en vert ou « Échec » en rouge, avec sa cause : compte inconnu, mot de passe incorrect, code de vérification incorrect, compte verrouillé ou désactivé,
- l'adresse IP du poste.

Personne ne peut modifier ni effacer une entrée depuis l'application. Le bouton « Vérifier l'intégrité » recalcule l'empreinte de chaque entrée et contrôle qu'elle est bien reliée à la précédente. Le bilan indique soit un journal intègre et le nombre d'entrées vérifiées, soit le numéro de la première entrée altérée.

