// Performs explicit registrar revocation and reads the private audit report; consumed by registrar.html.
const tokenInput = document.querySelector("#token");
const credentialInput = document.querySelector("#credential-id");
const result = document.querySelector("#result");
const auditEvents = document.querySelector("#audit-events");

document.querySelector("#revoke").addEventListener("click", async () => {
  const id = credentialInput.value.trim();
  if (!id || !tokenInput.value) {
    result.textContent = "Enter a credential ID and registrar token.";
    return;
  }
  const code = document.querySelector("#reason").value;
  const rationale = document.querySelector("#rationale").value.trim();
  if (rationale.length < 8) { result.textContent = "Enter a brief factual explanation."; return; }
  const confirmed = window.confirm(
    `Revoke credential ${id}? Reason: ${code}. Employers will see it as revoked. This action cannot be undone.`,
  );
  if (!confirmed) return;

  result.textContent = "Submitting revocation…";
  try {
    const response = await fetch(`/api/credentials/${encodeURIComponent(id)}/revocations`, {
      method: "POST",
      headers: { Authorization: `Bearer ${tokenInput.value}`, "Content-Type": "application/json" },
      body: JSON.stringify({code, rationale, reviewer:document.querySelector("#reviewer").value}),
      cache: "no-store",
    });
    const body = await response.json();
    result.textContent = response.ok ? `Status: ${body.status}` : `Request failed: ${body.error}`;
  } catch {
    result.textContent = "Revocation service unavailable.";
  }
});

document.querySelector("#refresh-audit").addEventListener("click", async () => {
  auditEvents.replaceChildren();
  try {
    const response = await fetch("/api/audit", {
      headers: { Authorization: `Bearer ${tokenInput.value}` },
      cache: "no-store",
    });
    if (!response.ok) throw new Error("Report unavailable");
    const report = await response.json();
    for (const event of report.events) {
      const item = document.createElement("li");
      item.textContent = `${event.eventType} — ${event.credentialId} — ${event.occurredAt}`;
      auditEvents.append(item);
    }
    if (report.events.length === 0) {
      auditEvents.textContent = "No audit events.";
    }
  } catch {
    auditEvents.textContent = "Audit report unavailable.";
  }
});
