import { api, imageUrl, toLocalDateTime, getToken } from "./api.js";
import { login, register, logout, currentUser } from "./auth.js";

const $ = (s, root=document) => root.querySelector(s);
const $$ = (s, root=document) => [...root.querySelectorAll(s)];
const categories = ["ELECTRONICS","ID_CARDS","BOOKS_AND_NOTES","STATIONERY","BAGS","KEYS","WALLET_AND_PURSE","ACCESSORIES","CLOTHING","FOOTWEAR","SPORTS_EQUIPMENT","WATER_BOTTLES","PERSONAL_ITEMS","DOCUMENTS","OTHER"];
const locations = ["MAIN_BLOCK","LIBRARY","CANTEEN","AUDITORIUM","COMPUTER_LABS","ELECTRONICS_LABS","CLASSROOMS","SEMINAR_HALLS","SPORTS_GROUND","PARKING_AREA","HOSTEL","ADMINISTRATIVE_OFFICE","RESTROOMS","COLLEGE_BUS","OTHER_CAMPUS_AREAS"];
let lostItems=[], foundItems=[], requestTab="sent", objectUrls=[];

function toast(message, error=false) {
  const el=$("#toast"); el.textContent=message; el.classList.toggle("error",error); el.classList.add("show");
  clearTimeout(toast.timer); toast.timer=setTimeout(()=>el.classList.remove("show"),3500);
}
function label(value="") { return String(value).toLowerCase().replaceAll("_"," ").replace(/\b\w/g,c=>c.toUpperCase()); }
function dateLabel(value) { if(!value) return "Date not provided"; const d=new Date(value); return Number.isNaN(d.getTime())?value:d.toLocaleDateString(undefined,{day:"numeric",month:"short",year:"numeric"}); }
function fillSelect(select, values, first="Choose…") {
  select.innerHTML=`<option value="">${first}</option>`+values.map(v=>`<option value="${v}">${label(v)}</option>`).join("");
}
function setupSelects(){
  $$("#lost-form select[name=category],#found-form select[name=category],#lost-category,#found-category").forEach(s=>fillSelect(s,categories,s.id?"All categories":"Choose category"));
  $$("#lost-form select[name=location],#found-form select[name=location]").forEach(s=>fillSelect(s,locations,"Choose campus location"));
}
function showApp(){
  $("#auth-view").classList.add("hidden"); $("#app-view").classList.remove("hidden");
  const user=currentUser()||{}; const name=user.name||"Student"; const initial=name.trim().charAt(0).toUpperCase()||"U";
  $("#welcome-name").textContent=name.split(" ")[0]; $("#sidebar-name").textContent=name; $("#sidebar-email").textContent=user.email||"";
  ["#user-avatar","#top-avatar","#profile-avatar"].forEach(s=>$(s).textContent=initial);
  $("#profile-name").textContent=name; $("#profile-email").textContent=user.email||"";
  navigate("dashboard"); refreshDashboard();
}
function showAuth(){
  $("#app-view").classList.add("hidden"); $("#auth-view").classList.remove("hidden");
}
function navigate(page){
  $$(".page").forEach(p=>p.classList.toggle("active",p.id===`page-${page}`));
  $$(".nav-link").forEach(b=>b.classList.toggle("active",b.dataset.page===page));
  $("#page-heading").textContent=({dashboard:"Overview",lost:"Lost items",found:"Found items",requests:"My requests",notifications:"Notifications",profile:"My profile"})[page]||"TraceBack";
  $("#sidebar").classList.remove("open");
  if(page==="lost") loadLost();
  if(page==="found") loadFound();
  if(page==="requests") loadRequests();
  if(page==="notifications") loadNotifications();
  if(page==="profile") loadProfile();
}
async function refreshDashboard(){
  try{
    const [lost,found,sent,unread]=await Promise.all([
      api("/api/lost-reports"),api("/api/found-items"),api("/api/requests/sent"),api("/api/notifications/unread/count")
    ]);
    lostItems=lost||[]; foundItems=found||[];
    $("#stat-lost").textContent=lostItems.filter(x=>x.status==="OPEN").length;
    $("#stat-found").textContent=foundItems.length;
    $("#stat-sent").textContent=(sent||[]).length;
    $("#stat-unread").textContent=unread?.unreadCount??0;
    $("#notification-badge").textContent=unread?.unreadCount??0;
    $("#notification-badge").classList.toggle("hidden",!(unread?.unreadCount));
    renderItems("#recent-items",[...foundItems.map(x=>({...x,_kind:"found"})),...lostItems.map(x=>({...x,_kind:"lost"}))].slice(0,3),false);
  }catch(e){toast(e.message,true);$("#recent-items").innerHTML='<div class="empty-state">Could not load dashboard. Check that the backend is running and you are signed in.</div>';}
}
function cardMarkup(item,kind,withAction=true){
  const number=kind==="lost"?item.complaintNumber:item.foundNumber;
  const status=item.status||"OPEN";
  return `<article class="item-card" data-item-id="${item.id||item.foundItemId||""}">
    <div class="item-photo" data-image-id="${item.imageId||""}">◇</div>
    <div class="item-body"><div class="item-meta"><span class="pill">${label(item.category)}</span><span class="pill ${status==="RETURNED"||status==="CLOSED"?"gray":"green"}">${label(status)}</span></div>
    <h3>${escapeHtml(item.title)}</h3><p>${escapeHtml(item.description||"No description provided.")}</p>
    <div class="item-foot"><span>${label(item.location)}</span><span>${dateLabel(kind==="lost"?item.lostDate:item.foundDate)}</span></div>
    ${withAction?`<div class="item-actions">${kind==="found"?`<button class="btn btn-primary claim-btn" data-id="${item.id}">I believe this is mine</button>`:`<button class="btn btn-secondary matches-btn" data-id="${item.id}">View matches</button>`}</div>`:""}
    <small class="muted">${escapeHtml(number||"")}</small></div></article>`;
}
function escapeHtml(v=""){return String(v).replace(/[&<>"']/g,c=>({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;"}[c]));}
async function renderItems(selector,items,actions=true){
  const root=$(selector); if(!items?.length){root.innerHTML='<div class="empty-state">Nothing to show here yet.</div>';return;}
  root.innerHTML=items.map(x=>cardMarkup(x,x._kind||(x.complaintNumber?"lost":"found"),actions)).join("");
  for(const el of $$("[data-image-id]",root)){
    const id=el.dataset.imageId;if(!id)continue;
    const url=await imageUrl(id);if(url){objectUrls.push(url);el.innerHTML=`<img src="${url}" alt="Item photo">`;}
  }
}
async function loadLost(){
  try{lostItems=await api("/api/lost-reports");filterItems("lost");}
  catch(e){toast(e.message,true);$("#lost-list").innerHTML='<div class="empty-state">Unable to load lost reports.</div>';}
}
async function loadFound(){
  try{foundItems=await api("/api/found-items");filterItems("found");}
  catch(e){toast(e.message,true);$("#found-list").innerHTML='<div class="empty-state">Unable to load found items.</div>';}
}
function filterItems(kind){
  const data=kind==="lost"?lostItems:foundItems;
  const term=$(`#${kind}-search`).value.toLowerCase(),cat=$(`#${kind}-category`).value;
  const filtered=data.filter(x=>(!cat||x.category===cat)&&(`${x.title} ${x.description} ${x.location} ${x.category}`).toLowerCase().includes(term));
  renderItems(`#${kind}-list`,filtered.map(x=>({...x,_kind:kind})));
}
function multipartPayload(key,data,file){
  const form=new FormData();form.append(key,new Blob([JSON.stringify(data)],{type:"application/json"}));
  if(file)form.append("image",file);return form;
}
async function submitItem(kind,form){
  const fd=new FormData(form);const file=fd.get("image");
  const data={title:fd.get("title").trim(),description:fd.get("description").trim(),category:fd.get("category"),location:fd.get("location"),[kind==="lost"?"lostDate":"foundDate"]:toLocalDateTime(fd.get("date"))};
  const endpoint=kind==="lost"?"/api/lost-reports":"/api/found-items";
  const key=kind==="lost"?"report":"item";
  try{
    await api(endpoint,{method:"POST",body:multipartPayload(key,data,file?.size?file:null)});
    toast(kind==="lost"?"Lost report submitted successfully.":"Found item registered successfully.");
    form.reset();form.classList.add("hidden");kind==="lost"?loadLost():loadFound();refreshDashboard();
  }catch(e){toast(e.message,true);}
}
async function showMatches(reportId){
  try{
    const matches=await api(`/api/lost-reports/${encodeURIComponent(reportId)}/matches`);
    if(!matches.length){toast("No matching found items yet.");return;}
    const first=matches.map(m=>`${m.title} (${m.foundNumber}) — ${label(m.location)}`).join("\n");
    alert(`Possible matches:\n\n${first}`);
  }catch(e){toast(e.message,true);}
}
async function openClaim(foundItem){
  const dialog=$("#claim-dialog");
  const lostReportSelect=$("#claim-form").elements.lostReportId;
  $("#claim-item-name").textContent=`You are requesting: ${foundItem.title}`;
  $("#claim-form").elements.foundItemId.value=foundItem.id;
  lostReportSelect.innerHTML='<option value="">Loading your open lost reports…</option>';
  try{
    const mine=await api("/api/lost-reports/my");
    const openReports=(mine||[]).filter(r=>r.status==="OPEN");
    if(!openReports.length){
      lostReportSelect.innerHTML='<option value="">No open lost reports found</option>';
      toast("Create an open lost report before claiming a found item.",true);
      return;
    }
    lostReportSelect.innerHTML='<option value="">Select your lost report…</option>'+openReports.map(r=>`<option value="${r.id}">${escapeHtml(r.title)} — ${escapeHtml(r.complaintNumber||r.id)}</option>`).join("");
    dialog.showModal();
  }catch(e){toast(e.message,true);}
}
async function loadRequests(){
  try{
    const list=await api(`/api/requests/${requestTab}`);
    const root=$("#requests-list");
    if(!list.length){root.innerHTML='<div class="empty-state">No requests in this section yet.</div>';return;}
    root.innerHTML=list.map(r=>{
      const isReceived=requestTab==="received";
      let actions="";
      if(isReceived&&r.status==="PENDING")actions=`<button class="btn btn-secondary verify-btn" data-id="${r.id}">Verify ownership</button><button class="btn btn-primary accept-btn" data-id="${r.id}">Accept</button><button class="btn btn-secondary reject-btn" data-id="${r.id}">Reject</button>`;
      if(r.status==="ACCEPTED"&&isReceived&&!r.finderHandoverConfirmed)actions=`<button class="btn btn-primary handover-btn" data-id="${r.id}">Confirm handover</button>`;
      if(r.status==="ACCEPTED"&&!isReceived&&!r.claimantReceiptConfirmed)actions=`<button class="btn btn-primary receipt-btn" data-id="${r.id}">Confirm receipt</button>`;
      return `<article class="list-card"><div><h3>${isReceived?"Claim from "+escapeHtml(r.claimantName):"Claim sent to "+escapeHtml(r.finderName)}</h3><p>Request: ${r.id}</p><p>Ownership verification: ${label(r.verificationStatus||"PENDING")} · Handover: ${r.finderHandoverConfirmed?"Confirmed":"Pending"} · Receipt: ${r.claimantReceiptConfirmed?"Confirmed":"Pending"}</p><span class="pill ${r.status==="COMPLETED"?"green":""}">${label(r.status)}</span></div><div class="list-actions">${actions}<button class="btn btn-secondary detail-btn" data-id="${r.id}">Details</button></div></article>`;
    }).join("");
  }catch(e){toast(e.message,true);}
}
async function requestAction(id,action,body){
  try{await api(`/api/requests/${id}/${action}`,{method:"PUT",...(body?{body:JSON.stringify(body)}:{})});toast("Request updated.");loadRequests();refreshDashboard();}
  catch(e){toast(e.message,true);}
}
async function loadNotifications(){
  try{
    const list=await api("/api/notifications");
    $("#notifications-list").innerHTML=list.length?list.map(n=>`<article class="list-card"><div><h3>${escapeHtml(n.title)}</h3><p>${escapeHtml(n.message)}</p><small class="muted">${dateLabel(n.createdAt)}</small></div><div class="list-actions">${n.read?'<span class="pill gray">Read</span>':`<button class="btn btn-secondary mark-read-btn" data-id="${n.id}">Mark as read</button>`}</div></article>`).join(""):'<div class="empty-state">You’re all caught up. No notifications yet.</div>';
  }catch(e){toast(e.message,true);}
}
async function loadProfile(){
  try{const p=await api("/api/users/me");$("#phone-form").elements.phoneNumber.value=p.phoneNumber||"";$("#profile-name").textContent=p.name;$("#profile-email").textContent=p.email;}
  catch(e){toast(e.message,true);}
}

