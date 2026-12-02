// Employer verifier. Only the opaque ID leaves the browser; JWS signing input uses the exact file bytes.
const input = document.querySelector("#credential-file");
const message = document.querySelector("#authenticity");
const current = document.querySelector("#current-status");
const claims = document.querySelector("#claims");
let selection = 0;
let pending;
const decode = (s) => Uint8Array.from(atob(s.replaceAll("-","+").replaceAll("_","/")), c => c.charCodeAt(0));
const readJson = (s) => JSON.parse(new TextDecoder("utf-8",{fatal:true}).decode(decode(s)));
const exactFields = (obj, fields) => obj && typeof obj === "object" &&
  Object.keys(obj).length===fields.length && fields.every(k=>Object.hasOwn(obj,k) && typeof obj[k]==="string" && obj[k].length);

async function authenticate(token, signal) {
  if (token.startsWith("{")) throw Error("Unsupported credential format. Choose a new .jws award.");
  const parts=token.split(".");
  if(parts.length!==3 || !parts.every(p=>/^[A-Za-z0-9_-]+$/.test(p))) throw Error("Invalid award file.");
  const [head,body,signature]=parts;
  let header;
  try { header=readJson(head); } catch { throw Error("Invalid award file."); }
  if(!exactFields(header,["typ","alg","kid"]) || header.typ!=="award+jws" || header.alg!=="Ed25519")
    throw Error("Unsupported credential format.");
  let keys;
  try {
    const response=await fetch("/api/trust-keys",{signal,cache:"no-store"});
    if(!response.ok) throw Error();
    keys=await response.json();
  } catch { throw Error("Trust keys unavailable."); }
  if(!Object.hasOwn(keys,header.kid)) throw Error("Issuer key is not trusted.");
  let key;
  try { key=await crypto.subtle.importKey("spki",decode(keys[header.kid]),"Ed25519",false,["verify"]); }
  catch { throw Error("Trust keys unavailable."); }
  const authentic=await crypto.subtle.verify("Ed25519",key,decode(signature),new TextEncoder().encode(head+"."+body));
  if(!authentic) throw Error("Signature is not authentic.");
  const award=readJson(body);
  if(!exactFields(award,["id","issuer","award","recipientName","issuedAt"]) ||
     !/^[a-f0-9]{8}-(?:[a-f0-9]{4}-){3}[a-f0-9]{12}$/i.test(award.id))
    throw Error("Invalid signed award claims.");
  return award;
}

input.addEventListener("change",async()=>{
  const sequence=++selection;
  pending?.abort();pending=new AbortController();
  const signal=pending.signal;
  claims.hidden=true;current.textContent="";
  const file=input.files?.[0];
  if(!file || file.size>65536){message.textContent="Choose an award file up to 64 KB.";return;}
  message.textContent="Checking signature…";
  try {
    const award=await authenticate((await file.text()).trim(),signal);
    if(sequence!==selection)return;
    message.textContent="Signature authentic.";
    for(const [id,field] of [["recipient","recipientName"],["award","award"],["issuer","issuer"],["issued","issuedAt"]])
      document.querySelector("#"+id).textContent=award[field];
    claims.hidden=false;current.textContent="Checking current status…";
    try {
      const reply=await fetch("/api/credentials/"+encodeURIComponent(award.id)+"/verification",{signal,cache:"no-store"});
      if(!reply.ok) throw Error();
      const {status}=await reply.json();
      if(!["VALID","REVOKED","UNVERIFIABLE"].includes(status)) throw Error();
      if(sequence===selection) current.textContent="Current status: "+status;
    } catch { if(sequence===selection)current.textContent="Current status unavailable"; }
  } catch(error) {
    if(sequence===selection)message.textContent=error instanceof SyntaxError ? "Invalid award file." : error.message;
  }
});
