import { useEffect, useState } from "react";
import { createFileRoute, Link, Outlet, redirect, useNavigate } from "@tanstack/react-router";
import { ShieldAlert } from "lucide-react";

import { clearStoredToken, getAuthSession } from "@/lib/auth";
import { LoadingOverlay } from "@/components/ui/spinner";
import { ApiHttpError, getAdminOrders } from "@/services/api";

export const Route = createFileRoute("/admin")({
  beforeLoad: () => {
    // Trava de segurança para o Server-Side Rendering (SSR)
    if (typeof window === "undefined") return;

    const session = getAuthSession();

    if (!session) {
      throw redirect({ to: "/login", search: { redirect: "/admin" } });
    }

    if (session.role && session.role !== "ADMIN") {
      throw redirect({ to: "/minha-conta" });
    }
  },
  component: AdminLayout,
});

type AdminAccessStatus = "checking" | "authorized" | "forbidden";

function AdminLayout() {
  const navigate = useNavigate();
  const [status, setStatus] = useState<AdminAccessStatus>("checking");

  // Validação real de autorização no backend: o token pode ser de um CUSTOMER.
  useEffect(() => {
    const session = getAuthSession();

    if (!session) {
      void navigate({ to: "/login", search: { redirect: "/admin" } });
      return;
    }

    let active = true;

    getAdminOrders(session.token)
      .then(() => {
        if (active) setStatus("authorized");
      })
      .catch((error: unknown) => {
        if (!active) return;

        if (error instanceof ApiHttpError && error.status === 401) {
          clearStoredToken();
          void navigate({ to: "/login", search: { redirect: "/admin" } });
          return;
        }

        setStatus("forbidden");
      });

    return () => {
      active = false;
    };
  }, [navigate]);

  const handleLogout = () => {
    clearStoredToken();
    void navigate({ to: "/" });
  };

  if (status === "checking") {
    return (
      <main className="flex min-h-screen items-center justify-center bg-slate-50 px-6">
        <p className="text-sm font-medium text-slate-500">A verificar suas permissões...</p>
        <LoadingOverlay show />
      </main>
    );
  }

  if (status === "forbidden") {
    return (
      <main className="flex min-h-screen items-center justify-center bg-slate-50 px-6 text-center">
        <div className="max-w-md">
          <div className="mx-auto flex size-16 items-center justify-center rounded-full bg-red-100 text-red-600">
            <ShieldAlert className="size-8" />
          </div>
          <h1 className="mt-6 text-3xl font-bold text-slate-800">Acesso restrito</h1>
          <p className="mt-3 text-slate-600">
            Esta área é exclusiva para administradores da MARÉ. Sua conta não tem permissão para
            acessar o painel.
          </p>
          <div className="mt-8 flex flex-wrap justify-center gap-3">
            <Link
              to="/minha-conta"
              className="rounded-md bg-slate-900 px-4 py-2 text-sm font-medium text-white transition-colors hover:bg-slate-800"
            >
              Minha conta
            </Link>
            <Link
              to="/"
              className="rounded-md border border-slate-300 px-4 py-2 text-sm font-medium text-slate-700 transition-colors hover:bg-slate-100"
            >
              Voltar à loja
            </Link>
          </div>
        </div>
      </main>
    );
  }

  return (
    <div className="flex min-h-screen bg-slate-50">
      {/* Menu Lateral (Sidebar) */}
      <aside className="w-64 bg-slate-900 text-white flex flex-col">
        <div className="p-6">
          <h2 className="text-2xl font-bold text-yellow-500 tracking-widest">MARÉ</h2>
          <p className="text-slate-400 text-sm">Painel Administrativo</p>
        </div>

        <nav className="flex-1 px-4 space-y-2 mt-4">
          <Link
            to="/admin"
            activeOptions={{ exact: true }}
            className="block px-4 py-2 rounded-md hover:bg-slate-800 [&.active]:bg-slate-800 [&.active]:text-yellow-500 transition-colors"
          >
            Dashboard
          </Link>
          <Link
            to="/admin/vendas"
            className="block px-4 py-2 rounded-md hover:bg-slate-800 [&.active]:bg-slate-800 [&.active]:text-yellow-500 transition-colors"
          >
            Gestão de Vendas
          </Link>
          <div className="pt-4 pb-2">
            <p className="px-4 text-xs font-semibold text-slate-400 uppercase tracking-wider">
              Catálogo
            </p>
          </div>
          <Link
            to="/admin/produtos"
            className="block px-4 py-2 rounded-md hover:bg-slate-800 [&.active]:bg-slate-800 [&.active]:text-yellow-500 transition-colors"
          >
            Produtos
          </Link>
          <Link
            to="/admin/categorias"
            className="block px-4 py-2 rounded-md hover:bg-slate-800 [&.active]:bg-slate-800 [&.active]:text-yellow-500 transition-colors"
          >
            Categorias
          </Link>
          <Link
            to="/admin/materiais"
            className="block px-4 py-2 rounded-md hover:bg-slate-800 [&.active]:bg-slate-800 [&.active]:text-yellow-500 transition-colors"
          >
            Materiais
          </Link>
          <div className="pt-4 pb-2">
            <p className="px-4 text-xs font-semibold text-slate-400 uppercase tracking-wider">
              Loja
            </p>
          </div>
          <Link
            to="/admin/vitrine"
            className="block px-4 py-2 rounded-md hover:bg-slate-800 [&.active]:bg-slate-800 [&.active]:text-yellow-500 transition-colors"
          >
            Vitrine
          </Link>
          <Link
            to="/admin/frete"
            className="block px-4 py-2 rounded-md hover:bg-slate-800 [&.active]:bg-slate-800 [&.active]:text-yellow-500 transition-colors"
          >
            Frete e Cidades
          </Link>
          <Link
            to="/admin/cupons"
            className="block px-4 py-2 rounded-md hover:bg-slate-800 [&.active]:bg-slate-800 [&.active]:text-yellow-500 transition-colors"
          >
            Cupons
          </Link>
        </nav>

        <div className="p-4">
          <button
            type="button"
            onClick={handleLogout}
            className="w-full text-left px-4 py-2 text-slate-400 hover:text-red-400 transition-colors"
          >
            Sair do sistema
          </button>
        </div>
      </aside>

      {/* Área Central Dinâmica (Onde as telas aparecem) */}
      <main className="flex-1 overflow-y-auto">
        <Outlet />
      </main>
    </div>
  );
}
