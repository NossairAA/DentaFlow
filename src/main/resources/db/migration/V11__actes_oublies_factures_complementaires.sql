-- Actes oubliés et factures complémentaires (F-020, ADR-0021). Données fictives uniquement.

-- Un acte oublié pendant la séance s'ajoute après la fin du rendez-vous, avec un motif. Seul un acte
-- réalisé porte ce motif, jamais une annulation.
ALTER TABLE acte_realise ADD COLUMN motif_ajout varchar(300);
ALTER TABLE acte_realise ADD CONSTRAINT ck_acte_realise_ajout
    CHECK (motif_ajout IS NULL OR nature = 'REALISE');

-- Une facture complémentaire facture les actes ajoutés après la fin du rendez-vous. Elle référence la
-- facture initiale, qui reste inchangée. Un rendez-vous a au plus une facture initiale.
ALTER TABLE facture ADD COLUMN facture_origine_id uuid REFERENCES facture (id);
ALTER TABLE facture ADD CONSTRAINT ck_facture_origine CHECK (facture_origine_id <> id);
ALTER TABLE facture DROP CONSTRAINT facture_rendez_vous_id_key;
CREATE UNIQUE INDEX uq_facture_initiale_rendez_vous ON facture (rendez_vous_id) WHERE facture_origine_id IS NULL;
CREATE INDEX ix_facture_rendez_vous ON facture (rendez_vous_id);
CREATE INDEX ix_facture_origine ON facture (facture_origine_id) WHERE facture_origine_id IS NOT NULL;
