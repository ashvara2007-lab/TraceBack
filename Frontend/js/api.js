import { API_BASE_URL } from "./config.js";

const TOKEN_KEY = "traceback_token";
const USER_KEY = "traceback_user";

let unauthorizedHandler = null;
const pendingAbortCallbacks = new Set();

export class ApiError extends Error {
  constructor(message, status = 0, data = null) {
    super(message);
    this.name = "ApiError";
    this.status = status;
    this.data = data;
  }
}

export function getToken() {
  return localStorage.getItem(TOKEN_KEY);
}

export function getStoredUser() {
  try {
    return JSON.parse(localStorage.getItem(USER_KEY) || "null");
  } catch {
    return null;
  }
}

export function setSession(authResult) {
  if (!authResult?.token) {
    throw new ApiError("The backend response did not contain a JWT token.", 500);
  }
  localStorage.setItem(TOKEN_KEY, authResult.token);
  localStorage.setItem(USER_KEY, JSON.stringify({
    userId: authResult.userId,
    name: authResult.name,
    email: authResult.email,
    phoneNumber: authResult.phoneNumber || null,
    avatarImageId: authResult.avatarImageId || null,
    totalPoints: authResult.totalPoints ?? 0
  }));
}

export function rotateToken(newToken) {
  if (newToken && typeof newToken === "string") {
    localStorage.setItem(TOKEN_KEY, newToken);
  }
}

export function updateSessionUser(profile) {
  const existing = getStoredUser() || {};
  localStorage.setItem(USER_KEY, JSON.stringify({
    userId: profile.userId || existing.userId,
    name: profile.name || existing.name,
    email: profile.email || existing.email,
    phoneNumber: profile.phoneNumber ?? existing.phoneNumber ?? null,
    avatarImageId: profile.avatarImageId !== undefined ? profile.avatarImageId : (existing.avatarImageId ?? null),
    totalPoints: profile.totalPoints ?? existing.totalPoints ?? 0,
    authProvider: profile.authProvider ?? existing.authProvider ?? "LOCAL",
    hasPassword: profile.hasPassword !== undefined ? profile.hasPassword : (existing.hasPassword ?? true)
  }));
}

export function abortPendingRequests() {
  for (const abortFn of [...pendingAbortCallbacks]) {
    try { abortFn(); } catch {}
  }
  pendingAbortCallbacks.clear();
}

export function clearSession() {
  abortPendingRequests();
  localStorage.removeItem(TOKEN_KEY);
  localStorage.removeItem(USER_KEY);
  sessionStorage.removeItem("traceback_welcome_seen");
  sessionStorage.removeItem("traceback_phone_prompt_dismissed");
}

export function setUnauthorizedHandler(handler) {
  unauthorizedHandler = typeof handler === "function" ? handler : null;
}

function handleUnauthorized(status, path) {
  const isAuthEndpoint = String(path || "").startsWith("/api/auth/");
  if (status !== 401 || isAuthEndpoint) {
    return;
  }
  const hadToken = Boolean(getToken());
  clearSession();
  if (hadToken && unauthorizedHandler) {
    unauthorizedHandler();
  }
}

function extractErrorMessage(data, status) {
  const validationMessage = data?.validationErrors
    ? Object.values(data.validationErrors).join(" ")
    : null;
  return validationMessage || data?.message || data?.error || data?.detail ||
    (typeof data === "string" && data.trim() ? data : `Request failed (${status})`);
}

function parseResponseText(raw) {
  if (!raw) return null;
  try {
    return JSON.parse(raw);
  } catch {
    return raw;
  }
}

