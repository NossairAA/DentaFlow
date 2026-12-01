-- Double authentification TOTP (F-012, ADR-0014).
-- Le secret est chiffré en AES-256-GCM par l'application : la base ne voit jamais le secret en clair.

ALTER TABLE utilisateur
    ADD COLUMN secret_totp_chiffre bytea,
    ADD COLUMN mfa_activee_le      timestamptz,
    ADD COLUMN totp_dernier_pas    bigint,
    ADD CONSTRAINT ck_utilisateur_mfa_coherente
        CHECK ((secret_totp_chiffre IS NULL) = (mfa_activee_le IS NULL));

COMMENT ON COLUMN utilisateur.secret_totp_chiffre IS 'Secret TOTP chiffré en AES-256-GCM : version de clé, vecteur d''initialisation, chiffré et étiquette.';
COMMENT ON COLUMN utilisateur.totp_dernier_pas IS 'Dernier pas TOTP accepté : un code de ce pas ou d''un pas antérieur est refusé (anti-rejeu).';

-- Codes de secours à usage unique. Seule leur empreinte HMAC-SHA256 est stockée.
-- La régénération remplace les anciens codes : le rôle applicatif garde DELETE sur cette table.
CREATE TABLE code_secours (
    id             uuid        PRIMARY KEY,
    utilisateur_id uuid        NOT NULL REFERENCES utilisateur (id),
    empreinte      varchar(64) NOT NULL,
    cree_le        timestamptz NOT NULL,
    utilise_le     timestamptz,
    CONSTRAINT uk_code_secours_empreinte UNIQUE (utilisateur_id, empreinte),
    CONSTRAINT ck_code_secours_empreinte CHECK (empreinte ~ '^[0-9a-f]{64}$')
);

CREATE INDEX ix_code_secours_utilisateur ON code_secours (utilisateur_id);

COMMENT ON TABLE code_secours IS 'Codes de secours de la double authentification, hachés par HMAC-SHA256 avec une clé serveur.';
