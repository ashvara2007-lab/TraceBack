import { api } from "./api.js";

export async function login(identifier, password) {
  const result = await api("/api/auth/login", {
    method: "POST",
    body: JSON.stringify({ identifier, password })
  });
  saveSession(result);
  return result;
}

export async function register(name, email, phoneNumber, password) {
  const result = await api("/api/auth/register", {
    method: "POST",
    body: JSON.stringify({ name, email, phoneNumber, password })
  });
  saveSession(result);
  return result;
}

export async function getAuthConfig() {
  return api("/api/auth/config");
}

export async function googleLogin(idToken) {
  const result = await api("/api/auth/google", {
    method: "POST",
    body: JSON.stringify({ idToken })
  });
  saveSession(result);
  return result;
}

function saveSession(result) {
  if (!result?.token) throw new Error("The backend response did not contain a JWT token.");
  localStorage.setItem("traceback_token", result.token);
  localStorage.setItem("traceback_user", JSON.stringify({
    userId: result.userId,
    name: result.name,
    email: result.email,
    phoneNumber: result.phoneNumber || null,
    avatarImageId: result.avatarImageId || null,
    totalPoints: result.totalPoints ?? 0
  }));
}

export function updateStoredUser(profile) {
  const existing = currentUser() || {};
  localStorage.setItem("traceback_user", JSON.stringify({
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

export function logout() {
  localStorage.removeItem("traceback_token");
  localStorage.removeItem("traceback_user");
  sessionStorage.removeItem("traceback_welcome_seen");
}

export function currentUser() {
  try { return JSON.parse(localStorage.getItem("traceback_user") || "null"); }
  catch { return null; }
}
