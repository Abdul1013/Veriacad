// Node contract for the same verifier script used by the hosted employer page.
import assert from "node:assert/strict";
import {test} from "node:test";
import {webcrypto} from "node:crypto";
import {readFile} from "node:fs/promises";
import vm from "node:vm";

const script=await readFile(new URL("../src/main/resources/static/verifier.js",import.meta.url),"utf8");
const pair=await webcrypto.subtle.generateKey("Ed25519",true,["sign","verify"]);
const key=Buffer.from(await webcrypto.subtle.exportKey("spki",pair.publicKey)).toString("base64");
const claims={id:"a0000000-0000-4000-8000-000000000001",issuer:"Demo",recipientName:"Synthetic Graduate",award:"Backend",issuedAt:"2026-12-01T08:00:00Z"};
const encode=value=>Buffer.from(JSON.stringify(value)).toString("base64url");
const header=encode({typ:"award+jws",alg:"Ed25519",kid:"school"});
const unsigned=header+"."+encode(claims);
const signature=Buffer.from(await webcrypto.subtle.sign("Ed25519",pair.privateKey,Buffer.from(unsigned))).toString("base64url");
const token=unsigned+"."+signature;
function page(fetch){
  const elements=new Map();
  const document={querySelector(id){if(!elements.has(id))elements.set(id,{addEventListener(_,fn){this.change=fn;}});return elements.get(id);}};
  vm.runInNewContext(script,{document,crypto:webcrypto,TextEncoder,TextDecoder,AbortController,atob,fetch});
  return {elements,async open(value){const i=elements.get("#credential-file");i.files=[{size:value.length,text:async()=>value}];await i.change();}};
}
const ok=value=>({ok:true,json:async()=>value});
test("signed award checked locally before an opaque status lookup",async()=>{
  const urls=[];
  const p=page(async url=>{urls.push(url);return ok(url==="/api/trust-keys"?{school:key}:{status:"REVOKED"});});
  await p.open(token);assert.equal(p.elements.get("#recipient").textContent,claims.recipientName);
  assert.equal(p.elements.get("#current-status").textContent,"Current status: REVOKED");
  assert.deepEqual(urls,["/api/trust-keys","/api/credentials/"+claims.id+"/verification"]);
  await p.open(header+"."+encode({...claims,award:"Changed"})+"."+signature);
  assert.equal(p.elements.get("#authenticity").textContent,"Signature is not authentic.");assert.equal(p.elements.get("#claims").hidden,true);
});
test("trust failure, status outage and legacy files have distinct outcomes",async()=>{
  const p=page(async()=>({ok:false}));await p.open(token);assert.equal(p.elements.get("#authenticity").textContent,"Trust keys unavailable.");
  await p.open("{}");assert.match(p.elements.get("#authenticity").textContent,/Unsupported/);
  const q=page(async url=>url==="/api/trust-keys"?ok({school:key}):{ok:false});await q.open(token);
  assert.equal(q.elements.get("#authenticity").textContent,"Signature authentic.");assert.equal(q.elements.get("#current-status").textContent,"Current status unavailable");
});
test("late response cannot overwrite a newly selected file",async()=>{
  let release,start;const waiting=new Promise(resolve=>{start=resolve;});
  const p=page(async url=>{if(url==="/api/trust-keys")return ok({school:key});start();return new Promise(r=>{release=r;});});
  const first=p.open(token);await waiting;await p.open("{}");release(ok({status:"VALID"}));await first;
  assert.equal(p.elements.get("#claims").hidden,true);assert.equal(p.elements.get("#current-status").textContent,"");
});
