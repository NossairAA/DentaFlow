-- Comptes utilisateurs du module identite (F-002, ADR-0009).
-- Un compte porte un seul rôle. Aucun compte n'est supprimé : il est désactivé.

CREATE TABLE utilisateur (
    id                      uuid         PRIMARY KEY,
    identifiant             varchar(50)  NOT NULL,
    nom_affiche             varchar(100) NOT NULL,
    empreinte_mot_de_passe  varchar(255) NOT NULL,
    role                    varchar(20)  NOT NULL,
    actif                   boolean      NOT NULL,
    mot_de_passe_provisoire boolean      NOT NULL,
    echecs_consecutifs      integer      NOT NULL,
    verrouille_jusqu_a      timestamptz,
    version_securite        integer      NOT NULL,
    cree_le                 timestamptz  NOT NULL,
    modifie_le              timestamptz  NOT NULL,
    version                 bigint       NOT NULL,
    CONSTRAINT uk_utilisateur_identifiant UNIQUE (identifiant),
    CONSTRAINT ck_utilisateur_identifiant CHECK (identifiant ~ '^[a-z0-9][a-z0-9._-]{2,49}$'),
    CONSTRAINT ck_utilisateur_nom_affiche CHECK (length(btrim(nom_affiche)) > 0),
    CONSTRAINT ck_utilisateur_role CHECK (role IN ('DENTISTE', 'ASSISTANT', 'SECRETAIRE', 'ADMIN')),
    CONSTRAINT ck_utilisateur_echecs CHECK (echecs_consecutifs >= 0),
    CONSTRAINT ck_utilisateur_version_securite CHECK (version_securite >= 0)
);

COMMENT ON TABLE utilisateur IS 'Comptes de connexion. Données fictives uniquement.';
COMMENT ON COLUMN utilisateur.empreinte_mot_de_passe IS 'Empreinte Argon2id préfixée par son algorithme, jamais le mot de passe.';
COMMENT ON COLUMN utilisateur.version_securite IS 'Incrémentée à chaque changement de mot de passe, de rôle ou d''activation : révoque les sessions ouvertes.';

-- Un compte se désactive, il ne se supprime pas : le rôle applicatif perd DELETE et TRUNCATE.
REVOKE DELETE, TRUNCATE ON utilisateur FROM ${roleApplicatif};
