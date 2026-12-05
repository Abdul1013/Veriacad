// Share controls use the authenticated in-memory wallet session and scoped award APIs.
let awardId;
async function selectAward(award) {
    awardId=award.id;
    byId("selected").textContent=award.institution+" · "+award.fieldOfStudy;
    byId("newlink").removeAttribute("href");byId("newlink").textContent="";
    byId("sharing").hidden=false;
    await refreshShares();
}
function sharePolicy() {
    return {purpose:byId("purpose").value,showGrade:byId("grade").checked,showReference:byId("reference").checked,
        expiresInDays:Number(byId("days").value),maxViews:Number(byId("views").value)};
}
byId("purpose").onchange=()=>{
    for (const field of ["grade","reference"]) {
        byId(field).disabled=byId("purpose").value!=="GRAD_ADMISSIONS";
        if (byId(field).disabled) byId(field).checked=false;
    }
};
async function refreshShares() {
    const id=awardId;
    const shares=await request("wallet/awards/"+id+"/shares");
    if (id!==awardId) return;
    byId("shares").replaceChildren();
    for (const share of shares) {
        const item=document.createElement("li");
        item.textContent=share.purpose+" · "+share.views+"/"+share.max_views+" views · "+share.expires_at;
        if (!share.withdrawn) {
            const button=document.createElement("button");button.textContent="Withdraw";
            button.onclick=handle(async()=>{await request("wallet/shares/"+share.id+"/withdraw",{});await refreshShares();});
            item.append(" ",button);
        } else item.append(" · withdrawn");
        byId("shares").append(item);
    }
}
byId("share").onclick=handle(async()=>{
    const currentId=awardId;
    const share=await request("wallet/awards/"+currentId+"/shares",sharePolicy());
    if (currentId!==awardId) return;
    byId("newlink").href=share.verificationUrl;byId("newlink").textContent=share.verificationUrl;
    await refreshShares();
});
byId("certificate").onclick=handle(async()=>{
    const response=await fetch("/api/v1/wallet/awards/"+awardId+"/certificate",{method:"POST",cache:"no-store",
        headers:{Authorization:"Bearer "+session.accessToken,"Content-Type":"application/json"},body:JSON.stringify(sharePolicy())});
    if (!response.ok) throw new Error("Certificate unavailable. Check the share settings or sign in again.");
    const file=document.createElement("a");file.href=URL.createObjectURL(await response.blob());file.download="academic-certificate.pdf";
    file.click();setTimeout(()=>URL.revokeObjectURL(file.href),1000);await refreshShares();
});
