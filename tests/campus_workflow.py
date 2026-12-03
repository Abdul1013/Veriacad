"""Exercise three real registrar accounts, independent institution signatures and one graduate wallet."""
import json
from pathlib import Path
import secrets
import time
import uuid
from urllib import error, request
from playwright.sync_api import sync_playwright, expect

ROOT=Path(__file__).resolve().parents[1]
PRIVATE="http://127.0.0.1:8081"
settings=dict(line.split("=",1) for line in (ROOT/".env").read_text().splitlines() if "=" in line and not line.startswith("#"))


def call(path, expected, token=None, body=None, retry=None):
    headers={"Content-Type":"application/json"}
    if token: headers["Authorization"]="Bearer "+token
    if retry: headers["Idempotency-Key"]=str(retry)
    message=request.Request(PRIVATE+"/api/v1/"+path,headers=headers,
                            data=json.dumps(body).encode() if body is not None else None)
    try:
        with request.urlopen(message,timeout=10) as response:
            status,raw=response.status,response.read()
    except error.HTTPError as failure:
        status,raw=failure.code,failure.read()
    assert status==expected,(path,status,expected)
    return json.loads(raw) if raw else None


def login(email,password):
    return call("auth/login",200,body={"email":email,"password":password})


def student():
    credentials={"email":"graduate-"+uuid.uuid4().hex+"@holder.example","password":secrets.token_hex(20)}
    call("auth/students",201,body=credentials)
    return credentials,login(**credentials)


def run():
    first,session=student()
    _,second=student()
    holder=session["accessToken"]
    assert call("wallet",200,holder)["awards"]==[]
    registrars={code:login(code.lower()+"@registrar.example",settings["CAMPUS_"+code+"_PASSWORD"])["accessToken"]
                for code in ("NORTH","COAST","LAKE")}
    levels=["BACHELORS","MASTERS","PHD"]
    codes=[]
    for (code,registrar),level in zip(registrars.items(),levels):
        body={"degreeLevel":level,"fieldOfStudy":"Computer Science","awardDate":"2026-11-30",
              "studentName":"Synthetic Graduate","enrollmentReference":"DEMO-"+uuid.uuid4().hex,"grade":"4.00"}
        key=uuid.uuid4()
        award=call("registrar/awards",201,registrar,body,key)["id"]
        assert call("registrar/awards",200,registrar,body,key)["id"]==award
        call("registrar/awards",409,registrar,dict(body,grade="3.50"),key)
        path="registrar/awards/"+award+"/claim-code"
        outsider=registrars["COAST" if code=="NORTH" else "NORTH"]
        call(path,404,outsider,{})
        call(path,403,holder,{})
        expired=call(path,200,registrar,{})["claimCode"]
        token=call(path,200,registrar,{})["claimCode"]
        call("wallet/claims",404,holder,{"claimCode":expired})
        codes.append(token)
    with sync_playwright() as runtime:
        browser=runtime.chromium.launch(channel="chrome")
        page=browser.new_page()
        page.goto(PRIVATE+"/wallet.html")
        page.locator("#email").fill(first["email"])
        page.locator("#password").fill(first["password"])
        page.get_by_role("button",name="Sign in",exact=True).click()
        expect(page.locator("#awards")).to_have_text("No awards claimed yet.")
        for token in codes:
            page.locator("#code").fill(token)
            page.get_by_role("button",name="Claim enrollment").click()
            expect(page.locator("#code")).to_have_value("")
            call("wallet/claims",404,second["accessToken"],{"claimCode":token})
        expect(page.locator("#awards li")).to_have_count(3)
        browser.close()
    awards=call("wallet",200,holder)["awards"]
    assert {x["institution"] for x in awards}==set(registrars)
    assert {x["degreeLevel"] for x in awards}==set(levels)
    assert call("wallet",200,second["accessToken"])["awards"]==[]
    public_keys=[pair.split("=",1)[1] for pair in settings["CAMPUS_VERIFY_KEYS"].split(";")]
    assert len(set(public_keys))==3
    family=session["refreshToken"]
    replacement=call("auth/refresh",200,body={"refreshToken":family})
    call("auth/refresh",401,body={"refreshToken":family})
    call("auth/refresh",401,body={"refreshToken":replacement["refreshToken"]})
    call("wallet",401,"invalid")
    report={"captured_utc":time.strftime("%Y-%m-%dT%H:%M:%SZ",time.gmtime()),
            "institutions":list(registrars),"distinct_keys":3,"wallet_degree_levels":levels,
            "claimed_via":"private Chrome holder UI","isolated_second_wallet":True,
            "prior_code_after_rotation":404,"claimed_code_replay":404,"foreign_registrar":404,
            "holder_using_registrar_route":403,"issued_replay":200,"changed_issuance_replay":409,
            "refresh_reuse_and_replacement_after_reuse":[401,401]}
    (ROOT/"traces"/"campus-wallet.json").write_text(json.dumps(report,indent=2)+"\n")
    print(json.dumps(report))

if __name__=="__main__":
    run()
