import { api, uploadMultipartWithProgress, imageUrl, toLocalDateTime, getToken } from "./api.js";
import { login, register, getAuthConfig, googleLogin, logout, currentUser, updateStoredUser } from "./auth.js";

const $ = (s, root = document) => root.querySelector(s);
const $$ = (s, root = document) => [...root.querySelectorAll(s)];

const categories = [
  "ELECTRONICS",
  "BAGS",
  "DOCUMENTS",
  "CLOTHING",
  "ACCESSORIES",
  "KEYS",
  "BOOKS_AND_NOTES",
  "WATER_BOTTLES",
  "SPORTS_EQUIPMENT",
  "PERSONAL_ITEMS",
  "OTHER"
];

const categoryLabels = {
  ELECTRONICS: "Electronics",
  BAGS: "Bags & Luggage",
  DOCUMENTS: "ID & Documents",
  CLOTHING: "Clothing",
  ACCESSORIES: "Accessories",
  KEYS: "Keys",
  BOOKS_AND_NOTES: "Books & Stationery",
  WATER_BOTTLES: "Bottles & Containers",
  SPORTS_EQUIPMENT: "Sports & Fitness",
  PERSONAL_ITEMS: "Personal Items",
  OTHER: "Other",
  // Legacy label fallbacks if older docs appear
  ID_CARDS: "ID & Documents",
  STATIONERY: "Books & Stationery",
  WALLET_AND_PURSE: "Accessories",
  FOOTWEAR: "Clothing"
};

const locations = [
  "MAIN_BLOCK", "LIBRARY", "CANTEEN", "AUDITORIUM", "COMPUTER_LABS",
  "ELECTRONICS_LABS", "CLASSROOMS", "SEMINAR_HALLS", "SPORTS_GROUND",
  "PARKING_AREA", "HOSTEL", "ADMINISTRATIVE_OFFICE", "RESTROOMS",
  "COLLEGE_BUS", "OTHER_CAMPUS_AREAS"
];

const MAX_UPLOAD_BYTES = 5 * 1024 * 1024;
const BROWSER_NOTIF_KEY = "traceback_browser_notif";

let lostItems = [];
let foundItems = [];
let matchesList = [];
let requestsCache = [];
let authorizedFoundItemIds = new Set();
let requestTab = "sent";
let objectUrls = [];
let previewUrls = { lost: null, found: null };
let deferredInstallPrompt = null;
let qrCountdownTimer = null;
let activeQrRequestId = null;
let qrScannerInstance = null;
let qrScanSubmitting = false;
let lastKnownUnreadCount = null;
let googleInitialized = false;

function dismissSplash() {
  const splash = $("#app-splash");
  if (!splash) return;
  splash.classList.add("splash-hidden");
  setTimeout(() => splash.remove(), 250);
}

function registerServiceWorker() {
  if ("serviceWorker" in navigator) {
    navigator.serviceWorker.register("./service-worker.js").catch(() => {
      // Ignore SW registration failure on unsupported local origins
    });
  }
}

function updateInstallCard() {
  const card = $("#install-app-card");
  const btn = $("#install-app-btn");
  const hint = $("#install-app-hint");
  if (!card || !btn || !hint) return;

  const isStandalone = window.matchMedia?.("(display-mode: standalone)").matches || window.navigator.standalone === true;
  if (isStandalone) {
    card.classList.add("hidden");
    return;
  }

  const isIos = /iphone|ipad|ipod/i.test(navigator.userAgent);
  if (deferredInstallPrompt) {
    card.classList.remove("hidden");
    btn.classList.remove("hidden");
    hint.textContent = "Install TraceBack on your device for quick launch and an app-like experience.";
  } else if (isIos) {
    card.classList.remove("hidden");
    btn.classList.add("hidden");
    hint.textContent = 'In Safari, tap the Share button and choose "Add to Home Screen" to install TraceBack.';
  } else {
    card.classList.add("hidden");
  }
}

window.addEventListener("beforeinstallprompt", e => {
  e.preventDefault();
  deferredInstallPrompt = e;
  updateInstallCard();
});

window.addEventListener("appinstalled", () => {
  deferredInstallPrompt = null;
  updateInstallCard();
  toast("TraceBack installed on your device.");
});

// Theme management (light default, dark, system)
const THEME_KEY = "traceback_theme";
const systemMedia = window.matchMedia ? window.matchMedia("(prefers-color-scheme: dark)") : null;

function applyTheme(preference = localStorage.getItem(THEME_KEY) || "light") {
  const mode = preference === "system"
    ? (systemMedia?.matches ? "dark" : "light")
    : preference;
  document.documentElement.setAttribute("data-theme", mode);
  $$("[data-theme-value]").forEach(btn => btn.classList.toggle("active", btn.dataset.themeValue === preference));
}

function setTheme(preference) {
  localStorage.setItem(THEME_KEY, preference);
  applyTheme(preference);
}

if (systemMedia?.addEventListener) {
  systemMedia.addEventListener("change", () => {
    if ((localStorage.getItem(THEME_KEY) || "light") === "system") applyTheme("system");
  });
}

function toast(message, error = false) {
  const el = $("#toast");
  el.textContent = message;
  el.classList.toggle("error", error);
  el.classList.add("show");
  clearTimeout(toast.timer);
  toast.timer = setTimeout(() => el.classList.remove("show"), 3800);
}

function showInlineError(selector, message = "") {
  const el = $(selector);
  if (!el) return;
  el.textContent = message;
  el.classList.toggle("hidden", !message);
}

function setBusy(button, busy, busyLabel) {
  if (!button) return;
  if (busy) {
    button.dataset.origHtml = button.innerHTML;
    button.disabled = true;
    button.textContent = busyLabel;
  } else {
    button.disabled = false;
    if (button.dataset.origHtml) {
      button.innerHTML = button.dataset.origHtml;
      delete button.dataset.origHtml;
    }
  }
}

function label(value = "") {
  return String(value).toLowerCase().replaceAll("_", " ").replace(/\b\w/g, c => c.toUpperCase());
}

function categoryLabel(value = "") {
  return categoryLabels[value] || label(value);
}

function dateLabel(value) {
  if (!value) return "Date not provided";
  const d = new Date(value);
  return Number.isNaN(d.getTime()) ? value : d.toLocaleDateString(undefined, { day: "numeric", month: "short", year: "numeric" });
}

function dateTimeLabel(value) {
  if (!value) return "";
  const d = new Date(value);
  if (Number.isNaN(d.getTime())) return String(value);
  return d.toLocaleString(undefined, { day: "numeric", month: "short", year: "numeric", hour: "2-digit", minute: "2-digit" });
}

function escapeHtml(v = "") {
  return String(v).replace(/[&<>"']/g, c => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", "\"": "&quot;", "'": "&#39;" }[c]));
}

function fillCategorySelect(select, first = "Choose…") {
  select.innerHTML = `<option value="">${first}</option>` + categories.map(v => `<option value="${v}">${categoryLabel(v)}</option>`).join("");
}

function fillSelect(select, values, first = "Choose…") {
  select.innerHTML = `<option value="">${first}</option>` + values.map(v => `<option value="${v}">${label(v)}</option>`).join("");
}

function setupSelects() {
  $$("#lost-form select[name=category],#found-form select[name=category],#lost-category,#found-category")
    .forEach(s => fillCategorySelect(s, s.id ? "All categories" : "Choose category"));
  $$("#lost-form select[name=location],#found-form select[name=location],#lost-location-filter,#found-location-filter")
    .forEach(s => fillSelect(s, locations, s.id ? "All locations" : "Choose campus location"));
}

function skeletonCards(count = 3) {
  return Array.from({ length: count }, () => `
    <div class="skeleton-card" aria-hidden="true">
      <div class="skeleton-line tall"></div>
      <div class="skeleton-line short"></div>
      <div class="skeleton-line"></div>
      <div class="skeleton-line short"></div>
    </div>
  `).join("");
}

function skeletonRows(count = 3) {
  return Array.from({ length: count }, () => `
    <div class="skeleton-card" aria-hidden="true">
      <div class="skeleton-line short"></div>
      <div class="skeleton-line"></div>
    </div>
  `).join("");
}

function confirmAction({ kicker = "CONFIRM ACTION", title = "Are you sure?", message = "", confirmLabel = "Confirm", danger = true } = {}) {
  return new Promise(resolve => {
    const dialog = $("#confirm-dialog");
    const okBtn = $("#confirm-ok-btn");
    const cancelBtn = $("#confirm-cancel-btn");
    const closeBtn = $("#confirm-close-btn");

    $("#confirm-kicker").textContent = kicker;
    $("#confirm-title").textContent = title;
    $("#confirm-message").textContent = message;
    okBtn.textContent = confirmLabel;
    okBtn.className = danger ? "btn btn-danger" : "btn btn-primary";

    const cleanup = answer => {
      okBtn.removeEventListener("click", onOk);
      cancelBtn.removeEventListener("click", onCancel);
      closeBtn.removeEventListener("click", onCancel);
      dialog.removeEventListener("cancel", onDialogCancel);
      if (dialog.open) dialog.close();
      resolve(answer);
    };
    const onOk = () => cleanup(true);
    const onCancel = () => cleanup(false);
    const onDialogCancel = e => { e.preventDefault(); cleanup(false); };

    okBtn.addEventListener("click", onOk);
    cancelBtn.addEventListener("click", onCancel);
    closeBtn.addEventListener("click", onCancel);
    dialog.addEventListener("cancel", onDialogCancel);
    dialog.showModal();
  });
}

async function initGoogleSignIn() {
  if (googleInitialized) return;
  try {
    const cfg = await getAuthConfig();
    if (!cfg?.googleEnabled || !cfg?.googleClientId) {
      $("#google-auth-wrap")?.classList.add("hidden");
      return;
    }
    googleInitialized = true;
    $("#google-auth-wrap")?.classList.remove("hidden");

    const renderButton = () => {
      if (!window.google?.accounts?.id) return;
      window.google.accounts.id.initialize({
        client_id: cfg.googleClientId,
        callback: async response => {
          if (!response?.credential) return;
          try {
            await googleLogin(response.credential);
            showApp();
            toast("Signed in with Google.");
          } catch (err) {
            toast(err.message, true);
          }
        }
      });
      const target = $("#google-gsi-btn");
      if (target) {
        target.innerHTML = "";
        window.google.accounts.id.renderButton(target, {
          theme: "outline",
          size: "large",
          width: Math.min(340, target.clientWidth || 320),
          text: "continue_with"
        });
      }
    };

    if (window.google?.accounts?.id) {
      renderButton();
      return;
    }
    const script = document.createElement("script");
    script.src = "https://accounts.google.com/gsi/client";
    script.async = true;
    script.defer = true;
    script.onload = renderButton;
    document.head.appendChild(script);
  } catch {
    // Keep Google section hidden if auth config fails to load
  }
}

