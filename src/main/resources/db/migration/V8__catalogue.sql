-- Catalogue des actes (F-011, ADR-0006) : nomenclature fictive inspirée de la CCAM et tarifs datés.
-- Toutes les valeurs sont fictives. Rien n'est supprimé : un acte se désactive. Seul un tarif qui
-- n'a pas encore commencé peut être retiré, ce qui n'a aucun effet rétroactif.

CREATE TABLE acte_catalogue (
    id             uuid         PRIMARY KEY,
    code           varchar(7)   NOT NULL,
    libelle        varchar(120) NOT NULL,
    porte_sur_dent boolean      NOT NULL,
    invasif        boolean      NOT NULL,
    actif          boolean      NOT NULL,
    cree_le        timestamptz  NOT NULL,
    modifie_le     timestamptz  NOT NULL,
    version        bigint       NOT NULL,
    CONSTRAINT uq_acte_catalogue_code UNIQUE (code),
    CONSTRAINT ck_acte_catalogue_code CHECK (code ~ '^[A-Z]{4}[0-9]{3}$'),
    CONSTRAINT ck_acte_catalogue_libelle CHECK (length(btrim(libelle)) > 0)
);

COMMENT ON COLUMN acte_catalogue.code IS 'Code fictif au format de la CCAM : quatre lettres puis trois chiffres. Jamais modifié.';

-- Bornes de validité incluses. Une fin absente signifie « sans date de fin ».
-- La contrainte d'exclusion interdit deux tarifs d'un même acte valables le même jour. Elle est
-- vérifiée à la validation de la transaction : Hibernate insère le nouveau tarif avant de poser la
-- fin du précédent, l'état intermédiaire se chevauche donc un instant.
CREATE TABLE tarif_acte (
    id                  uuid          PRIMARY KEY,
    acte_id             uuid          NOT NULL REFERENCES acte_catalogue (id),
    montant             numeric(10,2) NOT NULL,
    base_remboursement  numeric(10,2) NOT NULL,
    debut_validite      date          NOT NULL,
    fin_validite        date,
    cree_le             timestamptz   NOT NULL,
    CONSTRAINT ck_tarif_acte_montant CHECK (montant >= 0),
    CONSTRAINT ck_tarif_acte_base CHECK (base_remboursement >= 0 AND base_remboursement <= montant),
    CONSTRAINT ck_tarif_acte_periode CHECK (fin_validite IS NULL OR fin_validite >= debut_validite),
    CONSTRAINT ex_tarif_acte_periode EXCLUDE USING gist (
        acte_id WITH =,
        daterange(debut_validite, fin_validite, '[]') WITH &&) DEFERRABLE INITIALLY DEFERRED
);

CREATE INDEX ix_tarif_acte_acte ON tarif_acte (acte_id, debut_validite);
