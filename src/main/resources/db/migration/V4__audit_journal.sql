-- Journal d'audit du module audit (F-010, ADR-0005).
-- En ajout seul : le rôle applicatif n'a que INSERT et SELECT, et un déclencheur refuse
-- UPDATE, DELETE et TRUNCATE pour tous les rôles, propriétaire compris.
-- Chaque entrée est chaînée à la précédente par une empreinte SHA-256.

CREATE TABLE entree_audit (
    numero                bigint       PRIMARY KEY,
    id                    uuid         NOT NULL,
    horodatage            timestamptz  NOT NULL,
    utilisateur_id        uuid,
    nom_affiche           varchar(100),
    role                  varchar(20),
    action                varchar(50)  NOT NULL,
    type_ressource        varchar(30),
    ressource_id          uuid,
    patient_id            uuid,
    resultat              varchar(10)  NOT NULL,
    motif                 varchar(50),
    adresse_ip            varchar(45),
    empreinte_precedente  char(64)     NOT NULL,
    empreinte             char(64)     NOT NULL,
    CONSTRAINT uk_entree_audit_id UNIQUE (id),
    CONSTRAINT uk_entree_audit_empreinte UNIQUE (empreinte),
    CONSTRAINT ck_entree_audit_numero CHECK (numero > 0),
    CONSTRAINT ck_entree_audit_resultat CHECK (resultat IN ('SUCCES', 'ECHEC')),
    CONSTRAINT ck_entree_audit_ressource CHECK (ressource_id IS NULL OR type_ressource IS NOT NULL),
    CONSTRAINT ck_entree_audit_empreintes CHECK (
        empreinte ~ '^[0-9a-f]{64}$' AND empreinte_precedente ~ '^[0-9a-f]{64}$')
);

CREATE INDEX ix_entree_audit_utilisateur ON entree_audit (utilisateur_id, numero);
CREATE INDEX ix_entree_audit_patient ON entree_audit (patient_id, numero) WHERE patient_id IS NOT NULL;

COMMENT ON TABLE entree_audit IS 'Journal d''audit en ajout seul, chaîné par empreinte SHA-256. Données fictives uniquement.';
COMMENT ON COLUMN entree_audit.numero IS 'Rang dans la chaîne, sans trou, attribué sous verrou consultatif.';
COMMENT ON COLUMN entree_audit.nom_affiche IS 'Nom affiché de l''utilisateur, figé au moment de l''action.';
COMMENT ON COLUMN entree_audit.empreinte IS 'SHA-256 du contenu canonique de l''entrée et de l''empreinte précédente.';

-- Ajout seul, quel que soit le rôle. Seul le propriétaire du schéma peut désactiver ce déclencheur :
-- le chaînage détecte alors toute altération (limite documentée dans l'ADR-0005).
CREATE FUNCTION refuser_modification_audit() RETURNS trigger
    LANGUAGE plpgsql AS
$$
BEGIN
    RAISE EXCEPTION 'Le journal d''audit est en ajout seul : % refusé', TG_OP
        USING ERRCODE = 'insufficient_privilege';
END;
$$;

CREATE TRIGGER entree_audit_ajout_seul
    BEFORE UPDATE OR DELETE ON entree_audit
    FOR EACH ROW EXECUTE FUNCTION refuser_modification_audit();

CREATE TRIGGER entree_audit_sans_vidage
    BEFORE TRUNCATE ON entree_audit
    FOR EACH STATEMENT EXECUTE FUNCTION refuser_modification_audit();

REVOKE UPDATE, DELETE, TRUNCATE ON entree_audit FROM ${roleApplicatif};
