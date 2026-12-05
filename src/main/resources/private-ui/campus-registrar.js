// Keeps the registrar session in memory and drives tenant-scoped award issuance.
const element = id => document.getElementById(id);
let accessToken;
let awardId;
let requestKey = crypto.randomUUID();

async function api(path, body, idempotencyKey) {
    const headers = {"Content-Type":"application/json"};
    if (accessToken) headers.Authorization = "Bearer " + accessToken;
    if (idempotencyKey) headers["Idempotency-Key"] = idempotencyKey;
    const response = await fetch("/api/v1/" + path, {
        method:"POST", headers, cache:"no-store", body:JSON.stringify(body)
    });
    const text = await response.text();
    if (!response.ok) {
        const messages = {
            400:"Check the award fields and try again.",
            401:"These are campus registrar credentials. Check the email and password, then sign in again.",
            403:"This account does not have registrar permission.",
            404:"This award is unavailable to this institution.",
            409:"This request conflicts with an earlier award. Review the award and retry.",
            429:"The service is busy. Wait briefly and try again.",
            503:"The database is temporarily unavailable. Try again shortly."
        };
        const error = new Error(messages[response.status] || "The request failed ("+response.status+").");
        error.status = response.status;
        throw error;
    }
    return text ? JSON.parse(text) : null;
}

function handle(action) {
    return async event => {
        event.preventDefault();
        try { await action(); }
        catch (error) { element("status").textContent = error.message; }
    };
}

async function signIn() {
    const result = await api("auth/login", {
        email:element("email").value,
        password:element("password").value
    });
    accessToken = result.accessToken;
    element("password").value = "";
    element("login").hidden = true;
    element("workspace").hidden = false;
    element("identity").textContent = "Signed in. Your institution is taken from this registrar account.";
    element("status").textContent = "Registrar session is active in this tab.";
}

async function issueAward() {
    const award = {
        degreeLevel:element("degree").value,
        fieldOfStudy:element("field").value,
        awardDate:element("date").value,
        studentName:element("student").value,
        enrollmentReference:element("enrollment").value
    };
    if (element("grade").value) award.grade = element("grade").value;
    const result = await api("registrar/awards", award, requestKey);
    awardId = result.id;
    element("award-id").textContent = awardId;
    element("issued").hidden = false;
    requestKey = crypto.randomUUID();
    element("status").textContent = "Award issued. Generate a one-time code for the graduate.";
    try { await rotateClaimCode(); }
    catch (error) {
        if (error.status !== 404) throw error;
        element("status").textContent = "Award issued. No new claim code was created; this enrollment may already be claimed. Contact the graduate through the school's approved process.";
    }
}

async function rotateClaimCode() {
    const result = await api("registrar/awards/"+encodeURIComponent(awardId)+"/claim-code", {});
    element("claim-code").value = result.claimCode;
    element("status").textContent = "Claim code ready. Deliver it only to the intended graduate.";
}

element("login").onsubmit = handle(signIn);
element("award").onsubmit = handle(async () => {
    element("issue").disabled = true;
    try { await issueAward(); }
    finally { element("issue").disabled = false; }
});
element("award").addEventListener("input", () => { requestKey = crypto.randomUUID(); });
element("rotate").onclick = handle(rotateClaimCode);
element("logout").onclick = () => location.reload();