function updateBrowserNotifUi() {
  const btn = $("#browser-notif-btn");
  const statusEl = $("#browser-notif-status");
  if (!btn || !statusEl) return;

  if (!("Notification" in window)) {
    statusEl.textContent = "Browser notifications are not supported on this browser.";
    btn.disabled = true;
    btn.textContent = "Unavailable";
    return;
  }

  const enabled = localStorage.getItem(BROWSER_NOTIF_KEY) === "1" && Notification.permission === "granted";
  if (Notification.permission === "denied") {
    statusEl.textContent = "Blocked by browser settings. Allow notifications in site permissions to enable.";
    btn.disabled = true;
    btn.textContent = "Blocked";
    return;
  }
  btn.disabled = false;
  if (enabled) {
    statusEl.textContent = "Enabled — you will get browser alerts when new updates arrive.";
    btn.textContent = "Disable";
  } else {
    statusEl.textContent = "Show browser notifications when the app detects new updates.";
    btn.textContent = "Enable";
  }
}

function maybeSendBrowserAlert(unreadCount, summary) {
  if (typeof unreadCount !== "number") return;
  const previous = lastKnownUnreadCount;
  lastKnownUnreadCount = unreadCount;
  if (previous === null || unreadCount <= previous) return;
  if (localStorage.getItem(BROWSER_NOTIF_KEY) !== "1") return;
  if (!("Notification" in window) || Notification.permission !== "granted") return;

  const latest = summary?.recentActivity?.[0];
  try {
    new Notification(latest?.title || "New TraceBack Update", {
      body: latest?.message || `You have ${unreadCount} unread notifications.`,
      icon: "./icons/icon-192.png"
    });
  } catch {
    // Ignore browser notification errors in restricted contexts
  }
}

async function renderAvatarElements(initial, avatarImageId) {
  const slots = ["#user-avatar", "#top-avatar", "#profile-avatar"].map(s => $(s));
  slots.forEach(el => { if (el) el.textContent = initial; });
  if (!avatarImageId) return;
  const url = await imageUrl(avatarImageId);
  if (!url) return;
  objectUrls.push(url);
  slots.forEach(el => {
    if (el) el.innerHTML = `<img src="${url}" alt="Avatar">`;
  });
}

function syncUserHeader() {
  const user = currentUser() || {};
  const name = user.name || "Student";
  const initial = name.trim().charAt(0).toUpperCase() || "U";
  $("#welcome-name").textContent = name.split(" ")[0];
  $("#sidebar-name").textContent = name;
  $("#sidebar-email").textContent = user.email || "";
  $("#menu-user-name").textContent = name;
  $("#menu-user-email").textContent = user.email || "";
  $("#profile-name").textContent = name;
  $("#profile-email").textContent = user.email || "";
  $("#settings-account-email").textContent = user.email || "—";
  renderAvatarElements(initial, user.avatarImageId);
}

function closeTopDropdowns() {
  $("#notif-dropdown")?.classList.add("hidden");
  $("#profile-dropdown")?.classList.add("hidden");
  $("#notif-bell-btn")?.setAttribute("aria-expanded", "false");
  $("#profile-menu-btn")?.setAttribute("aria-expanded", "false");
}

function showApp() {
  $("#auth-view").classList.add("hidden");
  $("#app-view").classList.remove("hidden");
  requestTab = "sent";
  lastKnownUnreadCount = null;
  $$("[data-request-tab]").forEach(x => x.classList.toggle("active", x.dataset.requestTab === "sent"));
  syncUserHeader();
  navigate("dashboard");
}

function showAuth() {
  closeTopDropdowns();
  stopQrScanner();
  stopQrCountdown();
  $("#app-view").classList.add("hidden");
  $("#auth-view").classList.remove("hidden");
  lostItems = [];
  foundItems = [];
  matchesList = [];
  requestsCache = [];
  authorizedFoundItemIds = new Set();
  lastKnownUnreadCount = null;
  initGoogleSignIn();
}

function navigate(page) {
  closeTopDropdowns();
  stopQrScanner();
  $$(".page").forEach(p => p.classList.toggle("active", p.id === `page-${page}`));
  $$(".nav-link, .bottom-nav-link").forEach(b => b.classList.toggle("active", b.dataset.page === page));
  $("#page-heading").textContent = ({
    dashboard: "Overview",
    lost: "Lost items",
    found: "Found items",
    matches: "Matches",
    requests: "My requests",
    profile: "My Profile",
    settings: "Settings"
  })[page] || "TraceBack";
  $("#sidebar").classList.remove("open");
  if (page === "dashboard") refreshDashboard();
  if (page === "lost") loadLost();
  if (page === "found") loadFound();
  if (page === "matches") loadMatches();
  if (page === "requests") loadRequests();
  if (page === "profile") loadProfile();
  if (page === "settings") loadSettings();
}

async function hydrateImageInto(el, imageId) {
  if (!el || !imageId) return;
  const url = await imageUrl(imageId);
  if (url) {
    objectUrls.push(url);
    el.innerHTML = `<img src="${url}" alt="Item photo">`;
  }
}

function isImageAuthorizedForCard(item, kind) {
  const uid = currentUser()?.userId;
  if (!item?.imageId || !uid) return false;
  if (item.userId === uid) return true;
  if (kind === "found" && authorizedFoundItemIds.has(item.id)) return true;
  return false;
}

function renderWelcomeBackBanner(summary) {
  const banner = $("#welcome-back-banner");
  if (!banner) return;
  const unread = summary?.unreadNotifications ?? 0;
  if (unread <= 0 || sessionStorage.getItem("traceback_welcome_seen") === "1") {
    banner.classList.add("hidden");
    return;
  }

  const mCount = summary?.unreadMatchNotifications ?? 0;
  const rCount = summary?.unreadRequestNotifications ?? 0;
  const parts = [];
  if (mCount > 0) parts.push(`${mCount} match alert${mCount === 1 ? "" : "s"}`);
  if (rCount > 0) parts.push(`${rCount} claim update${rCount === 1 ? "" : "s"}`);

  $("#welcome-banner-title").textContent = `Welcome back! You have ${unread} unread notification${unread === 1 ? "" : "s"}`;
  $("#welcome-banner-text").textContent = parts.length
    ? `Including ${parts.join(" and ")}.`
    : "Check your notification bell to review recent activity.";
  banner.classList.remove("hidden");
}

function renderOnboarding(summary) {
  const card = $("#onboarding-card");
  const uid = currentUser()?.userId;
  if (!card || !uid) return;
  const dismissed = localStorage.getItem(`traceback_onboarding_dismissed_${uid}`) === "1";
  const experienced = (summary?.pointsEarned ?? 0) > 0 || (summary?.recentActivity?.length ?? 0) > 0;
  card.classList.toggle("hidden", dismissed || experienced);
}

async function refreshDashboard() {
  const activityEl = $("#recent-activity");
  if (!activityEl.children.length || activityEl.textContent.includes("Loading")) {
    activityEl.innerHTML = skeletonRows(3);
  }
  try {
    const [summary, matches, sent, profile] = await Promise.all([
      api("/api/dashboard/summary"),
      api("/api/matches"),
      api("/api/requests/sent"),
      api("/api/users/me")
    ]);
    matchesList = matches || [];
    authorizedFoundItemIds = new Set([
      ...matchesList.map(m => m.foundItemId),
      ...(sent || []).filter(r => r.status === "ACCEPTED" || r.status === "COMPLETED").map(r => r.foundItemId)
    ]);

    updateStoredUser(profile);
    syncUserHeader();

    $("#stat-lost").textContent = summary?.activeLostReports ?? 0;
    $("#stat-found").textContent = summary?.activeFoundReports ?? 0;
    $("#stat-matches").textContent = summary?.potentialMatches ?? 0;
    $("#stat-pending").textContent = summary?.pendingRequests ?? 0;
    $("#stat-points").textContent = summary?.pointsEarned ?? 0;

    updateBadges(summary?.unreadNotifications ?? 0, matchesList.length);
    renderWelcomeBackBanner(summary);
    renderOnboarding(summary);
    maybeSendBrowserAlert(summary?.unreadNotifications ?? 0, summary);
    renderRecentActivity(summary?.recentActivity || []);
  } catch (e) {
    if (!getToken()) {
      showAuth();
      return;
    }
    toast(e.message, true);
    activityEl.innerHTML = '<div class="empty-state">Could not load dashboard summary. Check your connection and try again.</div>';
  }
}

function renderRecentActivity(activities) {
  const root = $("#recent-activity");
  if (!activities.length) {
    root.innerHTML = '<div class="empty-state">No recent activity yet. Report a lost or found item to get started.</div>';
    return;
  }
  root.innerHTML = activities.map(n => `
    <article class="list-card clickable ${n.read ? "" : "notif-unread"}"
      data-notif-id="${n.id}"
      data-type="${escapeHtml(n.type || "")}"
      data-request-id="${escapeHtml(n.relatedRequestId || "")}"
      data-lost-id="${escapeHtml(n.relatedLostReportId || "")}"
      data-read="${n.read ? "1" : "0"}">
      <div>
        <h3>${escapeHtml(n.title)}</h3>
        <p>${escapeHtml(n.message)}</p>
        <small class="muted">${dateTimeLabel(n.createdAt)}</small>
      </div>
      <div class="list-actions">
        <span class="pill ${n.read ? "gray" : "green"}">${n.read ? "Viewed" : "New"}</span>
      </div>
    </article>
  `).join("");
}

function updateBadges(unreadCount, matchesCount) {
  if (typeof unreadCount === "number") {
    $("#notification-badge").textContent = unreadCount;
    $("#notification-badge").classList.toggle("hidden", unreadCount <= 0);
  }
  if (typeof matchesCount === "number") {
    $("#matches-badge").textContent = matchesCount;
    $("#matches-badge").classList.toggle("hidden", matchesCount <= 0);
    const mobileBadge = $("#mobile-matches-badge");
    if (mobileBadge) {
      mobileBadge.textContent = matchesCount;
      mobileBadge.classList.toggle("hidden", matchesCount <= 0);
    }
  }
}

function statusPillClass(status) {
  if (status === "AVAILABLE" || status === "OPEN" || status === "COMPLETED" || status === "ACCEPTED") return "green";
  if (status === "CLAIMED" || status === "MATCHED" || status === "PENDING") return "amber";
  if (status === "REJECTED") return "red";
  return "gray";
}

function cardMarkup(item, kind, withAction = true) {
  const number = kind === "lost" ? item.complaintNumber : item.foundNumber;
  const status = item.status || "OPEN";
  const uid = currentUser()?.userId;
  const isOwner = item.userId === uid;
  const canViewAuthImg = isImageAuthorizedForCard(item, kind);

  let actionButtons = "";
  if (withAction) {
    const detailsBtn = `<button class="btn btn-secondary item-detail-btn" data-kind="${kind}" data-id="${item.id}">Details</button>`;
    if (kind === "found" && !isOwner && status === "AVAILABLE") {
      actionButtons = `${detailsBtn}<button class="btn btn-primary claim-btn" data-id="${item.id}">Claim item</button>`;
    } else if (kind === "lost" && isOwner && status === "OPEN") {
      actionButtons = `${detailsBtn}<button class="btn btn-primary matches-btn" data-id="${item.id}">View matches</button>`;
    } else {
      actionButtons = detailsBtn;
    }
  }

  return `<article class="item-card" data-item-id="${item.id || ""}">
    <div class="item-photo" data-image-id="${canViewAuthImg ? (item.imageId || "") : ""}">◇</div>
    <div class="item-body"><div class="item-meta"><span class="pill">${categoryLabel(item.category)}</span><span class="pill ${statusPillClass(status)}">${label(status)}</span></div>
    <h3>${escapeHtml(item.title)}</h3>
    <p>${escapeHtml(item.description || "No description provided.")}</p>
    ${item.brand ? `<small class="muted" style="display:block;margin-bottom:6px">Brand: ${escapeHtml(item.brand)}</small>` : ""}
    <div class="item-foot"><span>${label(item.location)}</span><span>${dateLabel(kind === "lost" ? item.lostDate : item.foundDate)}</span></div>
    ${withAction ? `<div class="item-actions">${actionButtons}</div>` : ""}
    <small class="muted">${escapeHtml(number || "")}</small></div></article>`;
}

