#!/bin/bash
# Creates the read-only user QueryMitra connects as.
# Runs automatically the first time the sample MySQL container starts.
# The password comes from SAMPLE_RO_PASSWORD in .env, so it is never written in git.
set -euo pipefail

if [ -z "${SAMPLE_RO_PASSWORD:-}" ]; then
  echo "SAMPLE_RO_PASSWORD is not set" >&2
  exit 1
fi

mysql -uroot -p"${MYSQL_ROOT_PASSWORD}" <<SQL
CREATE USER 'querymitra_ro'@'%' IDENTIFIED BY '${SAMPLE_RO_PASSWORD}';
GRANT SELECT, SHOW VIEW ON shop.* TO 'querymitra_ro'@'%';
SQL
