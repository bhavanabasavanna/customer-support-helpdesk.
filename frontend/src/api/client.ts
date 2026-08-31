import { clearStoredAuth, getStoredAuth } from "../lib/authStorage";
import type { ApiErrorBody } from "./types";

export const BASE_URL = import.meta.env.VITE_API_BASE_URL ?? "http://localhost:8080";

const PUBLIC_PATHS = new Set([
  "/api/auth/login",
  "/api/health",
  "/api/auth/invitations/validate",
  "/api/auth/invitations/accept",
]);

export class ApiError extends Error {
  status: number;
  fieldErrors: Record<string, string> | null;

  constructor(body: ApiErrorBody, status: number) {
    super(body.message ?? "Something went wrong");
    this.status = status;
    this.fieldErrors = body.fieldErrors ?? null;
  }
}

// Set by AuthProvider so this module (which api/*.ts imports directly, outside React) can react
// to a session becoming invalid without importing React context here.
let onSessionExpired: (() => void) | null = null;
export function setSessionExpiredHandler(handler: (() => void) | null): void {
  onSessionExpired = handler;
}

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  const auth = getStoredAuth();
  const headers: Record<string, string> = {
    "Content-Type": "application/json",
    ...(init?.headers as Record<string, string> | undefined),
  };
  if (auth && !PUBLIC_PATHS.has(path)) {
    headers.Authorization = `Bearer ${auth.token}`;
  }

  let response: Response;
  try {
    response = await fetch(`${BASE_URL}${path}`, { ...init, headers });
  } catch {
    throw new ApiError(
      {
        status: 0,
        error: "Network Error",
        message: "Could not reach the server. Is the backend running?",
        path,
        timestamp: new Date().toISOString(),
        fieldErrors: null,
      },
      0,
    );
  }

  if (response.status === 204) {
    return undefined as T;
  }

  const text = await response.text();
  const body = text ? JSON.parse(text) : null;

  if (!response.ok) {
    // A 401 on the login call itself just means "wrong password" - only an expired/invalid
    // session on an already-authenticated request should force a logout+redirect.
    if (response.status === 401 && !PUBLIC_PATHS.has(path)) {
      clearStoredAuth();
      onSessionExpired?.();
    }
    throw new ApiError(
      body ?? {
        status: response.status,
        error: response.statusText,
        message: "Request failed",
        path,
        timestamp: new Date().toISOString(),
        fieldErrors: null,
      },
      response.status,
    );
  }

  return body as T;
}

export const apiClient = {
  get: <T>(path: string) => request<T>(path, { method: "GET" }),
  post: <T>(path: string, body?: unknown) =>
    request<T>(path, { method: "POST", body: body ? JSON.stringify(body) : undefined }),
  put: <T>(path: string, body?: unknown) =>
    request<T>(path, { method: "PUT", body: body ? JSON.stringify(body) : undefined }),
  patch: <T>(path: string, body?: unknown) =>
    request<T>(path, { method: "PATCH", body: body ? JSON.stringify(body) : undefined }),
  delete: <T>(path: string) => request<T>(path, { method: "DELETE" }),
};