async function renderItems(selector, items, actions = true) {
  const root = $(selector);
  if (!items?.length) {
    root.innerHTML = '<div class="empty-state">No matching items found. Try adjusting your search or filters.</div>';
    return;
  }
  root.innerHTML = items.map(x => cardMarkup(x, x._kind || (x.complaintNumber ? "lost" : "found"), actions)).join("");
  for (const el of $$("[data-image-id]", root)) {
    const id = el.dataset.imageId;
    if (id) await hydrateImageInto(el, id);
  }
}

async function loadLost() {
  $("#lost-list").innerHTML = skeletonCards(3);
  try {
    lostItems = await api("/api/lost-reports");
    filterItems("lost");
  } catch (e) {
    toast(e.message, true);
    $("#lost-list").innerHTML = '<div class="empty-state">Unable to load lost reports.</div>';
  }
}

async function loadFound() {
  $("#found-list").innerHTML = skeletonCards(3);
  try {
    const [found, matches] = await Promise.all([api("/api/found-items"), api("/api/matches")]);
    foundItems = found || [];
    matchesList = matches || [];
    matchesList.forEach(m => authorizedFoundItemIds.add(m.foundItemId));
    filterItems("found");
  } catch (e) {
    toast(e.message, true);
    $("#found-list").innerHTML = '<div class="empty-state">Unable to load found items.</div>';
  }
}

function filterItems(kind) {
  const data = kind === "lost" ? lostItems : foundItems;
  const term = ($(`#${kind}-search`)?.value || "").trim().toLowerCase();
  const cat = $(`#${kind}-category`)?.value || "";
  const loc = $(`#${kind}-location-filter`)?.value || "";
  const status = $(`#${kind}-status-filter`)?.value || "";
  const fromDate = $(`#${kind}-date-from`)?.value || "";
  const toDate = $(`#${kind}-date-to`)?.value || "";
  const sort = $(`#${kind}-sort`)?.value || "newest";

  const filtered = data.filter(x => {
    if (cat && x.category !== cat) return false;
    if (loc && x.location !== loc) return false;
    if (status && x.status !== status) return false;
    const rawDate = (kind === "lost" ? x.lostDate : x.foundDate) || "";
    const dayStr = rawDate ? rawDate.slice(0, 10) : "";
    if (fromDate && (!dayStr || dayStr < fromDate)) return false;
    if (toDate && (!dayStr || dayStr > toDate)) return false;
    if (!term) return true;
    const haystack = `${x.title || ""} ${x.description || ""} ${x.brand || ""} ${x.distinguishingFeatures || ""} ${x.location || ""} ${label(x.location || "")} ${x.category || ""} ${categoryLabel(x.category)} ${x.complaintNumber || x.foundNumber || ""}`.toLowerCase();
    return haystack.includes(term);
  });

  filtered.sort((a, b) => {
    if (sort === "title") return (a.title || "").localeCompare(b.title || "");
    const da = new Date((kind === "lost" ? a.lostDate : a.foundDate) || a.createdAt || 0).getTime();
    const db = new Date((kind === "lost" ? b.lostDate : b.foundDate) || b.createdAt || 0).getTime();
    return sort === "oldest" ? da - db : db - da;
  });

  renderItems(`#${kind}-list`, filtered.map(x => ({ ...x, _kind: kind })));
}

function updateImagePreview(kind, input) {
  const box = $(`#${kind}-image-preview`);
  if (!box) return;
  if (previewUrls[kind]) {
    URL.revokeObjectURL(previewUrls[kind]);
    previewUrls[kind] = null;
  }
  const file = input?.files?.[0];
  if (!file) {
    box.classList.add("hidden");
    box.innerHTML = "";
    return;
  }
  if (file.size > MAX_UPLOAD_BYTES) {
    toast("Selected image exceeds the 5 MB upload limit.", true);
    input.value = "";
    box.classList.add("hidden");
    box.innerHTML = "";
    return;
  }
  const url = URL.createObjectURL(file);
  previewUrls[kind] = url;
  const sizeKb = Math.max(1, Math.round(file.size / 1024));
  box.classList.remove("hidden");
  box.innerHTML = `
    <img src="${url}" alt="Selected upload preview">
    <div class="upload-preview-meta">
      <strong>${escapeHtml(file.name)}</strong>
      <small class="muted">${sizeKb} KB · Ready to upload</small>
    </div>
    <button type="button" class="btn btn-secondary clear-preview-btn" data-kind="${kind}" style="padding:7px 10px;font-size:11px">Remove</button>
  `;
}

function multipartPayload(key, data, file) {
  const form = new FormData();
  form.append(key, new Blob([JSON.stringify(data)], { type: "application/json" }));
  if (file) form.append("image", file);
  return form;
}

async function submitItem(kind, form) {
  const btn = form.querySelector("button[type=submit]");
  if (btn?.disabled) return;
  const fd = new FormData(form);
  const file = fd.get("image");
  if (kind === "found" && (!file || !file.size)) {
    toast("Please attach a photo of the found item.", true);
    return;
  }
  if (file?.size > MAX_UPLOAD_BYTES) {
    toast("Image must be 5 MB or smaller.", true);
    return;
  }

  const data = {
    title: fd.get("title").trim(),
    description: fd.get("description").trim(),
    brand: (fd.get("brand") || "").trim() || null,
    distinguishingFeatures: (fd.get("distinguishingFeatures") || "").trim() || null,
    category: fd.get("category"),
    location: fd.get("location"),
    [kind === "lost" ? "lostDate" : "foundDate"]: toLocalDateTime(fd.get("date"))
  };
  const endpoint = kind === "lost" ? "/api/lost-reports" : "/api/found-items";
  const key = kind === "lost" ? "report" : "item";
  const progressWrap = $(`#${kind}-upload-progress`);
  const progressFill = progressWrap?.querySelector(".upload-progress-fill");
  const progressText = progressWrap?.querySelector("small");

  try {
    setBusy(btn, true, "Submitting…");
    if (progressWrap) {
      progressWrap.classList.remove("hidden");
      if (progressFill) progressFill.style.width = "10%";
      if (progressText) progressText.textContent = "Uploading… 10%";
    }
    await uploadMultipartWithProgress(
      endpoint,
      multipartPayload(key, data, file?.size ? file : null),
      pct => {
        if (progressFill) progressFill.style.width = `${pct}%`;
        if (progressText) progressText.textContent = pct >= 100 ? "Processing & checking matches…" : `Uploading… ${pct}%`;
      }
    );
    toast(kind === "lost" ? "Lost report submitted and matches checked." : "Found item registered (+5 points) and matches checked.");
    form.reset();
    updateImagePreview(kind, $(`#${kind}-image-input`));
    form.classList.add("hidden");
    await (kind === "lost" ? loadLost() : loadFound());
    await refreshDashboard();
  } catch (e) {
    toast(e.message, true);
  } finally {
    if (progressWrap) {
      progressWrap.classList.add("hidden");
      if (progressFill) progressFill.style.width = "0%";
    }
    setBusy(btn, false);
  }
}

function confidenceMeta(level = "LOW") {
  switch ((level || "").toUpperCase()) {
    case "HIGH": return { text: "High confidence", cls: "green" };
    case "MEDIUM": return { text: "Medium confidence", cls: "blue" };
    default: return { text: "Low confidence", cls: "amber" };
  }
}

async function loadMatches(preselectReportId = null) {
  const root = $("#matches-list");
  root.innerHTML = skeletonCards(3);
  try {
    const [matches, myLost] = await Promise.all([api("/api/matches"), api("/api/lost-reports/my")]);
    matchesList = matches || [];
    matchesList.forEach(m => authorizedFoundItemIds.add(m.foundItemId));
    updateBadges(undefined, matchesList.length);

    const openReports = (myLost || []).filter(r => !r.archived && r.status === "OPEN");
    const select = $("#matches-report-filter");
    const currentSelection = preselectReportId ?? select.value;
    select.innerHTML = '<option value="">All open lost reports</option>' +
      openReports.map(r => `<option value="${r.id}">${escapeHtml(r.complaintNumber)} — ${escapeHtml(r.title)}</option>`).join("");
    if (currentSelection && openReports.some(r => r.id === currentSelection)) {
      select.value = currentSelection;
    }

    filterMatches();
  } catch (e) {
    toast(e.message, true);
    root.innerHTML = '<div class="empty-state">Unable to load matches right now.</div>';
  }
}

async function filterMatches() {
  const root = $("#matches-list");
  const term = ($("#matches-search")?.value || "").toLowerCase();
  const reportId = $("#matches-report-filter")?.value || "";
  const confFilter = $("#matches-confidence-filter")?.value || "";

  const filtered = matchesList.filter(m => {
    const conf = (m.confidenceLevel || (m.matchScore >= 82 ? "HIGH" : m.matchScore >= 68 ? "MEDIUM" : "LOW")).toUpperCase();
    return (!reportId || m.lostReportId === reportId) &&
      (!confFilter || conf === confFilter) &&
      (`${m.title} ${m.description} ${m.brand || ""} ${m.distinguishingFeatures || ""} ${m.location} ${m.category} ${m.foundNumber} ${m.lostReportTitle || ""}`).toLowerCase().includes(term);
  });

  if (!filtered.length) {
    root.innerHTML = '<div class="empty-state">No potential matches found yet. When a matching found item is registered, it will appear here.</div>';
    return;
  }

  root.innerHTML = filtered.map(m => {
    const conf = confidenceMeta(m.confidenceLevel || (m.matchScore >= 82 ? "HIGH" : m.matchScore >= 68 ? "MEDIUM" : "LOW"));
    return `
    <article class="item-card" data-match-key="${m.lostReportId}:${m.foundItemId}">
      <div class="item-photo" data-image-id="${m.imageId || ""}">◇</div>
      <div class="item-body">
        <div class="item-meta">
          <span class="pill">${categoryLabel(m.category)}</span>
          <span class="pill ${conf.cls}">${m.matchScore}% · ${conf.text}</span>
        </div>
        <h3>${escapeHtml(m.title)}</h3>
        <p>${escapeHtml(m.description || "No description provided.")}</p>
        <div class="match-reason">${escapeHtml(m.matchExplanation || "Potential match")}</div>
        <div class="item-foot"><span>${label(m.location)}</span><span>${dateLabel(m.foundDate)}</span></div>
        <small class="muted">For ${escapeHtml(m.lostComplaintNumber || "")}: ${escapeHtml(m.lostReportTitle || "")}</small>
        <div class="item-actions">
          <button class="btn btn-secondary match-detail-btn" data-lost="${m.lostReportId}" data-found="${m.foundItemId}">View details</button>
          ${m.alreadyRequested
            ? '<span class="pill gray" style="align-self:center">Claim sent</span>'
            : `<button class="btn btn-primary match-claim-btn" data-lost="${m.lostReportId}" data-found="${m.foundItemId}">Claim item</button>`}
        </div>
      </div>
    </article>`;
  }).join("");

  for (const el of $$("[data-image-id]", root)) {
    const id = el.dataset.imageId;
    if (id) await hydrateImageInto(el, id);
  }
}

