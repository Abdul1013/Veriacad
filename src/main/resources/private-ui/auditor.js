// Connects the private auditor page to the authenticated verification and export endpoints.
const token = document.getElementById("token");
const summary = document.getElementById("summary");
const proof = document.getElementById("proof");
async function auditRequest(format) {
    const buttons = document.querySelectorAll("button");
    for (const button of buttons) button.disabled = true;
    proof.textContent = "";
    summary.textContent = "Reading audit history…";
    try {
        const url = format ? "/api/auditor/events/export?format=" + format : "/api/auditor/chain/verify";
        const response = await fetch(url, {headers: {Authorization: "Bearer " + token.value}, cache: "no-store"});
        if (response.status === 401) throw new Error("Unauthorized. Use the AUDITOR_TOKEN value from local .env; operator and registrar tokens are different.");
        if (response.status === 403) throw new Error("The supplied credential does not have auditor permission.");
        if (!response.ok) throw new Error("Audit history is unavailable ("+response.status+").");
        if (format) {
            const download = document.createElement("a");
            download.href = URL.createObjectURL(await response.blob());
            download.download = "audit-events." + format;
            download.click();
            setTimeout(() => URL.revokeObjectURL(download.href), 1000);
            summary.textContent = response.headers.get("X-Audit-Verified") === "true"
                ? "Verified export downloaded." : "Downloaded for investigation. Integrity check failed.";
        } else {
            const result = await response.json();
            summary.textContent = result.verified ? "History verified through sequence " + result.sequence
                : "Integrity failure at sequence " + result.firstFailure;
            proof.textContent = result.hash;
        }
    } catch (failure) {
        summary.textContent = failure.message;
    } finally {
        for (const button of buttons) button.disabled = false;
    }
}
document.getElementById("verify").onclick = () => auditRequest();
for (const button of document.querySelectorAll("[data-format]"))
    button.onclick = () => auditRequest(button.dataset.format);
