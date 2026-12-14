import { API_BASE_URL } from "./config.js";

export function getToken() { return localStorage.getItem("traceback_token"); }

function clearStaleSession() {
  localStorage.removeItem("traceback_token");
  localStorage.removeItem("traceback_user");
}

function extractErrorMessage(data, status) {
  const validationMessage = data?.validationErrors
    ? Object.values(data.validationErrors).join(" ")
    : null;
  return validationMessage || data?.message || data?.error || data?.detail ||
    (typeof data === "string" && data.trim() ? data : `Request failed (${status})`);
}

export async function api(path, options = {}) {
  const headers = new Headers(options.headers || {});
  const token = getToken();
  const isAuthEndpoint = path.startsWith("/api/auth/");
  if (token && !isAuthEndpoint) headers.set("Authorization", `Bearer ${token}`);
  if (options.body && !(options.body instanceof FormData) && !headers.has("Content-Type")) {
    headers.set("Content-Type", "application/json");
  }
  const response = await fetch(`${API_BASE_URL}${path}`, { ...options, headers });
  if (response.status === 204) return null;
  const raw = await response.text();
  let data = null;
  try { data = raw ? JSON.parse(raw) : null; } catch { data = raw; }
  if (!response.ok) {
    if (response.status === 401 && !isAuthEndpoint && token) {
      clearStaleSession();
    }
    throw new Error(extractErrorMessage(data, response.status));
  }
  return data;
}

export function uploadMultipartWithProgress(path, formData, onProgress) {
  return new Promise((resolve, reject) => {
    const xhr = new XMLHttpRequest();
    xhr.open("POST", `${API_BASE_URL}${path}`);
    const token = getToken();
    if (token) xhr.setRequestHeader("Authorization", `Bearer ${token}`);

    xhr.upload.onprogress = evt => {
      if (evt.lengthComputable && typeof onProgress === "function") {
        onProgress(Math.min(99, Math.round((evt.loaded / evt.total) * 100)));
      }
    };

    xhr.onload = () => {
      let data = null;
      try { data = xhr.responseText ? JSON.parse(xhr.responseText) : null; }
      catch { data = xhr.responseText; }

      if (xhr.status >= 200 && xhr.status < 300) {
        if (typeof onProgress === "function") onProgress(100);
        resolve(data);
        return;
      }
      if (xhr.status === 401 && token) {
        clearStaleSession();
      }
      reject(new Error(extractErrorMessage(data, xhr.status)));
    };

    xhr.onerror = () => reject(new Error("Network error while uploading. Please check your connection and try again."));
    xhr.send(formData);
  });
}

export async function imageUrl(imageId) {
  if (!imageId) return "";
  const response = await fetch(`${API_BASE_URL}/api/images/${encodeURIComponent(imageId)}`, {
    headers: { Authorization: `Bearer ${getToken()}` }
  });
  if (!response.ok) return "";
  return URL.createObjectURL(await response.blob());
}

export function toLocalDateTime(dateString) {
  // Backend DTOs expect LocalDateTime strings such as 2026-12-09T10:30:00.
  return `${dateString}T12:00:00`;
}