async function openItemDetailModal(item, kind, matchInfo = null) {
  const dialog = $("#item-detail-dialog");
  const isFound = kind === "found";
  const uid = currentUser()?.userId;
  const isOwner = item.userId === uid;
  $("#item-detail-kicker").textContent = matchInfo ? `POTENTIAL MATCH · ${matchInfo.matchScore}%` : (isFound ? "FOUND ITEM" : "LOST REPORT");
  $("#item-detail-title").textContent = item.title;

  const canShowImg = matchInfo || isImageAuthorizedForCard(item, kind);
  const number = isFound ? item.foundNumber : item.complaintNumber;
  const dateVal = isFound ? item.foundDate : item.lostDate;
  const canDelete = !matchInfo && isOwner && ((isFound && item.status === "AVAILABLE") || (!isFound && item.status === "OPEN"));

  $("#item-detail-body").innerHTML = `
    <div id="detail-modal-photo-slot"></div>
    <div class="detail-grid">
      <div class="detail-row"><strong>Reference</strong><span>${escapeHtml(number || item.id)}</span></div>
      <div class="detail-row"><strong>Category</strong><span>${categoryLabel(item.category)}</span></div>
      ${item.brand ? `<div class="detail-row"><strong>Brand</strong><span>${escapeHtml(item.brand)}</span></div>` : ""}
      <div class="detail-row"><strong>Campus location</strong><span>${label(item.location)}</span></div>
      <div class="detail-row"><strong>${isFound ? "Date found" : "Date lost"}</strong><span>${dateLabel(dateVal)}</span></div>
      ${item.status ? `<div class="detail-row"><strong>Status</strong><span>${label(item.status)}</span></div>` : ""}
      ${matchInfo ? `<div class="detail-row"><strong>Your lost report</strong><span>${escapeHtml(matchInfo.lostComplaintNumber || "")} — ${escapeHtml(matchInfo.lostReportTitle || "")}</span></div>` : ""}
    </div>
    <div class="summary-box" style="margin-top:12px">
      <strong>Description</strong>
      <span>${escapeHtml(item.description || "No description provided.")}</span>
    </div>
    ${item.distinguishingFeatures ? `<div class="summary-box" style="margin-top:10px"><strong>Distinguishing features</strong><span>${escapeHtml(item.distinguishingFeatures)}</span></div>` : ""}
    ${matchInfo?.matchExplanation ? `<div class="match-reason"><strong>Match breakdown:</strong> ${escapeHtml(matchInfo.matchExplanation)}</div>` : ""}
    ${matchInfo && !matchInfo.alreadyRequested ? `<button class="btn btn-primary btn-wide" id="detail-claim-now-btn" style="margin-top:12px">Claim this item</button>` : ""}
    ${canDelete ? `<button class="btn btn-danger btn-wide" id="detail-delete-item-btn" style="margin-top:12px">Delete ${isFound ? "found item" : "lost report"}</button>` : ""}
  `;

  if (canShowImg && item.imageId) {
    const url = await imageUrl(item.imageId);
    if (url) {
      objectUrls.push(url);
      $("#detail-modal-photo-slot").innerHTML = `<img class="detail-photo" src="${url}" alt="Item photo">`;
    }
  }

  const claimBtn = $("#detail-claim-now-btn");
  if (claimBtn && matchInfo) {
    claimBtn.addEventListener("click", () => {
      dialog.close();
      openClaim({ id: matchInfo.foundItemId, title: matchInfo.title, foundNumber: matchInfo.foundNumber, category: matchInfo.category, location: matchInfo.location, foundDate: matchInfo.foundDate }, matchInfo.lostReportId);
    });
  }

  const deleteBtn = $("#detail-delete-item-btn");
  if (deleteBtn) {
    deleteBtn.addEventListener("click", async () => {
      const ok = await confirmAction({
        kicker: "DELETE RECORD",
        title: `Delete ${isFound ? "found item" : "lost report"}?`,
        message: "This will permanently remove the active listing if no claim requests exist for it.",
        confirmLabel: "Delete"
      });
      if (!ok) return;
      try {
        setBusy(deleteBtn, true, "Deleting…");
        await api(isFound ? `/api/found-items/${item.id}` : `/api/lost-reports/${item.id}`, { method: "DELETE" });
        dialog.close();
        toast(isFound ? "Found item deleted." : "Lost report deleted.");
        await Promise.all([isFound ? loadFound() : loadLost(), refreshDashboard()]);
      } catch (err) {
        toast(err.message, true);
      } finally {
        setBusy(deleteBtn, false);
      }
    });
  }

  dialog.showModal();
}

async function openClaim(foundItem, preselectedLostReportId = null) {
  const dialog = $("#claim-dialog");
  const form = $("#claim-form");
  const lostReportSelect = form.elements.lostReportId;
  showInlineError("#claim-error", "");
  form.reset();
  form.elements.foundItemId.value = foundItem.id;
  $("#claim-found-summary").innerHTML = `
    <strong>Found Item: ${escapeHtml(foundItem.title)}</strong>
    <span>${escapeHtml(foundItem.foundNumber || "")} · ${categoryLabel(foundItem.category)} · ${label(foundItem.location)} · ${dateLabel(foundItem.foundDate)}</span>
  `;
  $("#claim-lost-summary").classList.add("hidden");
  lostReportSelect.innerHTML = '<option value="">Loading your open lost reports…</option>';

  try {
    const mine = await api("/api/lost-reports/my");
    const openReports = (mine || []).filter(r => !r.archived && r.status === "OPEN");
    if (!openReports.length) {
      toast("Create an open lost report before claiming a found item.", true);
      return;
    }

    lostReportSelect.innerHTML = '<option value="">Select your lost report…</option>' +
      openReports.map(r => `<option value="${r.id}">${escapeHtml(r.complaintNumber || r.id)} — ${escapeHtml(r.title)}</option>`).join("");

    const updateLostSummary = () => {
      const selected = openReports.find(r => r.id === lostReportSelect.value);
      const box = $("#claim-lost-summary");
      if (!selected) {
        box.classList.add("hidden");
        box.innerHTML = "";
        return;
      }
      box.classList.remove("hidden");
      box.innerHTML = `<strong>Lost Report: ${escapeHtml(selected.title)}</strong><span>${escapeHtml(selected.description || "")}</span>`;
    };

    lostReportSelect.onchange = updateLostSummary;
    if (preselectedLostReportId && openReports.some(r => r.id === preselectedLostReportId)) {
      lostReportSelect.value = preselectedLostReportId;
      updateLostSummary();
    }

    dialog.showModal();
  } catch (e) {
    toast(e.message, true);
  }
}

function describeNextAction(r, isReceived) {
  if (r.status === "COMPLETED") {
    return { title: "Return completed", text: `Completed on ${dateTimeLabel(r.completedAt || r.updatedAt)}.` };
  }
  if (r.status === "REJECTED") {
    return { title: "Claim closed", text: r.verificationRemarks ? `Reason: ${r.verificationRemarks}` : "This claim request was rejected." };
  }
  if (r.status === "PENDING") {
    if (r.verificationStatus === "PENDING") {
      return isReceived
        ? { title: "Action required (Finder)", text: "Review the claimant's ownership proof and verify or reject this claim." }
        : { title: "Waiting for Finder", text: "The finder is reviewing your ownership explanation." };
    }
    if (r.verificationStatus === "VERIFIED") {
      return isReceived
        ? { title: "Action required (Finder)", text: "Ownership is verified. Accept this claim to coordinate handover." }
        : { title: "Waiting for Finder", text: "Ownership verified! Waiting for the finder to accept the claim." };
    }
  }
  if (r.status === "ACCEPTED") {
    if (!r.finderHandoverConfirmed && !r.claimantReceiptConfirmed) {
      return isReceived
        ? { title: "Action required (Handover)", text: "Schedule a campus meetup or show your Handover QR code to the claimant." }
        : { title: "Action required (Handover)", text: "Meet the finder on campus and scan their Handover QR code (or confirm receipt)." };
    }
    if (r.finderHandoverConfirmed && !r.claimantReceiptConfirmed) {
      return isReceived
        ? { title: "Waiting for Claimant", text: "You confirmed handover. Waiting for the claimant to confirm receipt." }
        : { title: "Action required (Claimant)", text: "Finder confirmed handover. Tap Scan Handover QR or Confirm receipt to finish." };
    }
    if (!r.finderHandoverConfirmed && r.claimantReceiptConfirmed) {
      return isReceived
        ? { title: "Action required (Finder)", text: "Claimant confirmed receipt. Confirm handover to complete the return (+25 pts)." }
        : { title: "Waiting for Finder", text: "You confirmed receipt. Waiting for the finder's final handover confirmation." };
    }
  }
  return { title: label(r.status), text: "" };
}

function buildClaimTimeline(r) {
  const rejected = r.status === "REJECTED";
  const verifiedDone = r.verificationStatus === "VERIFIED";
  const acceptedDone = r.status === "ACCEPTED" || r.status === "COMPLETED";
  const scheduledDone = Boolean(r.scheduledLocation && r.scheduledAt);
  const completedDone = r.status === "COMPLETED";

  const steps = [
    {
      title: "Request submitted",
      meta: dateTimeLabel(r.createdAt) || "Submitted",
      state: "done"
    },
    {
      title: r.verificationStatus === "FAILED" ? "Ownership verification failed" : "Ownership verification",
      meta: verifiedDone
        ? `Verified${r.verifiedAt ? " · " + dateTimeLabel(r.verifiedAt) : ""}`
        : r.verificationStatus === "FAILED" ? "Did not match" : "Pending finder review",
      state: verifiedDone ? "done" : (r.verificationStatus === "FAILED" ? "rejected" : "active")
    },
    {
      title: rejected ? "Request rejected" : "Finder accepted claim",
      meta: acceptedDone ? (r.acceptedAt ? dateTimeLabel(r.acceptedAt) : "Accepted") : (rejected ? "Closed" : "Awaiting acceptance"),
      state: acceptedDone ? "done" : (rejected ? "rejected" : (verifiedDone ? "active" : ""))
    },
    {
      title: "Handover coordination",
      meta: scheduledDone
        ? `${label(r.scheduledLocation)} · ${dateTimeLabel(r.scheduledAt)}`
        : (acceptedDone ? "Optional campus meetup time/place" : "Available after acceptance"),
      state: scheduledDone || completedDone ? "done" : (acceptedDone ? "active" : "")
    },
    {
      title: "Finder handover confirmation",
      meta: r.finderHandoverConfirmed ? `Confirmed${r.handoverConfirmedAt ? " · " + dateTimeLabel(r.handoverConfirmedAt) : ""}` : "Pending",
      state: r.finderHandoverConfirmed ? "done" : (acceptedDone ? "active" : "")
    },
    {
      title: "Claimant receipt confirmation",
      meta: r.claimantReceiptConfirmed ? `Confirmed${r.receiptConfirmedAt ? " · " + dateTimeLabel(r.receiptConfirmedAt) : ""}` : "Pending",
      state: r.claimantReceiptConfirmed ? "done" : (acceptedDone ? "active" : "")
    },
    {
      title: "Return completed",
      meta: completedDone ? `Completed · ${dateTimeLabel(r.completedAt)}` : "Waiting for both confirmations",
      state: completedDone ? "done" : ""
    }
  ];

  return `
    <div class="claim-timeline" aria-label="Claim progress timeline">
      ${steps.map((s, idx) => `
        <div class="timeline-step ${s.state}">
          <span class="timeline-dot">${s.state === "done" ? "✓" : s.state === "rejected" ? "✕" : (idx + 1)}</span>
          <div><strong>${escapeHtml(s.title)}</strong><small>${escapeHtml(s.meta)}</small></div>
        </div>
      `).join("")}
    </div>
  `;
}

