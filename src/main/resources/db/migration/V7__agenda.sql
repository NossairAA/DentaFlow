-- Agenda du cabinet (F-004, ADR-0017) : praticiens, fauteuils et rendez-vous.
-- Données fictives uniquement. Rien n'est supprimé : un praticien ou un fauteuil se désactive, un
-- rendez-vous s'annule.

-- Contraintes d'exclusion mêlant égalité sur un UUID et chevauchement d'intervalles.
-- Extension de confiance depuis PostgreSQL 13 : le rôle propriétaire de la base peut l'installer.
CREATE EXTENSION IF NOT EXISTS btree_gist WITH SCHEMA dentaflow;

-- Le compte est un utilisateur du module identite, référencé par identifiant sans clé étrangère.
-- Son nom affiché est figé à la création, comme dans le journal d'audit.
CREATE TABLE praticien (
    id             uuid         PRIMARY KEY,
    utilisateur_id uuid         NOT NULL,
    nom            varchar(100) NOT NULL,
    specialite     varchar(20)  NOT NULL,
    actif          boolean      NOT NULL,
    cree_le        timestamptz  NOT NULL,
    modifie_le     timestamptz  NOT NULL,
    version        bigint       NOT NULL,
    CONSTRAINT uq_praticien_utilisateur UNIQUE (utilisateur_id),
    CONSTRAINT ck_praticien_nom CHECK (length(btrim(nom)) > 0),
    CONSTRAINT ck_praticien_specialite CHECK (
        specialite IN ('OMNIPRATIQUE', 'ORTHODONTIE', 'PARODONTOLOGIE', 'IMPLANTOLOGIE', 'PEDODONTIE'))
);

CREATE TABLE fauteuil (
    id                 uuid        PRIMARY KEY,
    libelle            varchar(40) NOT NULL,
    libelle_normalise  varchar(40) NOT NULL,
    actif              boolean     NOT NULL,
    cree_le            timestamptz NOT NULL,
    modifie_le         timestamptz NOT NULL,
    version            bigint      NOT NULL,
    CONSTRAINT uq_fauteuil_libelle UNIQUE (libelle_normalise),
    CONSTRAINT ck_fauteuil_libelle CHECK (length(btrim(libelle)) > 0)
);

COMMENT ON COLUMN fauteuil.libelle_normalise IS 'Libellé en minuscules sans accents, pour l''unicité. Calculé par l''application.';

-- Le patient appartient au module patients : référencé par identifiant, sans clé étrangère.
CREATE TABLE rendez_vous (
    id                  uuid         PRIMARY KEY,
    patient_id          uuid         NOT NULL,
    praticien_id        uuid         NOT NULL REFERENCES praticien (id),
    fauteuil_id         uuid         NOT NULL REFERENCES fauteuil (id),
    debut               timestamptz  NOT NULL,
    fin                 timestamptz  NOT NULL,
    motif               varchar(20)  NOT NULL,
    statut              varchar(10)  NOT NULL,
    cree_par            uuid,
    cree_par_nom        varchar(100) NOT NULL,
    cree_le             timestamptz  NOT NULL,
    modifie_le          timestamptz  NOT NULL,
    arrive_le           timestamptz,
    commence_le         timestamptz,
    termine_le          timestamptz,
    absent_le           timestamptz,
    annule_le           timestamptz,
    annule_par          uuid,
    annule_par_nom      varchar(100),
    cause_annulation    varchar(10),
    version             bigint       NOT NULL,
    CONSTRAINT ck_rendez_vous_intervalle CHECK (fin > debut),
    CONSTRAINT ck_rendez_vous_motif CHECK (
        motif IN ('CONSULTATION', 'CONTROLE', 'DETARTRAGE', 'SOIN', 'URGENCE', 'CHIRURGIE', 'AUTRE')),
    CONSTRAINT ck_rendez_vous_statut CHECK (
        statut IN ('PLANIFIE', 'ARRIVE', 'EN_COURS', 'TERMINE', 'ANNULE', 'ABSENT')),
    CONSTRAINT ck_rendez_vous_annulation CHECK (
        (statut = 'ANNULE') = (annule_le IS NOT NULL AND annule_par IS NOT NULL
            AND annule_par_nom IS NOT NULL AND cause_annulation IS NOT NULL)),
    CONSTRAINT ck_rendez_vous_cause CHECK (cause_annulation IS NULL OR cause_annulation IN ('PATIENT', 'CABINET')),
    -- Anti double-réservation : un praticien, un fauteuil et un patient n'ont jamais deux rendez-vous
    -- actifs qui se chevauchent. Les intervalles sont semi-ouverts : 9 h à 9 h 30 puis 9 h 30 à 10 h
    -- ne se chevauchent pas. Un rendez-vous annulé ou manqué libère le créneau.
    CONSTRAINT ex_rendez_vous_praticien EXCLUDE USING gist (
        praticien_id WITH =, tstzrange(debut, fin, '[)') WITH &&) WHERE (statut NOT IN ('ANNULE', 'ABSENT')),
    CONSTRAINT ex_rendez_vous_fauteuil EXCLUDE USING gist (
        fauteuil_id WITH =, tstzrange(debut, fin, '[)') WITH &&) WHERE (statut NOT IN ('ANNULE', 'ABSENT')),
    CONSTRAINT ex_rendez_vous_patient EXCLUDE USING gist (
        patient_id WITH =, tstzrange(debut, fin, '[)') WITH &&) WHERE (statut NOT IN ('ANNULE', 'ABSENT'))
);

CREATE INDEX ix_rendez_vous_debut ON rendez_vous (debut);
CREATE INDEX ix_rendez_vous_patient ON rendez_vous (patient_id, debut);

COMMENT ON TABLE rendez_vous IS 'Rendez-vous du cabinet. Données fictives uniquement. Un rendez-vous s''annule, il n''est jamais supprimé.';

-- Aucune suppression : le rôle applicatif perd DELETE et TRUNCATE sur les tables du module.
REVOKE DELETE, TRUNCATE ON praticien, fauteuil, rendez_vous FROM ${roleApplicatif};
