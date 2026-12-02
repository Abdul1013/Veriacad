"""Export or compare a private revocation checkpoint from a local Compose database before routing public traffic."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import subprocess

def checkpoint(database):
    query = """SELECT c.id,c.lifecycle_signature,r.reason_code,r.rationale,r.registrar,r.assigned_to,r.decided_at
               FROM credentials c JOIN review_items r ON r.credential_id=c.id
               WHERE c.lifecycle_status='REVOKED' ORDER BY c.id"""
    command = ["docker","compose","exec","-T","postgres","psql","-XAt","-v","ON_ERROR_STOP=1","-U","postgres","-d",database,
               "-c",f"SELECT row_to_json(item) FROM ({query}) item"]
    rows = subprocess.check_output(command,text=True).splitlines()
    result = {}
    for row in map(json.loads,rows):
        canonical = json.dumps(row,sort_keys=True,separators=(",",":")).encode()
        result[row["id"]] = hashlib.sha256(canonical).hexdigest()
    return result

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("action",choices=["export","check"])
    parser.add_argument("file",type=Path)
    parser.add_argument("--database",default="credentials_v2")
    args = parser.parse_args()
    current = checkpoint(args.database)
    if args.action == "export":
        with os.fdopen(os.open(args.file,os.O_CREAT|os.O_EXCL|os.O_WRONLY,0o600),"w") as out:
            json.dump(current,out,sort_keys=True)
        return
    required = json.loads(args.file.read_text())
    missing = sum(current.get(key)!=digest for key,digest in required.items())
    if missing:
        raise SystemExit(f"Keep status traffic disabled: {missing} retained decision(s) missing or changed.")
    print(f"Reconciled {len(required)} retained revocation decisions.")

if __name__=="__main__":
    main()
