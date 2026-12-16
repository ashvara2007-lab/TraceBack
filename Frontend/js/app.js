import { api, uploadMultipartWithProgress, imageUrl, toLocalDateTime, getToken, setUnauthorizedHandler, abortPendingRequests, rotateToken } from "./api.js";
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

const categoryMeta = {
  ELECTRONICS: { label: "Electronics", icon: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><rect x="7" y="2" width="10" height="20" rx="2"/><path d="M12 18h.01"/></svg>' },
  BAGS: { label: "Bags & Luggage", icon: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M6 7V5a3 3 0 0 1 3-3h6a3 3 0 0 1 3 3v2"/><rect x="4" y="7" width="16" height="14" rx="3"/><path d="M4 13h16"/></svg>' },
  DOCUMENTS: { label: "ID & Documents", icon: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><rect x="3" y="5" width="18" height="14" rx="2"/><circle cx="9" cy="12" r="2.5"/><path d="M14 10h4M14 14h3"/></svg>' },
  CLOTHING: { label: "Clothing", icon: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="m15 4 5 3-2 4-2-1v10H8V10l-2 1-2-4 5-3a3 3 0 0 0 6 0Z"/></svg>' },
  ACCESSORIES: { label: "Accessories", icon: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><circle cx="12" cy="12" r="5"/><path d="M9 7V3h6v4M9 17v4h6v-4"/></svg>' },
  KEYS: { label: "Keys", icon: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><circle cx="7.5" cy="15.5" r="4.5"/><path d="m11 12 8-8M16 7l3 3M14 9l2 2"/></svg>' },
  BOOKS_AND_NOTES: { label: "Books & Notes", icon: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M4 19.5v-15A2.5 2.5 0 0 1 6.5 2H20v20H6.5a2.5 2.5 0 0 1 0-5H20"/></svg>' },
  WATER_BOTTLES: { label: "Water Bottles", icon: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M9 3h6v3l2 3v11a2 2 0 0 1-2 2H9a2 2 0 0 1-2-2V9l2-3V3Z"/><path d="M7 13h10"/></svg>' },
  SPORTS_EQUIPMENT: { label: "Sports & Fitness", icon: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><circle cx="12" cy="12" r="9"/><path d="M5.6 5.6c3.5 3.5 3.5 9.3 0 12.8M18.4 5.6c-3.5 3.5-3.5 9.3 0 12.8M3 12h18"/></svg>' },
  PERSONAL_ITEMS: { label: "Personal Items", icon: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M20.42 4.58a5.4 5.4 0 0 0-7.65 0l-.77.78-.77-.78a5.4 5.4 0 0 0-7.65 7.65l8.42 8.42 8.42-8.42a5.4 5.4 0 0 0 0-7.65Z"/></svg>' },
  OTHER: { label: "Other", icon: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><rect x="3" y="8" width="18" height="12" rx="2"/><path d="M8 8V6a4 4 0 0 1 8 0v2"/></svg>' },
  ID_CARDS: { label: "ID & Documents" },
  STATIONERY: { label: "Books & Notes" },
  WALLET_AND_PURSE: { label: "Accessories" },
  FOOTWEAR: { label: "Clothing" }
};

const locations = [
  "MAIN_BLOCK", "LIBRARY", "CANTEEN", "AUDITORIUM", "COMPUTER_LABS",
  "ELECTRONICS_LABS", "CLASSROOMS", "SEMINAR_HALLS", "SPORTS_GROUND",
  "PARKING_AREA", "HOSTEL", "ADMINISTRATIVE_OFFICE", "RESTROOMS",
  "COLLEGE_BUS", "OTHER_CAMPUS_AREAS"
];

const MAX_UPLOAD_BYTES = 5 * 1024 * 1024;
const BROWSER_NOTIF_KEY = "traceback_browser_notif";
const THEME_KEY = "traceback_theme";

let lostItems = [];
let foundItems = [];
let matchesList = [];
let requestsCache = [];
let notificationsCache = [];
let authorizedFoundItemIds = new Set();

const PAGE_SIZE = 12;
let browseLimits = { lost: PAGE_SIZE, found: PAGE_SIZE };
let browseTab = "all";
let reportKind = "lost";
let activityTab = "matches";
let requestTab = "sent";
let notifFilter = "all";
let postAuthDestination = null;

let objectUrls = [];
let previewUrls = { lost: null, found: null };
let deferredInstallPrompt = null;
let qrCountdownTimer = null;
let activeQrRequestId = null;
let qrScannerInstance = null;
let qrScanSubmitting = false;
let lastKnownUnreadCount = null;
let googleInitialized = false;
let pollTimer = null;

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
  const hint = $("#install-app-hint");
  if (!card || !hint) return;

  const isStandalone = window.matchMedia?.("(display-mode: standalone)").matches || window.navigator.standalone === true;
  if (isStandalone) {
    card.classList.add("hidden");
    return;
  }

  const isIos = /iphone|ipad|ipod/i.test(navigator.userAgent);
  if (deferredInstallPrompt) {
    card.classList.remove("hidden");
    card.dataset.installMode = "prompt";
    hint.textContent = "Tap to install TraceBack on your device";
  } else if (isIos) {
    card.classList.remove("hidden");
    card.dataset.installMode = "ios";
    hint.textContent = 'In Safari, tap Share then "Add to Home Screen"';
  } else {
    card.classList.add("hidden");
    delete card.dataset.installMode;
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

// Theme management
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
  if (!el) return;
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
  return categoryMeta[value]?.label || label(value);
}

function categoryIconSvg(value = "") {
  return categoryMeta[value]?.icon || categoryMeta.OTHER.icon;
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
  if (!select) return;
  select.innerHTML = `<option value="">${first}</option>` + categories.map(v => `<option value="${v}">${categoryLabel(v)}</option>`).join("");
}

function fillSelect(select, values, first = "Choose…") {
  if (!select) return;
  select.innerHTML = `<option value="">${first}</option>` + values.map(v => `<option value="${v}">${label(v)}</option>`).join("");
}

function setupSelects() {
  $$("#lost-form select[name=category],#found-form select[name=category],#lost-category,#found-category")
    .forEach(s => fillCategorySelect(s, (s.id && !s.name) ? "All categories" : "Choose category"));
  $$("#lost-form select[name=location],#found-form select[name=location],#lost-location-filter,#found-location-filter")
    .forEach(s => fillSelect(s, locations, s.id ? "All locations" : "Choose campus location"));
}

function renderCategoryCards(containerSelector) {
  const root = $(containerSelector);
  if (!root) return;
  root.innerHTML = categories.map(cat => `
    <button type="button" class="category-card" data-browse-category="${cat}">
      <span class="category-icon" aria-hidden="true">${categoryIconSvg(cat)}</span>
      <strong>${escapeHtml(categoryLabel(cat))}</strong>
    </button>
  `).join("");
}

function emptyStateHtml(title, subtitle = "", retryId = "") {
  return `
    <div class="empty-state">
      <svg viewBox="0 0 48 48" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
        <circle cx="22" cy="22" r="14"/>
        <path d="m32 32 10 10"/>
      </svg>
      <strong>${escapeHtml(title)}</strong>
      ${subtitle ? `<span>${escapeHtml(subtitle)}</span>` : ""}
      ${retryId ? `<div style="margin-top:14px"><button type="button" class="btn btn-secondary btn-sm" id="${retryId}">Try again</button></div>` : ""}
    </div>
  `;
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
    statusEl.textContent = "Blocked by browser settings. In-app notifications continue to work.";
    btn.disabled = true;
    btn.textContent = "Blocked";
    return;
  }
  btn.disabled = false;
  if (enabled) {
    statusEl.textContent = "Enabled — browser alerts will accompany in-app updates.";
    btn.textContent = "Disable";
  } else {
    statusEl.textContent = "Requires permission; in-app notifications always work independently.";
    btn.textContent = "Enable";
  }
}

function maybeSendBrowserAlert(unreadCount, recentNotif = null) {
  if (typeof unreadCount !== "number") return;
  const previous = lastKnownUnreadCount;
  lastKnownUnreadCount = unreadCount;
  if (previous === null || unreadCount <= previous) return;
  if (localStorage.getItem(BROWSER_NOTIF_KEY) !== "1") return;
  if (!("Notification" in window) || Notification.permission !== "granted") return;

  try {
    new Notification(recentNotif?.title || "New TraceBack Update", {
      body: recentNotif?.message || `You have ${unreadCount} unread notifications.`,
      icon: "./icons/icon-192.png"
    });
  } catch {
    // Ignore restricted contexts
  }
}

async function renderAvatarElements(initial, avatarImageId) {
  const slots = ["#top-avatar", "#profile-avatar"].map(s => $(s));
  slots.forEach(el => { if (el) el.textContent = initial; });
  if (!avatarImageId) return;
  const url = await imageUrl(avatarImageId);
  if (!url) return;
  objectUrls.push(url);
  slots.forEach(el => {
    if (el) el.innerHTML = `<img src="${url}" alt="Profile picture">`;
  });
}

function greetingForHour() {
  const h = new Date().getHours();
  if (h < 12) return "Good morning";
  if (h < 17) return "Good afternoon";
  return "Good evening";
}

function syncUserHeader() {
  const user = currentUser() || {};
  const name = user.name || "Student";
  const initial = name.trim().charAt(0).toUpperCase() || "U";
  const heading = $("#welcome-heading");
  if (heading) {
    heading.innerHTML = `${greetingForHour()}, <span id="welcome-name">${escapeHtml(name.split(" ")[0])}</span>.`;
  }
  $("#menu-user-name").textContent = name;
  $("#menu-user-email").textContent = user.email || "";
  $("#profile-name").textContent = name;
  $("#profile-email").textContent = user.email || "";
  renderAvatarElements(initial, user.avatarImageId);
}

function closeTopDropdowns() {
  $("#notif-dropdown")?.classList.add("hidden");
  $("#profile-dropdown")?.classList.add("hidden");
  $("#notif-bell-btn")?.setAttribute("aria-expanded", "false");
  $("#profile-menu-btn")?.setAttribute("aria-expanded", "false");
}

function switchAuthTab(mode = "login") {
  const registerMode = mode === "register";
  $$(".auth-tab").forEach(x => x.classList.toggle("active", x.dataset.authTab === (registerMode ? "register" : "login")));
  $("#login-form").classList.toggle("hidden", registerMode);
  $("#register-form").classList.toggle("hidden", !registerMode);
  showInlineError("#login-error", "");
  showInlineError("#register-error", "");
}

function revokeAllObjectUrls() {
  objectUrls.forEach(u => {
    try { URL.revokeObjectURL(u); } catch {}
  });
  objectUrls = [];
  Object.keys(previewUrls).forEach(k => {
    if (previewUrls[k]) {
      try { URL.revokeObjectURL(previewUrls[k]); } catch {}
      previewUrls[k] = null;
    }
  });
}

function showAuth(mode = "login", intent = null) {
  abortPendingRequests();
  $$("dialog[open]").forEach(d => d.close());
  closeTopDropdowns();
  stopQrScanner();
  stopQrCountdown();
  if (pollTimer) { clearInterval(pollTimer); pollTimer = null; }
  revokeAllObjectUrls();
  postAuthDestination = intent;
  $("#app-view").classList.add("hidden");
  $("#auth-view").classList.remove("hidden");
  switchAuthTab(mode);
  lostItems = [];
  foundItems = [];
  matchesList = [];
  requestsCache = [];
  notificationsCache = [];
  authorizedFoundItemIds = new Set();
  lastKnownUnreadCount = null;
  activeQrRequestId = null;
  ["#requests-list", "#matches-list", "#home-matches-grid", "#home-pending-requests-list", "#lost-list", "#found-list", "#notifications-list", "#recent-activity", "#qr-canvas-box", "#request-detail-body", "#item-detail-body"]
    .forEach(sel => { const el = $(sel); if (el) el.innerHTML = ""; });
  ["#profile-name", "#profile-email", "#profile-meta-line", "#settings-personal-preview", "#profile-points", "#settings-points-preview", "#menu-user-name", "#menu-user-email", "#qr-payload-text"]
    .forEach(sel => { const el = $(sel); if (el) el.textContent = ""; });
  $$(".avatar-slot").forEach(el => { el.textContent = ""; });
  ["#lost-form", "#found-form", "#profile-form", "#password-form", "#claim-form", "#verify-form"]
    .forEach(sel => { $(sel)?.reset(); });
  ["#lost-search", "#found-search", "#matches-search", "#home-search-input"]
    .forEach(sel => { const el = $(sel); if (el) el.value = ""; });
  $("#home-matches-section")?.classList.add("hidden");
  $("#home-pending-requests-section")?.classList.add("hidden");
  initGoogleSignIn();
}

function showApp() {
  $("#auth-view").classList.add("hidden");
  $("#app-view").classList.remove("hidden");
  requestTab = "sent";
  activityTab = "matches";
  browseTab = "all";
  notifFilter = "all";
  lastKnownUnreadCount = null;
  $$("[data-request-tab]").forEach(x => x.classList.toggle("active", x.dataset.requestTab === "sent"));
  $$("[data-activity-tab]").forEach(x => x.classList.toggle("active", x.dataset.activityTab === "matches"));
  $$("[data-browse-tab]").forEach(x => x.classList.toggle("active", x.dataset.browseTab === "all"));
  $$("[data-notif-filter]").forEach(x => x.classList.toggle("active", x.dataset.notifFilter === "all"));
  $("#activity-matches-panel")?.classList.remove("hidden");
  $("#activity-claims-panel")?.classList.add("hidden");
  $("#activity-stats-panel")?.classList.add("hidden");
  $("#lost-browse-panel")?.classList.remove("hidden");
  $("#found-browse-panel")?.classList.remove("hidden");
  syncUserHeader();
  renderCategoryCards("#home-categories-grid");

  if (!pollTimer) {
    pollTimer = setInterval(() => {
      if (getToken() && !document.hidden) refreshUnreadBadge();
    }, 60000);
  }

  if (postAuthDestination?.kind === "report") {
    const type = postAuthDestination.type || "lost";
    postAuthDestination = null;
    switchReportKind(type);
    navigate("report");
    return;
  }
  if (postAuthDestination?.kind === "search") {
    const q = postAuthDestination.q || "";
    const cat = postAuthDestination.cat || "";
    postAuthDestination = null;
    $("#lost-search").value = q;
    $("#found-search").value = q;
    $("#lost-category").value = cat;
    $("#found-category").value = cat;
    navigate("browse");
    return;
  }
  postAuthDestination = null;
  navigate("dashboard");
}

function navigate(page) {
  closeTopDropdowns();
  stopQrScanner();
  $$(".page").forEach(p => p.classList.toggle("active", p.id === `page-${page}`));
  $$(".nav-link, .bottom-nav-link").forEach(b => b.classList.toggle("active", b.dataset.page === page));
  window.scrollTo({ top: 0, behavior: "auto" });

  refreshUnreadBadge();
  if (page === "dashboard") refreshDashboard();
  if (page === "browse") loadBrowse(true);
  if (page === "report") switchReportKind(reportKind);
  if (page === "activity") loadActivitySection();
  if (page === "notifications") loadNotificationCentre();
  if (page === "profile") loadProfile();
}

function switchBrowseTab(tab = "all") {
  browseTab = tab;
  $$("[data-browse-tab]").forEach(b => b.classList.toggle("active", b.dataset.browseTab === tab));
  const showLost = tab === "all" || tab === "lost";
  const showFound = tab === "all" || tab === "found";
  $("#lost-browse-panel").classList.toggle("hidden", !showLost);
  $("#found-browse-panel").classList.toggle("hidden", !showFound);
}

function switchReportKind(kind = "lost") {
  reportKind = kind;
  $$("[data-report-kind]").forEach(b => b.classList.toggle("active", b.dataset.reportKind === kind));
  $("#lost-form").classList.toggle("hidden", kind !== "lost");
  $("#found-form").classList.toggle("hidden", kind !== "found");
}

function switchActivityTab(tab = "matches") {
  activityTab = tab;
  $$("[data-activity-tab]").forEach(b => b.classList.toggle("active", b.dataset.activityTab === tab));
  $("#activity-matches-panel").classList.toggle("hidden", tab !== "matches");
  $("#activity-claims-panel").classList.toggle("hidden", tab !== "claims");
  $("#activity-stats-panel").classList.toggle("hidden", tab !== "stats");
  loadActivitySection();
}

function loadActivitySection() {
  if (activityTab === "matches") loadMatches();
  if (activityTab === "claims") loadRequests();
  if (activityTab === "stats") loadActivityStats();
}

async function refreshUnreadBadge() {
  if (!getToken()) return;
  try {
    const res = await api("/api/notifications/unread/count");
    const count = res?.unreadCount ?? 0;
    updateBadges(count, undefined);
    maybeSendBrowserAlert(count);
  } catch {
    // Silent badge refresh failure
  }
}

function updateBadges(unreadCount, matchesCount) {
  if (typeof unreadCount === "number") {
    $("#notification-badge").textContent = unreadCount;
    $("#notification-badge").classList.toggle("hidden", unreadCount <= 0);
    const mobileNotif = $("#mobile-notif-badge");
    if (mobileNotif) {
      mobileNotif.textContent = unreadCount;
      mobileNotif.classList.toggle("hidden", unreadCount <= 0);
    }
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

async function hydrateImageInto(el, imageId) {
  if (!el || !imageId) return;
  const url = await imageUrl(imageId);
  if (url) {
    objectUrls.push(url);
    el.innerHTML = `<img src="${url}" alt="Item photograph" loading="lazy">`;
  }
}

function isImageAuthorizedForCard(item, kind) {
  const uid = currentUser()?.userId;
  if (!item?.imageId || !uid) return false;
  if (item.userId === uid) return true;
  if (kind === "found" && authorizedFoundItemIds.has(item.id)) return true;
  return false;
}

function updateOnboardingAndProfilePrompts(profile) {
  const profileBanner = $("#complete-profile-banner");
  if (profileBanner) {
    const needsPhone = profile?.hasPassword === false && !profile?.phoneNumber && sessionStorage.getItem("traceback_phone_prompt_dismissed") !== "1";
    profileBanner.classList.toggle("hidden", !needsPhone);
  }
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
  $("#welcome-banner-title").textContent = `You have ${unread} unread notification${unread === 1 ? "" : "s"}`;
  $("#welcome-banner-text").textContent = parts.length
    ? `Includes ${parts.join(" and ")}. Open the Notification Centre to take action.`
    : "Open the Notification Centre to check recent campus updates.";
  banner.classList.remove("hidden");
}

function matchCardHtml(m) {
  return `
    <article class="match-card" data-match-key="${m.lostReportId}:${m.foundItemId}">
      <div class="match-card-top">
        <div class="match-thumb" data-image-id="${m.imageId || ""}">
          ${categoryIconSvg(m.category)}
        </div>
        <div class="match-head-copy">
          <div class="match-meta-line">
            <span class="badge badge-neutral">${categoryLabel(m.category)}</span>
            <span class="badge badge-primary">${m.matchScore}% match</span>
          </div>
          <h3>${escapeHtml(m.title)}</h3>
          <div class="match-meta-line">
            <span>${label(m.location)}</span>
            <span>·</span>
            <span>${dateLabel(m.foundDate)}</span>
          </div>
        </div>
      </div>
      <p class="match-desc">${escapeHtml(m.description || "No description provided.")}</p>
      <div class="match-reason">${escapeHtml(m.matchExplanation || "Suggested match based on your lost report.")}</div>
      <div class="match-card-foot">
        <small class="muted" style="min-width:0;overflow:hidden;text-overflow:ellipsis;white-space:nowrap">For: ${escapeHtml(m.lostReportTitle || m.lostComplaintNumber || "Lost report")}</small>
        <div style="display:flex;gap:8px;flex-shrink:0;align-items:center">
          <button type="button" class="btn btn-secondary btn-sm match-detail-btn" data-lost="${m.lostReportId}" data-found="${m.foundItemId}">View Match</button>
          ${m.alreadyRequested
            ? '<span class="badge badge-neutral">Claim sent</span>'
            : `<button type="button" class="btn btn-primary btn-sm match-claim-btn" data-lost="${m.lostReportId}" data-found="${m.foundItemId}">Claim</button>`}
        </div>
      </div>
    </article>
  `;
}

function renderHomeRecommendedMatches(matches) {
  const section = $("#home-matches-section");
  const root = $("#home-matches-grid");
  if (!section || !root) return;
  if (!matches?.length) {
    section.classList.add("hidden");
    root.innerHTML = "";
    return;
  }
  section.classList.remove("hidden");
  root.innerHTML = matches.slice(0, 2).map(matchCardHtml).join("");

  for (const el of $$("[data-image-id]", root)) {
    const id = el.dataset.imageId;
    if (id) hydrateImageInto(el, id);
  }
}

function renderHomePendingRequests(sent = [], received = []) {
  const section = $("#home-pending-requests-section");
  const root = $("#home-pending-requests-list");
  if (!section || !root) return;

  const active = [
    ...(received || []).filter(r => r.status === "PENDING" || r.status === "ACCEPTED").map(r => ({ ...r, _isReceived: true })),
    ...(sent || []).filter(r => r.status === "PENDING" || r.status === "ACCEPTED").map(r => ({ ...r, _isReceived: false }))
  ]
    .sort((a, b) => new Date(b.updatedAt || b.createdAt || 0).getTime() - new Date(a.updatedAt || a.createdAt || 0).getTime())
    .slice(0, 3);

  if (!active.length) {
    section.classList.add("hidden");
    root.innerHTML = "";
    return;
  }

  section.classList.remove("hidden");
  root.innerHTML = active.map(r => {
    const next = describeNextAction(r, r._isReceived);
    return `
      <article class="list-card clickable home-pending-card" data-request-id="${r.id}" data-is-received="${r._isReceived ? "1" : "0"}">
        <div style="min-width:0;flex:1">
          <div style="display:flex;align-items:center;gap:8px;flex-wrap:wrap;margin-bottom:4px">
            <span class="badge ${statusBadgeClass(r.status)}">${label(r.status)}</span>
            <small class="muted">${r._isReceived ? "Received claim" : "Sent claim"}</small>
          </div>
          <h3>${escapeHtml(r.foundItemTitle || r.foundNumber || "Claim request")}</h3>
          <p class="muted" style="margin:4px 0 0;font-size:13px"><strong>${escapeHtml(next.title)}:</strong> ${escapeHtml(next.text)}</p>
        </div>
        <div class="list-actions">
          <button type="button" class="btn btn-secondary btn-sm home-request-open-btn" data-id="${r.id}" data-is-received="${r._isReceived ? "1" : "0"}">Open</button>
        </div>
      </article>
    `;
  }).join("");
}

async function refreshDashboard() {
  try {
    const [summary, matches, sent, received, profile] = await Promise.all([
      api("/api/dashboard/summary"),
      api("/api/matches"),
      api("/api/requests/sent"),
      api("/api/requests/received"),
      api("/api/users/me")
    ]);
    matchesList = matches || [];
    authorizedFoundItemIds = new Set([
      ...matchesList.map(m => m.foundItemId),
      ...(sent || []).filter(r => r.status === "ACCEPTED" || r.status === "COMPLETED").map(r => r.foundItemId)
    ]);

    updateStoredUser(profile);
    syncUserHeader();
    updateOnboardingAndProfilePrompts(profile);
    updateBadges(summary?.unreadNotifications ?? 0, matchesList.length);
    renderWelcomeBackBanner(summary);
    renderHomeRecommendedMatches(matchesList);
    renderHomePendingRequests(sent, received);
    maybeSendBrowserAlert(summary?.unreadNotifications ?? 0, summary?.recentActivity?.[0] || null);
  } catch (e) {
    if (!getToken()) {
      showAuth();
      return;
    }
    toast(e.message, true);
  }
}

async function loadActivityStats() {
  $("#recent-activity").innerHTML = skeletonRows(3);
  try {
    const summary = await api("/api/dashboard/summary");
    $("#stat-lost").textContent = summary?.activeLostReports ?? 0;
    $("#stat-found").textContent = summary?.activeFoundReports ?? 0;
    $("#stat-matches").textContent = summary?.potentialMatches ?? 0;
    $("#stat-pending").textContent = summary?.pendingRequests ?? 0;
    $("#stat-points").textContent = summary?.pointsEarned ?? 0;
    renderRecentActivity(summary?.recentActivity || []);
  } catch (e) {
    toast(e.message, true);
    $("#recent-activity").innerHTML = emptyStateHtml("Unable to load activity log");
  }
}

function renderRecentActivity(activities) {
  const root = $("#recent-activity");
  if (!activities.length) {
    root.innerHTML = emptyStateHtml("No recent activity yet", "Match alerts, claims, and returns will appear here.");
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
        <p class="muted" style="margin:4px 0 4px">${escapeHtml(n.message)}</p>
        <small class="muted">${dateTimeLabel(n.createdAt)}</small>
      </div>
      <div class="list-actions">
        <span class="badge ${n.read ? "badge-neutral" : "badge-success"}">${n.read ? "Viewed" : "New"}</span>
      </div>
    </article>
  `).join("");
}

function statusBadgeClass(status) {
  if (status === "AVAILABLE" || status === "OPEN" || status === "COMPLETED" || status === "ACCEPTED") return "badge-success";
  if (status === "CLAIMED" || status === "MATCHED" || status === "PENDING") return "badge-warning";
  if (status === "REJECTED") return "badge-danger";
  return "badge-neutral";
}

function cardMarkup(item, kind, withAction = true) {
  const number = kind === "lost" ? item.complaintNumber : item.foundNumber;
  const status = item.status || "OPEN";
  const uid = currentUser()?.userId;
  const isOwner = item.userId === uid;
  const canViewAuthImg = isImageAuthorizedForCard(item, kind);
  const kindBadgeCls = kind === "lost" ? "badge-danger" : "badge-primary";

  let actionButtons = "";
  if (withAction) {
    const detailsBtn = `<button type="button" class="btn btn-secondary btn-sm item-detail-btn" data-kind="${kind}" data-id="${item.id}">View details</button>`;
    if (kind === "found" && !isOwner && status === "AVAILABLE") {
      actionButtons = `${detailsBtn}<button type="button" class="btn btn-primary btn-sm claim-btn" data-id="${item.id}">Claim item</button>`;
    } else if (kind === "lost" && isOwner && status === "OPEN") {
      actionButtons = `${detailsBtn}<button type="button" class="btn btn-soft btn-sm matches-btn" data-id="${item.id}">View matches</button>`;
    } else {
      actionButtons = detailsBtn;
    }
  }

  return `<article class="item-card" data-item-id="${item.id || ""}">
    <div class="item-photo" data-image-id="${canViewAuthImg ? (item.imageId || "") : ""}">
      <span class="photo-corner-pill">${kind === "lost" ? "Lost" : "Found"}</span>
      <div class="photo-placeholder">
        ${categoryIconSvg(item.category)}
        <span>${canViewAuthImg ? "Loading photo…" : (kind === "found" ? "Photo protected until matched" : categoryLabel(item.category))}</span>
      </div>
    </div>
    <div class="item-body">
      <div class="item-meta">
        <span class="badge badge-neutral">${categoryLabel(item.category)}</span>
        <span class="badge ${statusBadgeClass(status)}">${label(status)}</span>
      </div>
      <h3>${escapeHtml(item.title)}</h3>
      <p>${escapeHtml(item.description || "No description provided.")}</p>
      ${item.brand ? `<small class="muted" style="display:block;margin-bottom:8px">Brand: ${escapeHtml(item.brand)}</small>` : ""}
      <div class="item-foot">
        <span>${label(item.location)}</span>
        <span>${dateLabel(kind === "lost" ? item.lostDate : item.foundDate)}</span>
      </div>
      ${withAction ? `<div class="item-actions">${actionButtons}</div>` : ""}
      <small class="mono muted" style="margin-top:8px;font-size:11px">${escapeHtml(number || "")}</small>
    </div>
  </article>`;
}

async function renderItems(selector, items, actions = true) {
  const root = $(selector);
  if (!root) return;
  if (!items?.length) {
    root.innerHTML = emptyStateHtml("No matching items found", "Try clearing filters or searching with different words.");
    return;
  }
  root.innerHTML = items.map(x => cardMarkup(x, x._kind || (x.complaintNumber ? "lost" : "found"), actions)).join("");
  for (const el of $$("[data-image-id]", root)) {
    const id = el.dataset.imageId;
    if (id) hydrateImageInto(el, id);
  }
}

function renderPaginatedBrowseList(kind) {
  const list = kind === "lost" ? lostItems : foundItems;
  const total = list.length;
  const limit = browseLimits[kind] || PAGE_SIZE;
  const visible = list.slice(0, limit).map(x => ({ ...x, _kind: kind }));

  const countEl = $(`#${kind}-count-label`);
  if (countEl) {
    countEl.textContent = total ? `Showing ${visible.length} of ${total}` : "0 items";
  }

  const pagEl = $(`#${kind}-pagination`);
  if (pagEl) {
    if (total > visible.length) {
      pagEl.classList.remove("hidden");
      pagEl.innerHTML = `
        <span class="muted" style="font-size:13px">Showing ${visible.length} of ${total} ${kind === "lost" ? "lost reports" : "found items"}</span>
        <button type="button" class="btn btn-secondary btn-sm" id="${kind}-load-more-btn">Show more (${Math.min(PAGE_SIZE, total - visible.length)} more)</button>
      `;
    } else {
      pagEl.classList.add("hidden");
      pagEl.innerHTML = "";
    }
  }

  return renderItems(`#${kind}-list`, visible);
}

async function loadBrowse(resetLimits = false) {
  if (resetLimits) browseLimits = { lost: PAGE_SIZE, found: PAGE_SIZE };
  await Promise.all([loadLost(resetLimits), loadFound(resetLimits)]);
}

function buildServerQueryParams(kind) {
  const params = new URLSearchParams();
  const q = ($(`#${kind}-search`)?.value || "").trim();
  const category = $(`#${kind}-category`)?.value || "";
  const location = $(`#${kind}-location-filter`)?.value || "";
  const status = $(`#${kind}-status-filter`)?.value || "";
  const fromDate = $(`#${kind}-date-from`)?.value || "";
  const toDate = $(`#${kind}-date-to`)?.value || "";
  const sort = $(`#${kind}-sort`)?.value || "newest";
  if (q) params.set("q", q);
  if (category) params.set("category", category);
  if (location) params.set("location", location);
  if (status) params.set("status", status);
  if (fromDate) params.set("fromDate", fromDate);
  if (toDate) params.set("toDate", toDate);
  if (sort) params.set("sort", sort);
  const qs = params.toString();
  return qs ? `?${qs}` : "";
}

async function loadLost(resetLimit = false) {
  if (resetLimit) browseLimits.lost = PAGE_SIZE;
  $("#lost-list").innerHTML = skeletonCards(3);
  $("#lost-pagination")?.classList.add("hidden");
  try {
    lostItems = (await api(`/api/lost-reports${buildServerQueryParams("lost")}`)) || [];
    await renderPaginatedBrowseList("lost");
  } catch (e) {
    toast(e.message, true);
    $("#lost-list").innerHTML = emptyStateHtml("Unable to load lost reports", "Please check your connection and try again.", "retry-lost-btn");
  }
}

async function loadFound(resetLimit = false) {
  if (resetLimit) browseLimits.found = PAGE_SIZE;
  $("#found-list").innerHTML = skeletonCards(3);
  $("#found-pagination")?.classList.add("hidden");
  try {
    const [found, matches] = await Promise.all([
      api(`/api/found-items${buildServerQueryParams("found")}`),
      api("/api/matches")
    ]);
    foundItems = found || [];
    matchesList = matches || [];
    matchesList.forEach(m => authorizedFoundItemIds.add(m.foundItemId));
    await renderPaginatedBrowseList("found");
  } catch (e) {
    toast(e.message, true);
    $("#found-list").innerHTML = emptyStateHtml("Unable to load found items", "Please check your connection and try again.", "retry-found-btn");
  }
}

function debounce(fn, delay = 260) {
  let timer;
  return (...args) => {
    clearTimeout(timer);
    timer = setTimeout(() => fn(...args), delay);
  };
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
    <button type="button" class="btn btn-secondary clear-preview-btn" data-kind="${kind}" style="min-height:36px;padding:6px 10px;font-size:12px">Remove</button>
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
  const titleVal = (fd.get("title") || "").trim();
  const descVal = (fd.get("description") || "").trim();
  const catVal = fd.get("category");
  const locVal = fd.get("location");
  const dateVal = fd.get("date");

  if (!titleVal || !catVal || !locVal || !dateVal || !descVal) {
    toast("Please fill in all required item fields.", true);
    return;
  }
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
    title: titleVal,
    description: descVal,
    brand: (fd.get("brand") || "").trim() || null,
    distinguishingFeatures: (fd.get("distinguishingFeatures") || "").trim() || null,
    category: catVal,
    location: locVal,
    [kind === "lost" ? "lostDate" : "foundDate"]: toLocalDateTime(dateVal)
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
    $(`#${kind}-desc-counter`).textContent = "0 / 800";
    updateImagePreview(kind, $(`#${kind}-image-input`));
    navigate("browse");
    switchBrowseTab(kind);
    await loadBrowse();
    await refreshUnreadBadge();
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
    case "HIGH": return { text: "High confidence", cls: "badge-success" };
    case "MEDIUM": return { text: "Medium confidence", cls: "badge-primary" };
    default: return { text: "Low confidence", cls: "badge-warning" };
  }
}

async function loadMatches(preselectReportId = null) {
  const root = $("#matches-list");
  root.innerHTML = skeletonRows(3);
  try {
    const [matches, myLost] = await Promise.all([api("/api/matches"), api("/api/lost-reports/my")]);
    matchesList = matches || [];
    matchesList.forEach(m => authorizedFoundItemIds.add(m.foundItemId));
    updateBadges(undefined, matchesList.length);

    const openReports = (myLost || []).filter(r => !r.archived && r.status === "OPEN");
    const select = $("#matches-report-filter");
    const currentSelection = preselectReportId ?? select.value;
    select.innerHTML = '<option value="">All reports</option>' +
      openReports.map(r => `<option value="${r.id}">${escapeHtml(r.complaintNumber)} — ${escapeHtml(r.title)}</option>`).join("");
    select.classList.toggle("hidden", openReports.length <= 1 && !preselectReportId);
    if (currentSelection && openReports.some(r => r.id === currentSelection)) {
      select.value = currentSelection;
    }

    filterMatches();
  } catch (e) {
    toast(e.message, true);
    root.innerHTML = emptyStateHtml(
      "Unable to load matches",
      e?.message || "Please check your network connection and try again.",
      "retry-matches-btn"
    );
  }
}

async function filterMatches() {
  const root = $("#matches-list");
  const term = ($("#matches-search")?.value || "").trim().toLowerCase();
  const reportId = $("#matches-report-filter")?.value || "";

  const filtered = matchesList.filter(m =>
    (!reportId || m.lostReportId === reportId) &&
    (!term || (`${m.title} ${m.description} ${m.brand || ""} ${m.distinguishingFeatures || ""} ${m.location} ${m.category} ${m.foundNumber} ${m.lostReportTitle || ""}`).toLowerCase().includes(term))
  );

  if (!filtered.length) {
    if (matchesList.length && (term || reportId)) {
      root.innerHTML = emptyStateHtml(
        "No matches fit your filter",
        "Try clearing your search or selecting all lost reports.",
        "clear-matches-search-btn"
      );
      const clearBtn = $("#clear-matches-search-btn");
      if (clearBtn) clearBtn.textContent = "Show all matches";
    } else {
      root.innerHTML = emptyStateHtml(
        "No potential matches found yet",
        "When a similar found item is reported on campus, TraceBack will alert you automatically."
      );
    }
    return;
  }

  root.innerHTML = filtered.map(matchCardHtml).join("");

  for (const el of $$("[data-image-id]", root)) {
    const id = el.dataset.imageId;
    if (id) hydrateImageInto(el, id);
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
  const relatedMatches = !matchInfo
    ? matchesList.filter(m => (isFound ? m.foundItemId === item.id : m.lostReportId === item.id))
    : [];

  $("#item-detail-body").innerHTML = `
    <div id="detail-modal-photo-slot"></div>
    <div class="detail-grid">
      <div class="detail-row"><strong>Reference</strong><span class="mono">${escapeHtml(number || item.id)}</span></div>
      <div class="detail-row"><strong>Category</strong><span>${categoryLabel(item.category)}</span></div>
      ${item.brand ? `<div class="detail-row"><strong>Brand</strong><span>${escapeHtml(item.brand)}</span></div>` : ""}
      <div class="detail-row"><strong>Campus location</strong><span>${label(item.location)}</span></div>
      <div class="detail-row"><strong>${isFound ? "Date found" : "Date lost"}</strong><span>${dateLabel(dateVal)}</span></div>
      ${item.status ? `<div class="detail-row"><strong>Status</strong><span>${label(item.status)}</span></div>` : ""}
      ${item.userName ? `<div class="detail-row"><strong>Posted by</strong><span>${escapeHtml(item.userName)} (contact protected)</span></div>` : ""}
      ${matchInfo ? `<div class="detail-row"><strong>Your lost report</strong><span>${escapeHtml(matchInfo.lostComplaintNumber || "")} — ${escapeHtml(matchInfo.lostReportTitle || "")}</span></div>` : ""}
    </div>
    <div class="summary-box" style="margin-top:12px">
      <strong>Description</strong>
      <span>${escapeHtml(item.description || "No description provided.")}</span>
    </div>
    ${item.distinguishingFeatures ? `<div class="summary-box" style="margin-top:10px"><strong>Distinguishing features</strong><span>${escapeHtml(item.distinguishingFeatures)}</span></div>` : ""}
    ${matchInfo?.matchExplanation ? `<div class="match-reason"><strong>Match breakdown:</strong> ${escapeHtml(matchInfo.matchExplanation)}</div>` : ""}
    ${relatedMatches.length ? `<div class="summary-box" style="margin-top:10px"><strong>Matching suggestions (${relatedMatches.length})</strong><span>${relatedMatches.map(m => `${escapeHtml(m.title)} (${m.matchScore}%)`).join(" · ")}</span></div>` : ""}
    ${matchInfo && !matchInfo.alreadyRequested ? `<button type="button" class="btn btn-primary btn-wide" id="detail-claim-now-btn" style="margin-top:12px">Claim this item</button>` : ""}
    ${!matchInfo && isFound && !isOwner && item.status === "AVAILABLE" ? `<button type="button" class="btn btn-primary btn-wide" id="detail-public-claim-btn" style="margin-top:12px">Claim this item</button>` : ""}
    ${canDelete ? `<button type="button" class="btn btn-danger btn-wide" id="detail-delete-item-btn" style="margin-top:12px">Delete ${isFound ? "found item" : "lost report"}</button>` : ""}
  `;

  if (canShowImg && item.imageId) {
    const url = await imageUrl(item.imageId);
    if (url) {
      objectUrls.push(url);
      $("#detail-modal-photo-slot").innerHTML = `<img class="detail-photo" src="${url}" alt="Item photograph">`;
    }
  }

  $("#detail-claim-now-btn")?.addEventListener("click", () => {
    dialog.close();
    openClaim({ id: matchInfo.foundItemId, title: matchInfo.title, foundNumber: matchInfo.foundNumber, category: matchInfo.category, location: matchInfo.location, foundDate: matchInfo.foundDate }, matchInfo.lostReportId);
  });

  $("#detail-public-claim-btn")?.addEventListener("click", () => {
    dialog.close();
    openClaim(item);
  });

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
        await Promise.all([loadBrowse(), refreshDashboard()]);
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
        ? { title: "Action required (You — Finder)", text: "Review the claimant's ownership explanation and verify or reject this claim." }
        : { title: "Waiting for Finder", text: "The finder is reviewing your ownership explanation." };
    }
    if (r.verificationStatus === "VERIFIED") {
      return isReceived
        ? { title: "Action required (You — Finder)", text: "Ownership is verified. Accept this claim to coordinate handover." }
        : { title: "Waiting for Finder", text: "Ownership verified! Waiting for the finder to accept the claim." };
    }
  }
  if (r.status === "ACCEPTED") {
    if (!r.finderHandoverConfirmed && !r.claimantReceiptConfirmed) {
      return isReceived
        ? { title: "Action required (You — Finder)", text: "Schedule a campus meetup or show your Handover QR code to the claimant." }
        : { title: "Action required (You — Claimant)", text: "Coordinate meetup and scan the finder's Handover QR code (or confirm receipt)." };
    }
    if (r.finderHandoverConfirmed && !r.claimantReceiptConfirmed) {
      return isReceived
        ? { title: "Waiting for Claimant", text: "You confirmed handover. Waiting for the claimant to confirm receipt." }
        : { title: "Action required (You — Claimant)", text: "Finder confirmed handover. Tap Scan Handover QR or Confirm receipt to complete." };
    }
    if (!r.finderHandoverConfirmed && r.claimantReceiptConfirmed) {
      return isReceived
        ? { title: "Action required (You — Finder)", text: "Claimant confirmed receipt. Confirm handover to complete the return (+25 pts)." }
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
    { title: "Request submitted", meta: dateTimeLabel(r.createdAt) || "Submitted", state: "done" },
    {
      title: r.verificationStatus === "FAILED" ? "Ownership verification failed" : "Ownership verification",
      meta: verifiedDone ? `Verified${r.verifiedAt ? " · " + dateTimeLabel(r.verifiedAt) : ""}` : r.verificationStatus === "FAILED" ? "Did not match" : "Pending finder review",
      state: verifiedDone ? "done" : (r.verificationStatus === "FAILED" ? "rejected" : "active")
    },
    {
      title: rejected ? "Request rejected" : "Finder decision",
      meta: acceptedDone ? (r.acceptedAt ? `Accepted · ${dateTimeLabel(r.acceptedAt)}` : "Accepted") : (rejected ? "Rejected" : "Awaiting acceptance"),
      state: acceptedDone ? "done" : (rejected ? "rejected" : (verifiedDone ? "active" : ""))
    },
    {
      title: "Handover coordination",
      meta: scheduledDone ? `${label(r.scheduledLocation)} · ${dateTimeLabel(r.scheduledAt)}` : (acceptedDone ? "Optional campus meetup time/place" : "Available after acceptance"),
      state: scheduledDone || completedDone ? "done" : (acceptedDone ? "active" : "")
    },
    {
      title: "Handover confirmation (Finder)",
      meta: r.finderHandoverConfirmed ? `Confirmed${r.handoverConfirmedAt ? " · " + dateTimeLabel(r.handoverConfirmedAt) : ""}` : "Pending",
      state: r.finderHandoverConfirmed ? "done" : (acceptedDone ? "active" : "")
    },
    {
      title: "Receipt confirmation (Claimant)",
      meta: r.claimantReceiptConfirmed ? `Confirmed${r.receiptConfirmedAt ? " · " + dateTimeLabel(r.receiptConfirmedAt) : ""}` : "Pending",
      state: r.claimantReceiptConfirmed ? "done" : (acceptedDone ? "active" : "")
    },
    {
      title: "Completed return",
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
      root.innerHTML = emptyStateHtml("No claim requests yet", requestTab === "sent" ? "Requests you submit for found items will appear here." : "Claims submitted by students for your found items will appear here.");
      return;
    }
    root.innerHTML = requestsCache.map(r => {
      const isReceived = requestTab === "received";
      let actions = "";
      if (isReceived && r.status === "PENDING") {
        if (r.verificationStatus === "PENDING") {
          actions = `<button type="button" class="btn btn-primary verify-btn" data-id="${r.id}">Review &amp; verify</button><button type="button" class="btn btn-secondary reject-btn" data-id="${r.id}">Reject</button>`;
        } else if (r.verificationStatus === "VERIFIED") {
          actions = `<button type="button" class="btn btn-primary accept-btn" data-id="${r.id}">Accept claim</button><button type="button" class="btn btn-secondary reject-btn" data-id="${r.id}">Reject</button>`;
        }
      }
      if (r.status === "ACCEPTED" && isReceived) {
        const parts = [`<button type="button" class="btn btn-primary qr-show-btn" data-id="${r.id}">Show Handover QR</button>`];
        if (!r.finderHandoverConfirmed) parts.push(`<button type="button" class="btn btn-secondary handover-btn" data-id="${r.id}">Confirm handover</button>`);
        actions = parts.join("");
      }
      if (r.status === "ACCEPTED" && !isReceived) {
        const parts = [`<button type="button" class="btn btn-primary qr-scan-btn" data-id="${r.id}">Scan Handover QR</button>`];
        if (!r.claimantReceiptConfirmed) parts.push(`<button type="button" class="btn btn-secondary receipt-btn" data-id="${r.id}">Confirm receipt</button>`);
        actions = parts.join("");
      }

      const itemLabel = r.foundItemTitle ? `${escapeHtml(r.foundItemTitle)} (${escapeHtml(r.foundNumber || "")})` : `Found item ${r.foundItemId}`;
      const lostLabel = r.lostReportTitle ? `${escapeHtml(r.lostReportTitle)} (${escapeHtml(r.lostComplaintNumber || "")})` : `Lost report ${r.lostReportId}`;
      const next = describeNextAction(r, isReceived);
      const meetupLine = r.scheduledLocation && r.scheduledAt
        ? `<p><strong>Scheduled meetup:</strong> ${label(r.scheduledLocation)} · ${dateTimeLabel(r.scheduledAt)}</p>`
        : "";

      return `<article class="list-card">
        <div style="min-width:0;flex:1">
          <h3>${itemLabel} · ${isReceived ? "Claim from " + escapeHtml(r.claimantName) : "Claim to " + escapeHtml(r.finderName)}</h3>
          <p><strong>Lost report:</strong> ${lostLabel}</p>
          <p><strong>Ownership details:</strong> ${escapeHtml(r.ownershipDetails || "")}</p>
          ${meetupLine}
          <div class="next-action-box"><strong>${escapeHtml(next.title)}</strong><span>${escapeHtml(next.text)}</span></div>
          <p style="font-size:12px">Verification: <strong>${label(r.verificationStatus || "PENDING")}</strong> · Handover: ${r.finderHandoverConfirmed ? "Confirmed" : "Pending"} · Receipt: ${r.claimantReceiptConfirmed ? "Confirmed" : "Pending"}</p>
          <span class="badge ${statusBadgeClass(r.status)}">${label(r.status)}</span>
        </div>
        <div class="list-actions">${actions}<button type="button" class="btn btn-secondary btn-sm detail-btn" data-id="${r.id}">Timeline &amp; Details</button></div>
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
      toast("Return completed! Contribution points awarded and active listings archived.");
    } else {
      toast("Request updated.");
    }
    await Promise.all([loadRequests(), refreshUnreadBadge(), loadMatches()]);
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
        colorDark: "#0B1220",
        colorLight: "#FFFFFF",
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
  if (scanner) {
    try {
      if (scanner.isScanning) await scanner.stop();
    } catch {}
    try {
      await scanner.clear();
    } catch {}
  }
  $$("#qr-reader video").forEach(video => {
    const stream = video.srcObject;
    if (stream && typeof stream.getTracks === "function") {
      stream.getTracks().forEach(track => {
        try { track.stop(); } catch {}
      });
    }
    video.srcObject = null;
  });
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
    await Promise.all([loadRequests(), refreshUnreadBadge(), loadMatches()]);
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

  try {
    await scanner.start(
      { facingMode: "environment" },
      { fps: 10, qrbox: { width: 220, height: 220 }, aspectRatio: 1.0 },
      decodedText => submitQrVerification(requestId, decodedText),
      () => {}
    );
    statusEl.textContent = "Camera active — align the finder's QR code inside the frame.";
  } catch (err) {
    await stopQrScanner();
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
            <p class="muted" style="margin:0;font-size:12px">Optional campus pickup time and location (no live GPS required).</p>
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
          <label>Date &amp; Time *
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
    body.innerHTML = emptyStateHtml("Unable to load request details", e.message);
  }
}

function notificationGroupFor(type = "") {
  if (type === "MATCH_FOUND") return "Match Alerts";
  if (type === "OWNERSHIP_VERIFIED" || type === "OWNERSHIP_VERIFICATION_FAILED") return "Ownership Verification";
  if (type === "HANDOVER_SCHEDULED" || type === "HANDOVER_CONFIRMED") return "Handover Updates";
  if (type === "RECEIPT_CONFIRMED" || type === "RETURN_COMPLETED") return "Return Confirmations";
  return "Claim Requests";
}

function notificationCardHtml(n, compact = false) {
  return `
    <article class="${compact ? "notif-item" : "list-card clickable"} ${n.read ? "" : (compact ? "unread" : "notif-unread")}"
      data-notif-id="${n.id}"
      data-type="${escapeHtml(n.type || "")}"
      data-request-id="${escapeHtml(n.relatedRequestId || "")}"
      data-lost-id="${escapeHtml(n.relatedLostReportId || "")}"
      data-read="${n.read ? "1" : "0"}">
      <div style="min-width:0;flex:1">
        <div style="display:flex;align-items:center;gap:8px;flex-wrap:wrap;margin-bottom:4px">
          <span class="badge ${n.read ? "badge-neutral" : "badge-primary"}">${escapeHtml(notificationGroupFor(n.type))}</span>
          <small class="muted">${dateTimeLabel(n.createdAt)}</small>
        </div>
        <strong style="display:block;margin-bottom:2px;font-size:13.5px">${escapeHtml(n.title)}</strong>
        <span style="font-size:13px;color:var(--text-secondary)">${escapeHtml(n.message)}</span>
      </div>
      <div class="${compact ? "notif-item-foot" : "list-actions"}">
        ${n.read ? '<span class="badge badge-neutral">Read</span>' : `<button type="button" class="btn btn-secondary btn-sm mark-read-btn" data-id="${n.id}">Mark read</button>`}
      </div>
    </article>
  `;
}

async function loadNotificationsDropdown() {
  const root = $("#notifications-dropdown-list");
  try {
    const list = await api("/api/notifications");
    notificationsCache = list || [];
    const unreadCount = notificationsCache.filter(n => !n.read).length;
    updateBadges(unreadCount, undefined);

    const preview = notificationsCache.slice(0, 6);
    root.innerHTML = preview.length
      ? preview.map(n => notificationCardHtml(n, true)).join("")
      : '<div class="empty-state" style="padding:20px">You’re all caught up.</div>';
  } catch (e) {
    toast(e.message, true);
  }
}

async function loadNotificationCentre() {
  const root = $("#notifications-list");
  root.innerHTML = skeletonRows(3);
  try {
    const list = await api("/api/notifications");
    notificationsCache = list || [];
    const unreadCount = notificationsCache.filter(n => !n.read).length;
    updateBadges(unreadCount, undefined);
    renderNotificationGroups();
  } catch (e) {
    toast(e.message, true);
    root.innerHTML = emptyStateHtml("Unable to load notifications", "Please check your connection and try again.", "retry-notifs-btn");
  }
}

function matchesNotificationFilter(n) {
  const group = notificationGroupFor(n.type);
  switch (notifFilter) {
    case "unread": return !n.read;
    case "read": return Boolean(n.read);
    case "matches": return group === "Match Alerts";
    case "claims": return group === "Claim Requests";
    case "verification": return group === "Ownership Verification";
    case "handover": return group === "Handover Updates";
    case "returns": return group === "Return Confirmations";
    default: return true;
  }
}

function renderNotificationGroups() {
  const root = $("#notifications-list");
  const filtered = notificationsCache.filter(matchesNotificationFilter);

  if (!filtered.length) {
    root.innerHTML = emptyStateHtml(
      notifFilter === "unread" ? "No unread notifications" : "No notifications in this view",
      "Alerts for matches, claim requests, ownership checks, and handovers will appear here."
    );
    return;
  }

  const order = ["Match Alerts", "Claim Requests", "Ownership Verification", "Handover Updates", "Return Confirmations"];
  const buckets = new Map(order.map(g => [g, []]));
  filtered.forEach(n => {
    const g = notificationGroupFor(n.type);
    buckets.get(g).push(n);
  });

  root.innerHTML = order
    .filter(g => buckets.get(g).length > 0)
    .map(g => `
      <section>
        <div class="notif-group-head">
          <h3>${escapeHtml(g)}</h3>
          <span class="badge badge-neutral">${buckets.get(g).length}</span>
        </div>
        <div class="stack-list">${buckets.get(g).map(n => notificationCardHtml(n, false)).join("")}</div>
      </section>
    `).join("");
}

async function handleNotificationClick(card) {
  const id = card.dataset.notifId;
  const type = card.dataset.type;
  const requestId = card.dataset.requestId;
  const lostId = card.dataset.lostId;

  if (card.dataset.read !== "1") {
    try {
      await api(`/api/notifications/${id}/read`, { method: "PUT" });
    } catch {}
  }

  closeTopDropdowns();
  await refreshUnreadBadge();

  if (type === "MATCH_FOUND") {
    switchActivityTab("matches");
    navigate("activity");
    if (lostId) await loadMatches(lostId);
    return;
  }

  if (requestId) {
    const receivedTypes = ["REQUEST_CREATED", "RECEIPT_CONFIRMED", "HANDOVER_SCHEDULED"];
    requestTab = receivedTypes.includes(type) ? "received" : "sent";
    $$("[data-request-tab]").forEach(x => x.classList.toggle("active", x.dataset.requestTab === requestTab));
    switchActivityTab("claims");
    navigate("activity");
    await openRequestDetailModal(requestId);
  }
}

function renderPointsTransactions(container, transactions) {
  if (!transactions?.length) {
    container.innerHTML = emptyStateHtml("No points earned yet", "Report a found item (+5 pts) and complete its return (+25 pts) to earn contribution points.");
    return;
  }
  container.innerHTML = transactions.map(tx => `
    <article class="list-card">
      <div>
        <h3>${escapeHtml(tx.description)}</h3>
        <small class="muted">${label(tx.actionType || "")} · Ref: ${escapeHtml(tx.referenceId || "")} · ${dateLabel(tx.createdAt)}</small>
      </div>
      <div class="list-actions">
        <span class="badge badge-success">+${tx.points} pts</span>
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
        <span>+${summary.foundItemPointsRule} pts per found item report · +${summary.returnFinderPointsRule} pts to the finder when the return is completed.</span>
      </div>
      <div id="points-modal-list" class="stack-list"></div>
    `;
    renderPointsTransactions($("#points-modal-list"), summary.transactions || []);
  } catch (e) {
    body.innerHTML = emptyStateHtml("Unable to load points history", e.message);
  }
}

async function loadProfile() {
  showInlineError("#profile-error", "");
  showInlineError("#password-error", "");
  applyTheme();
  updateInstallCard();
  updateBrowserNotifUi();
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
    const metaParts = [];
    if (p.department) metaParts.push(p.department);
    if (p.academicYear) metaParts.push(p.academicYear);
    if (!metaParts.length && p.createdAt) metaParts.push(`Member since ${dateLabel(p.createdAt)}`);
    const metaEl = $("#profile-meta-line");
    if (metaEl) metaEl.textContent = metaParts.join(" · ");

    const previewParts = [];
    if (p.phoneNumber) previewParts.push(p.phoneNumber);
    if (p.department) previewParts.push(p.department);
    const previewEl = $("#settings-personal-preview");
    if (previewEl) previewEl.textContent = previewParts.length ? previewParts.join(" · ") : "Add mobile number, department & year";

    const ptsVal = points?.totalPoints ?? p.totalPoints ?? 0;
    $("#profile-points").textContent = ptsVal;
    const ptsPreview = $("#settings-points-preview");
    if (ptsPreview) ptsPreview.textContent = `${ptsVal} pts · View transactions`;
    $("#remove-avatar-btn").classList.toggle("hidden", !p.avatarImageId);

    const prefsForm = $("#preferences-form");
    prefsForm.elements.matchNotificationsEnabled.checked = p.matchNotificationsEnabled !== false;
    prefsForm.elements.requestNotificationsEnabled.checked = p.requestNotificationsEnabled !== false;

    const isGoogleOnly = p.hasPassword === false;
    $("#google-security-note")?.classList.toggle("hidden", !isGoogleOnly);
    $("#open-change-password-btn")?.classList.toggle("hidden", isGoogleOnly);

    updateStoredUser(p);
    syncUserHeader();
  } catch (e) {
    toast(e.message, true);
  }
}

// ================= EVENT LISTENERS =================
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

  const quickSearch = e.target.closest("[data-quick-search]");
  if (quickSearch) {
    const q = quickSearch.dataset.quickSearch || "";
    $("#lost-search").value = q;
    $("#found-search").value = q;
    switchBrowseTab("all");
    navigate("browse");
    return;
  }

  if (e.target.id === "lost-load-more-btn") {
    browseLimits.lost += PAGE_SIZE;
    renderPaginatedBrowseList("lost");
    return;
  }
  if (e.target.id === "found-load-more-btn") {
    browseLimits.found += PAGE_SIZE;
    renderPaginatedBrowseList("found");
    return;
  }
  if (e.target.id === "retry-lost-btn") { loadLost(); return; }
  if (e.target.id === "retry-found-btn") { loadFound(); return; }
  if (e.target.id === "retry-notifs-btn") { loadNotificationCentre(); return; }
  if (e.target.id === "retry-matches-btn") { loadMatches(); return; }
  if (e.target.id === "clear-matches-search-btn") {
    $("#matches-search").value = "";
    $("#matches-report-filter").value = "";
    filterMatches();
    return;
  }

  const catBtn = e.target.closest("[data-browse-category]");
  if (catBtn) {
    const cat = catBtn.dataset.browseCategory;
    $("#lost-category").value = cat;
    $("#found-category").value = cat;
    switchBrowseTab("all");
    navigate("browse");
    return;
  }

  const openAuthBtn = e.target.closest(".open-auth-btn");
  if (openAuthBtn) {
    const intentType = openAuthBtn.dataset.intent;
    showAuth(openAuthBtn.dataset.authMode || "login", intentType ? { kind: "report", type: intentType } : null);
    return;
  }

  if (!e.target.closest(".dropdown-wrap")) {
    closeTopDropdowns();
  }
});

$$(".close-dialog").forEach(btn => btn.addEventListener("click", () => $("#" + btn.dataset.dialog)?.close()));
$$("dialog.modal").forEach(dlg => dlg.addEventListener("click", e => {
  if (e.target === dlg) dlg.close();
}));

// Auth interactions
$$("[data-auth-tab]").forEach(b => b.addEventListener("click", () => switchAuthTab(b.dataset.authTab)));

$("#login-form").addEventListener("submit", async e => {
  e.preventDefault();
  showInlineError("#login-error", "");
  const form = e.currentTarget;
  const btn = form.querySelector("button[type=submit]");
  const f = new FormData(form);
  const identifier = (f.get("identifier") || "").trim();
  const password = f.get("password") || "";
  if (!identifier || !password) {
    showInlineError("#login-error", "Please enter your email or mobile number and password.");
    return;
  }
  try {
    setBusy(btn, true, "Signing in…");
    await login(identifier, password);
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
  const name = (f.get("name") || "").trim();
  const email = (f.get("email") || "").trim();
  const phoneNumber = (f.get("phoneNumber") || "").trim();
  const password = f.get("password") || "";
  const confirmPassword = f.get("confirmPassword") || "";
  if (name.length < 2) {
    showInlineError("#register-error", "Please enter your full name (at least 2 characters).");
    return;
  }
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) {
    showInlineError("#register-error", "Please enter a valid email address.");
    return;
  }
  if (!/^\+?[1-9][0-9]{7,14}$/.test(phoneNumber)) {
    showInlineError("#register-error", "Please enter a valid mobile number (8–15 digits, optional leading +).");
    return;
  }
  if (password.length < 6) {
    showInlineError("#register-error", "Password must be at least 6 characters.");
    return;
  }
  if (password !== confirmPassword) {
    showInlineError("#register-error", "Passwords do not match.");
    return;
  }
  try {
    setBusy(btn, true, "Creating account…");
    await register(name, email, phoneNumber, password);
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

// Navigation & Header interactions
$$("[data-page]").forEach(b => b.addEventListener("click", e => {
  e.preventDefault();
  navigate(b.dataset.page);
}));

$("#header-search-btn")?.addEventListener("click", () => {
  navigate("browse");
  $("#lost-search")?.focus();
});

$("#home-search-form")?.addEventListener("submit", e => {
  e.preventDefault();
  const q = ($("#home-search-input")?.value || "").trim();
  $("#lost-search").value = q;
  $("#found-search").value = q;
  $("#lost-category").value = "";
  $("#found-category").value = "";
  switchBrowseTab("all");
  navigate("browse");
});

$("#open-guide-btn")?.addEventListener("click", () => {
  $("#guide-dialog")?.showModal();
});
$("#open-guide-sheet-btn")?.addEventListener("click", () => {
  $("#guide-dialog")?.showModal();
});
$("#open-edit-profile-btn")?.addEventListener("click", () => {
  showInlineError("#profile-error", "");
  $("#edit-profile-dialog")?.showModal();
});
$("#open-change-password-btn")?.addEventListener("click", () => {
  showInlineError("#password-error", "");
  $("#change-password-dialog")?.showModal();
});
$("#open-notif-prefs-btn")?.addEventListener("click", () => {
  updateBrowserNotifUi();
  $("#notif-prefs-dialog")?.showModal();
});
$("#open-privacy-sheet-btn")?.addEventListener("click", () => {
  $("#privacy-info-dialog")?.showModal();
});
$("#open-points-sheet-btn")?.addEventListener("click", openPointsHistoryModal);
$("#open-points-row-btn")?.addEventListener("click", openPointsHistoryModal);

$("#qa-lost").addEventListener("click", () => { switchReportKind("lost"); navigate("report"); });
$("#qa-found").addEventListener("click", () => { switchReportKind("found"); navigate("report"); });

$("#home-all-matches-btn")?.addEventListener("click", () => {
  switchActivityTab("matches");
  navigate("activity");
});
$("#home-all-claims-btn")?.addEventListener("click", () => {
  switchActivityTab("claims");
  navigate("activity");
});
$("#home-pending-requests-list")?.addEventListener("click", async e => {
  const card = e.target.closest("[data-request-id]");
  const btn = e.target.closest(".home-request-open-btn");
  const id = btn?.dataset?.id || card?.dataset?.requestId;
  const isReceived = (btn?.dataset?.isReceived || card?.dataset?.isReceived) === "1";
  if (!id) return;
  requestTab = isReceived ? "received" : "sent";
  $$("[data-request-tab]").forEach(x => x.classList.toggle("active", x.dataset.requestTab === requestTab));
  switchActivityTab("claims");
  navigate("activity");
  await openRequestDetailModal(id);
});
$("#menu-matches-btn")?.addEventListener("click", () => {
  switchActivityTab("matches");
  navigate("activity");
});
$("#complete-profile-go-btn")?.addEventListener("click", async () => {
  await navigate("profile");
  $("#edit-profile-dialog")?.showModal();
  $("#profile-form")?.elements?.phoneNumber?.focus();
});
$("#complete-profile-dismiss-btn")?.addEventListener("click", () => {
  sessionStorage.setItem("traceback_phone_prompt_dismissed", "1");
  $("#complete-profile-banner")?.classList.add("hidden");
});

$("#welcome-banner-dismiss-btn")?.addEventListener("click", () => {
  sessionStorage.setItem("traceback_welcome_seen", "1");
  $("#welcome-back-banner")?.classList.add("hidden");
});
$("#welcome-banner-review-btn")?.addEventListener("click", () => {
  sessionStorage.setItem("traceback_welcome_seen", "1");
  $("#welcome-back-banner")?.classList.add("hidden");
  navigate("notifications");
});

$("#notif-bell-btn").addEventListener("click", async e => {
  e.stopPropagation();
  const panel = $("#notif-dropdown");
  const opening = panel.classList.contains("hidden");
  closeTopDropdowns();
  if (opening) {
    panel.classList.remove("hidden");
    $("#notif-bell-btn").setAttribute("aria-expanded", "true");
    await loadNotificationsDropdown();
  }
});

$("#view-all-notifs-btn")?.addEventListener("click", () => navigate("notifications"));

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

// Browse filters & tabs
$$("[data-browse-tab]").forEach(b => b.addEventListener("click", () => switchBrowseTab(b.dataset.browseTab)));
$$("[data-report-kind]").forEach(b => b.addEventListener("click", () => switchReportKind(b.dataset.reportKind)));
$$("[data-activity-tab]").forEach(b => b.addEventListener("click", () => switchActivityTab(b.dataset.activityTab)));
$$("[data-activity-jump]").forEach(c => c.addEventListener("click", () => switchActivityTab(c.dataset.activityJump)));
$$(".filter-toggle-btn").forEach(btn => btn.addEventListener("click", () => {
  $("#" + btn.dataset.advTarget)?.classList.toggle("hidden");
}));

const debouncedLostSearch = debounce(() => loadLost(true));
const debouncedFoundSearch = debounce(() => loadFound(true));

$("#lost-search")?.addEventListener("input", debouncedLostSearch);
[`#lost-category`, `#lost-location-filter`, `#lost-status-filter`, `#lost-date-from`, `#lost-date-to`, `#lost-sort`]
  .forEach(sel => $(sel)?.addEventListener("change", () => loadLost(true)));
$("#lost-clear-filters")?.addEventListener("click", () => {
  ["#lost-search", "#lost-category", "#lost-location-filter", "#lost-status-filter", "#lost-date-from", "#lost-date-to"].forEach(s => { $(s).value = ""; });
  $("#lost-sort").value = "newest";
  loadLost(true);
});

$("#found-search")?.addEventListener("input", debouncedFoundSearch);
[`#found-category`, `#found-location-filter`, `#found-status-filter`, `#found-date-from`, `#found-date-to`, `#found-sort`]
  .forEach(sel => $(sel)?.addEventListener("change", () => loadFound(true)));
$("#found-clear-filters")?.addEventListener("click", () => {
  ["#found-search", "#found-category", "#found-location-filter", "#found-status-filter", "#found-date-from", "#found-date-to"].forEach(s => { $(s).value = ""; });
  $("#found-sort").value = "newest";
  loadFound(true);
});

document.addEventListener("keydown", e => {
  if (e.key === "Escape") closeTopDropdowns();
});

// Report forms, char counters, dropzones
["lost", "found"].forEach(k => {
  const form = $(`#${k}-form`);
  const input = $(`#${k}-image-input`);
  const dz = $(`#${k}-dropzone`);
  const ta = form?.querySelector('textarea[name="description"]');
  const counter = $(`#${k}-desc-counter`);

  ta?.addEventListener("input", () => {
    if (counter) counter.textContent = `${ta.value.length} / 800`;
  });

  input?.addEventListener("change", () => updateImagePreview(k, input));

  dz?.addEventListener("dragover", e => { e.preventDefault(); dz.classList.add("drag-over"); });
  dz?.addEventListener("dragleave", () => dz.classList.remove("drag-over"));
  dz?.addEventListener("drop", e => {
    e.preventDefault();
    dz.classList.remove("drag-over");
    const file = e.dataTransfer?.files?.[0];
    if (file && input) {
      const dt = new DataTransfer();
      dt.items.add(file);
      input.files = dt.files;
      updateImagePreview(k, input);
    }
  });

  form?.addEventListener("submit", e => { e.preventDefault(); submitItem(k, form); });
});

// Item lists click delegation
$("#lost-list").addEventListener("click", e => {
  const matchBtn = e.target.closest(".matches-btn");
  if (matchBtn) {
    switchActivityTab("matches");
    navigate("activity");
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

// Matches & Claims handlers
$("#refresh-matches-btn").addEventListener("click", () => loadMatches());
$("#matches-search").addEventListener("input", filterMatches);
$("#matches-report-filter").addEventListener("change", filterMatches);

const handleMatchGridClick = e => {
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
};

$("#matches-list").addEventListener("click", handleMatchGridClick);
$("#home-matches-grid")?.addEventListener("click", handleMatchGridClick);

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
    await refreshUnreadBadge();
    if (activityTab === "matches") await loadMatches();
    if (activityTab === "claims") await loadRequests();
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
    await Promise.all([loadRequests(), refreshUnreadBadge()]);
  } catch (err) {
    showInlineError("#verify-error", err.message);
    toast(err.message, true);
  } finally {
    setBusy(btn, false);
  }
});

$("#stat-points-card")?.addEventListener("click", openPointsHistoryModal);

// Notifications dropdown & Notification Centre handlers
async function onNotificationContainerClick(e) {
  e.stopPropagation();
  const markBtn = e.target.closest(".mark-read-btn");
  if (markBtn) {
    try {
      await api(`/api/notifications/${markBtn.dataset.id}/read`, { method: "PUT" });
      await Promise.all([refreshUnreadBadge(), loadNotificationsDropdown(), loadNotificationCentre()]);
    } catch (err) {
      toast(err.message, true);
    }
    return;
  }
  const card = e.target.closest("[data-notif-id]");
  if (card) handleNotificationClick(card);
}

$("#notifications-dropdown-list")?.addEventListener("click", onNotificationContainerClick);
$("#notifications-list")?.addEventListener("click", onNotificationContainerClick);
$("#recent-activity")?.addEventListener("click", onNotificationContainerClick);

$$("[data-notif-filter]").forEach(btn => btn.addEventListener("click", () => {
  notifFilter = btn.dataset.notifFilter;
  $$("[data-notif-filter]").forEach(b => b.classList.toggle("active", b === btn));
  renderNotificationGroups();
}));

async function handleMarkAllRead(e) {
  e.stopPropagation();
  try {
    await api("/api/notifications/read-all", { method: "PUT" });
    toast("All notifications marked as read.");
    await Promise.all([refreshUnreadBadge(), loadNotificationsDropdown(), loadNotificationCentre()]);
  } catch (err) {
    toast(err.message, true);
  }
}

$("#read-all-btn")?.addEventListener("click", handleMarkAllRead);
$("#notif-center-read-all-btn")?.addEventListener("click", handleMarkAllRead);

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

// Profile updates & Settings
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
    $("#profile-name").textContent = updated.name || "Student";
    const metaParts = [];
    if (updated.department) metaParts.push(updated.department);
    if (updated.academicYear) metaParts.push(updated.academicYear);
    if (!metaParts.length && updated.createdAt) metaParts.push(`Member since ${dateLabel(updated.createdAt)}`);
    if ($("#profile-meta-line")) $("#profile-meta-line").textContent = metaParts.join(" · ");
    const previewParts = [];
    if (updated.phoneNumber) previewParts.push(updated.phoneNumber);
    if (updated.department) previewParts.push(updated.department);
    if ($("#settings-personal-preview")) {
      $("#settings-personal-preview").textContent = previewParts.length ? previewParts.join(" · ") : "Add mobile number, department & year";
    }
    $("#edit-profile-dialog")?.close();
    toast("Profile updated successfully.");
  } catch (err) {
    showInlineError("#profile-error", err.message);
    toast(err.message, true);
  } finally {
    setBusy(btn, false);
  }
});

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
    const res = await api("/api/users/me/password", {
      method: "PUT",
      body: JSON.stringify({ currentPassword, newPassword, confirmPassword })
    });
    if (res?.token) rotateToken(res.token);
    form.reset();
    $("#change-password-dialog")?.close();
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
    $("#notif-prefs-dialog")?.close();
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

// QR dialog handlers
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
$("#install-app-card")?.addEventListener("click", async () => {
  if (!deferredInstallPrompt) {
    if ($("#install-app-card")?.dataset.installMode === "ios") {
      toast('In Safari, tap Share and choose "Add to Home Screen".');
    }
    return;
  }
  deferredInstallPrompt.prompt();
  await deferredInstallPrompt.userChoice;
  deferredInstallPrompt = null;
  updateInstallCard();
});

// Initialize
setUnauthorizedHandler(() => {
  if (!$("#auth-view")?.classList.contains("hidden")) return;
  showAuth();
  toast("Your session has expired. Please sign in again.", true);
});
registerServiceWorker();
applyTheme();
setupSelects();
updateInstallCard();
updateBrowserNotifUi();
if (getToken()) showApp(); else showAuth();
dismissSplash();

document.addEventListener("visibilitychange", () => {
  if (document.hidden) {
    stopQrScanner();
  }
});

window.addEventListener("beforeunload", () => {
  abortPendingRequests();
  stopQrScanner();
  stopQrCountdown();
  if (pollTimer) clearInterval(pollTimer);
  revokeAllObjectUrls();
});
