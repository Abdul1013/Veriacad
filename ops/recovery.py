"""Export or compare a private revocation checkpoint from a local Compose database before routing public traffic."""
import argparse
import csv
from verify_audit import unique_object, verify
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

def verify_restored_audit(database, head_file):
    """Stream one atomic ordered snapshot from a quarantined restore into the independent verifier."""
    query = ("COPY (SELECT sequence_no,previous_hash,institution,actor,event_type,entity,recorded_us,detail,event_hash "
             "FROM audit_events ORDER BY sequence_no) TO STDOUT WITH (FORMAT csv, HEADER true)")
    required = json.loads(head_file.read_text(), object_pairs_hook=unique_object)
    if not isinstance(required, dict):
        raise ValueError("invalid audit checkpoint")
    command = ["docker","compose","exec","-T","postgres","psql","-Xq","-v","ON_ERROR_STOP=1",
               "-U","postgres","-d",database,"-c",query]
    with subprocess.Popen(command, stdout=subprocess.PIPE,text=True) as reader:
        try:
            head = verify(csv.DictReader(reader.stdout),required)
        finally:
            reader.stdout.close()
        if reader.wait() != 0:
            raise ValueError("could not read restored audit history")
    return head


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("action",choices=["export","check"])
    parser.add_argument("file",type=Path)
    parser.add_argument("--database",default="credentials_v2")
    parser.add_argument("--audit-checkpoint",type=Path,help="Also check the restored audit history against this independent head")
    args = parser.parse_args()
    if args.audit_checkpoint and args.action != "check":
        parser.error("--audit-checkpoint requires check")
    current = checkpoint(args.database)
    if args.action == "export":
        with os.fdopen(os.open(args.file,os.O_CREAT|os.O_EXCL|os.O_WRONLY,0o600),"w") as out:
            json.dump(current,out,sort_keys=True)
        return
    required = json.loads(args.file.read_text())
    missing = sum(current.get(key)!=digest for key,digest in required.items())
    if missing:
        raise SystemExit(f"Keep status traffic disabled: {missing} retained decision(s) missing or changed.")
    if args.audit_checkpoint:
        try:
            head = verify_restored_audit(args.database,args.audit_checkpoint)
        except (OSError, KeyError, TypeError, ValueError) as failure:
            raise SystemExit(f"Keep status traffic disabled: {failure}")
        print(f"Verified restored ledger through sequence {head['sequence']}.")
    print(f"Reconciled {len(required)} retained revocation decisions.")

if __name__=="__main__":
    main()
