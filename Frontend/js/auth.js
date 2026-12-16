import { api, setSession, updateSessionUser, clearSession, getStoredUser } from "./api.js";

export async function login(identifier, password) {
  const result = await api("/api/auth/login", {
    method: "POST",
    json: { identifier, password }
  });
  setSession(result);
  return result;
}

export async function register(name, email, phoneNumber, password) {
  const result = await api("/api/auth/register", {
    method: "POST",
    json: { name, email, phoneNumber, password }
  });
  setSession(result);
  return result;
}

export async function getAuthConfig() {
  return api("/api/auth/config");
}

export async function googleLogin(idToken) {
  const result = await api("/api/auth/google", {
    method: "POST",
    json: { idToken }
  });
  setSession(result);
  return result;
}

export function updateStoredUser(profile) {
  updateSessionUser(profile);
}

export function logout() {
  clearSession();
}

export function currentUser() {
  return getStoredUser();
}
