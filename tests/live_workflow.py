"""Exercise real Compose HTTP listeners, browser, worker and assignments. Optional --record produces a captioned demo."""
import argparse
import base64
import json
import os
from pathlib import Path
import tempfile
import time
import uuid
from urllib import request, error
from playwright.sync_api import sync_playwright, expect

ROOT=Path(__file__).resolve().parents[1]
PUBLIC="http://127.0.0.1:8080"
PRIVATE="http://127.0.0.1:8081"
settings=dict(line.split("=",1) for line in (ROOT/".env").read_text().splitlines() if "=" in line and not line.startswith("#"))

def api(base,path,token=None,body=None,method=None):
    headers={}
    if token: headers["Authorization"]="Bearer "+settings[token]
    if body is not None: headers["Content-Type"]="application/json"
    req=request.Request(base+path,headers=headers,data=json.dumps(body).encode() if body is not None else None,method=method)
    try:
        with request.urlopen(req,timeout=8) as reply: return reply.status,reply.read().decode()
    except error.HTTPError as exc: return exc.code,exc.read().decode()

def poll(read,timeout=14):
    end=time.monotonic()+timeout
    while time.monotonic()<end:
        value=read()
        if value:return value
        time.sleep(.06)
    raise AssertionError("Timed out waiting for workflow milestone")

