-- Schéma dentaire et actes réalisés (F-005, ADR-0006, ADR-0019). Données fictives uniquement.
-- Aucune clé étrangère vers une autre table de module : patient, rendez-vous et praticien sont
-- référencés par identifiant seul.

-- Constat de l'état d'une dent, en notation FDI. L'état courant d'une dent est le dernier constat
-- validé : il n'est pas stocké à part.
CREATE TABLE constat_dent (
    id              uuid         PRIMARY KEY,
    patient_id      uuid         NOT NULL,
    numero_dent     integer     NOT NULL,
    etat            varchar(20)  NOT NULL,
    commentaire     varchar(300),
    statut          varchar(20)  NOT NULL,
    auteur_id       uuid         NOT NULL,
    auteur_nom      varchar(100) NOT NULL,
    saisi_le        timestamptz  NOT NULL,
    traite_par_id   uuid,
    traite_par_nom  varchar(100),
    traite_le       timestamptz,
    motif_rejet     varchar(300),
    version         bigint       NOT NULL,
    CONSTRAINT ck_constat_dent_numero CHECK (
        (numero_dent / 10 BETWEEN 1 AND 4 AND numero_dent % 10 BETWEEN 1 AND 8)
        OR (numero_dent / 10 BETWEEN 5 AND 8 AND numero_dent % 10 BETWEEN 1 AND 5)),
    CONSTRAINT ck_constat_dent_etat CHECK (etat IN (
        'SAINE', 'CARIEE', 'OBTUREE', 'DEVITALISEE', 'COURONNEE', 'FRACTUREE', 'ABSENTE', 'IMPLANT')),
    CONSTRAINT ck_constat_dent_statut CHECK (statut IN ('A_VALIDER', 'VALIDE', 'REJETE')),
    CONSTRAINT ck_constat_dent_traitement CHECK (
        (statut = 'A_VALIDER' AND traite_par_id IS NULL AND traite_le IS NULL)
        OR (statut <> 'A_VALIDER' AND traite_par_id IS NOT NULL AND traite_le IS NOT NULL)),
    CONSTRAINT ck_constat_dent_rejet CHECK ((statut = 'REJETE') = (motif_rejet IS NOT NULL))
);

CREATE INDEX ix_constat_dent_patient ON constat_dent (patient_id, saisi_le DESC);

-- Acte réalisé à tarif figé, ou acte d'annulation qui le référence. Historique en ajout seul :
-- une erreur se corrige par une annulation, jamais par une modification.
CREATE TABLE acte_realise (
    id                  uuid          PRIMARY KEY,
    nature              varchar(12)   NOT NULL,
    patient_id          uuid          NOT NULL,
    rendez_vous_id      uuid          NOT NULL,
    praticien_id        uuid          NOT NULL,
    numero_dent         integer,
    faces               varchar(5),
    code                varchar(7)    NOT NULL,
    libelle             varchar(120)  NOT NULL,
    invasif             boolean       NOT NULL,
    montant             numeric(10,2) NOT NULL,
    base_remboursement  numeric(10,2) NOT NULL,
    date_acte           date          NOT NULL,
    acte_annule_id      uuid          REFERENCES acte_realise (id),
    motif_annulation    varchar(300),
    auteur_id           uuid          NOT NULL,
    auteur_nom          varchar(100)  NOT NULL,
    enregistre_le       timestamptz   NOT NULL,
    CONSTRAINT ck_acte_realise_nature CHECK (nature IN ('REALISE', 'ANNULATION')),
    CONSTRAINT ck_acte_realise_annulation CHECK (
        (nature = 'REALISE' AND acte_annule_id IS NULL AND motif_annulation IS NULL)
        OR (nature = 'ANNULATION' AND acte_annule_id IS NOT NULL AND motif_annulation IS NOT NULL)),
    CONSTRAINT ck_acte_realise_numero CHECK (numero_dent IS NULL OR
        (numero_dent / 10 BETWEEN 1 AND 4 AND numero_dent % 10 BETWEEN 1 AND 8)
        OR (numero_dent / 10 BETWEEN 5 AND 8 AND numero_dent % 10 BETWEEN 1 AND 5)),
    CONSTRAINT ck_acte_realise_faces CHECK (faces IS NULL OR (numero_dent IS NOT NULL AND faces ~ '^M?O?D?V?L?$' AND faces <> '')),
    CONSTRAINT ck_acte_realise_montant CHECK (montant >= 0 AND base_remboursement >= 0 AND base_remboursement <= montant)
);

-- Un acte ne s'annule qu'une fois, même entre deux annulations simultanées.
CREATE UNIQUE INDEX uq_acte_realise_annulation ON acte_realise (acte_annule_id) WHERE acte_annule_id IS NOT NULL;
CREATE INDEX ix_acte_realise_patient ON acte_realise (patient_id, enregistre_le DESC);
CREATE INDEX ix_acte_realise_rendez_vous ON acte_realise (rendez_vous_id);

CREATE FUNCTION refuser_modification_acte_realise() RETURNS trigger
    LANGUAGE plpgsql AS
$$
BEGIN
    RAISE EXCEPTION 'Les actes réalisés sont en ajout seul : % refusé, une erreur se corrige par un acte d''annulation', TG_OP
        USING ERRCODE = 'insufficient_privilege';
END;
$$;

CREATE TRIGGER acte_realise_ajout_seul
    BEFORE UPDATE OR DELETE ON acte_realise
    FOR EACH ROW EXECUTE FUNCTION refuser_modification_acte_realise();

CREATE TRIGGER acte_realise_sans_vidage
    BEFORE TRUNCATE ON acte_realise
    FOR EACH STATEMENT EXECUTE FUNCTION refuser_modification_acte_realise();

REVOKE UPDATE, DELETE, TRUNCATE ON acte_realise FROM ${roleApplicatif};
