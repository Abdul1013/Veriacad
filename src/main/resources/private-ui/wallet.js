// Graduate wallet UI. Session credentials live in memory and are cleared when the page closes.
const byId = id => document.getElementById(id);
let session;
let cursor;
async function request(path, body) {
    const headers = {};
    if (body) headers["Content-Type"] = "application/json";
    if (session) headers.Authorization = "Bearer " + session.accessToken;
    const response = await fetch("/api/v1/" + path, {
        method: body ? "POST" : "GET", headers, cache: "no-store", body: body && JSON.stringify(body)
    });
    if (!response.ok) {
        const errors = {400:"Check the input and try again.",401:"Sign in again.",403:"A student account is required.",
            404:"This enrollment code is unavailable.",409:"The request could not be completed. Check the account or contact the registrar.",
            429:"Sign-in capacity is busy. Try again shortly.",503:"The service is temporarily unavailable."};
        throw new Error(errors[response.status] || "The request failed.");
    }
    const text = await response.text();
    return text ? JSON.parse(text) : null;
}
async function loadAwards(append = false) {
    const data = await request("wallet" + (append ? "?after=" + encodeURIComponent(cursor) : ""));
    const list = byId("awards");
    if (!append) list.replaceChildren();
    for (const award of data.awards) {
        const item = document.createElement("li");
        item.textContent = [award.institution, award.degreeLevel, award.fieldOfStudy, award.awardDate].join(" · ");
        const select = document.createElement("button");
        select.textContent = "Share or download";
        select.onclick = handle(() => selectAward(award));
        item.append(" ",select);
        list.appendChild(item);
    }
    if (!list.children.length) list.textContent = "No awards claimed yet.";
    cursor = data.nextCursor;
    byId("more").hidden = !cursor;
}
async function signIn(register) {
    const credentials = {email: byId("email").value, password: byId("password").value};
    if (register) await request("auth/students", credentials);
    session = await request("auth/login", credentials);
    await loadAwards();
    byId("password").value = "";
    byId("wallet").hidden = false;
    byId("login").hidden = true;
    byId("status").textContent = "Signed in.";
}
function handle(task) {
    return async event => {
        event.preventDefault();
        try { await task(); } catch (error) { byId("status").textContent = error.message; }
    };
}
byId("login").onsubmit = handle(() => signIn(false));
byId("register").onclick = handle(() => signIn(true));
byId("redeem").onsubmit = handle(async () => {
    await request("wallet/claims", {claimCode: byId("code").value});
    byId("code").value = "";
    await loadAwards();
    byId("status").textContent = "Enrollment claimed.";
});
byId("more").onclick = handle(() => loadAwards(true));
byId("logout").onclick = () => location.reload();