function buildRequestInit(path, options = {}, signal = null) {
  const headers = new Headers(options.headers || {});
  const isAuthEndpoint = path.startsWith("/api/auth/");
  const token = getToken();

  if (token && !isAuthEndpoint) {
    headers.set("Authorization", `Bearer ${token}`);
  }

  let body = options.body;
  if (options.json !== undefined && body === undefined) {
    body = JSON.stringify(options.json);
  }

  if (body instanceof FormData) {
    headers.delete("Content-Type");
  } else if (body !== undefined && body !== null && !headers.has("Content-Type")) {
    headers.set("Content-Type", "application/json");
  }

  const init = { ...options, headers };
  delete init.json;
  if (body !== undefined) {
    init.body = body;
  }
  if (signal && !init.signal) {
    init.signal = signal;
  }
  return init;
}

export async function apiRequest(path, options = {}) {
  const controller = new AbortController();
  const abortFn = () => controller.abort();
  pendingAbortCallbacks.add(abortFn);

  try {
    const response = await fetch(`${API_BASE_URL}${path}`, buildRequestInit(path, options, controller.signal));
    if (response.status === 204) return null;

    const raw = await response.text();
    const data = parseResponseText(raw);

    if (!response.ok) {
      handleUnauthorized(response.status, path);
      throw new ApiError(extractErrorMessage(data, response.status), response.status, data);
    }
    return data;
  } finally {
    pendingAbortCallbacks.delete(abortFn);
  }
}

export const api = apiRequest;

export const apiGet = (path, options = {}) => apiRequest(path, { ...options, method: "GET" });
export const apiPost = (path, json, options = {}) => apiRequest(path, { ...options, method: "POST", json });
export const apiPut = (path, json, options = {}) => apiRequest(path, { ...options, method: "PUT", json });
export const apiDelete = (path, json, options = {}) => apiRequest(path, { ...options, method: "DELETE", ...(json !== undefined ? { json } : {}) });

export function uploadMultipartWithProgress(path, formData, onProgress) {
  return new Promise((resolve, reject) => {
    const xhr = new XMLHttpRequest();
    const abortFn = () => xhr.abort();
    pendingAbortCallbacks.add(abortFn);

    xhr.open("POST", `${API_BASE_URL}${path}`);

    const token = getToken();
    if (token) {
      xhr.setRequestHeader("Authorization", `Bearer ${token}`);
    }

    xhr.upload.onprogress = evt => {
      if (evt.lengthComputable && typeof onProgress === "function") {
        onProgress(Math.min(99, Math.round((evt.loaded / evt.total) * 100)));
      }
    };

    xhr.onload = () => {
      pendingAbortCallbacks.delete(abortFn);
      const data = parseResponseText(xhr.responseText);

      if (xhr.status >= 200 && xhr.status < 300) {
        if (typeof onProgress === "function") onProgress(100);
        resolve(data);
        return;
      }

      handleUnauthorized(xhr.status, path);
      reject(new ApiError(extractErrorMessage(data, xhr.status), xhr.status, data));
    };

    xhr.onerror = () => {
      pendingAbortCallbacks.delete(abortFn);
      reject(new ApiError("Network error while uploading. Please check your connection and try again.", 0));
    };

    xhr.onabort = () => {
      pendingAbortCallbacks.delete(abortFn);
      reject(new ApiError("Upload cancelled.", 0));
    };

    xhr.send(formData);
  });
}

export async function imageUrl(imageId) {
  if (!imageId || !getToken()) return "";
  const path = `/api/images/${encodeURIComponent(imageId)}`;
  const controller = new AbortController();
  const abortFn = () => controller.abort();
  pendingAbortCallbacks.add(abortFn);

  try {
    const response = await fetch(`${API_BASE_URL}${path}`, buildRequestInit(path, { method: "GET" }, controller.signal));
    if (response.status === 401) {
      handleUnauthorized(response.status, path);
      return "";
    }
    if (!response.ok) return "";
    return URL.createObjectURL(await response.blob());
  } catch {
    return "";
  } finally {
    pendingAbortCallbacks.delete(abortFn);
  }
}

export function toLocalDateTime(dateString) {
  return `${dateString}T12:00:00`;
}
