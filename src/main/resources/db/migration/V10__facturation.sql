-- Facturation (F-007, ADR-0006, ADR-0007, ADR-0020). Données fictives uniquement.
-- Aucune clé étrangère vers une autre table de module : patient, rendez-vous, praticien et acte
-- sont référencés par identifiant seul. Factures, lignes, paiements et avoirs sont en ajout seul.

-- Compteur annuel des numéros de facture et d'avoir. Incrémenté dans la transaction qui émet :
-- une transaction annulée n'avance pas le compteur, la numérotation reste sans trou.
CREATE TABLE compteur_numerotation (
    type            varchar(10) NOT NULL,
    annee           integer     NOT NULL,
    dernier_numero  integer     NOT NULL,
    PRIMARY KEY (type, annee),
    CONSTRAINT ck_compteur_numerotation_type CHECK (type IN ('FACTURE', 'AVOIR')),
    CONSTRAINT ck_compteur_numerotation_numero CHECK (dernier_numero > 0)
);

-- Facture d'un rendez-vous terminé. L'identité du patient, le praticien et le taux de prise en
-- charge sont figés à l'émission. L'état de règlement n'est pas stocké : il est calculé.
CREATE TABLE facture (
    id                    uuid          PRIMARY KEY,
    numero                varchar(13)   NOT NULL UNIQUE,
    rendez_vous_id        uuid          NOT NULL UNIQUE,
    patient_id            uuid          NOT NULL,
    patient_nom           varchar(100)  NOT NULL,
    patient_prenom        varchar(100)  NOT NULL,
    nom_normalise         varchar(100)  NOT NULL,
    prenom_normalise      varchar(100)  NOT NULL,
    praticien_id          uuid          NOT NULL,
    praticien_nom         varchar(100)  NOT NULL,
    date_soin             date          NOT NULL,
    emise_le              timestamptz   NOT NULL,
    taux_prise_en_charge  numeric(3,2)  NOT NULL,
    montant_total         numeric(12,2) NOT NULL,
    part_prise_en_charge  numeric(12,2) NOT NULL,
    part_patient          numeric(12,2) NOT NULL,
    CONSTRAINT ck_facture_numero CHECK (numero ~ '^F-[0-9]{4}-[0-9]{6}$'),
    CONSTRAINT ck_facture_taux CHECK (taux_prise_en_charge BETWEEN 0 AND 1),
    CONSTRAINT ck_facture_montants CHECK (
        montant_total >= 0
        AND part_prise_en_charge >= 0
        AND part_prise_en_charge <= montant_total
        AND part_patient = montant_total - part_prise_en_charge)
);

CREATE INDEX ix_facture_patient ON facture (patient_id, emise_le DESC);
CREATE INDEX ix_facture_emission ON facture (emise_le DESC, id DESC);

-- Acte recopié dans la facture, au tarif figé le jour de l'acte. Un acte n'est facturé qu'une fois.
CREATE TABLE ligne_facture (
    id                    uuid          PRIMARY KEY,
    facture_id            uuid          NOT NULL REFERENCES facture (id),
    ordre                 integer       NOT NULL,
    acte_realise_id       uuid          NOT NULL UNIQUE,
    code                  varchar(7)    NOT NULL,
    libelle               varchar(120)  NOT NULL,
    numero_dent           integer,
    date_acte             date          NOT NULL,
    montant               numeric(10,2) NOT NULL,
    base_remboursement    numeric(10,2) NOT NULL,
    part_prise_en_charge  numeric(10,2) NOT NULL,
    CONSTRAINT uq_ligne_facture_ordre UNIQUE (facture_id, ordre),
    CONSTRAINT ck_ligne_facture_montants CHECK (
        montant >= 0
        AND base_remboursement >= 0
        AND base_remboursement <= montant
        AND part_prise_en_charge >= 0
        AND part_prise_en_charge <= base_remboursement)
);