// Auth interactions
$$("[data-auth-tab]").forEach(b=>b.addEventListener("click",()=>{
  const registerMode=b.dataset.authTab==="register";
  $$(".auth-tab").forEach(x=>x.classList.toggle("active",x===b));
  $("#login-form").classList.toggle("hidden",registerMode);$("#register-form").classList.toggle("hidden",!registerMode);
}));
$("#login-form").addEventListener("submit",async e=>{e.preventDefault();const f=new FormData(e.currentTarget);try{await login(f.get("email"),f.get("password"));showApp();toast("Welcome back.");}catch(err){toast(err.message,true);}});
$("#register-form").addEventListener("submit",async e=>{e.preventDefault();const f=new FormData(e.currentTarget);try{await register(f.get("name"),f.get("email"),f.get("password"));showApp();toast("Account created successfully.");}catch(err){toast(err.message,true);}});
$("#logout-btn").addEventListener("click",()=>{logout();showAuth();toast("You have signed out.");});

// Navigation and page actions
$$("[data-page]").forEach(b=>b.addEventListener("click",()=>navigate(b.dataset.page)));
$("#menu-toggle").addEventListener("click",()=>$("#sidebar").classList.toggle("open"));
$("#show-lost-form").addEventListener("click",()=>$("#lost-form").classList.toggle("hidden"));
$("#show-found-form").addEventListener("click",()=>$("#found-form").classList.toggle("hidden"));
$$("[data-close]").forEach(b=>b.addEventListener("click",()=>$("#"+b.dataset.close).classList.add("hidden")));
$("#lost-form").addEventListener("submit",e=>{e.preventDefault();submitItem("lost",e.currentTarget);});
$("#found-form").addEventListener("submit",e=>{e.preventDefault();submitItem("found",e.currentTarget);});
["lost","found"].forEach(k=>{$(`#${k}-search`).addEventListener("input",()=>filterItems(k));$(`#${k}-category`).addEventListener("change",()=>filterItems(k));});
$("#lost-list").addEventListener("click",e=>{const b=e.target.closest(".matches-btn");if(b)showMatches(b.dataset.id);});
$("#found-list").addEventListener("click",e=>{const b=e.target.closest(".claim-btn");if(b){const item=foundItems.find(x=>x.id===b.dataset.id);if(item)openClaim(item);}});
$("#recent-items").addEventListener("click",e=>{const b=e.target.closest(".claim-btn,.matches-btn");if(!b)return;if(b.classList.contains("claim-btn")){const item=foundItems.find(x=>x.id===b.dataset.id);if(item)openClaim(item);}else showMatches(b.dataset.id);});
$("#claim-form").addEventListener("submit",async e=>{
  e.preventDefault();const f=new FormData(e.currentTarget);
  try{await api("/api/requests",{method:"POST",body:JSON.stringify({lostReportId:f.get("lostReportId"),foundItemId:f.get("foundItemId"),ownershipDetails:f.get("ownershipDetails")})});$("#claim-dialog").close();e.currentTarget.reset();toast("Claim request sent.");loadRequests();refreshDashboard();}
  catch(err){toast(err.message,true);}
});
$$("[data-request-tab]").forEach(b=>b.addEventListener("click",()=>{requestTab=b.dataset.requestTab;$$("[data-request-tab]").forEach(x=>x.classList.toggle("active",x===b));loadRequests();}));
$("#requests-list").addEventListener("click",async e=>{
  const b=e.target.closest("button");if(!b)return;const id=b.dataset.id;
  if(b.classList.contains("accept-btn"))requestAction(id,"accept");
  if(b.classList.contains("reject-btn"))requestAction(id,"reject");
  if(b.classList.contains("handover-btn"))requestAction(id,"confirm-handover");
  if(b.classList.contains("receipt-btn"))requestAction(id,"confirm-receipt");
  if(b.classList.contains("verify-btn")){
    const verified=confirm("Verify that the claimant has provided sufficient ownership details?");const remarks=prompt("Add verification remarks (optional):")||"";
    requestAction(id,"verify-ownership",{verified,remarks});
  }
  if(b.classList.contains("detail-btn")){
    try{const r=await api(`/api/requests/${id}`);alert(JSON.stringify(r,null,2));}catch(err){toast(err.message,true);}
  }
});
$("#notifications-list").addEventListener("click",async e=>{const b=e.target.closest(".mark-read-btn");if(!b)return;try{await api(`/api/notifications/${b.dataset.id}/read`,{method:"PUT"});loadNotifications();refreshDashboard();}catch(err){toast(err.message,true);}});
$("#read-all-btn").addEventListener("click",async()=>{try{await api("/api/notifications/read-all",{method:"PUT"});toast("All notifications marked as read.");loadNotifications();refreshDashboard();}catch(e){toast(e.message,true);}});
$("#phone-form").addEventListener("submit",async e=>{e.preventDefault();const phoneNumber=new FormData(e.currentTarget).get("phoneNumber");try{await api("/api/users/me/phone",{method:"PUT",body:JSON.stringify({phoneNumber})});toast("Phone number updated.");}catch(err){toast(err.message,true);}});

setupSelects();
if(getToken()) showApp(); else showAuth();
window.addEventListener("beforeunload",()=>objectUrls.forEach(URL.revokeObjectURL));