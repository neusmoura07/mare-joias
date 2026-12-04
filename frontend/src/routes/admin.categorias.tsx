import { createFileRoute } from "@tanstack/react-router";
import { useEffect, useState, type FormEvent } from "react";
import { Pencil, Plus, Power, X } from "lucide-react";

import { LoadingOverlay, Spinner } from "@/components/ui/spinner";
import { getStoredToken } from "@/lib/auth";
import {
  activateCategory,
  createCategory,
  deactivateCategory,
  getAdminCategories,
  updateCategory,
  type CategoryDto,
} from "@/services/categoryService";

export const Route = createFileRoute("/admin/categorias")({
  head: () => ({ meta: [{ title: "Categorias — MARÉ" }] }),
  component: AdminCategorias,
});

/** Converte "Anéis Especiais" em "aneis-especiais". */
const slugifyCategory = (value: string): string =>
  value
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .toLowerCase()
    .trim()
    .replace(/[^a-z0-9]+/g, "-")
    .replace(/^-+|-+$/g, "");

const sortByName = (categories: CategoryDto[]): CategoryDto[] =>
  [...categories].sort((a, b) => a.name.localeCompare(b.name, "pt-BR"));

const errorMessage = (error: unknown, fallback: string): string =>
  error instanceof Error && error.message.trim().length > 0 ? error.message : fallback;

