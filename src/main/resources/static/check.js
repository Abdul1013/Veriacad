// Public certificate lookup. A share token travels in the fragment and a bounded POST body.
const result = document.getElementById("result");
const message = document.getElementById("message");
let current = 0;
async function verify(mode, body) {
    const version = ++current;
    result.replaceChildren();
    message.textContent = "Checking the signed credential…";
    try {
        const response = await fetch("/api/v1/public/verify/" + mode, {method:"POST", cache:"no-store",
            headers:{"Content-Type":"application/json"}, body:JSON.stringify(body)});
        if (version !== current) return;
        if (!response.ok) {
            const errors = {404:"This verification is unavailable.",409:"Integrity check failed.",429:"Too many checks. Try again shortly."};
            message.textContent = errors[response.status] || "Verification could not be completed.";
            return;
        }
        const data = await response.json();
        if (version !== current) return;
        message.textContent = "Current status: " + data.status;
        const labels = {studentName:"Graduate",institution:"Institution",degreeLevel:"Degree",fieldOfStudy:"Field",
            awardDate:"Awarded",grade:"Grade",enrollmentReference:"Enrollment",serial:"Serial",purpose:"Share purpose",
            revokedAt:"Revoked on",reasonCode:"Reason code",publicReason:"School statement"};
        for (const [key,label] of Object.entries(labels)) {
            if (!(key in data)) continue;
            const term=document.createElement("dt"), value=document.createElement("dd");
            term.textContent=label; value.textContent=data[key];result.append(term,value);
        }
    } catch {
        if (version === current) message.textContent="Verification service is unavailable.";
    }
}
const token = location.hash.slice(1);
if (token) {
    history.replaceState(null,"",location.pathname);
    verify("share",{token});
}
document.getElementById("manual").onsubmit = event => {
    event.preventDefault();verify("serial",{serial:document.getElementById("serial").value.trim()});
};
