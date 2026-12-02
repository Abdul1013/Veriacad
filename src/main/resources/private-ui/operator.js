// Live, authenticated run state and durable controls for OperatorController.
const monitor=document.querySelector("#monitor");
let timer;
async function request(action){
  const response=await fetch("/api/operator/"+action,{method:action==="runs"?"GET":"POST",cache:"no-store",
    headers:{Authorization:"Bearer "+document.querySelector("#token").value}});
  if(!response.ok)throw Error("Operator service unavailable or access denied.");
  return response.json();
}
async function refresh(){try{monitor.textContent=JSON.stringify(await request("runs"),null,2);}
  catch(error){clearInterval(timer);monitor.textContent=error.message;}}
document.querySelector("#watch").onclick=()=>{clearInterval(timer);refresh();timer=setInterval(refresh,1500);};
for(const action of ["stop","resume"])document.querySelector("#"+action).onclick=async()=>{
  try{await request(action);await refresh();}catch(error){monitor.textContent=error.message;}
};
