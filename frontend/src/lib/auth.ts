export const TOKEN_STORAGE_KEY = "mare_token";

/** Evento emitido no `window` sempre que a sessão local muda (login/logout). */
export const AUTH_CHANGE_EVENT = "mare-auth-change";

export type JwtPayload = {
  sub?: string | undefined;
  role?: string | undefined;
  exp?: number | undefined;
};

export type AuthSession = {
  token: string;
  email: string;
  role: string | undefined;
};

const isBrowser = (): boolean => typeof window !== "undefined";

const emitAuthChange = (): void => {
  if (!isBrowser()) return;

  try {
    window.dispatchEvent(new Event(AUTH_CHANGE_EVENT));
  } catch {
    // Ambiente sem suporte a eventos: os listeners simplesmente não são notificados.
  }
};

/**
 * Lê o JWT armazenado. Retorna `null` no SSR ou quando o storage não está acessível.
 */
export function getStoredToken(): string | null {
  if (!isBrowser()) return null;

  try {
    return window.localStorage.getItem(TOKEN_STORAGE_KEY);
  } catch {
    return null;
  }
}

export function setStoredToken(token: string): void {
  if (!isBrowser()) return;

  try {
    window.localStorage.setItem(TOKEN_STORAGE_KEY, token);
  } catch {
    // Storage indisponível (modo privado/cotas): a sessão simplesmente não persiste.
  }

  emitAuthChange();
}

export function clearStoredToken(): void {
  if (!isBrowser()) return;

  try {
    window.localStorage.removeItem(TOKEN_STORAGE_KEY);
  } catch {
    // Nada a fazer se o storage está bloqueado.
  }

  emitAuthChange();
}

/**
 * Decodifica o payload de um JWT (Base64URL + UTF-8) sem validar a assinatura.
 * A validação real da assinatura é responsabilidade do backend.
 */
export function decodeJwtPayload(token: string): JwtPayload | null {
  try {
    const segments = token.split(".");
    const payloadSegment = segments[1];

    if (!payloadSegment) return null;

    const base64 = payloadSegment.replace(/-/g, "+").replace(/_/g, "/");
    const padded = base64.padEnd(base64.length + ((4 - (base64.length % 4)) % 4), "=");

    const binary = atob(padded);
    const bytes = Uint8Array.from(binary, (char) => char.charCodeAt(0));
    const parsed: unknown = JSON.parse(new TextDecoder().decode(bytes));

    if (typeof parsed !== "object" || parsed === null) return null;

    const record = parsed as Record<string, unknown>;

    return {
      sub: typeof record["sub"] === "string" ? record["sub"] : undefined,
      role: typeof record["role"] === "string" ? record["role"] : undefined,
      exp: typeof record["exp"] === "number" ? record["exp"] : undefined,
    };
  } catch {
    return null;
  }
}

/**
 * Sessão autenticada válida ou `null`. Tokens expirados/malformados são descartados.
 */
export function getAuthSession(): AuthSession | null {
  const token = getStoredToken();

  if (!token) return null;

  const payload = decodeJwtPayload(token);

  if (!payload) {
    clearStoredToken();
    return null;
  }

  if (typeof payload.exp === "number" && payload.exp * 1000 <= Date.now()) {
    clearStoredToken();
    return null;
  }

  return { token, email: payload.sub ?? "", role: payload.role };
}

/**
 * Evita Open Redirect aceitando somente caminhos internos absolutos (`/foo`).
 */
export function sanitizeRedirectPath(redirect?: string): string {
  if (typeof redirect === "string" && redirect.startsWith("/") && !redirect.startsWith("//")) {
    return redirect;
  }

  return "/minha-conta";
}
