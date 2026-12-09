import { API_BASE_URL } from "./config.js";

export function getToken() { return localStorage.getItem("traceback_token"); }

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
      localStorage.removeItem("traceback_token");
      localStorage.removeItem("traceback_user");
    }
    const validationMessage = data?.validationErrors
      ? Object.values(data.validationErrors).join(" ")
      : null;
    const message = validationMessage || data?.message || data?.error || data?.detail ||
      (typeof data === "string" ? data : `Request failed (${response.status})`);
    throw new Error(message);
  }
  return data;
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