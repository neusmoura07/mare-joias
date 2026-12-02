import { clearStoredToken, getStoredToken } from "@/lib/auth";

/**
 * Fallback único de desenvolvimento. Em produção/QA a URL vem de `VITE_API_URL`.
 * (Nenhum outro arquivo de `src/` deve conter `localhost:8080` hardcoded.)
 */
const FALLBACK_API_BASE_URL = "http://localhost:8080/api/v1";

const normalizeBaseUrl = (value: string): string => value.trim().replace(/\/+$/, "");

const envApiUrl = import.meta.env.VITE_API_URL;

export const API_BASE_URL = normalizeBaseUrl(
  typeof envApiUrl === "string" && envApiUrl.trim().length > 0 ? envApiUrl : FALLBACK_API_BASE_URL
);

/**
 * Erro HTTP tipado com o status da resposta, permitindo decisões de fluxo (401/403/404).
 */
export class ApiHttpError extends Error {
  readonly status: number;

  constructor(message: string, status: number) {
    super(message);
    this.name = "ApiHttpError";
    this.status = status;
  }
}

export type HttpMethod = "GET" | "POST" | "PUT" | "PATCH" | "DELETE";

export type HttpRequestOptions = {
  method?: HttpMethod | undefined;
  body?: unknown;
  auth?: boolean | undefined;
  token?: string | undefined;
  headers?: Record<string, string> | undefined;
  signal?: AbortSignal | undefined;
  /** Mensagem usada quando o backend não devolve `message`/`error`. */
  errorMessage?: string | undefined;
};

export type HttpRequestConfig = Omit<HttpRequestOptions, "method" | "body">;

const normalizePath = (path: string): string => (path.startsWith("/") ? path : `/${path}`);

const buildUrl = (path: string): string => `${API_BASE_URL}${normalizePath(path)}`;

const defaultErrorMessage = (status: number): string => {
  if (status === 401) return "Sua sessão expirou. Faça login novamente.";
  if (status === 403) return "Acesso restrito: você não tem permissão para esta ação.";
  if (status === 404) return "Recurso não encontrado.";

  return `Não foi possível concluir a solicitação (HTTP ${status}).`;
};

const readErrorMessage = async (response: Response, fallback: string): Promise<string> => {
  try {
    const contentType = response.headers.get("content-type") ?? "";

    if (!contentType.includes("json")) return fallback;

    const data: unknown = await response.json();

    if (typeof data === "object" && data !== null) {
      const record = data as Record<string, unknown>;

      for (const key of ["message", "error", "detail"]) {
        const value = record[key];

        if (typeof value === "string" && value.trim().length > 0) return value;
      }
    }

    return fallback;
  } catch {
    return fallback;
  }
};

const parseResponseBody = async <T>(response: Response): Promise<T> => {
  if (response.status === 204) return undefined as unknown as T;

  const text = await response.text();

  if (text.trim().length === 0) return undefined as unknown as T;

  try {
    return JSON.parse(text) as T;
  } catch {
    return text as unknown as T;
  }
};

/**
 * Cliente HTTP compartilhado (SSR-safe: token lido/limpo apenas via `src/lib/auth.ts`).
 *
 * - `auth: true` (ou `token` explícito) anexa `Authorization: Bearer <token>`.
 * - `body` em JSON recebe `Content-Type: application/json`; `FormData` preserva o boundary do browser.
 * - `401` em rota autenticada limpa o token; `403` preserva (usuário autenticado sem permissão).
 * - `POST /auth/login` nunca limpa sessão/redireciona em `401` (credenciais inválidas).
 */
export async function httpRequest<T>(
  path: string,
  options: HttpRequestOptions = {}
): Promise<T> {
  const method = options.method ?? "GET";
  const body = options.body;
  const isFormData = typeof FormData !== "undefined" && body instanceof FormData;
  const requiresAuth = options.auth === true || typeof options.token === "string";
  const token = options.token ?? (requiresAuth ? getStoredToken() : null);
  const isLoginRequest = normalizePath(path) === "/auth/login";

  const headers: Record<string, string> = { ...options.headers };

  if (body !== undefined && !isFormData && !headers["Content-Type"]) {
    headers["Content-Type"] = "application/json";
  }

  if (requiresAuth && token) {
    headers["Authorization"] = `Bearer ${token}`;
  }

  const init: RequestInit = { method, headers };

  if (body !== undefined) {
    init.body = isFormData ? (body as BodyInit) : JSON.stringify(body);
  }

  if (options.signal !== undefined) {
    init.signal = options.signal;
  }

  const response = await fetch(buildUrl(path), init);

  if (response.ok) {
    return parseResponseBody<T>(response);
  }

  const status = response.status;
  const message = await readErrorMessage(
    response,
    options.errorMessage ?? defaultErrorMessage(status)
  );

  if (status === 401 && requiresAuth && !isLoginRequest) {
    clearStoredToken();
  }

  throw new ApiHttpError(message, status);
}

export const httpGet = <T>(path: string, config: HttpRequestConfig = {}): Promise<T> =>
  httpRequest<T>(path, { ...config, method: "GET" });

export const httpPost = <T>(
  path: string,
  body?: unknown,
  config: HttpRequestConfig = {}
): Promise<T> => httpRequest<T>(path, { ...config, method: "POST", body });

export const httpPut = <T>(
  path: string,
  body?: unknown,
  config: HttpRequestConfig = {}
): Promise<T> => httpRequest<T>(path, { ...config, method: "PUT", body });

export const httpPatch = <T>(
  path: string,
  body?: unknown,
  config: HttpRequestConfig = {}
): Promise<T> => httpRequest<T>(path, { ...config, method: "PATCH", body });

export const httpDelete = <T>(path: string, config: HttpRequestConfig = {}): Promise<T> =>
  httpRequest<T>(path, { ...config, method: "DELETE" });
