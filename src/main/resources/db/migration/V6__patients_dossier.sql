-- Dossier patient du module patients (F-003, ADR-0009, ADR-0016).
-- Données fictives uniquement. Rien n'est supprimé : un dossier s'archive, une entrée médicale se
-- retire, un consentement se révoque.

CREATE TABLE patient (
    id                   uuid         PRIMARY KEY,
    nom                  varchar(100) NOT NULL,
    prenom               varchar(100) NOT NULL,
    nom_normalise        varchar(100) NOT NULL,
    prenom_normalise     varchar(100) NOT NULL,
    date_naissance       date         NOT NULL,
    telephone            varchar(20),
    courriel             varchar(254),
    adresse              varchar(300),
    statut               varchar(10)  NOT NULL,
    archive_le           timestamptz,
    archive_par          uuid,
    date_dernier_passage date,
    cree_le              timestamptz  NOT NULL,
    modifie_le           timestamptz  NOT NULL,
    version              bigint       NOT NULL,
    CONSTRAINT ck_patient_nom CHECK (length(btrim(nom)) > 0),
    CONSTRAINT ck_patient_prenom CHECK (length(btrim(prenom)) > 0),
    CONSTRAINT ck_patient_date_naissance CHECK (date_naissance >= DATE '1900-01-01'),
    CONSTRAINT ck_patient_statut CHECK (statut IN ('ACTIF', 'ARCHIVE')),
    CONSTRAINT ck_patient_archivage CHECK ((statut = 'ARCHIVE') = (archive_le IS NOT NULL AND archive_par IS NOT NULL))
);

-- Recherche par préfixe sur les colonnes normalisées par l'application : minuscules, sans accents.
CREATE INDEX ix_patient_nom_normalise ON patient (nom_normalise text_pattern_ops);
CREATE INDEX ix_patient_prenom_normalise ON patient (prenom_normalise text_pattern_ops);

COMMENT ON TABLE patient IS 'Identité et coordonnées des patients. Données fictives uniquement.';
COMMENT ON COLUMN patient.nom_normalise IS 'Nom en minuscules sans accents, pour la recherche. Calculé par l''application.';

-- Les auteurs sont des comptes du module identite, référencés par identifiant sans clé étrangère.
-- Leur nom affiché est figé, comme dans le journal d'audit. Un auteur absent désigne une donnée de
-- démonstration créée au démarrage.

CREATE TABLE antecedent (
    id               uuid         PRIMARY KEY,
    patient_id       uuid         NOT NULL REFERENCES patient (id),
    type             varchar(20)  NOT NULL,
    description      varchar(500) NOT NULL,
    date_survenue    date,
    saisi_par        uuid,
    saisi_par_nom    varchar(100) NOT NULL,
    saisi_le         timestamptz  NOT NULL,
    retire_le        timestamptz,
    retire_par       uuid,
    retire_par_nom   varchar(100),
    motif_retrait    varchar(200),
    version          bigint       NOT NULL,
    CONSTRAINT ck_antecedent_type CHECK (type IN ('MEDICAL', 'CHIRURGICAL', 'TRAITEMENT_EN_COURS', 'AUTRE')),
    CONSTRAINT ck_antecedent_description CHECK (length(btrim(description)) > 0),
    CONSTRAINT ck_antecedent_retrait CHECK (
        (retire_le IS NULL AND retire_par IS NULL AND retire_par_nom IS NULL AND motif_retrait IS NULL)
        OR (retire_le IS NOT NULL AND retire_par IS NOT NULL AND retire_par_nom IS NOT NULL AND motif_retrait IS NOT NULL))
);

CREATE INDEX ix_antecedent_patient ON antecedent (patient_id);

CREATE TABLE allergie (
    id                   uuid         PRIMARY KEY,
    patient_id           uuid         NOT NULL REFERENCES patient (id),
    substance            varchar(100) NOT NULL,
    substance_normalisee varchar(100) NOT NULL,
    severite             varchar(10)  NOT NULL,
    saisi_par            uuid,
    saisi_par_nom        varchar(100) NOT NULL,
    saisi_le             timestamptz  NOT NULL,
    retire_le            timestamptz,
    retire_par           uuid,
    retire_par_nom       varchar(100),
    motif_retrait        varchar(200),
    version              bigint       NOT NULL,
    CONSTRAINT ck_allergie_substance CHECK (length(btrim(substance)) > 0),
    CONSTRAINT ck_allergie_severite CHECK (severite IN ('LEGERE', 'MODEREE', 'SEVERE')),
    CONSTRAINT ck_allergie_retrait CHECK (
        (retire_le IS NULL AND retire_par IS NULL AND retire_par_nom IS NULL AND motif_retrait IS NULL)
        OR (retire_le IS NOT NULL AND retire_par IS NOT NULL AND retire_par_nom IS NOT NULL AND motif_retrait IS NOT NULL))
);

-- Une même substance ne figure qu'une fois parmi les allergies actives d'un patient.
CREATE UNIQUE INDEX ux_allergie_active ON allergie (patient_id, substance_normalisee) WHERE retire_le IS NULL;

CREATE TABLE consentement (
    id                 uuid         PRIMARY KEY,
    patient_id         uuid         NOT NULL REFERENCES patient (id),
    objet              varchar(30)  NOT NULL,
    date_signature     date         NOT NULL,
    recueilli_par      uuid,
    recueilli_par_nom  varchar(100) NOT NULL,
    enregistre_le      timestamptz  NOT NULL,
    revoque_le         timestamptz,
    revoque_par        uuid,
    revoque_par_nom    varchar(100),
    version            bigint       NOT NULL,
    CONSTRAINT ck_consentement_objet CHECK (
        objet IN ('SOINS_CONSERVATEURS', 'CHIRURGIE', 'IMPLANTOLOGIE', 'ORTHODONTIE', 'ANESTHESIE')),
    CONSTRAINT ck_consentement_revocation CHECK (
        (revoque_le IS NULL AND revoque_par IS NULL AND revoque_par_nom IS NULL)
        OR (revoque_le IS NOT NULL AND revoque_par IS NOT NULL AND revoque_par_nom IS NOT NULL))
);

CREATE INDEX ix_consentement_patient ON consentement (patient_id);

-- Aucune suppression : le rôle applicatif perd DELETE et TRUNCATE sur les tables du module.
REVOKE DELETE, TRUNCATE ON patient, antecedent, allergie, consentement FROM ${roleApplicatif};
