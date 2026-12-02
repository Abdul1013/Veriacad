"""Exercise two fresh quarantined restore databases and actual Compose role grants. Requires a running local stack."""
import json
import os
import subprocess
import sys
import tempfile
import time
import uuid
from pathlib import Path
from urllib import request

ROOT=Path(__file__).resolve().parents[1]
TOOLS=["docker","compose","exec","-T","postgres"]
env=dict(line.split("=",1) for line in (ROOT/".env").read_text().splitlines() if "=" in line and not line.startswith("#"))

def pg(*args,stdin=None):
    return subprocess.check_output([*TOOLS,*args],input=stdin)

def sql(db,statement):
    return pg("psql","-XAt","-v","ON_ERROR_STOP=1","-U","postgres","-d",db,"-c",statement).decode().strip()

def call(path,role,body=None,method="POST"):
    headers={"Authorization":"Bearer "+env[role],"Idempotency-Key":str(uuid.uuid4()),"Content-Type":"application/json"}
    req=request.Request("http://127.0.0.1:8081"+path,headers=headers,method=method,data=json.dumps(body).encode() if body else None)
    with request.urlopen(req,timeout=10) as reply:return reply.read()

def run():
    import base64
    db="credentials_v2"
    issued=call("/api/credentials","ISSUER_TOKEN",{"recipientReference":"GRAD-2026-002","award":"Data Analysis"}).split(b".")
    ref=json.loads(base64.urlsafe_b64decode(issued[1]+b"==="))["id"]
    old=pg("pg_dump","-U","postgres","-d",db,"-Fc")
    call("/api/credentials/"+ref+"/revocations","REGISTRAR_TOKEN",{"code":"AWARD_REPLACED","rationale":"Reissued synthetic training award."})
    latest=pg("pg_dump","-U","postgres","-d",db,"-Fc")
    with tempfile.TemporaryDirectory() as temp:
        checkpoint=str(Path(temp)/"checkpoint")
        command=[sys.executable,str(ROOT/"ops/recovery.py")]
        subprocess.run([*command,"export",checkpoint],check=True)
        for archive,expected in [(old,1),(latest,0)]:
            quarantine="drill_"+uuid.uuid4().hex
            pg("createdb","-U","postgres",quarantine)
            try:
                pg("pg_restore","--exit-on-error","-U","postgres","-d",quarantine,stdin=archive)
                checked=subprocess.run([*command,"check",checkpoint,"--database",quarantine],capture_output=True)
                assert checked.returncode==expected,(checked.returncode,expected)
            finally:pg("dropdb","-U","postgres",quarantine)
    for role,table,verb in [("award_worker","credentials","UPDATE"),("award_worker","review_items","SELECT"),
                            ("award_public","review_items","SELECT"),("award_public","credentials","SELECT"),
                            ("award_private","credential_audit_events","DELETE")]:
        assert sql(db,f"SELECT has_table_privilege('{role}','{table}','{verb}')")=="f"
    call("/api/operator/stop","OPERATOR_TOKEN")
    try:
        subprocess.run(["docker","compose","restart","worker"],check=True,capture_output=True)
        control=json.loads(call("/api/operator/runs","OPERATOR_TOKEN",method="GET"))["control"]
        assert control["enabled"] is False
    finally:call("/api/operator/resume","OPERATOR_TOKEN")
    report={"date_utc":time.strftime("%Y-%m-%dT%H:%M:%SZ",time.gmtime()),"engine":sql(db,"SHOW server_version"),
        "stale_snapshot":"rejected","current_snapshot":"reconciled","forbidden_database_grants_checked":5,
        "worker_restart_while_stopped":"durable stop retained; explicit resume succeeded"}
    (ROOT/"traces/restore-and-grants.json").write_text(json.dumps(report,indent=2)+"\n")
    print(json.dumps(report))

if __name__=="__main__":run()
