// Assigned reviewer workspace. All authorization and access auditing are enforced by ReviewLedger.
const $ = id=>document.getElementById(id);
function element(tag,text){const node=document.createElement(tag);node.textContent=text;return node;}
async function api(path,body){
  const response=await fetch(path,{method:body?"POST":"GET",cache:"no-store",
    headers:{Authorization:"Bearer "+$("token").value,"Content-Type":"application/json"},
    body:body?JSON.stringify(body):undefined});
  if(!response.ok)throw Error("Review unavailable or access denied.");
  return response.json();
}
async function view(id){
  $("detail").replaceChildren();
  try{
    const {decision,investigations}=await api("/api/reviews/"+id);
    $("detail").append(element("h2","Revocation decision"),element("p",decision.reason_code+" · "+decision.registrar),
      element("p",decision.rationale),element("p","Recorded "+decision.decided_at),element("h3","Verification activity"));
    if(!investigations.length)$("detail").append(element("p","No investigation cases."));
    for(const item of investigations){
      $("detail").append(element("p",item.event_count+" distinct checks · "+item.rule_version+" · "+item.disposition),
        element("p","Evidence: "+item.evidence.join(", ")));
      for(const disposition of ["BENIGN","FOLLOW_UP"]){
        const button=element("button",disposition==="BENIGN"?"Mark benign":"Flag for follow-up");
        button.onclick=async()=>{try{await api("/api/reviews/cases/"+item.id+"/disposition",{disposition});await view(id);}
          catch(error){$("notice").textContent=error.message;}};
        $("detail").append(button);
      }
    }
  }catch(error){$("notice").textContent=error.message;}
}
$("load").onclick=async()=>{
  $("items").replaceChildren();$("detail").replaceChildren();
  try{
    const items=await api("/api/reviews");$("notice").textContent=items.length?"Choose an assigned review.":"No assigned reviews.";
    for(const item of items){const button=element("button",item.credential_id);button.onclick=()=>view(item.credential_id);
      const li=element("li","");li.append(button);$("items").append(li);}
  }catch(error){$("notice").textContent=error.message;}
};
$("token").oninput=()=>{$("items").replaceChildren();$("detail").replaceChildren();$("notice").textContent="";};
