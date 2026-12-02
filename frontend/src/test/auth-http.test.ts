import { beforeEach, describe, expect, it, vi } from "vitest";

import {
  clearStoredToken,
  decodeJwtPayload,
  getAuthSession,
  sanitizeRedirectPath,
  setStoredToken,
  TOKEN_STORAGE_KEY,
} from "@/lib/auth";
import { API_BASE_URL, ApiHttpError, httpGet, httpPost, httpRequest } from "@/lib/http";

const encodePayload = (payload: Record<string, unknown>): string =>
  btoa(JSON.stringify(payload)).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");

const makeToken = (payload: Record<string, unknown>): string =>
  `header.${encodePayload(payload)}.signature`;

const futureExp = (): number => Math.floor(Date.now() / 1000) + 3600;
const pastExp = (): number => Math.floor(Date.now() / 1000) - 60;

const jsonResponse = (body: unknown, status = 200): Response =>
  new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });

const fetchMock = vi.fn();

const firstCall = (): [string, RequestInit] => {
  const call = fetchMock.mock.calls[0];

  if (!call) throw new Error("fetch não foi chamado");

  return call as [string, RequestInit];
};

const headersOf = (init: RequestInit): Record<string, string> =>
  (init.headers ?? {}) as Record<string, string>;

beforeEach(() => {
  fetchMock.mockReset();
  vi.stubGlobal("fetch", fetchMock);
});

describe("getAuthSession / decodeJwtPayload", () => {
  it("retorna a sessão para um token válido", () => {
    const token = makeToken({ sub: "ana@mare.com", role: "ADMIN", exp: futureExp() });
    setStoredToken(token);

    expect(getAuthSession()).toEqual({ token, email: "ana@mare.com", role: "ADMIN" });
  });

  it("descarta e remove token expirado", () => {
    const token = makeToken({ sub: "ana@mare.com", exp: pastExp() });
    setStoredToken(token);

    expect(getAuthSession()).toBeNull();
    expect(window.localStorage.getItem(TOKEN_STORAGE_KEY)).toBeNull();
  });

  it("descarta e remove token malformado", () => {
    setStoredToken("isto-nao-e-um-jwt");

    expect(getAuthSession()).toBeNull();
    expect(window.localStorage.getItem(TOKEN_STORAGE_KEY)).toBeNull();
  });

  it("retorna null para payload base64 inválido", () => {
    expect(decodeJwtPayload("a.%%%.c")).toBeNull();
  });

  it("retorna null quando não há sessão armazenada", () => {
    expect(getAuthSession()).toBeNull();
  });

  it("clearStoredToken remove o token", () => {
    setStoredToken("abc");
    clearStoredToken();

    expect(window.localStorage.getItem(TOKEN_STORAGE_KEY)).toBeNull();
  });
});

describe("sanitizeRedirectPath", () => {
  it("aceita caminhos internos absolutos", () => {
    expect(sanitizeRedirectPath("/minha-conta?tab=pedidos")).toBe("/minha-conta?tab=pedidos");
    expect(sanitizeRedirectPath("/admin")).toBe("/admin");
  });

  it("bloqueia open redirects e entradas inválidas", () => {
    expect(sanitizeRedirectPath("//evil.example")).toBe("/minha-conta");
    expect(sanitizeRedirectPath("https://evil.example")).toBe("/minha-conta");
    expect(sanitizeRedirectPath("javascript:alert(1)")).toBe("/minha-conta");
    expect(sanitizeRedirectPath(undefined)).toBe("/minha-conta");
  });
});

