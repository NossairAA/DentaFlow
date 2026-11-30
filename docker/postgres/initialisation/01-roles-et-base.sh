#!/usr/bin/env bash
# Crée les deux rôles PostgreSQL de DentaFlow et la base (ADR-0009).
# Exécuté une seule fois par l'image officielle postgres, à la création du volume.
# Le superutilisateur ne sert qu'ici. L'application n'utilise jamais ce compte.
set -euo pipefail

: "${DENTAFLOW_DB_NAME:?variable manquante}"
: "${DENTAFLOW_DB_OWNER_USER:?variable manquante}"
: "${DENTAFLOW_DB_OWNER_PASSWORD:?variable manquante}"
: "${DENTAFLOW_DB_APP_USER:?variable manquante}"
: "${DENTAFLOW_DB_APP_PASSWORD:?variable manquante}"

psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" \
    -v base="$DENTAFLOW_DB_NAME" \
    -v proprietaire="$DENTAFLOW_DB_OWNER_USER" \
    -v mdp_proprietaire="$DENTAFLOW_DB_OWNER_PASSWORD" \
    -v applicatif="$DENTAFLOW_DB_APP_USER" \
    -v mdp_applicatif="$DENTAFLOW_DB_APP_PASSWORD" <<'SQL'
CREATE ROLE :"proprietaire" LOGIN PASSWORD :'mdp_proprietaire';
CREATE ROLE :"applicatif" LOGIN PASSWORD :'mdp_applicatif';
CREATE DATABASE :"base" OWNER :"proprietaire";
REVOKE ALL ON DATABASE :"base" FROM PUBLIC;
GRANT CONNECT ON DATABASE :"base" TO :"applicatif";
SQL
