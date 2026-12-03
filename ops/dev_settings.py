"""Generate local demo secrets for Compose; never print keys or overwrite existing settings."""
import base64
import os
from pathlib import Path
import secrets
import subprocess
import sys

def main():
    if sys.argv[1:] == ["--extend"]:
        path = Path(".env")
        with path.open("r+") as settings_file:
            current = settings_file.read()
            if not any(line.startswith("AUDITOR_TOKEN=") for line in current.splitlines()):
                settings_file.write(("" if current.endswith("\n") else "\n") + "AUDITOR_TOKEN=" + secrets.token_hex(32) + "\n")
        return
    path = Path(sys.argv[1] if len(sys.argv) > 1 else ".env")
    private = subprocess.check_output(["openssl", "genpkey", "-algorithm", "ED25519", "-outform", "DER"])
    public = subprocess.check_output(["openssl", "pkey", "-inform", "DER", "-pubout", "-outform", "DER"], input=private)
    settings = {key: secrets.token_hex(32) for key in (
        "ADMIN_DB_PASSWORD", "PUBLIC_DB_PASSWORD", "PRIVATE_DB_PASSWORD", "WORKER_DB_PASSWORD",
        "AUDITOR_TOKEN", "REGISTRAR_TOKEN", "ISSUER_TOKEN", "OPERATOR_TOKEN", "REVIEWER_A_TOKEN", "REVIEWER_B_TOKEN")}
    settings["CREDENTIAL_KEY_ID"] = "school-demo-v2"
    settings["CREDENTIAL_PRIVATE_KEY"] = base64.b64encode(private).decode()
    settings["CREDENTIAL_TRUSTED_PUBLIC_KEYS"] = "school-demo-v2=" + base64.b64encode(public).decode()
    with os.fdopen(os.open(path, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600), "w") as output:
        for key, value in settings.items():
            print(f"{key}={value}", file=output)

if __name__ == "__main__":
    main()