async function loadRequests() {
  const root = $("#requests-list");
  root.innerHTML = skeletonRows(3);
  try {
    const list = await api(`/api/requests/${requestTab}`);
    requestsCache = list || [];
    if (!requestsCache.length) {
      root.innerHTML = '<div class="empty-state">No requests in this section yet.</div>';
      return;
    }
    root.innerHTML = requestsCache.map(r => {
      const isReceived = requestTab === "received";
      let actions = "";
      if (isReceived && r.status === "PENDING") {
        if (r.verificationStatus === "PENDING") {
          actions = `<button class="btn btn-primary verify-btn" data-id="${r.id}">Review & verify</button><button class="btn btn-secondary reject-btn" data-id="${r.id}">Reject</button>`;
        } else if (r.verificationStatus === "VERIFIED") {
          actions = `<button class="btn btn-primary accept-btn" data-id="${r.id}">Accept claim</button><button class="btn btn-secondary reject-btn" data-id="${r.id}">Reject</button>`;
        }
      }
      if (r.status === "ACCEPTED" && isReceived) {
        const parts = [`<button class="btn btn-primary qr-show-btn" data-id="${r.id}">Show Handover QR</button>`];
        if (!r.finderHandoverConfirmed) {
          parts.push(`<button class="btn btn-secondary handover-btn" data-id="${r.id}">Confirm handover</button>`);
        }
        actions = parts.join("");
      }
      if (r.status === "ACCEPTED" && !isReceived) {
        const parts = [`<button class="btn btn-primary qr-scan-btn" data-id="${r.id}">Scan Handover QR</button>`];
        if (!r.claimantReceiptConfirmed) {
          parts.push(`<button class="btn btn-secondary receipt-btn" data-id="${r.id}">Confirm receipt</button>`);
        }
        actions = parts.join("");
      }

      const itemLabel = r.foundItemTitle ? `${escapeHtml(r.foundItemTitle)} (${escapeHtml(r.foundNumber || "")})` : `Found item ${r.foundItemId}`;
      const lostLabel = r.lostReportTitle ? `${escapeHtml(r.lostReportTitle)} (${escapeHtml(r.lostComplaintNumber || "")})` : `Lost report ${r.lostReportId}`;
      const next = describeNextAction(r, isReceived);
      const meetupLine = r.scheduledLocation && r.scheduledAt
        ? `<p><strong>Scheduled meetup:</strong> ${label(r.scheduledLocation)} · ${dateTimeLabel(r.scheduledAt)}</p>`
        : "";

      return `<article class="list-card">
        <div>
          <h3>${itemLabel} · ${isReceived ? "Claim from " + escapeHtml(r.claimantName) : "Claim to " + escapeHtml(r.finderName)}</h3>
          <p><strong>Lost report:</strong> ${lostLabel}</p>
          <p><strong>Ownership details:</strong> ${escapeHtml(r.ownershipDetails || "")}</p>
          ${meetupLine}
          <div class="next-action-box"><strong>${escapeHtml(next.title)}</strong><span>${escapeHtml(next.text)}</span></div>
          <p>Verification: <strong>${label(r.verificationStatus || "PENDING")}</strong> · Handover: ${r.finderHandoverConfirmed ? "Confirmed" : "Pending"} · Receipt: ${r.claimantReceiptConfirmed ? "Confirmed" : "Pending"}</p>
          <span class="pill ${statusPillClass(r.status)}">${label(r.status)}</span>
        </div>
        <div class="list-actions">${actions}<button class="btn btn-secondary detail-btn" data-id="${r.id}">Timeline & Details</button></div>
      </article>`;
    }).join("");
  } catch (e) {
    toast(e.message, true);
  }
}

async function requestAction(id, action, body, triggerBtn = null) {
  if (triggerBtn?.disabled) return;
  try {
    setBusy(triggerBtn, true, "Updating…");
    const updated = await api(`/api/requests/${id}/${action}`, { method: "PUT", ...(body ? { body: JSON.stringify(body) } : {}) });
    if (updated?.status === "COMPLETED") {
      toast("Return completed! Contribution points awarded and active listings updated.");
    } else {
      toast("Request updated.");
    }
    await Promise.all([loadRequests(), refreshDashboard(), loadLost(), loadFound(), loadMatches()]);
  } catch (e) {
    toast(e.message, true);
  } finally {
    setBusy(triggerBtn, false);
  }
}

function stopQrCountdown() {
  if (qrCountdownTimer) {
    clearInterval(qrCountdownTimer);
    qrCountdownTimer = null;
  }
}

async function openQrShowModal(requestId) {
  activeQrRequestId = requestId;
  const dialog = $("#qr-show-dialog");
  const box = $("#qr-canvas-box");
  const countdownEl = $("#qr-countdown");
  const payloadEl = $("#qr-payload-text");
  showInlineError("#qr-show-error", "");
  stopQrCountdown();
  box.innerHTML = '<span class="muted">Generating…</span>';
  countdownEl.textContent = "Generating single-use QR code…";
  payloadEl.textContent = "";
  if (!dialog.open) dialog.showModal();

  try {
    const data = await api(`/api/requests/${encodeURIComponent(requestId)}/qr-token`, { method: "POST" });
    box.innerHTML = "";
    if (typeof window.QRCode === "function") {
      new window.QRCode(box, {
        text: data.qrPayload,
        width: 200,
        height: 200,
        colorDark: "#0b1220",
        colorLight: "#ffffff",
        correctLevel: window.QRCode.CorrectLevel.M
      });
    } else {
      box.innerHTML = '<span class="muted">QR renderer unavailable offline. Share the code below.</span>';
    }
    payloadEl.textContent = data.qrPayload;

    let remaining = Math.max(1, Number(data.ttlSeconds || 600));
    const renderTimer = () => {
      if (remaining <= 0) {
        stopQrCountdown();
        countdownEl.textContent = "QR code expired — tap Generate fresh QR code.";
        return;
      }
      const mins = String(Math.floor(remaining / 60)).padStart(2, "0");
      const secs = String(remaining % 60).padStart(2, "0");
      countdownEl.textContent = `Valid for ${mins}:${secs} (single use)`;
      remaining -= 1;
    };
    renderTimer();
    qrCountdownTimer = setInterval(renderTimer, 1000);
  } catch (err) {
    box.innerHTML = "";
    countdownEl.textContent = "";
    showInlineError("#qr-show-error", err.message);
    toast(err.message, true);
  }
}

async function stopQrScanner() {
  const scanner = qrScannerInstance;
  qrScannerInstance = null;
  if (!scanner) return;
  try {
    if (scanner.isScanning) {
      await scanner.stop();
    }
  } catch {
    // Ignore stop errors if stream already closed
  }
  try {
    await scanner.clear();
  } catch {
    // Ignore cleanup errors
  }
}

async function submitQrVerification(requestId, qrPayload) {
  if (qrScanSubmitting) return;
  const trimmed = (qrPayload || "").trim();
  if (!trimmed) {
    showInlineError("#qr-scan-error", "Please scan or enter a valid QR handover code.");
    return;
  }
  qrScanSubmitting = true;
  showInlineError("#qr-scan-error", "");
  const btn = $("#qr-manual-submit-btn");
  try {
    setBusy(btn, true, "Verifying handover…");
    await stopQrScanner();
    await api(`/api/requests/${encodeURIComponent(requestId)}/qr-verify`, {
      method: "POST",
      body: JSON.stringify({ requestId, qrPayload: trimmed })
    });
    $("#qr-scan-dialog").close();
    toast("Handover verified via QR! Return completed.");
    await Promise.all([loadRequests(), refreshDashboard(), loadLost(), loadFound(), loadMatches()]);
  } catch (err) {
    showInlineError("#qr-scan-error", err.message);
    toast(err.message, true);
  } finally {
    qrScanSubmitting = false;
    setBusy(btn, false);
  }
}

async function startQrCamera(requestId) {
  const statusEl = $("#qr-scan-status");
  const retryBtn = $("#qr-retry-camera-btn");
  showInlineError("#qr-scan-error", "");
  retryBtn.classList.add("hidden");
  await stopQrScanner();

  if (!window.isSecureContext && location.hostname !== "localhost" && location.hostname !== "127.0.0.1") {
    statusEl.textContent = "Camera scanning requires HTTPS on mobile browsers. Use the manual code input below or open via HTTPS.";
    return;
  }
  if (!navigator.mediaDevices?.getUserMedia) {
    statusEl.textContent = "Camera API is unavailable on this browser. Use the manual code input below.";
    return;
  }
  if (typeof window.Html5Qrcode !== "function") {
    statusEl.textContent = "QR camera scanner unavailable. Use the manual code input below.";
    return;
  }

  statusEl.textContent = "Requesting rear camera access…";
  const scanner = new window.Html5Qrcode("qr-reader");
  qrScannerInstance = scanner;

  const onDecode = decodedText => {
    submitQrVerification(requestId, decodedText);
  };

  try {
    await scanner.start(
      { facingMode: "environment" },
      { fps: 10, qrbox: { width: 220, height: 220 }, aspectRatio: 1.0 },
      onDecode,
      () => {}
    );
    statusEl.textContent = "Camera active — align the finder's QR code inside the frame.";
  } catch (err) {
    qrScannerInstance = null;
    try { await scanner.clear(); } catch {}
    const msg = String(err?.message || err || "");
    if (/NotAllowedError|Permission/i.test(msg)) {
      statusEl.textContent = "Camera permission was denied. Allow camera access in browser settings or paste the code below.";
    } else if (/NotFoundError|no camera/i.test(msg)) {
      statusEl.textContent = "No camera detected on this device. Paste the handover code below.";
    } else {
      statusEl.textContent = "Unable to start rear camera. You can retry or paste the handover code below.";
    }
    retryBtn.classList.remove("hidden");
  }
}

async function openQrScanModal(requestId) {
  activeQrRequestId = requestId;
  const dialog = $("#qr-scan-dialog");
  $("#qr-manual-form").reset();
  showInlineError("#qr-scan-error", "");
  if (!dialog.open) dialog.showModal();
  await startQrCamera(requestId);
}