def workflow(record, auditor=False):
    def ready():
        try:
            return api(PRIVATE,"/issue.html")[0]==200 and api(PUBLIC,"/api/trust-keys")[0]==200
        except (OSError,TimeoutError):
            return False
    poll(ready,45)
    export=ROOT/"docs"/"release"
    export.mkdir(parents=True,exist_ok=True)
    with tempfile.TemporaryDirectory() as temp, sync_playwright() as playwright:
        browser=playwright.chromium.launch(channel=os.environ.get("CAPSTONE_BROWSER_CHANNEL","chrome"))
        context=browser.new_context(viewport={"width":1184,"height":848},
            **({"record_video_dir":temp,"record_video_size":{"width":1184,"height":848}} if record else {}))
        page=context.new_page()
        def explain(text,seconds):
            if not record:return
            page.evaluate("""text=>{let e=document.getElementById('demo-caption');if(!e){e=document.createElement('aside');e.id='demo-caption';document.body.append(e);}
                Object.assign(e.style,{position:'fixed',bottom:'0',left:'0',right:'0',background:'#173b42',color:'white',padding:'17px 50px',
                font:'21px/1.45 system-ui',zIndex:999});e.textContent=text;}""",text)
            page.wait_for_timeout(seconds*1000)
        page.goto(PRIVATE+"/issue.html")
        page.locator("#token").fill(settings["ISSUER_TOKEN"])
        explain("The school issues an award from its synthetic roster. Only this private service holds the signing key.",16)
        with page.expect_download() as download:page.get_by_role("button",name="Issue and download").click()
        award=Path(temp)/"award.jws";download.value.save_as(award)
        token=award.read_text();head,body,sig=token.split(".")
        claims=json.loads(base64.urlsafe_b64decode(body+"==="));reference=claims["id"]
        assert json.loads(base64.urlsafe_b64decode(head+"==="))["alg"]=="Ed25519"
        page.goto(PUBLIC);page.locator("#credential-file").set_input_files(award)
        expect(page.locator("#current-status")).to_have_text("Current status: VALID")
        explain("The employer’s browser verifies the exact signed award. Only its opaque reference is sent to check current status.",19)
        changed=Path(temp)/"changed.jws"
        modified=base64.urlsafe_b64encode(json.dumps(dict(claims,award="Modified example")).encode()).decode().rstrip("=")
        changed.write_text(head+"."+modified+"."+sig)
        page.locator("#credential-file").set_input_files(changed)
        expect(page.locator("#authenticity")).to_have_text("Signature is not authentic.")
        explain("Changing the award breaks its signature. The verifier hides the claims and makes no status lookup for this file.",16)
        page.goto(PRIVATE+"/registrar.html")
        page.locator("#token").fill(settings["REGISTRAR_TOKEN"]);page.locator("#credential-id").fill(reference)
        page.locator("#rationale").fill("The registrar confirmed that the synthetic award was issued in error.")
        explain("The registrar records the category, a factual explanation and an assigned reviewer before confirming revocation.",18)
        page.once("dialog",lambda dialog:dialog.accept());page.locator("#revoke").click()
        expect(page.locator("#result")).to_have_text("Status: REVOKED")
        page.locator("#refresh-audit").click()
        explain("Revocation, its audit event and the private reviewer assignment commit together. The reason is withheld from the public status response.",15)
        detail_path="/api/reviews/"+reference
        assert api(PRIVATE,detail_path,"REVIEWER_B_TOKEN")[0]==404
        page.goto(PRIVATE+"/reviews.html");page.locator("#token").fill(settings["REVIEWER_A_TOKEN"]);page.locator("#load").click()
        page.get_by_role("button",name=reference).click()
        expect(page.locator("#detail")).to_contain_text("issued in error")
        explain("The assigned reviewer can now see who revoked the award and why. A second reviewer was denied access to this same decision.",18)
        page.goto(PUBLIC);page.locator("#credential-file").set_input_files(award)
        expect(page.locator("#current-status")).to_have_text("Current status: REVOKED")
        explain("The original file still has a valid signature. Its live status has changed to revoked.",16)
        # Generate five fresh HTTP requests in one UTC bucket, independently of the minute of the initial verification.
        if time.time()%600>596:time.sleep(5)
        path="/api/credentials/"+reference+"/verification"
        for _ in range(5):
            status,data=api(PUBLIC,path);assert status==200 and json.loads(data)=={"status":"REVOKED"}
        def case():
            data=json.loads(api(PRIVATE,detail_path,"REVIEWER_A_TOKEN")[1])
            return next((c for c in data["investigations"] if c["event_count"]>=5),None)
        found=poll(case)
        page.goto(PRIVATE+"/reviews.html");page.locator("#token").fill(settings["REVIEWER_A_TOKEN"]);page.locator("#load").click()
        page.get_by_role("button",name=reference).click();expect(page.locator("#detail")).to_contain_text("distinct checks")
        explain("Five distinct checks in a ten-minute window produce one investigation. The worker links the evidence; the reviewer decides what it means.",20)
        page.get_by_role("button",name="Mark benign").first.click();expect(page.locator("#detail")).to_contain_text("BENIGN")
        explain("The reviewer marks the repeated checks benign. Closing a lead never changes the credential’s revoked state.",14)
        def monitor():return json.loads(api(PRIVATE,"/api/operator/runs","OPERATOR_TOKEN")[1])
        poll(lambda:monitor()["queued"]==0)
        api(PUBLIC,path)
        active=poll(lambda:next((r for r in monitor()["runs"] if r["stage"]=="EVALUATING"),None))
        assert api(PRIVATE,"/api/operator/stop","OPERATOR_TOKEN",method="POST")[0]==200
        stopped=monitor();cancelled=next(r for r in stopped["runs"] if r["id"]==active["id"])
        assert cancelled["stage"]=="CANCELLED" and not stopped["control"]["enabled"]
        api(PUBLIC,path);assert monitor()["queued"]>=1
        page.goto(PRIVATE+"/operator.html");page.locator("#token").fill(settings["OPERATOR_TOKEN"]);page.locator("#watch").click()
        expect(page.locator("#monitor")).to_contain_text("CANCELLED")
        explain("One operator stop cancels an active run. Its generation cannot commit a case after acknowledgement. New verification events remain queued.",20)
        page.locator("#resume").click();poll(lambda:monitor()["control"]["enabled"] and monitor()["queued"]==0)
        explain("Explicit resume processes the backlog. The durable case retains its prior evidence and the reviewer’s disposition.",15)
        assert api(PUBLIC,"/registrar.html")[0]==404 and api(PUBLIC,"/api/reviews","REVIEWER_A_TOKEN")[0]==404
        assert api(PUBLIC,"/api/credentials", "ISSUER_TOKEN",body={})[0] in (404,405)
        final=case()
        trace={"observed_utc":time.strftime("%Y-%m-%dT%H:%M:%SZ",time.gmtime()),"runtime":"Chromium, Spring Boot, PostgreSQL 16, separate Compose roles",
          "actual_browser":["issued","VALID","changed award rejected","REVOKED","assigned rationale displayed","unassigned review denied"],
          "case_id":found["id"],"rule_version":found["rule_version"],"evidence_at_detection":found["evidence"],"disposition":final["disposition"],
          "stopped_run":cancelled,"generation_at_stop":stopped["control"]["generation"],
          "completed_runs":[r for r in monitor()["runs"] if r["stage"]=="COMPLETED"][:4],
          "checkpoint_after_resume":{"queued":monitor()["queued"],"quarantined":monitor()["quarantined"]}}
        def run_detail(run):
            return json.loads(api(PRIVATE,"/api/operator/runs/"+run["id"],"OPERATOR_TOKEN")[1])
        trace["cancelled_run_detail"]=run_detail(cancelled)
        trace["case_run"]=next(detail for detail in (run_detail(r) for r in monitor()["runs"] if r["case_count"]>0) if found["id"] in detail["caseIds"])
        assert trace["cancelled_run_detail"]["caseIds"]==[]
        if auditor:
            (ROOT/"traces"/"audited-investigation.json").write_text(json.dumps(trace,indent=2)+"\n")
        else:
            (ROOT/"traces"/"live-investigation.json").write_text(json.dumps(trace,indent=2)+"\n")
            data_dir=ROOT/"data"/"awards";data_dir.mkdir(exist_ok=True)
            (data_dir/"revoked-example.jws").write_text(token+"\n");(data_dir/"changed-example.jws").write_text(changed.read_text()+"\n")
            (data_dir/"example-public-keys.json").write_text(json.dumps(json.loads(api(PUBLIC,"/api/trust-keys")[1]),indent=2)+"\n")
            fresh=request.Request(PRIVATE+"/api/credentials",method="POST",data=json.dumps({"recipientReference":"GRAD-2026-002","award":"Data Analysis"}).encode(),
                headers={"Authorization":"Bearer "+settings["ISSUER_TOKEN"],"Idempotency-Key":str(uuid.uuid4()),"Content-Type":"application/json"})
            with request.urlopen(fresh,timeout=8) as response:(data_dir/"valid-example.jws").write_bytes(response.read()+b"\n")
        if auditor:
            from auditor_workflow import exercise_auditor
            exercise_auditor(page, PRIVATE, reference, found["id"], settings["AUDITOR_TOKEN"], temp, explain)
        video=page.video
        context.close()
        if record:video.save_as(export/("audited-credential-demo.webm" if auditor else "credential-demo.webm"))
        browser.close()
        print("Browser verified signed and altered awards. Private review, unattended case, stopped run and resumed checkpoint passed.")

if __name__=="__main__":
    parser=argparse.ArgumentParser();parser.add_argument("--record",action="store_true")
    parser.add_argument("--auditor",action="store_true")
    options=parser.parse_args()
    workflow(options.record, options.auditor)