describe("cliente HTTP", () => {
  it("httpGet envia GET para a URL base e devolve JSON", async () => {
    fetchMock.mockResolvedValueOnce(jsonResponse({ content: [] }));

    const result = await httpGet<{ content: unknown[] }>("/products?page=0&size=4");
    const [url, init] = firstCall();

    expect(result).toEqual({ content: [] });
    expect(url).toBe(`${API_BASE_URL}/products?page=0&size=4`);
    expect(init.method).toBe("GET");
    expect(headersOf(init)["Authorization"]).toBeUndefined();
  });

  it("anexa Bearer do token armazenado quando auth é true", async () => {
    setStoredToken("token-guardado");
    fetchMock.mockResolvedValueOnce(jsonResponse([]));

    await httpGet("/admin/orders", { auth: true });
    const [, init] = firstCall();

    expect(headersOf(init)["Authorization"]).toBe("Bearer token-guardado");
  });

  it("token explícito tem prioridade sobre o token armazenado", async () => {
    setStoredToken("token-guardado");
    fetchMock.mockResolvedValueOnce(jsonResponse([]));

    await httpGet("/admin/orders", { token: "token-explicito" });
    const [, init] = firstCall();

    expect(headersOf(init)["Authorization"]).toBe("Bearer token-explicito");
  });

  it("httpPost serializa JSON e define Content-Type", async () => {
    fetchMock.mockResolvedValueOnce(jsonResponse({ ok: true }));

    await httpPost("/checkout", { addressId: "addr-1" });
    const [, init] = firstCall();

    expect(init.method).toBe("POST");
    expect(init.body).toBe(JSON.stringify({ addressId: "addr-1" }));
    expect(headersOf(init)["Content-Type"]).toBe("application/json");
  });

  it("preserva FormData sem forçar Content-Type JSON", async () => {
    setStoredToken("token-admin");
    const form = new FormData();
    form.append("file", new Blob(["conteudo"]), "foto.png");
    fetchMock.mockResolvedValueOnce(jsonResponse({ ok: true }));

    await httpRequest("/products/1/image", { method: "POST", auth: true, body: form });
    const [, init] = firstCall();

    expect(headersOf(init)["Content-Type"]).toBeUndefined();
    expect(init.body).toBe(form);
    expect(headersOf(init)["Authorization"]).toBe("Bearer token-admin");
  });

  it("limpa o token em 401 de rota autenticada", async () => {
    setStoredToken("token-expirado");
    fetchMock.mockResolvedValueOnce(jsonResponse({ message: "Sessão expirada" }, 401));

    const promise = httpGet("/admin/orders", { auth: true });

    await expect(promise).rejects.toBeInstanceOf(ApiHttpError);
    await expect(promise).rejects.toMatchObject({ status: 401, message: "Sessão expirada" });
    expect(window.localStorage.getItem(TOKEN_STORAGE_KEY)).toBeNull();
  });

  it("não limpa a sessão anterior em 401 de /auth/login", async () => {
    setStoredToken("token-anterior");
    fetchMock.mockResolvedValueOnce(jsonResponse({ message: "Credenciais inválidas" }, 401));

    const promise = httpPost("/auth/login", { email: "ana@mare.com", password: "errada" });

    await expect(promise).rejects.toMatchObject({ status: 401, message: "Credenciais inválidas" });
    expect(window.localStorage.getItem(TOKEN_STORAGE_KEY)).toBe("token-anterior");
  });

  it("preserva o token em 403 e usa a mensagem do backend", async () => {
    setStoredToken("token-customer");
    fetchMock.mockResolvedValueOnce(jsonResponse({ message: "Acesso negado" }, 403));

    const promise = httpGet("/admin/orders", { auth: true });

    await expect(promise).rejects.toMatchObject({ status: 403, message: "Acesso negado" });
    expect(window.localStorage.getItem(TOKEN_STORAGE_KEY)).toBe("token-customer");
  });

  it("usa mensagem padrão amigável quando o erro não é JSON", async () => {
    fetchMock.mockResolvedValueOnce(
      new Response("falha interna", { status: 500, headers: { "content-type": "text/plain" } })
    );

    await expect(httpGet("/qualquer")).rejects.toMatchObject({
      status: 500,
      message: "Não foi possível concluir a solicitação (HTTP 500).",
    });
  });

  it("retorna undefined para respostas 204", async () => {
    fetchMock.mockResolvedValueOnce(new Response(null, { status: 204 }));

    await expect(httpRequest("/auth/logout", { method: "POST" })).resolves.toBeUndefined();
  });
});