function openVerifyModal(r) {
  const form = $("#verify-form");
  showInlineError("#verify-error", "");
  form.reset();
  form.elements.requestId.value = r.id;
  $("#verify-summary").innerHTML = `
    <strong>Claim from ${escapeHtml(r.claimantName)} for ${escapeHtml(r.foundItemTitle || r.foundItemId)}</strong>
    <p style="margin:6px 0 4px"><strong>Lost report:</strong> ${escapeHtml(r.lostReportTitle || r.lostReportId)} — ${escapeHtml(r.lostReportDescription || "")}</p>
    <p style="margin:0"><strong>Claimant's ownership explanation:</strong> ${escapeHtml(r.ownershipDetails || "")}</p>
  `;
  $("#verify-dialog").showModal();
}

async function openRequestDetailModal(id) {
  const dialog = $("#request-detail-dialog");
  const body = $("#request-detail-body");
  body.innerHTML = skeletonRows(3);
  dialog.showModal();

  try {
    const r = await api(`/api/requests/${id}`);
    const uid = currentUser()?.userId;
    const isReceived = r.finderId === uid;
    const next = describeNextAction(r, isReceived);
    $("#request-detail-title").textContent = r.foundItemTitle || "Claim Request";

    let contactHtml = "";
    if (r.status === "ACCEPTED") {
      try {
        const contact = await api(`/api/users/requests/${id}/contact`);
        contactHtml = `<div class="summary-box" style="margin-top:12px">
          <strong>Participant Contact Details</strong>
          <span>${escapeHtml(contact.name || "")} · Mobile: ${escapeHtml(contact.phoneNumber || "Not provided yet")}</span>
        </div>`;
      } catch {
        contactHtml = "";
      }
    }

    const scheduleSection = r.status === "ACCEPTED" ? `
      <div class="handover-schedule-box">
        <div class="form-title" style="margin-bottom:10px">
          <div>
            <strong>Handover Meetup Appointment</strong>
            <p class="muted" style="margin:0">Coordinate a safe public campus pickup point without sharing live GPS.</p>
          </div>
        </div>
        ${r.scheduledLocation && r.scheduledAt ? `
          <div class="summary-box" style="margin-bottom:12px">
            <strong>Current Meetup Plan</strong>
            <span>${label(r.scheduledLocation)} · ${dateTimeLabel(r.scheduledAt)}${r.scheduledByName ? ` (set by ${escapeHtml(r.scheduledByName)})` : ""}${r.scheduledNotes ? ` — ${escapeHtml(r.scheduledNotes)}` : ""}</span>
          </div>
        ` : ""}
        <form id="handover-schedule-form" class="form-grid" style="gap:10px">
          <label>Campus Location *
            <select name="location" required></select>
          </label>
          <label>Date & Time *
            <input name="scheduledAt" type="datetime-local" required>
          </label>
          <label class="full">Meetup notes (optional)
            <input name="notes" type="text" maxlength="250" placeholder="e.g. Near library entrance helpdesk" value="${escapeHtml(r.scheduledNotes || "")}">
          </label>
          <div class="full">
            <button type="submit" id="handover-schedule-submit" class="btn btn-secondary btn-wide">${r.scheduledAt ? "Update appointment" : "Save appointment"}</button>
          </div>
        </form>
      </div>
    ` : "";

    body.innerHTML = `
      <div id="request-detail-photo-slot"></div>
      <div class="next-action-box"><strong>${escapeHtml(next.title)}</strong><span>${escapeHtml(next.text)}</span></div>
      ${buildClaimTimeline(r)}
      <div class="detail-grid">
        <div class="detail-row"><strong>Claimant</strong><span>${escapeHtml(r.claimantName)}</span></div>
        <div class="detail-row"><strong>Finder</strong><span>${escapeHtml(r.finderName)}</span></div>
        <div class="detail-row"><strong>Found item</strong><span>${escapeHtml(r.foundNumber || "")} — ${escapeHtml(r.foundItemTitle || r.foundItemId)}</span></div>
        <div class="detail-row"><strong>Lost report</strong><span>${escapeHtml(r.lostComplaintNumber || "")} — ${escapeHtml(r.lostReportTitle || r.lostReportId)}</span></div>
      </div>
      <div class="summary-box" style="margin-top:12px">
        <strong>Claimant Ownership Explanation</strong>
        <span>${escapeHtml(r.ownershipDetails || "")}</span>
      </div>
      ${r.verificationRemarks ? `<div class="summary-box" style="margin-top:10px"><strong>Verification Remarks</strong><span>${escapeHtml(r.verificationRemarks)}</span></div>` : ""}
      ${contactHtml}
      ${scheduleSection}
    `;

    const scheduleForm = $("#handover-schedule-form");
    if (scheduleForm) {
      fillSelect(scheduleForm.elements.location, locations, "Choose campus meetup point");
      if (r.scheduledLocation) scheduleForm.elements.location.value = r.scheduledLocation;
      if (r.scheduledAt) scheduleForm.elements.scheduledAt.value = String(r.scheduledAt).slice(0, 16);

      scheduleForm.addEventListener("submit", async ev => {
        ev.preventDefault();
        const fd = new FormData(scheduleForm);
        const rawDt = fd.get("scheduledAt");
        const formattedDt = rawDt && rawDt.length === 16 ? `${rawDt}:00` : rawDt;
        const btn = $("#handover-schedule-submit");
        try {
          setBusy(btn, true, "Saving…");
          await api(`/api/requests/${encodeURIComponent(id)}/schedule-handover`, {
            method: "PUT",
            body: JSON.stringify({
              location: fd.get("location"),
              scheduledAt: formattedDt,
              notes: (fd.get("notes") || "").trim() || null
            })
          });
          toast("Handover meetup saved and participant notified.");
          await Promise.all([openRequestDetailModal(id), loadRequests()]);
        } catch (err) {
          toast(err.message, true);
        } finally {
          setBusy(btn, false);
        }
      });
    }

    if (r.foundItemImageId) {
      const url = await imageUrl(r.foundItemImageId);
      if (url) {
        objectUrls.push(url);
        $("#request-detail-photo-slot").innerHTML = `<img class="detail-photo" src="${url}" alt="Found item photo">`;
      }
    }
  } catch (e) {
    body.innerHTML = `<div class="empty-state">${escapeHtml(e.message)}</div>`;
  }
}

async function loadNotifications() {
  const root = $("#notifications-list");
  try {
    const list = await api("/api/notifications");
    const unreadCount = (list || []).filter(n => !n.read).length;
    updateBadges(unreadCount, undefined);

    root.innerHTML = list.length ? list.map(n => `
      <article class="notif-item ${n.read ? "" : "unread"}"
        data-notif-id="${n.id}"
        data-type="${escapeHtml(n.type || "")}"
        data-request-id="${escapeHtml(n.relatedRequestId || "")}"
        data-lost-id="${escapeHtml(n.relatedLostReportId || "")}"
        data-read="${n.read ? "1" : "0"}">
        <strong>${escapeHtml(n.title)}</strong>
        <span style="font-size:12px;color:var(--muted)">${escapeHtml(n.message)}</span>
        <div class="notif-item-foot">
          <small class="muted">${dateTimeLabel(n.createdAt)}</small>
          ${n.read ? '<span class="pill gray">Read</span>' : `<button class="btn btn-secondary mark-read-btn" data-id="${n.id}" style="padding:4px 8px;font-size:10px">Mark read</button>`}
        </div>
      </article>
    `).join("") : '<div class="empty-state">You’re all caught up. No notifications yet.</div>';
  } catch (e) {
    toast(e.message, true);
  }
}

async function handleNotificationClick(card) {
  const id = card.dataset.notifId;
  const type = card.dataset.type;
  const requestId = card.dataset.requestId;
  const lostId = card.dataset.lostId;

  if (card.dataset.read !== "1") {
    try {
      await api(`/api/notifications/${id}/read`, { method: "PUT" });
    } catch {
      // Ignore mark-read error during navigation
    }
  }

  closeTopDropdowns();

  if (type === "MATCH_FOUND") {
    navigate("matches");
    if (lostId) loadMatches(lostId);
    refreshDashboard();
    return;
  }

  if (requestId) {
    const receivedTypes = ["REQUEST_CREATED", "RECEIPT_CONFIRMED", "HANDOVER_SCHEDULED"];
    requestTab = receivedTypes.includes(type) ? "received" : "sent";
    $$("[data-request-tab]").forEach(x => x.classList.toggle("active", x.dataset.requestTab === requestTab));
    navigate("requests");
    await openRequestDetailModal(requestId);
    refreshDashboard();
  }
}

function renderPointsTransactions(container, transactions) {
  if (!transactions?.length) {
    container.innerHTML = '<div class="empty-state">No points earned yet. Report a found item (+5 pts) and complete its return (+25 pts) to earn contribution points.</div>';
    return;
  }
  container.innerHTML = transactions.map(tx => `
    <article class="list-card">
      <div>
        <h3>${escapeHtml(tx.description)}</h3>
        <small class="muted">${label(tx.actionType || "")} · Ref: ${escapeHtml(tx.referenceId || "")} · ${dateLabel(tx.createdAt)}</small>
      </div>
      <div class="list-actions">
        <span class="pill green">+${tx.points} pts</span>
      </div>
    </article>
  `).join("");
}

async function openPointsHistoryModal() {
  const dialog = $("#points-history-dialog");
  const body = $("#points-dialog-body");
  body.innerHTML = skeletonRows(2);
  dialog.showModal();
  try {
    const summary = await api("/api/points/me");
    body.innerHTML = `
      <div class="summary-box" style="margin-bottom:14px">
        <strong>Total Contribution Points: ${summary.totalPoints} pts</strong>
        <span>+${summary.foundItemPointsRule} pts per found item report · +${summary.returnFinderPointsRule} pts to the finder when the return is completed (0 pts for reporting or recovering a lost item).</span>
      </div>
      <div id="points-modal-list" class="stack-list"></div>
    `;
    renderPointsTransactions($("#points-modal-list"), summary.transactions || []);
  } catch (e) {
    body.innerHTML = `<div class="empty-state">${escapeHtml(e.message)}</div>`;
  }
}

async function loadProfile() {
  showInlineError("#profile-error", "");
  try {
    const [p, points] = await Promise.all([api("/api/users/me"), api("/api/points/me")]);
    const form = $("#profile-form");
    form.elements.name.value = p.name || "";
    form.elements.email.value = p.email || "";
    form.elements.phoneNumber.value = p.phoneNumber || "";
    form.elements.studentId.value = p.studentId || "";
    form.elements.department.value = p.department || "";
    form.elements.academicYear.value = p.academicYear || "";

    $("#department-options").innerHTML = (p.departmentOptions || [])
      .map(d => `<option value="${escapeHtml(d)}"></option>`).join("");
    $("#year-options").innerHTML = (p.academicYearOptions || [])
      .map(y => `<option value="${escapeHtml(y)}"></option>`).join("");

    $("#profile-name").textContent = p.name || "Student";
    $("#profile-email").textContent = p.email || "";
    $("#profile-created").textContent = p.createdAt ? `Member since ${dateLabel(p.createdAt)}` : "";
    $("#profile-points").textContent = points?.totalPoints ?? p.totalPoints ?? 0;
    $("#remove-avatar-btn").classList.toggle("hidden", !p.avatarImageId);

    renderPointsTransactions($("#profile-points-history"), points?.transactions || []);
    updateStoredUser(p);
    syncUserHeader();
  } catch (e) {
    toast(e.message, true);
  }
}

