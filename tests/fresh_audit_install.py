"""Validate the published Compose bootstrap in a unique disposable project with its own empty volume."""
import json
from pathlib import Path
import subprocess
import tempfile
import uuid

ROOT = Path(__file__).resolve().parents[1]


def check():
    project = "credential-fresh-" + uuid.uuid4().hex
    local = ["docker","compose"]
    image = subprocess.check_output(local + ["images","-q","migrate"],text=True).strip()
    if not image:
        raise RuntimeError("Build and run the local migrate service first")
    tags = json.loads(subprocess.check_output(["docker","image","inspect",image,"--format","{{json .RepoTags}}"],text=True))
    image = next(tag for tag in tags if "migrate" in tag)
    with tempfile.TemporaryDirectory() as temp:
        overlay = Path(temp)/"fresh.yaml"
        overlay.write_text("services:\n  migrate:\n    image: "+image+"\n")
        fresh = local + ["-p",project,"-f","compose.yaml","-f",str(overlay)]
        try:
            subprocess.run(fresh+["up","-d","--wait","postgres"],check=True)
            subprocess.run(fresh+["run","--rm","--pull","never","--no-deps","migrate"],check=True)
            result = subprocess.check_output(fresh+["exec","-T","postgres","psql","-XAt","-U","postgres",
                "-d","credentials_v2","-c","SELECT event_type,detail FROM audit_events ORDER BY sequence_no"],text=True).strip()
            assert result == "COVERAGE_START|prior_lifecycle_events=0,prior_cases=0,prior_review_actions=0", result
            (ROOT/"traces"/"audit-fresh-install.json").write_text(json.dumps({
                "database":"fresh PostgreSQL 16 Compose volume", "first_event":result,
                "migration_version":3},indent=2)+"\n")
        finally:
            subprocess.run(fresh+["down","--volumes"],check=True)


if __name__ == "__main__":
    check()