-- Paiement partiel ou total. La clé d'idempotence fournie par le client empêche un double
-- enregistrement, même entre deux envois simultanés.
CREATE TABLE paiement (
    id                uuid          PRIMARY KEY,
    facture_id        uuid          NOT NULL REFERENCES facture (id),
    montant           numeric(12,2) NOT NULL,
    mode              varchar(10)   NOT NULL,
    cle_idempotence   varchar(64)   NOT NULL UNIQUE,
    auteur_id         uuid          NOT NULL,
    auteur_nom        varchar(100)  NOT NULL,
    recu_le           timestamptz   NOT NULL,
    CONSTRAINT ck_paiement_montant CHECK (montant > 0),
    CONSTRAINT ck_paiement_mode CHECK (mode IN ('CARTE', 'ESPECES', 'CHEQUE', 'VIREMENT'))
);

CREATE INDEX ix_paiement_facture ON paiement (facture_id, recu_le);

-- Avoir qui corrige une facture émise, numéroté avec son propre compteur.
CREATE TABLE avoir (
    id           uuid          PRIMARY KEY,
    numero       varchar(13)   NOT NULL UNIQUE,
    facture_id   uuid          NOT NULL REFERENCES facture (id),
    montant      numeric(12,2) NOT NULL,
    motif        varchar(300)  NOT NULL,
    auteur_id    uuid          NOT NULL,
    auteur_nom   varchar(100)  NOT NULL,
    emis_le      timestamptz   NOT NULL,
    CONSTRAINT ck_avoir_numero CHECK (numero ~ '^A-[0-9]{4}-[0-9]{6}$'),
    CONSTRAINT ck_avoir_montant CHECK (montant > 0)
);

CREATE INDEX ix_avoir_facture ON avoir (facture_id, emis_le);

CREATE FUNCTION refuser_modification_facturation() RETURNS trigger
    LANGUAGE plpgsql AS
$$
BEGIN
    RAISE EXCEPTION 'La table % est en ajout seul : % refusé, une erreur se corrige par un avoir', TG_TABLE_NAME, TG_OP
        USING ERRCODE = 'insufficient_privilege';
END;
$$;

CREATE TRIGGER facture_ajout_seul BEFORE UPDATE OR DELETE ON facture
    FOR EACH ROW EXECUTE FUNCTION refuser_modification_facturation();
CREATE TRIGGER facture_sans_vidage BEFORE TRUNCATE ON facture
    FOR EACH STATEMENT EXECUTE FUNCTION refuser_modification_facturation();
CREATE TRIGGER ligne_facture_ajout_seul BEFORE UPDATE OR DELETE ON ligne_facture
    FOR EACH ROW EXECUTE FUNCTION refuser_modification_facturation();
CREATE TRIGGER ligne_facture_sans_vidage BEFORE TRUNCATE ON ligne_facture
    FOR EACH STATEMENT EXECUTE FUNCTION refuser_modification_facturation();
CREATE TRIGGER paiement_ajout_seul BEFORE UPDATE OR DELETE ON paiement
    FOR EACH ROW EXECUTE FUNCTION refuser_modification_facturation();
CREATE TRIGGER paiement_sans_vidage BEFORE TRUNCATE ON paiement
    FOR EACH STATEMENT EXECUTE FUNCTION refuser_modification_facturation();
CREATE TRIGGER avoir_ajout_seul BEFORE UPDATE OR DELETE ON avoir
    FOR EACH ROW EXECUTE FUNCTION refuser_modification_facturation();
CREATE TRIGGER avoir_sans_vidage BEFORE TRUNCATE ON avoir
    FOR EACH STATEMENT EXECUTE FUNCTION refuser_modification_facturation();

-- Le droit UPDATE reste accordé sur facture : PostgreSQL l'exige pour verrouiller une ligne par
-- SELECT … FOR UPDATE avant un paiement ou un avoir (ADR-0020). Le déclencheur refuse toute
-- modification effective.
REVOKE DELETE, TRUNCATE ON facture FROM ${roleApplicatif};
REVOKE UPDATE, DELETE, TRUNCATE ON ligne_facture, paiement, avoir FROM ${roleApplicatif};
-- Le compteur avance, il ne recule jamais et ne disparaît pas.
REVOKE DELETE, TRUNCATE ON compteur_numerotation FROM ${roleApplicatif};