async function loadSettings() {
  showInlineError("#password-error", "");
  applyTheme();
  updateInstallCard();
  updateBrowserNotifUi();
  try {
    const p = await api("/api/users/me");
    updateStoredUser(p);
    const prefsForm = $("#preferences-form");
    prefsForm.elements.matchNotificationsEnabled.checked = p.matchNotificationsEnabled !== false;
    prefsForm.elements.requestNotificationsEnabled.checked = p.requestNotificationsEnabled !== false;
    $("#settings-account-email").textContent = p.email || "—";

    const passwordForm = $("#password-form");
    if (passwordForm) {
      const hasPassword = p.hasPassword !== false;
      $$("input,button[type=submit]", passwordForm).forEach(el => { el.disabled = !hasPassword; });
      if (!hasPassword) {
        showInlineError("#password-error", "This account uses Google Sign-In and has no local password.");
      }
    }
  } catch (e) {
    toast(e.message, true);
  }
}

// Show/hide password toggles & outside dropdown close
document.addEventListener("click", e => {
  const toggle = e.target.closest("[data-toggle-password]");
  if (toggle) {
    const input = toggle.previousElementSibling;
    if (!input) return;
    const show = input.type === "password";
    input.type = show ? "text" : "password";
    toggle.textContent = show ? "Hide" : "Show";
    toggle.setAttribute("aria-label", show ? "Hide password" : "Show password");
    return;
  }

  const clearPreview = e.target.closest(".clear-preview-btn");
  if (clearPreview) {
    const k = clearPreview.dataset.kind;
    const input = $(`#${k}-image-input`);
    if (input) input.value = "";
    updateImagePreview(k, input);
    return;
  }

  if (!e.target.closest(".dropdown-wrap")) {
    closeTopDropdowns();
  }
});

// Close dialog buttons
$$(".close-dialog").forEach(btn => btn.addEventListener("click", () => $("#" + btn.dataset.dialog)?.close()));

// Welcome-back & onboarding actions
$("#welcome-banner-dismiss-btn")?.addEventListener("click", () => {
  sessionStorage.setItem("traceback_welcome_seen", "1");
  $("#welcome-back-banner")?.classList.add("hidden");
});
$("#welcome-banner-review-btn")?.addEventListener("click", async () => {
  sessionStorage.setItem("traceback_welcome_seen", "1");
  $("#welcome-back-banner")?.classList.add("hidden");
  $("#notif-dropdown")?.classList.remove("hidden");
  $("#notif-bell-btn")?.setAttribute("aria-expanded", "true");
  await loadNotifications();
});
$("#dismiss-onboarding-btn")?.addEventListener("click", () => {
  const uid = currentUser()?.userId;
  if (uid) localStorage.setItem(`traceback_onboarding_dismissed_${uid}`, "1");
  $("#onboarding-card")?.classList.add("hidden");
});

// Top-right Bell & Profile Dropdowns
$("#notif-bell-btn").addEventListener("click", async e => {
  e.stopPropagation();
  const panel = $("#notif-dropdown");
  const opening = panel.classList.contains("hidden");
  closeTopDropdowns();
  if (opening) {
    panel.classList.remove("hidden");
    $("#notif-bell-btn").setAttribute("aria-expanded", "true");
    await loadNotifications();
  }
});

$("#profile-menu-btn").addEventListener("click", e => {
  e.stopPropagation();
  const panel = $("#profile-dropdown");
  const opening = panel.classList.contains("hidden");
  closeTopDropdowns();
  if (opening) {
    panel.classList.remove("hidden");
    $("#profile-menu-btn").setAttribute("aria-expanded", "true");
  }
});

$("#menu-profile-btn").addEventListener("click", () => navigate("profile"));
$("#menu-settings-btn").addEventListener("click", () => navigate("settings"));

// Auth interactions
$$("[data-auth-tab]").forEach(b => b.addEventListener("click", () => {
  const registerMode = b.dataset.authTab === "register";
  $$(".auth-tab").forEach(x => x.classList.toggle("active", x === b));
  $("#login-form").classList.toggle("hidden", registerMode);
  $("#register-form").classList.toggle("hidden", !registerMode);
  showInlineError("#login-error", "");
  showInlineError("#register-error", "");
}));

$("#login-form").addEventListener("submit", async e => {
  e.preventDefault();
  showInlineError("#login-error", "");
  const form = e.currentTarget;
  const btn = form.querySelector("button[type=submit]");
  const f = new FormData(form);
  try {
    setBusy(btn, true, "Signing in…");
    await login(f.get("identifier"), f.get("password"));
    form.reset();
    showApp();
    toast("Welcome back.");
  } catch (err) {
    showInlineError("#login-error", err.message);
    toast(err.message, true);
  } finally {
    setBusy(btn, false);
  }
});

$("#register-form").addEventListener("submit", async e => {
  e.preventDefault();
  showInlineError("#register-error", "");
  const form = e.currentTarget;
  const btn = form.querySelector("button[type=submit]");
  const f = new FormData(form);
  const password = f.get("password");
  const confirmPassword = f.get("confirmPassword");
  if (password !== confirmPassword) {
    showInlineError("#register-error", "Passwords do not match.");
    return;
  }
  try {
    setBusy(btn, true, "Creating account…");
    await register(f.get("name"), f.get("email"), f.get("phoneNumber"), password);
    form.reset();
    showApp();
    toast("Account created successfully.");
  } catch (err) {
    showInlineError("#register-error", err.message);
    toast(err.message, true);
  } finally {
    setBusy(btn, false);
  }
});

$("#logout-btn").addEventListener("click", () => {
  logout();
  showAuth();
  toast("You have signed out.");
});

// Navigation & Dashboard shortcuts
$$("[data-page]").forEach(b => b.addEventListener("click", () => navigate(b.dataset.page)));
$("#stat-points-card").addEventListener("click", openPointsHistoryModal);
$("#qa-lost").addEventListener("click", () => { navigate("lost"); $("#lost-form").classList.remove("hidden"); });
$("#qa-found").addEventListener("click", () => { navigate("found"); $("#found-form").classList.remove("hidden"); });

$("#menu-toggle").addEventListener("click", () => $("#sidebar").classList.toggle("open"));
$("#show-lost-form").addEventListener("click", () => $("#lost-form").classList.toggle("hidden"));
$("#show-found-form").addEventListener("click", () => $("#found-form").classList.toggle("hidden"));
$$("[data-close]").forEach(b => b.addEventListener("click", () => $("#" + b.dataset.close).classList.add("hidden")));

$("#lost-image-input")?.addEventListener("change", e => updateImagePreview("lost", e.currentTarget));
$("#found-image-input")?.addEventListener("change", e => updateImagePreview("found", e.currentTarget));

$("#lost-form").addEventListener("submit", e => { e.preventDefault(); submitItem("lost", e.currentTarget); });
$("#found-form").addEventListener("submit", e => { e.preventDefault(); submitItem("found", e.currentTarget); });

$$(".filter-toggle-btn").forEach(btn => btn.addEventListener("click", () => {
  $("#" + btn.dataset.advTarget)?.classList.toggle("hidden");
}));

["lost", "found"].forEach(k => {
  $(`#${k}-search`)?.addEventListener("input", () => filterItems(k));
  [`#${k}-category`, `#${k}-location-filter`, `#${k}-status-filter`, `#${k}-date-from`, `#${k}-date-to`, `#${k}-sort`]
    .forEach(sel => $(sel)?.addEventListener("change", () => filterItems(k)));
  $(`#${k}-clear-filters`)?.addEventListener("click", () => {
    $(`#${k}-search`).value = "";
    $(`#${k}-category`).value = "";
    $(`#${k}-location-filter`).value = "";
    $(`#${k}-status-filter`).value = "";
    $(`#${k}-date-from`).value = "";
    $(`#${k}-date-to`).value = "";
    $(`#${k}-sort`).value = "newest";
    filterItems(k);
  });
});

$("#refresh-matches-btn").addEventListener("click", () => loadMatches());
$("#matches-search").addEventListener("input", filterMatches);
$("#matches-report-filter").addEventListener("change", filterMatches);
$("#matches-confidence-filter")?.addEventListener("change", filterMatches);

$("#lost-list").addEventListener("click", e => {
  const matchBtn = e.target.closest(".matches-btn");
  if (matchBtn) {
    navigate("matches");
    loadMatches(matchBtn.dataset.id);
    return;
  }
  const detailBtn = e.target.closest(".item-detail-btn");
  if (detailBtn) {
    const item = lostItems.find(x => x.id === detailBtn.dataset.id);
    if (item) openItemDetailModal(item, "lost");
  }
});

$("#found-list").addEventListener("click", e => {
  const claimBtn = e.target.closest(".claim-btn");
  if (claimBtn) {
    const item = foundItems.find(x => x.id === claimBtn.dataset.id);
    if (item) openClaim(item);
    return;
  }
  const detailBtn = e.target.closest(".item-detail-btn");
  if (detailBtn) {
    const item = foundItems.find(x => x.id === detailBtn.dataset.id);
    if (item) openItemDetailModal(item, "found");
  }
});

$("#matches-list").addEventListener("click", e => {
  const detailBtn = e.target.closest(".match-detail-btn");
  if (detailBtn) {
    const match = matchesList.find(m => m.lostReportId === detailBtn.dataset.lost && m.foundItemId === detailBtn.dataset.found);
    if (match) openItemDetailModal(match, "found", match);
    return;
  }
  const claimBtn = e.target.closest(".match-claim-btn");
  if (claimBtn) {
    const match = matchesList.find(m => m.lostReportId === claimBtn.dataset.lost && m.foundItemId === claimBtn.dataset.found);
    if (match) openClaim({ id: match.foundItemId, title: match.title, foundNumber: match.foundNumber, category: match.category, location: match.location, foundDate: match.foundDate }, match.lostReportId);
  }
});

$("#claim-form").addEventListener("submit", async e => {
  e.preventDefault();
  showInlineError("#claim-error", "");
  const form = e.currentTarget;
  const f = new FormData(form);
  const lostReportId = f.get("lostReportId");
  const foundItemId = f.get("foundItemId");
  const ownershipDetails = (f.get("ownershipDetails") || "").trim();

  if (!lostReportId) {
    showInlineError("#claim-error", "Please select your lost report.");
    return;
  }
  if (ownershipDetails.length < 10) {
    showInlineError("#claim-error", "Please provide at least 10 characters explaining how you can identify the item.");
    return;
  }

  const btn = $("#claim-submit-btn");
  try {
    setBusy(btn, true, "Sending claim…");
    await api("/api/requests", {
      method: "POST",
      body: JSON.stringify({ lostReportId, foundItemId, ownershipDetails })
    });
    $("#claim-dialog").close();
    form.reset();
    toast("Claim request sent successfully.");
    await refreshDashboard();
    if ($("#page-matches").classList.contains("active")) await loadMatches();
    if ($("#page-requests").classList.contains("active")) await loadRequests();
  } catch (err) {
    showInlineError("#claim-error", err.message);
    toast(err.message, true);
  } finally {
    setBusy(btn, false);
  }
});

