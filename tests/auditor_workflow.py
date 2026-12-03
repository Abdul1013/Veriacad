"""Auditor segment used by the live browser workflow. Exercises real exports and offline proof verification."""
import json
from pathlib import Path
import subprocess
import sys
import time
from playwright.sync_api import expect

ROOT = Path(__file__).resolve().parents[1]
VERIFY = ROOT / "ops" / "verify_audit.py"


def run_verifier(export, *flags, expected=0):
    result = subprocess.run([sys.executable, str(VERIFY), str(export), *map(str, flags)],
                            capture_output=True, text=True)
    assert result.returncode == expected, result.stderr
    return result.stdout.strip() if expected == 0 else result.stderr.strip()


def exercise_auditor(page, private_url, credential, case, token, temp, explain):
    page.goto(private_url + "/auditor.html")
    page.locator("#token").fill(token)
    page.locator("#verify").click()
    expect(page.locator("#summary")).to_contain_text("History verified through sequence")
    explain("The auditor verifies each event from the migration boundary to the current head. The export covers the registrar, worker and reviewer.", 10)
    files = {}
    for fmt in ("json", "csv"):
        with page.expect_download() as download:
            page.get_by_role("button", name="Download " + fmt.upper()).click()
        files[fmt] = Path(temp) / ("audit-events." + fmt)
        download.value.save_as(files[fmt])
    checkpoint = Path(temp) / "checkpoint.json"
    head = json.loads(run_verifier(files["json"], "--save-checkpoint", checkpoint))
    run_verifier(files["csv"], "--checkpoint", checkpoint)
    document = json.loads(files["json"].read_text())
    events = document["events"]
    assert head["hash"] == document["proof"]["hash"]
    required = {(credential, "ISSUED"), (credential, "REVOKED"), (case, "CASE_OPENED"), (case, "DISPOSITION_BENIGN")}
    assert required <= {(entry["entity"], entry["event_type"]) for entry in events}
    recent = next(event for event in events if event["entity"] == credential and event["event_type"] == "ISSUED")
    sequence = recent["sequence_no"]
    changed = Path(temp) / "altered.json"
    recent["actor"] = "changed-in-offline-copy"
    changed.write_text(json.dumps(document))
    changed_error = run_verifier(changed, "--checkpoint", checkpoint, expected=1)
    assert changed_error.endswith("sequence " + str(sequence))
    truncated = Path(temp) / "shortened.json"
    truncated.write_text(json.dumps({"events": json.loads(files["json"].read_text())["events"][:-1]}))
    truncation_error = run_verifier(truncated, "--checkpoint", checkpoint, expected=1)
    assert truncation_error.endswith("sequence " + str(head["sequence"]))
    page.goto("about:blank")
    page.set_content('<main style="font:24px system-ui;padding:48px"><h1>Offline verifier</h1>'
                     '<p>Separate copies of the synthetic export · Python standard library</p>'
                     '<p id="summary"></p><pre id="proof"></pre></main>')
    page.locator("#summary").evaluate("(el, value) => el.textContent=value",
        "Independent export checks completed")
    page.locator("#proof").evaluate("(el, value) => el.textContent=value",
        "Offline verifier output\nChanged actor: " + changed_error + "\nRemoved tail: " + truncation_error)
    explain("An independent verifier checks a downloaded copy against a separately saved checkpoint. Editing one actor breaks its digest. Removing the last event breaks the checkpoint comparison.", 13)
    (ROOT/"traces"/"audit-export.json").write_bytes(files["json"].read_bytes())
    (ROOT/"traces"/"audit-checkpoint.json").write_bytes(checkpoint.read_bytes())
    report = {"captured_utc": time.strftime("%Y-%m-%dT%H:%M:%SZ",time.gmtime()), "verified_head":head,
              "observed_lifecycle":sorted(kind for _,kind in required), "formats_checked":["json","csv"],
              "changed_export":changed_error, "truncated_export":truncation_error,
              "checkpoint_custody":"Temporary separate file during the drill; no external WORM custody"}
    (ROOT/"traces"/"auditor-acceptance.json").write_text(json.dumps(report, indent=2)+"\n")
