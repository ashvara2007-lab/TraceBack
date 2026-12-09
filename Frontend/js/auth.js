import { api } from "./api.js";

export async function login(email, password) {
  const result = await api("/api/auth/login", { method: "POST", body: JSON.stringify({ email, password }) });
  saveSession(result);
  return result;
}
export async function register(name, email, password) {
  const result = await api("/api/auth/register", { method: "POST", body: JSON.stringify({ name, email, password }) });
  saveSession(result);
  return result;
}
function saveSession(result) {
  if (!result?.token) throw new Error("The backend response did not contain a JWT token.");
  localStorage.setItem("traceback_token", result.token);
  localStorage.setItem("traceback_user", JSON.stringify({
    userId: result.userId, name: result.name, email: result.email
  }));
}
export function logout() {
  localStorage.removeItem("traceback_token");
  localStorage.removeItem("traceback_user");
}
export function currentUser() {
  try { return JSON.parse(localStorage.getItem("traceback_user") || "null"); }
  catch { return null; }
}