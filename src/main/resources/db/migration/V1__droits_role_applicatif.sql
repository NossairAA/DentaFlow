-- Droits du rôle applicatif (ADR-0009).
-- Flyway s'exécute avec le rôle propriétaire. L'application s'exécute avec ${roleApplicatif},
-- qui ne peut ni créer ni modifier le schéma. Les droits par défaut couvrent les tables futures.
-- Une table qui doit être restreinte davantage, comme l'audit, retire ses droits dans sa migration.

GRANT USAGE ON SCHEMA dentaflow TO ${roleApplicatif};

ALTER DEFAULT PRIVILEGES IN SCHEMA dentaflow
    GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO ${roleApplicatif};

ALTER DEFAULT PRIVILEGES IN SCHEMA dentaflow
    GRANT USAGE, SELECT ON SEQUENCES TO ${roleApplicatif};
