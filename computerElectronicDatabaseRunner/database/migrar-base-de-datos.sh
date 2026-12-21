#!/usr/bin/env sh
# Ejecutor portatil de migraciones. No imprime variables de entorno.
# Colocar junto a ce-db-migrate.jar. La configuracion privada esta en
# ../backend/application-local.properties salvo que CE_CONFIG_FILE ya exista.
# Requiere Java 21 en PATH. No usa Maven ni rutas fijas de una maquina.
set -eu

SCRIPT_DIR=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
JAR="$SCRIPT_DIR/ce-db-migrate.jar"

if [ ! -f "$JAR" ]; then
  echo "No se encontro ce-db-migrate.jar junto al script." >&2
  exit 70
fi

if ! command -v java >/dev/null 2>&1; then
  echo "No se encontro Java 21 en PATH." >&2
  exit 70
fi

if [ -z "${CE_CONFIG_FILE:-}" ]; then
  CE_CONFIG_FILE="$SCRIPT_DIR/../backend/application-local.properties"
  export CE_CONFIG_FILE
fi

if [ -z "${CE_DB_MIGRATE_LOG:-}" ]; then
  CE_DB_MIGRATE_LOG="$SCRIPT_DIR/../logs/db-migrate.log"
  export CE_DB_MIGRATE_LOG
fi

exec java -Dfile.encoding=UTF-8 -jar "$JAR" "$@"
