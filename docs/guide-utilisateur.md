# Guide d'utilisation de DentaFlow

<!-- Guide destiné aux utilisateurs. Une section par fonctionnalité visible, avec captures dans docs/images/. Ne décrire que ce qui existe. -->

<!-- Sections à ajouter au fil des fonctionnalités : le parcours en un coup d'œil, premiers pas. -->

Toutes les données présentées dans l'application et dans ce guide sont fictives.

## Bandeau de démonstration

Un bandeau en haut de chaque page rappelle que l'application est une démonstration et qu'aucune donnée de santé réelle ne doit y être saisie.

## Disposition des écrans

Avant la connexion, l'écran est partagé en deux : la présentation de l'application à gauche, le formulaire de connexion à droite.

Une fois connecté, une barre latérale à gauche porte le menu, votre nom, votre rôle et le bouton « Se déconnecter ». Sur un écran étroit, comme un téléphone, cette barre passe en haut de la page.

En bas de la barre latérale, ou du panneau de présentation avant la connexion, l'application indique si elle communique avec son serveur :

- « API disponible », suivi de la version de l'application,
- « API indisponible » si le serveur ne répond pas.

## Qui fait quoi

Chaque compte a un seul rôle.

| Rôle | Accès actuel |
| --- | --- |
| Dentiste | Accueil, changement de son mot de passe |
| Assistant dentaire | Accueil, changement de son mot de passe |
| Secrétaire | Accueil, changement de son mot de passe |
| Administrateur | Gestion des comptes du cabinet, changement de son mot de passe. Aucun accès aux données de santé |

Les écrans métier (patients, agenda, soins, facturation) seront ajoutés au fil des versions.

## Se connecter

Toutes les pages demandent une connexion. Saisissez votre identifiant et votre mot de passe, puis choisissez « Se connecter ». L'identifiant ne tient pas compte des majuscules.

En cas d'erreur, le message est volontairement le même dans tous les cas : identifiant inconnu, mot de passe incorrect ou compte verrouillé. Il ne révèle rien sur l'existence d'un compte.

- Après 5 mots de passe incorrects de suite, le compte est verrouillé pendant 15 minutes. Un administrateur peut le déverrouiller plus tôt.
- Après de nombreux échecs depuis le même poste, les connexions sont refusées pendant quelques minutes.
- La session se ferme après 30 minutes sans activité, et au plus tard 10 heures après la connexion. Elle se ferme aussi si un administrateur désactive votre compte, change votre rôle ou réinitialise votre mot de passe. L'application vous ramène alors à la connexion avec un message.

Pour quitter, choisissez « Se déconnecter » sous votre nom, dans la barre latérale.

## Accueil

L'accueil vous salue par votre nom et rappelle votre rôle. Il présente les modules sous forme de tuiles. L'administrateur y trouve un accès direct à la gestion des comptes. Les modules prévus mais pas encore livrés (patients, agenda, soins et facturation) portent la mention « Prochaine version » et ne sont pas cliquables.

## Choisir et changer son mot de passe

Un compte créé ou réinitialisé par un administrateur reçoit un mot de passe provisoire. À la première connexion, l'application demande d'en choisir un nouveau avant tout autre écran.

Pour changer votre mot de passe à tout moment, choisissez « Mot de passe » dans le menu. Saisissez le mot de passe actuel, puis deux fois le nouveau.

Règles d'un mot de passe :

- de 12 à 128 caractères, tous les caractères sont acceptés, une phrase de passe est idéale,
- pas de mot de passe courant, même complété par des chiffres ou des symboles,
- pas de mot de passe trop répétitif,
- pas votre identifiant.

Changer de mot de passe ferme vos autres sessions ouvertes.

## Gérer les comptes (administrateur)

Choisissez « Comptes » dans le menu. Le tableau liste les comptes du cabinet, triés par identifiant, avec leur état sous forme de pastilles de couleur : actif en vert, désactivé en gris, verrouillé en rouge, mot de passe provisoire en orange.

- **Créer un compte** : identifiant (3 à 50 caractères : lettres, chiffres, point, tiret, tiret bas), nom affiché, rôle et mot de passe provisoire. Transmettez ce mot de passe à son titulaire par un canal sûr.
- **Changer le rôle** : choisissez le nouveau rôle dans la liste de la ligne. Les sessions ouvertes du compte sont fermées.
- **Désactiver ou réactiver** : un compte désactivé ne peut plus se connecter et ses sessions sont fermées. Aucun compte n'est supprimé.
- **Déverrouiller** : lève un verrouillage après des échecs de connexion.
- **Réinitialiser le mot de passe** : fixe un nouveau mot de passe provisoire, par exemple après un oubli.

Un administrateur ne peut ni changer son propre rôle, ni désactiver son propre compte.
