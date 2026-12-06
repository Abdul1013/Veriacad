"""Validate Compose release settings without displaying any secret material."""
import base64
import os
from pathlib import Path
import re
import stat
import sys
from urllib.parse import urlsplit


REQUIRED = (
    "ADMIN_DB_PASSWORD", "PUBLIC_DB_PASSWORD", "PRIVATE_DB_PASSWORD", "WORKER_DB_PASSWORD",
    "ISSUER_TOKEN", "REGISTRAR_TOKEN", "REVIEWER_A_TOKEN", "REVIEWER_B_TOKEN",
    "OPERATOR_TOKEN", "AUDITOR_TOKEN", "CREDENTIAL_KEY_ID", "CREDENTIAL_PRIVATE_KEY",
    "CREDENTIAL_TRUSTED_PUBLIC_KEYS", "CAMPUS_SESSION_SECRET", "CAMPUS_SIGNING_KEYS",
    "CAMPUS_VERIFY_KEYS", "CAMPUS_NORTH_PASSWORD", "CAMPUS_COAST_PASSWORD",
    "CAMPUS_LAKE_PASSWORD", "CAMPUS_PUBLIC_ORIGIN",
)
TOKENS = ("ISSUER_TOKEN", "REGISTRAR_TOKEN", "REVIEWER_A_TOKEN", "REVIEWER_B_TOKEN",
          "OPERATOR_TOKEN", "AUDITOR_TOKEN")


def read_settings(path):
    settings = {}
    for line_number, line in enumerate(path.read_text().splitlines(), 1):
        if not line.strip() or line.lstrip().startswith("#"):
            continue
        if "=" not in line:
            raise ValueError(f"invalid .env line {line_number}")
        name, value = line.split("=", 1)
        if name in settings:
            raise ValueError(f"duplicate setting {name}")
        settings[name] = value
    return settings


def registry(value, pattern):
    entries = {}
    for item in value.split(";"):
        name, separator, encoded = item.partition("=")
        if not separator or not re.fullmatch(pattern, name) or not encoded or name in entries:
            raise ValueError("invalid signing key registry")
        base64.b64decode(encoded, validate=True)
        entries[name] = encoded
    return entries


def validate(settings):
    missing = [name for name in REQUIRED if not settings.get(name)]
    if missing:
        raise ValueError("missing settings: " + ", ".join(missing))
    if any(len(settings[name]) < 32 for name in TOKENS):
        raise ValueError("each role token must contain at least 32 characters")
    if len({settings[name] for name in TOKENS}) != len(TOKENS):
        raise ValueError("role tokens must be distinct")
    db_names = ("ADMIN_DB_PASSWORD", "PUBLIC_DB_PASSWORD", "PRIVATE_DB_PASSWORD", "WORKER_DB_PASSWORD")
    if len({settings[name] for name in db_names}) != len(db_names):
        raise ValueError("database passwords must be distinct")
    if not re.fullmatch(r"[0-9a-f]{64}", settings["CAMPUS_SESSION_SECRET"]):
        raise ValueError("CAMPUS_SESSION_SECRET must be 32 random bytes in hex")

    origin = urlsplit(settings["CAMPUS_PUBLIC_ORIGIN"])
    if origin.scheme != "https" or not origin.hostname or origin.path not in ("", "/") or origin.query or origin.fragment:
        raise ValueError("CAMPUS_PUBLIC_ORIGIN must be an HTTPS origin without a path, query or fragment")

    public = registry(settings["CAMPUS_VERIFY_KEYS"], r"[A-Z]{2,16}[.]v[0-9]+")
    private = registry(settings["CAMPUS_SIGNING_KEYS"], r"[A-Z]{2,16}[.]v[0-9]+")
    if not private.keys() <= public.keys():
        raise ValueError("every private campus signing key needs a matching public key ID")
    trusted = registry(settings["CREDENTIAL_TRUSTED_PUBLIC_KEYS"], r"[a-zA-Z0-9_-]{1,64}")
    if settings["CREDENTIAL_KEY_ID"] not in trusted:
        raise ValueError("CREDENTIAL_KEY_ID is missing from the trusted public-key registry")
    base64.b64decode(settings["CREDENTIAL_PRIVATE_KEY"], validate=True)


def main():
    path = Path(sys.argv[1] if len(sys.argv) > 1 else ".env")
    if not path.is_file():
        raise SystemExit("Create the deployment .env file first.")
    if os.name == "posix" and stat.S_IMODE(path.stat().st_mode) & 0o077:
        raise SystemExit("Restrict .env permissions to owner read/write (chmod 600 .env).")
    try:
        settings = read_settings(path)
        settings.update({name: value for name, value in os.environ.items() if name in REQUIRED})
        validate(settings)
    except (OSError, ValueError) as failure:
        raise SystemExit("Release configuration rejected: " + str(failure)) from None
    print("Release configuration is structurally valid; secret values were not printed.")


if __name__ == "__main__":
    main()
