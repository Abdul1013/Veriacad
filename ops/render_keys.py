"""Create fresh Render deployment signing/session keys in a protected env file."""
import base64
import os
from pathlib import Path
import secrets
import subprocess
import sys


def ed25519_pair():
    private = subprocess.check_output(
        ["openssl", "genpkey", "-algorithm", "ED25519", "-outform", "DER"]
    )
    public = subprocess.check_output(
        ["openssl", "pkey", "-inform", "DER", "-pubout", "-outform", "DER"], input=private
    )
    return private, public


def encoded(value):
    return base64.b64encode(value).decode("ascii")


def create_settings():
    campus_signing, campus_verify = [], []
    for institution in ("NORTH", "COAST", "LAKE"):
        private, public = ed25519_pair()
        campus_signing.append(f"{institution}.v1={encoded(private)}")
        campus_verify.append(f"{institution}.v1={encoded(public)}")
    credential_private, credential_public = ed25519_pair()
    key_id = "render-" + secrets.token_hex(8)
    return {
        "CAMPUS_SESSION_SECRET": secrets.token_hex(32),
        "CAMPUS_SIGNING_KEYS": ";".join(campus_signing),
        "CAMPUS_VERIFY_KEYS": ";".join(campus_verify),
        "CREDENTIAL_KEY_ID": key_id,
        "CREDENTIAL_PRIVATE_KEY": encoded(credential_private),
        "CREDENTIAL_TRUSTED_PUBLIC_KEYS": f"{key_id}={encoded(credential_public)}",
    }


def main():
    path = Path(sys.argv[1] if len(sys.argv) > 1 else ".env.render")
    try:
        values = create_settings()
        with os.fdopen(os.open(path, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600), "w") as output:
            for name, value in values.items():
                output.write(f"{name}={value}\n")
    except FileExistsError:
        raise SystemExit("Refusing to overwrite an existing key file.") from None
    except (OSError, subprocess.CalledProcessError) as failure:
        path.unlink(missing_ok=True)
        raise SystemExit(f"Could not create deployment keys: {failure}") from None
    print(f"Fresh key material saved with owner-only permissions to {path}.")


if __name__ == "__main__":
    main()
