"""Apply the Compose migrator to a fresh quarantined restore, comparing pre-upgrade v2 records."""
import json
from pathlib import Path
import subprocess
import tempfile
import sys
import uuid

ROOT = Path(__file__).resolve().parents[1]
DB = "credentials_v2"
COMPOSE = ["docker", "compose"]
POSTGRES = COMPOSE + ["exec", "-T", "postgres"]
TABLES = ("credentials", "review_items", "credential_audit_events", "verification_events",
          "worker_control", "investigation_cases", "case_evidence", "run_cases", "run_receipts")


def read_sql(database, statement):
    return subprocess.check_output(POSTGRES + ["psql", "-XAt", "-v", "ON_ERROR_STOP=1", "-U", "postgres",
                                              "-d", database, "-c", statement], text=True).strip()


def counts(database):
    return {table:int(read_sql(database, "SELECT count(*) FROM "+table)) for table in TABLES}


def run():
    database = "audit_upgrade_" + uuid.uuid4().hex
    subprocess.run(POSTGRES + ["createdb", "-U", "postgres", database], check=True)
    try:
        with tempfile.TemporaryFile() as snapshot:
            subprocess.run(POSTGRES + ["pg_dump", "-U", "postgres", "-Fc", DB], stdout=snapshot, check=True)
            snapshot.seek(0)
            subprocess.run(POSTGRES + ["pg_restore", "--exit-on-error", "-U", "postgres", "-d", database],
                           stdin=snapshot, check=True)
        before = counts(database)
        # On later re-runs a backup may already have Flyway history; report that fact explicitly.
        was_v2 = read_sql(database, "SELECT to_regclass('audit_events') IS NULL") == "t"
        subprocess.run(COMPOSE + ["run", "--rm", "--no-deps", "-e",
                       "DATABASE_URL=jdbc:postgresql://postgres:5432/"+database, "migrate"], check=True)
        assert before == counts(database)
        for role in ("award_public", "award_worker", "award_private"):
            for privilege in ("INSERT", "UPDATE", "DELETE", "TRUNCATE"):
                assert read_sql(database, f"SELECT has_table_privilege('{role}','audit_events','{privilege}')") == "f"
            assert read_sql(database, f"SELECT has_function_privilege('{role}',"
                            "'append_audit_event(text,text,text,text)','EXECUTE')") == "f"
        assert read_sql(database, "SELECT count(*) FROM audit_events WHERE event_type='COVERAGE_START'") == "1"
        evidence = {"source":"v2" if was_v2 else "already migrated", "quarantined_restore":True,
                    "row_counts_preserved":before, "forbidden_ledger_grants_checked":15}
        if not was_v2:
            sys.path.insert(0,str(ROOT/"ops"))
            from recovery import verify_restored_audit
            head_file = ROOT/"traces"/"audit-checkpoint.json"
            evidence["retained_head_verified"] = verify_restored_audit(database,head_file)
            read_sql(database, "UPDATE audit_events SET actor='changed-in-quarantine' WHERE sequence_no=1")
            try:
                verify_restored_audit(database,head_file)
            except ValueError as failure:
                assert "sequence 1" in str(failure)
                evidence["altered_restore"] = str(failure)
            else:
                raise AssertionError("An altered restored database was accepted")
        print(json.dumps(evidence))
        name = "audit-migration.json" if was_v2 else "audit-restore.json"
        (ROOT/"traces"/name).write_text(json.dumps(evidence, indent=2)+"\n")
    finally:
        subprocess.run(POSTGRES + ["dropdb", "-U", "postgres", database], check=True)


if __name__ == "__main__":
    run()
