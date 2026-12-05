// Registrar-facing issuer form; retries retain the idempotency key until the request is resolved.
const form=document.querySelector("#form");
let requestKey=crypto.randomUUID();
form.addEventListener("change",()=>{requestKey=crypto.randomUUID();});
form.onsubmit=async event=>{
  event.preventDefault();const result=document.querySelector("#result");form.querySelector("button").disabled=true;
  try {
    const reply=await fetch("/api/credentials",{method:"POST",headers:{
      Authorization:"Bearer "+document.querySelector("#token").value,"Content-Type":"application/json","Idempotency-Key":requestKey},
      body:JSON.stringify({recipientReference:document.querySelector("#recipient").value,award:document.querySelector("#award").value})});
    if(reply.status===401)throw Error("Unauthorized: this legacy page requires ISSUER_TOKEN from the local .env. Campus registrar passwords do not work here; use University registrar for wallet awards.");
    if(!reply.ok)throw Error("Issuance request failed ("+reply.status+").");
    const file=await reply.blob(),url=URL.createObjectURL(file);
    const link=document.createElement("a");link.href=url;link.download="award.jws";link.click();
    setTimeout(()=>URL.revokeObjectURL(url),1000);
    result.textContent="Award issued. The signed file is ready to share.";requestKey=crypto.randomUUID();
  }catch(error){result.textContent=error.message;}finally{form.querySelector("button").disabled=false;}
};