function AdminCategorias() {
  const [categories, setCategories] = useState<CategoryDto[]>([]);
  const [loading, setLoading] = useState(true);
  const [busyId, setBusyId] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [feedback, setFeedback] = useState<string | null>(null);

  const [name, setName] = useState("");
  const [slug, setSlug] = useState("");
  const [slugTouched, setSlugTouched] = useState(false);
  const [creating, setCreating] = useState(false);

  const [editingId, setEditingId] = useState<string | null>(null);
  const [editName, setEditName] = useState("");
  const [editSlug, setEditSlug] = useState("");
  const [savingEdit, setSavingEdit] = useState(false);

  const requireToken = (): string | null => {
    const token = getStoredToken();

    if (!token) {
      setError("Sua sessão expirou. Faça login novamente para gerir as categorias.");
      return null;
    }

    return token;
  };

  useEffect(() => {
    let cancelled = false;

    const load = async () => {
      const token = getStoredToken();

      if (!token) {
        if (!cancelled) {
          setError("Sua sessão expirou. Faça login novamente para gerir as categorias.");
          setLoading(false);
        }
        return;
      }

      try {
        const data = await getAdminCategories(token);
        if (!cancelled) setCategories(sortByName(data));
      } catch (err) {
        if (!cancelled) {
          setError(errorMessage(err, "Não foi possível carregar as categorias."));
        }
      } finally {
        if (!cancelled) setLoading(false);
      }
    };

    void load();

    return () => {
      cancelled = true;
    };
  }, []);

  const handleNameChange = (value: string) => {
    setName(value);
    if (!slugTouched) setSlug(slugifyCategory(value));
  };

  const handleCreate = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    setError(null);
    setFeedback(null);

    const token = requireToken();
    if (!token) return;

    const finalName = name.trim();
    const finalSlug = slugifyCategory(slug);

    if (finalName.length === 0) {
      setError("Informe o nome da categoria.");
      return;
    }

    if (finalSlug.length === 0) {
      setError("Informe um slug válido (letras, números e hífens).");
      return;
    }

    setCreating(true);

    try {
      const created = await createCategory({ name: finalName, slug: finalSlug }, token);
      setCategories((prev) => sortByName([...prev.filter((item) => item.id !== created.id), created]));
      setName("");
      setSlug("");
      setSlugTouched(false);
      setFeedback(`Categoria "${created.name}" criada com sucesso.`);
    } catch (err) {
      setError(errorMessage(err, "Não foi possível criar a categoria."));
    } finally {
      setCreating(false);
    }
  };

  const startEdit = (category: CategoryDto) => {
    setEditingId(category.id);
    setEditName(category.name);
    setEditSlug(category.slug);
    setError(null);
    setFeedback(null);
  };

  const cancelEdit = () => {
    setEditingId(null);
    setEditName("");
    setEditSlug("");
  };

  const handleUpdate = async () => {
    if (!editingId) return;

    setError(null);
    setFeedback(null);

    const token = requireToken();
    if (!token) return;

    const finalName = editName.trim();
    const finalSlug = slugifyCategory(editSlug);

    if (finalName.length === 0 || finalSlug.length === 0) {
      setError("Informe o nome e um slug válido para a categoria.");
      return;
    }

    setSavingEdit(true);

    try {
      await updateCategory(editingId, { name: finalName, slug: finalSlug }, token);
      setCategories((prev) =>
        sortByName(
          prev.map((category) =>
            category.id === editingId ? { ...category, name: finalName, slug: finalSlug } : category
          )
        )
      );
      setFeedback(`Categoria "${finalName}" atualizada com sucesso.`);
      cancelEdit();
    } catch (err) {
      setError(errorMessage(err, "Não foi possível atualizar a categoria."));
    } finally {
      setSavingEdit(false);
    }
  };

  const handleToggle = async (category: CategoryDto) => {
    setError(null);
    setFeedback(null);

    const token = requireToken();
    if (!token) return;

    setBusyId(category.id);

    try {
      if (category.isActive) {
        await deactivateCategory(category.id, token);
      } else {
        await activateCategory(category.id, token);
      }

      setCategories((prev) =>
        prev.map((item) =>
          item.id === category.id ? { ...item, isActive: !category.isActive } : item
        )
      );
      setFeedback(
        `Categoria "${category.name}" ${category.isActive ? "desativada" : "ativada"} com sucesso.`
      );
    } catch (err) {
      setError(
        errorMessage(
          err,
          `Não foi possível ${category.isActive ? "desativar" : "ativar"} a categoria.`
        )
      );
    } finally {
      setBusyId(null);
    }
  };

  const isBusy = creating || savingEdit || busyId !== null;

  return (
    <div className="p-8">
      <div className="mb-6 flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-3xl font-bold text-slate-800">Categorias</h1>
          <p className="mt-1 text-sm text-slate-500">
            {categories.length} categoria{categories.length === 1 ? "" : "s"} cadastrada
            {categories.length === 1 ? "" : "s"} · categorias inativas saem dos filtros da loja.
          </p>
        </div>
      </div>

      {error && (
        <div
          role="alert"
          className="mb-5 rounded-md border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-700"
        >
          {error}
        </div>
      )}

      {feedback && (
        <div
          role="status"
          className="mb-5 rounded-md border border-emerald-200 bg-emerald-50 px-4 py-3 text-sm text-emerald-700"
        >
          {feedback}
        </div>
      )}

      <section className="mb-8 rounded-lg border border-slate-200 bg-white p-5 shadow-sm">
        <h2 className="mb-4 flex items-center gap-2 text-lg font-semibold text-slate-800">
          <Plus className="size-4 text-yellow-600" /> Nova categoria
        </h2>

        <form onSubmit={handleCreate} className="grid gap-4 sm:grid-cols-2">
          <div>
            <label htmlFor="categoria-nome" className="block text-sm font-medium text-slate-700">
              Nome da categoria
            </label>
            <input
              id="categoria-nome"
              type="text"
              value={name}
              onChange={(event) => handleNameChange(event.target.value)}
              placeholder="Anéis"
              className="mt-1 block w-full rounded-md border border-slate-300 p-2"
            />
          </div>

          <div>
            <label htmlFor="categoria-slug" className="block text-sm font-medium text-slate-700">
              Slug (URL amigável)
            </label>
            <input
              id="categoria-slug"
              type="text"
              value={slug}
              onChange={(event) => {
                setSlugTouched(true);
                setSlug(event.target.value);
              }}
              placeholder="aneis"
              className="mt-1 block w-full rounded-md border border-slate-300 p-2"
            />
          </div>

          <div className="sm:col-span-2">
            <button
              type="submit"
              disabled={isBusy}
              className="inline-flex items-center gap-2 rounded-md bg-slate-900 px-4 py-2 text-sm font-medium text-white transition-colors hover:bg-slate-800 disabled:opacity-50"
            >
              <Plus className="size-4" /> Criar categoria
            </button>
          </div>
        </form>
      </section>

      <section className="rounded-lg border border-slate-200 bg-white shadow-sm">
        {loading ? (
          <div className="flex items-center gap-3 p-6 text-slate-500">
            <Spinner size="md" />
            <p className="text-sm font-medium">A carregar categorias...</p>
          </div>
        ) : categories.length === 0 ? (
          <p className="p-6 text-sm text-slate-500">Nenhuma categoria cadastrada ainda.</p>
        ) : (
          <table aria-label="Categorias cadastradas" className="min-w-full divide-y divide-gray-200">
            <thead className="bg-gray-50">
              <tr>
                <th className="px-6 py-3 text-left text-xs font-medium uppercase tracking-wider text-gray-500">
                  Nome
                </th>
                <th className="px-6 py-3 text-left text-xs font-medium uppercase tracking-wider text-gray-500">
                  Slug
                </th>
                <th className="px-6 py-3 text-left text-xs font-medium uppercase tracking-wider text-gray-500">
                  Status
                </th>
                <th className="px-6 py-3 text-right text-xs font-medium uppercase tracking-wider text-gray-500">
                  Ações
                </th>
              </tr>
            </thead>
            <tbody className="divide-y divide-gray-200 bg-white">
              {categories.map((category) => {
                const isEditing = editingId === category.id;

                return (
                  <tr key={category.id}>
                    <td className="px-6 py-4 text-sm font-medium text-slate-800">
                      {isEditing ? (
                        <input
                          aria-label={`Nome de ${category.name}`}
                          type="text"
                          value={editName}
                          onChange={(event) => setEditName(event.target.value)}
                          className="w-full rounded-md border border-slate-300 p-2 text-sm"
                        />
                      ) : (
                        category.name
                      )}
                    </td>
                    <td className="px-6 py-4 text-sm text-slate-600">
                      {isEditing ? (
                        <input
                          aria-label={`Slug de ${category.name}`}
                          type="text"
                          value={editSlug}
                          onChange={(event) => setEditSlug(event.target.value)}
                          className="w-full rounded-md border border-slate-300 p-2 text-sm"
                        />
                      ) : (
                        <code className="rounded bg-slate-100 px-2 py-1 text-xs">{category.slug}</code>
                      )}
                    </td>
                    <td className="px-6 py-4 text-sm">
                      <span
                        className={
                          category.isActive
                            ? "rounded-full bg-emerald-100 px-3 py-1 text-xs font-semibold text-emerald-700"
                            : "rounded-full bg-slate-200 px-3 py-1 text-xs font-semibold text-slate-600"
                        }
                      >
                        {category.isActive ? "Ativa" : "Inativa"}
                      </span>
                    </td>
                    <td className="px-6 py-4 text-right text-sm">
                      {isEditing ? (
                        <div className="flex justify-end gap-2">
                          <button
                            type="button"
                            onClick={() => void handleUpdate()}
                            disabled={isBusy}
                            className="rounded-md bg-slate-900 px-3 py-1.5 text-xs font-medium text-white hover:bg-slate-800 disabled:opacity-50"
                          >
                            Salvar
                          </button>
                          <button
                            type="button"
                            onClick={cancelEdit}
                            disabled={isBusy}
                            className="inline-flex items-center gap-1 rounded-md border border-slate-300 px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-100 disabled:opacity-50"
                          >
                            <X className="size-3" /> Cancelar
                          </button>
                        </div>
                      ) : (
                        <div className="flex justify-end gap-2">
                          <button
                            type="button"
                            aria-label={`Editar ${category.name}`}
                            onClick={() => startEdit(category)}
                            disabled={isBusy}
                            className="inline-flex items-center gap-1 rounded-md border border-slate-300 px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-100 disabled:opacity-50"
                          >
                            <Pencil className="size-3" /> Editar
                          </button>
                          <button
                            type="button"
                            aria-label={`${category.isActive ? "Desativar" : "Ativar"} ${category.name}`}
                            onClick={() => handleToggle(category)}
                            disabled={isBusy}
                            className="inline-flex items-center gap-1 rounded-md border border-slate-300 px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-100 disabled:opacity-50"
                          >
                            <Power className="size-3" />
                            {category.isActive ? "Desativar" : "Ativar"}
                          </button>
                        </div>
                      )}
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        )}
      </section>

      <LoadingOverlay show={loading || isBusy} />
    </div>
  );
}
