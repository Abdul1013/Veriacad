// Client for campus-registrar.html; calls private auth, award, claim-code, and revocation APIs.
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
            409:"The request conflicts with existing award state. Review the award before retrying.",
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
    element("revoke-award-id").value = awardId;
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

async function revokeAward() {
    const id = element("revoke-award-id").value.trim();
    const reasonCode = element("revoke-reason").value;
    const reviewer = element("assigned-reviewer").value;
    const confirmed = window.confirm(
        `Revoke campus award ${id} for ${reasonCode}? Public serial checks will show it as revoked. A valid holder-authorized share may show the public statement. Private notes will be available only to ${reviewer}. This cannot be undone.`,
    );
    if (!confirmed) {
        element("status").textContent = "Revocation cancelled. No changes were made.";
        return;
    }

    const button = element("submit-revocation");
    button.disabled = true;
    element("status").textContent = "Submitting revocation…";
    try {
        const result = await api("registrar/awards/"+encodeURIComponent(id)+"/revoke", {
            reasonCode,
            publicReason:element("public-reason").value.trim(),
            internalNotes:element("internal-notes").value.trim(),
            reviewer,
            confirmPublicStatement:element("confirm-public-statement").checked
        });
        if (result?.status !== "REVOKED") {
            element("status").textContent = "Unexpected response. Check award status before retrying.";
            return;
        }
        element("status").textContent = "Award revoked. The assigned reviewer can read the private notes.";
    } finally {
        button.disabled = false;
    }
}

element("login").onsubmit = handle(signIn);
element("award").onsubmit = handle(async () => {
    element("issue").disabled = true;
    try { await issueAward(); }
    finally { element("issue").disabled = false; }
});
element("award").addEventListener("input", () => { requestKey = crypto.randomUUID(); });
element("rotate").onclick = handle(rotateClaimCode);
element("revoke-award").onsubmit = handle(revokeAward);
element("logout").onclick = () => location.reload();
