import { useRef, useState, type FormEvent } from "react";
import { createFileRoute, Link, useRouter } from "@tanstack/react-router";

import { Button } from "@/components/ui/button";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Spinner, LoadingOverlay } from "@/components/ui/spinner";
import { sanitizeRedirectPath, setStoredToken } from "@/lib/auth";
import { ApiHttpError, loginUser } from "@/services/api";

const INVALID_CREDENTIALS_MESSAGE =
  "E-mail ou senha inválidos. Verifique seus dados e tente novamente.";

const GENERIC_LOGIN_ERROR_MESSAGE = "Não foi possível entrar. Tente novamente.";

/** Status de autenticação inválida devolvidos pelo backend/Spring Security. */
const CREDENTIALS_ERROR_STATUSES = new Set([400, 401, 403]);

export type LoginSearch = {
  redirect?: string | undefined;
  cadastrado?: string | undefined;
};

export const Route = createFileRoute("/login")({
  validateSearch: (search: Record<string, unknown>): LoginSearch => {
    const redirectParam = search["redirect"];
    const cadastrado = search["cadastrado"];

    return {
      redirect: typeof redirectParam === "string" ? redirectParam : undefined,
      cadastrado: cadastrado === true || cadastrado === 1 || cadastrado === "1" ? "1" : undefined,
    };
  },
  head: () => ({
    meta: [
      { title: "Entrar na sua conta — MARÉ" },
      {
        name: "description",
        content: "Acesse sua conta MARÉ para acompanhar pedidos e finalizar suas compras.",
      },
      { property: "og:title", content: "Entrar na sua conta — MARÉ" },
      {
        property: "og:description",
        content: "Acesse sua conta MARÉ para acompanhar pedidos e finalizar suas compras.",
      },
      { property: "og:type", content: "website" },
      { name: "twitter:card", content: "summary" },
    ],
  }),
  component: LoginPage,
});

function LoginPage() {
  const { redirect: redirectParam, cadastrado } = Route.useSearch();
  const router = useRouter();
  const emailInputRef = useRef<HTMLInputElement>(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [credentialsErrorOpen, setCredentialsErrorOpen] = useState(false);

  const handleSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    setLoading(true);
    setError(null);

    const form = new FormData(event.currentTarget);
    const email = String(form.get("email") ?? "").trim();
    const password = String(form.get("password") ?? "");

    try {
      const { token } = await loginUser({ email, password });
      setStoredToken(token);

      // Navegação com caminho sanitizado (string dinâmica) sem furar a tipagem do router.
      router.history.push(sanitizeRedirectPath(redirectParam));
    } catch (err: unknown) {
      if (err instanceof ApiHttpError && CREDENTIALS_ERROR_STATUSES.has(err.status)) {
        // Nunca expõe a mensagem técnica do backend ("Access Denied" etc.).
        setCredentialsErrorOpen(true);
      } else {
        setError(GENERIC_LOGIN_ERROR_MESSAGE);
      }

      setLoading(false);
    }
  };

  return (
    <main className="flex min-h-[70vh] items-center justify-center bg-ivory px-5 py-20">
      <div className="w-full max-w-md">
        <p className="text-[11px] font-bold uppercase tracking-[0.25em] text-gold">Minha conta</p>
        <h1 className="mt-3 font-serif text-5xl leading-none sm:text-6xl">Entrar</h1>
        <p className="mt-4 text-sm leading-6 text-muted-foreground">
          Acesse sua conta para acompanhar pedidos, endereços e finalizar suas compras.
        </p>

        {cadastrado && (
          <div className="mt-6 rounded-md border border-green-200 bg-green-50 p-4 text-sm text-green-800">
            Cadastro realizado com sucesso! Faça login para continuar.
          </div>
        )}

        {error && (
          <div
            role="alert"
            className="mt-6 rounded-md border border-red-200 bg-red-50 p-4 text-sm font-medium text-red-600"
          >
            {error}
          </div>
        )}

        <form onSubmit={handleSubmit} className="mt-8 space-y-5">
          <div className="space-y-2">
            <Label htmlFor="email">E-mail</Label>
            <Input
              ref={emailInputRef}
              id="email"
              name="email"
              type="email"
              autoComplete="email"
              required
              className="h-12"
              placeholder="voce@email.com"
            />
          </div>

          <div className="space-y-2">
            <Label htmlFor="password">Senha</Label>
            <Input
              id="password"
              name="password"
              type="password"
              autoComplete="current-password"
              required
              className="h-12"
              placeholder="••••••••"
            />
          </div>

          <Button type="submit" size="lg" className="w-full" disabled={loading}>
            {loading ? (
              <>
                <Spinner size="sm" className="text-primary-foreground" /> Entrando...
              </>
            ) : (
              "Entrar"
            )}
          </Button>
        </form>

        <p className="mt-6 text-center text-sm text-muted-foreground">
          Ainda não tem conta?{" "}
          <Link
            to="/cadastro"
            className="font-semibold text-primary underline-offset-4 hover:underline"
          >
            Criar conta
          </Link>
        </p>

        <p className="mt-4 text-center text-xs uppercase tracking-widest text-muted-foreground">
          <Link to="/catalogo" className="hover:text-foreground">
            Continuar sem entrar
          </Link>
        </p>

        <Dialog open={credentialsErrorOpen} onOpenChange={setCredentialsErrorOpen}>
          <DialogContent
            onCloseAutoFocus={(event) => {
              event.preventDefault();
              emailInputRef.current?.focus();
            }}
          >
            <DialogHeader>
              <DialogTitle className="font-serif text-2xl">Não foi possível entrar</DialogTitle>
              <DialogDescription>{INVALID_CREDENTIALS_MESSAGE}</DialogDescription>
            </DialogHeader>
            <DialogFooter>
              <Button type="button" onClick={() => setCredentialsErrorOpen(false)}>
                Tentar novamente
              </Button>
            </DialogFooter>
          </DialogContent>
        </Dialog>
      </div>
      <LoadingOverlay show={loading} />
    </main>
  );
}
