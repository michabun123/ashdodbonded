set -e
TARGET=ashdod_bonded
# 1. own role and own database (server owner "bearing"); the sclad database is not touched
PGPASSWORD="$ADMIN_PW" psql -q -v ON_ERROR_STOP=1 -v pw="$APP_PW" -U bearing -d bearing <<'SQL'
SELECT format('CREATE ROLE ashdod_bonded LOGIN PASSWORD %L', :'pw') WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'ashdod_bonded') \gexec
SELECT format('ALTER ROLE ashdod_bonded LOGIN PASSWORD %L', :'pw') \gexec
GRANT ashdod_bonded TO bearing;
SELECT 'CREATE DATABASE ashdod_bonded OWNER ashdod_bonded' WHERE NOT EXISTS (SELECT 1 FROM pg_database WHERE datname = 'ashdod_bonded') \gexec
REVOKE ALL ON DATABASE ashdod_bonded FROM PUBLIC;
SELECT 'connections ' || count(*) || ' of ' || current_setting('max_connections') FROM pg_stat_activity;
SQL
new() { PGPASSWORD="$APP_PW" psql -qAt -v ON_ERROR_STOP=1 -U ashdod_bonded -d $TARGET "$@"; }
old() { PGPASSWORD="$SOURCE_PW" PGOPTIONS='-c default_transaction_read_only=on' "$@"; }
# 2. never overwrite data by accident
if [ "$(new -c "select to_regclass('public.tally_report') is not null")" = t ] && [ "$RESET" != yes ]; then
  echo "STOP: $TARGET already has data (RESET=yes replaces it)"; exit 3
fi
# 3. read-only dump of sclad, loaded in one transaction
old pg_dump -U sclad -d sclad --no-owner --no-privileges -f /tmp/sclad.sql
new -c 'DROP SCHEMA IF EXISTS public CASCADE; CREATE SCHEMA public;'
new --single-transaction -f /tmp/sclad.sql > /dev/null
# 4. test mails must not go to the real office by default
new -c 'UPDATE mail_contact SET default_selected = FALSE WHERE default_selected'
for t in tally_report tally_line tally_remark tally_photo app_user employee job_role package_type mail_contact flyway_schema_history; do
  echo "$t: sclad $(old psql -At -U sclad -d sclad -c "select count(*) from $t" 2>&1) / new $(new -c "select count(*) from $t" 2>&1)"
done
echo "copy finished"