$$("[data-request-tab]").forEach(b => b.addEventListener("click", () => {
  requestTab = b.dataset.requestTab;
  $$("[data-request-tab]").forEach(x => x.classList.toggle("active", x === b));
  loadRequests();
}));

$("#requests-list").addEventListener("click", async e => {
  const b = e.target.closest("button");
  if (!b) return;
  const id = b.dataset.id;
  if (b.classList.contains("accept-btn")) requestAction(id, "accept", null, b);
  if (b.classList.contains("reject-btn")) {
    const ok = await confirmAction({
      kicker: "REJECT CLAIM",
      title: "Reject this claim request?",
      message: "The claimant will be notified and will not be able to claim this found item with this request.",
      confirmLabel: "Reject claim"
    });
    if (ok) requestAction(id, "reject", null, b);
  }
  if (b.classList.contains("handover-btn")) requestAction(id, "confirm-handover", null, b);
  if (b.classList.contains("receipt-btn")) requestAction(id, "confirm-receipt", null, b);
  if (b.classList.contains("qr-show-btn")) openQrShowModal(id);
  if (b.classList.contains("qr-scan-btn")) openQrScanModal(id);
  if (b.classList.contains("verify-btn")) {
    const req = requestsCache.find(r => r.id === id);
    if (req) openVerifyModal(req);
  }
  if (b.classList.contains("detail-btn")) {
    openRequestDetailModal(id);
  }
});

$("#verify-form").addEventListener("submit", async e => {
  e.preventDefault();
  showInlineError("#verify-error", "");
  const form = e.currentTarget;
  const f = new FormData(form);
  const decision = f.get("verified");
  if (decision !== "true" && decision !== "false") {
    showInlineError("#verify-error", "Please select a verification decision.");
    return;
  }
  const btn = $("#verify-submit-btn");
  try {
    setBusy(btn, true, "Saving…");
    await api(`/api/requests/${f.get("requestId")}/verify-ownership`, {
      method: "PUT",
      body: JSON.stringify({ verified: decision === "true", remarks: (f.get("remarks") || "").trim() })
    });
    $("#verify-dialog").close();
    toast("Ownership verification submitted.");
    await loadRequests();
    await refreshDashboard();
  } catch (err) {
    showInlineError("#verify-error", err.message);
    toast(err.message, true);
  } finally {
    setBusy(btn, false);
  }
});

// Notification click & Recent Activity click handlers
$("#notifications-list").addEventListener("click", async e => {
  e.stopPropagation();
  const markBtn = e.target.closest(".mark-read-btn");
  if (markBtn) {
    try {
      await api(`/api/notifications/${markBtn.dataset.id}/read`, { method: "PUT" });
      await loadNotifications();
      await refreshDashboard();
    } catch (err) {
      toast(err.message, true);
    }
    return;
  }
  const card = e.target.closest("[data-notif-id]");
  if (card) handleNotificationClick(card);
});

$("#recent-activity").addEventListener("click", e => {
  const card = e.target.closest("[data-notif-id]");
  if (card) handleNotificationClick(card);
});

$("#read-all-btn").addEventListener("click", async e => {
  e.stopPropagation();
  try {
    await api("/api/notifications/read-all", { method: "PUT" });
    toast("All notifications marked as read.");
    await loadNotifications();
    await refreshDashboard();
  } catch (err) {
    toast(err.message, true);
  }
});

$("#browser-notif-btn")?.addEventListener("click", async () => {
  if (!("Notification" in window)) return;
  const currentlyEnabled = localStorage.getItem(BROWSER_NOTIF_KEY) === "1" && Notification.permission === "granted";
  if (currentlyEnabled) {
    localStorage.removeItem(BROWSER_NOTIF_KEY);
    updateBrowserNotifUi();
    toast("Browser push alerts disabled.");
    return;
  }
  const perm = await Notification.requestPermission();
  if (perm === "granted") {
    localStorage.setItem(BROWSER_NOTIF_KEY, "1");
    toast("Browser push alerts enabled.");
  } else {
    localStorage.removeItem(BROWSER_NOTIF_KEY);
    toast("Browser notification permission was not granted.", true);
  }
  updateBrowserNotifUi();
});

// Profile updates & Avatar upload
$("#avatar-file-input").addEventListener("change", async e => {
  const input = e.currentTarget;
  const file = input.files?.[0];
  if (!file) return;
  if (file.size > MAX_UPLOAD_BYTES) {
    toast("Profile photo must be 5 MB or smaller.", true);
    input.value = "";
    return;
  }
  const form = new FormData();
  form.append("image", file);
  try {
    const updated = await api("/api/users/me/avatar", { method: "POST", body: form });
    updateStoredUser(updated);
    syncUserHeader();
    $("#remove-avatar-btn").classList.toggle("hidden", !updated.avatarImageId);
    toast("Profile picture updated.");
  } catch (err) {
    toast(err.message, true);
  } finally {
    input.value = "";
  }
});

$("#remove-avatar-btn").addEventListener("click", async () => {
  try {
    const updated = await api("/api/users/me/avatar", { method: "DELETE" });
    updateStoredUser(updated);
    syncUserHeader();
    $("#remove-avatar-btn").classList.add("hidden");
    toast("Profile picture removed.");
  } catch (err) {
    toast(err.message, true);
  }
});

$("#profile-form").addEventListener("submit", async e => {
  e.preventDefault();
  showInlineError("#profile-error", "");
  const form = e.currentTarget;
  const btn = form.querySelector("button[type=submit]");
  const f = new FormData(form);
  try {
    setBusy(btn, true, "Saving…");
    const updated = await api("/api/users/me", {
      method: "PUT",
      body: JSON.stringify({
        name: f.get("name").trim(),
        phoneNumber: (f.get("phoneNumber") || "").trim(),
        department: (f.get("department") || "").trim(),
        academicYear: (f.get("academicYear") || "").trim(),
        studentId: (f.get("studentId") || "").trim()
      })
    });
    updateStoredUser(updated);
    syncUserHeader();
    toast("Profile updated successfully.");
  } catch (err) {
    showInlineError("#profile-error", err.message);
    toast(err.message, true);
  } finally {
    setBusy(btn, false);
  }
});

// Settings: Change Password, Appearance, Notification Preferences, Delete Account
$("#password-form").addEventListener("submit", async e => {
  e.preventDefault();
  showInlineError("#password-error", "");
  const form = e.currentTarget;
  const btn = form.querySelector("button[type=submit]");
  const f = new FormData(form);
  const currentPassword = f.get("currentPassword");
  const newPassword = f.get("newPassword");
  const confirmPassword = f.get("confirmPassword");
  if (newPassword !== confirmPassword) {
    showInlineError("#password-error", "New password and confirmation do not match.");
    return;
  }
  try {
    setBusy(btn, true, "Updating…");
    await api("/api/users/me/password", {
      method: "PUT",
      body: JSON.stringify({ currentPassword, newPassword, confirmPassword })
    });
    form.reset();
    toast("Password updated successfully.");
  } catch (err) {
    showInlineError("#password-error", err.message);
    toast(err.message, true);
  } finally {
    setBusy(btn, false);
  }
});

$("#theme-selector").addEventListener("click", e => {
  const btn = e.target.closest("[data-theme-value]");
  if (!btn) return;
  setTheme(btn.dataset.themeValue);
  toast(`Theme set to ${btn.textContent}.`);
});

$("#preferences-form").addEventListener("submit", async e => {
  e.preventDefault();
  const form = e.currentTarget;
  const btn = form.querySelector("button[type=submit]");
  try {
    setBusy(btn, true, "Saving…");
    await api("/api/users/me/preferences", {
      method: "PUT",
      body: JSON.stringify({
        matchNotificationsEnabled: form.elements.matchNotificationsEnabled.checked,
        requestNotificationsEnabled: form.elements.requestNotificationsEnabled.checked
      })
    });
    toast("Notification preferences saved.");
  } catch (err) {
    toast(err.message, true);
  } finally {
    setBusy(btn, false);
  }
});

$("#open-delete-account-btn").addEventListener("click", () => {
  const form = $("#delete-account-form");
  form.reset();
  const user = currentUser() || {};
  const pwdLabel = form.elements.password?.closest("label");
  if (pwdLabel) {
    const labelText = user.hasPassword === false ? "Enter your account email to confirm" : "Enter your current password";
    pwdLabel.childNodes[0].textContent = labelText;
    form.elements.password.placeholder = user.hasPassword === false ? (user.email || "you@college.edu") : "Your password";
    form.elements.password.type = user.hasPassword === false ? "email" : "password";
  }
  showInlineError("#delete-account-error", "");
  $("#delete-account-dialog").showModal();
});

$("#delete-account-form").addEventListener("submit", async e => {
  e.preventDefault();
  showInlineError("#delete-account-error", "");
  const form = e.currentTarget;
  const f = new FormData(form);
  if ((f.get("confirmText") || "").trim() !== "DELETE") {
    showInlineError("#delete-account-error", 'Please type "DELETE" in all caps to confirm.');
    return;
  }
  const password = f.get("password");
  if (!password) {
    showInlineError("#delete-account-error", "Please enter your confirmation credential.");
    return;
  }
  const btn = $("#delete-account-submit-btn");
  try {
    setBusy(btn, true, "Deleting account…");
    await api("/api/users/me", {
      method: "DELETE",
      body: JSON.stringify({ password })
    });
    $("#delete-account-dialog").close();
    logout();
    showAuth();
    toast("Your account has been permanently deleted.");
  } catch (err) {
    showInlineError("#delete-account-error", err.message);
    toast(err.message, true);
  } finally {
    setBusy(btn, false);
  }
});

$("#qr-regenerate-btn").addEventListener("click", () => {
  if (activeQrRequestId) openQrShowModal(activeQrRequestId);
});
$("#qr-show-dialog").addEventListener("close", stopQrCountdown);
$("#qr-scan-dialog").addEventListener("close", () => { stopQrScanner(); });
$("#qr-retry-camera-btn").addEventListener("click", () => {
  if (activeQrRequestId) startQrCamera(activeQrRequestId);
});
$("#qr-manual-form").addEventListener("submit", e => {
  e.preventDefault();
  if (!activeQrRequestId) return;
  const code = new FormData(e.currentTarget).get("qrPayload");
  submitQrVerification(activeQrRequestId, code);
});
$("#install-app-btn").addEventListener("click", async () => {
  if (!deferredInstallPrompt) return;
  deferredInstallPrompt.prompt();
  await deferredInstallPrompt.userChoice;
  deferredInstallPrompt = null;
  updateInstallCard();
});

registerServiceWorker();
applyTheme();
setupSelects();
updateInstallCard();
updateBrowserNotifUi();
if (getToken()) showApp(); else showAuth();
dismissSplash();
window.addEventListener("beforeunload", () => {
  stopQrScanner();
  stopQrCountdown();
  objectUrls.forEach(URL.revokeObjectURL);
  Object.values(previewUrls).forEach(u => { if (u) URL.revokeObjectURL(u); });
});
