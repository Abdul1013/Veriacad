"""Create installation-specific demo registrar passwords and institution signing keys for dev_settings."""
import base64
import secrets
import subprocess


def build_wallet_settings(existing):
    campuses = ("NORTH", "COAST", "LAKE")
    result = {}
    for code in campuses:
        name = "CAMPUS_" + code + "_PASSWORD"
        if name not in existing:
            result[name] = secrets.token_hex(24)
    if "CAMPUS_SESSION_SECRET" not in existing:
        result["CAMPUS_SESSION_SECRET"] = secrets.token_hex(32)
    secret_keys = "CAMPUS_SIGNING_KEYS"
    public_keys = "CAMPUS_VERIFY_KEYS"
    if (secret_keys in existing) != (public_keys in existing):
        raise ValueError("Restore the matching campus key registry before extending settings")
    if secret_keys not in existing:
        private_registry, public_registry = [], []
        for code in campuses:
            private = subprocess.check_output(["openssl","genpkey","-algorithm","ED25519","-outform","DER"])
            public = subprocess.check_output(["openssl","pkey","-inform","DER","-pubout","-outform","DER"], input=private)
            for registry, key in ((private_registry,private),(public_registry,public)):
                registry.append(code+".v1="+base64.b64encode(key).decode())
        result[secret_keys] = ";".join(private_registry)
        result[public_keys] = ";".join(public_registry)
    return result
