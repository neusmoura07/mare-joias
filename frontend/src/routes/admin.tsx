import { useEffect, useState } from "react";
import { createFileRoute, Link, Outlet, redirect, useNavigate } from "@tanstack/react-router";
import { Menu, ShieldAlert, X } from "lucide-react";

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
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);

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
    setMobileMenuOpen(false);
    clearStoredToken();
    void navigate({ to: "/" });
  };

  const closeMobileMenu = () => setMobileMenuOpen(false);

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

  const navLinks = (
    <>
      <nav className="flex-1 px-4 space-y-2 mt-4 overflow-y-auto">
        <Link
          to="/admin"
          activeOptions={{ exact: true }}
          onClick={closeMobileMenu}
          className="block px-4 py-2 rounded-md hover:bg-slate-800 [&.active]:bg-slate-800 [&.active]:text-yellow-500 transition-colors"
        >
          Dashboard
        </Link>
        <Link
          to="/admin/vendas"
          onClick={closeMobileMenu}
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
          onClick={closeMobileMenu}
          className="block px-4 py-2 rounded-md hover:bg-slate-800 [&.active]:bg-slate-800 [&.active]:text-yellow-500 transition-colors"
        >
          Produtos
        </Link>
        <Link
          to="/admin/categorias"
          onClick={closeMobileMenu}
          className="block px-4 py-2 rounded-md hover:bg-slate-800 [&.active]:bg-slate-800 [&.active]:text-yellow-500 transition-colors"
        >
          Categorias
        </Link>
        <Link
          to="/admin/materiais"
          onClick={closeMobileMenu}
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
          onClick={closeMobileMenu}
          className="block px-4 py-2 rounded-md hover:bg-slate-800 [&.active]:bg-slate-800 [&.active]:text-yellow-500 transition-colors"
        >
          Vitrine
        </Link>
        <Link
          to="/admin/frete"
          onClick={closeMobileMenu}
          className="block px-4 py-2 rounded-md hover:bg-slate-800 [&.active]:bg-slate-800 [&.active]:text-yellow-500 transition-colors"
        >
          Frete e Cidades
        </Link>
        <Link
          to="/admin/cupons"
          onClick={closeMobileMenu}
          className="block px-4 py-2 rounded-md hover:bg-slate-800 [&.active]:bg-slate-800 [&.active]:text-yellow-500 transition-colors"
        >
          Cupons
        </Link>
      </nav>

      <div className="p-4 border-t border-slate-800">
        <button
          type="button"
          onClick={handleLogout}
          className="w-full text-left px-4 py-2 text-slate-400 hover:text-red-400 transition-colors"
        >
          Sair do sistema
        </button>
      </div>
    </>
  );

  return (
    <div className="flex min-h-screen flex-col bg-slate-50 lg:flex-row">
      {/* Barra superior mobile */}
      <header className="flex items-center justify-between bg-slate-900 px-4 py-3 text-white lg:hidden">
        <div>
          <span className="text-lg font-bold tracking-widest text-yellow-500">MARÉ</span>
          <span className="ml-2 text-xs text-slate-400">Admin</span>
        </div>
        <button
          type="button"
          aria-label="Abrir menu administrativo"
          aria-expanded={mobileMenuOpen}
          onClick={() => setMobileMenuOpen(true)}
          className="inline-flex items-center justify-center rounded-md p-2 text-slate-200 hover:bg-slate-800 hover:text-white"
        >
          <Menu className="size-6" />
        </button>
      </header>

      {/* Drawer lateral mobile */}
      {mobileMenuOpen && (
        <div
          role="dialog"
          aria-modal="true"
          aria-label="Menu administrativo"
          className="fixed inset-0 z-50 flex lg:hidden"
        >
          <div
            className="fixed inset-0 bg-black/50"
            aria-hidden="true"
            onClick={closeMobileMenu}
          />
          <aside className="relative z-10 flex w-72 max-w-[85vw] flex-col bg-slate-900 text-white shadow-xl">
            <div className="flex items-center justify-between p-5 border-b border-slate-800">
              <div>
                <h2 className="text-xl font-bold text-yellow-500 tracking-widest">MARÉ</h2>
                <p className="text-slate-400 text-xs">Painel Administrativo</p>
              </div>
              <button
                type="button"
                aria-label="Fechar menu administrativo"
                onClick={closeMobileMenu}
                className="rounded-md p-1.5 text-slate-300 hover:bg-slate-800 hover:text-white"
              >
                <X className="size-5" />
              </button>
            </div>
            {navLinks}
          </aside>
        </div>
      )}

      {/* Menu Lateral (Sidebar Desktop) */}
      <aside className="hidden w-64 shrink-0 flex-col bg-slate-900 text-white lg:flex">
        <div className="p-6">
          <h2 className="text-2xl font-bold text-yellow-500 tracking-widest">MARÉ</h2>
          <p className="text-slate-400 text-sm">Painel Administrativo</p>
        </div>
        {navLinks}
      </aside>

      {/* Área Central Dinâmica (Onde as telas aparecem) */}
      <main className="min-w-0 flex-1 overflow-y-auto">
        <Outlet />
      </main>
    </div>
  );
}
