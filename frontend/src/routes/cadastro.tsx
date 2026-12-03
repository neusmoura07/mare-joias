import { useState, type FormEvent } from "react";
import { createFileRoute, Link, useNavigate } from "@tanstack/react-router";

import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Spinner, LoadingOverlay } from "@/components/ui/spinner";
import { ApiHttpError, registerUser } from "@/services/api";

export const Route = createFileRoute("/cadastro")({
  head: () => ({
    meta: [
      { title: "Criar conta — MARÉ" },
      {
        name: "description",
        content: "Crie sua conta MARÉ e acompanhe seus pedidos de joias em prata 925.",
      },
      { property: "og:title", content: "Criar conta — MARÉ" },
      {
        property: "og:description",
        content: "Crie sua conta MARÉ e acompanhe seus pedidos de joias em prata 925.",
      },
      { property: "og:type", content: "website" },
      { name: "twitter:card", content: "summary" },
    ],
  }),
  component: CadastroPage,
});

function CadastroPage() {
  const navigate = useNavigate();
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const handleSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    setLoading(true);
    setError(null);

    const form = new FormData(event.currentTarget);

    try {
      await registerUser({
        name: String(form.get("name") ?? "").trim(),
        email: String(form.get("email") ?? "").trim(),
        cpf: String(form.get("cpf") ?? "").trim(),
        password: String(form.get("password") ?? ""),
      });

      await navigate({ to: "/login", search: { cadastrado: "1" } });
    } catch (err: unknown) {
      if (err instanceof ApiHttpError && err.status === 400) {
        setError(
          "Não foi possível concluir o cadastro. Verifique os dados informados (e-mail ou CPF já cadastrados)."
        );
      } else {
        setError(
          err instanceof Error ? err.message : "Não foi possível concluir o cadastro. Tente novamente."
        );
      }

      setLoading(false);
    }
  };

  return (
    <main className="flex min-h-[70vh] items-center justify-center bg-ivory px-5 py-20">
      <div className="w-full max-w-md">
        <p className="text-[11px] font-bold uppercase tracking-[0.25em] text-gold">Minha conta</p>
        <h1 className="mt-3 font-serif text-5xl leading-none sm:text-6xl">Criar conta</h1>
        <p className="mt-4 text-sm leading-6 text-muted-foreground">
          Leva menos de um minuto. Depois é só entrar e escolher suas joias.
        </p>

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
            <Label htmlFor="name">Nome completo</Label>
            <Input
              id="name"
              name="name"
              autoComplete="name"
              required
              className="h-12"
              placeholder="Como podemos te chamar?"
            />
          </div>

          <div className="space-y-2">
            <Label htmlFor="email">E-mail</Label>
            <Input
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
            <Label htmlFor="cpf">CPF</Label>
            <Input
              id="cpf"
              name="cpf"
              inputMode="numeric"
              autoComplete="off"
              required
              className="h-12"
              placeholder="000.000.000-00"
            />
          </div>

          <div className="space-y-2">
            <Label htmlFor="password">Senha</Label>
            <Input
              id="password"
              name="password"
              type="password"
              autoComplete="new-password"
              required
              minLength={6}
              className="h-12"
              placeholder="Mínimo de 6 caracteres"
            />
          </div>

          <Button type="submit" size="lg" className="w-full" disabled={loading}>
            {loading ? (
              <>
                <Spinner size="sm" className="text-primary-foreground" /> Criando conta...
              </>
            ) : (
              "Criar conta"
            )}
          </Button>
        </form>

        <p className="mt-6 text-center text-sm text-muted-foreground">
          Já tem conta?{" "}
          <Link to="/login" className="font-semibold text-primary underline-offset-4 hover:underline">
            Entrar
          </Link>
        </p>
      </div>
      <LoadingOverlay show={loading} />
    </main>
  );
}
