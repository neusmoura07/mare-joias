import { createFileRoute } from "@tanstack/react-router";
import { useEffect, useState, type FormEvent } from "react";
import { Pencil, Plus, Power, X } from "lucide-react";

import { LoadingOverlay, Spinner } from "@/components/ui/spinner";
import { getStoredToken } from "@/lib/auth";
import {
  activateMaterial,
  createMaterial,
  deactivateMaterial,
  getAdminMaterials,
  updateMaterial,
  type MaterialDto,
} from "@/services/materialService";

export const Route = createFileRoute("/admin/materiais")({
  head: () => ({ meta: [{ title: "Materiais — MARÉ" }] }),
  component: AdminMateriais,
});

/** Converte "Prata 925" em "prata-925". */
const slugifyMaterial = (value: string): string =>
  value
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .toLowerCase()
    .trim()
    .replace(/[^a-z0-9]+/g, "-")
    .replace(/^-+|-+$/g, "");

const sortByName = (materials: MaterialDto[]): MaterialDto[] =>
  [...materials].sort((a, b) => a.name.localeCompare(b.name, "pt-BR"));

const errorMessage = (error: unknown, fallback: string): string =>
  error instanceof Error && error.message.trim().length > 0 ? error.message : fallback;

function AdminMateriais() {
  const [materials, setMaterials] = useState<MaterialDto[]>([]);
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
      setError("Sua sessão expirou. Faça login novamente para gerir os materiais.");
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
          setError("Sua sessão expirou. Faça login novamente para gerir os materiais.");
          setLoading(false);
        }
        return;
      }

      try {
        const data = await getAdminMaterials(token);
        if (!cancelled) setMaterials(sortByName(data));
      } catch (err) {
        if (!cancelled) {
          setError(errorMessage(err, "Não foi possível carregar os materiais."));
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
    if (!slugTouched) setSlug(slugifyMaterial(value));
  };

  const handleCreate = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    setError(null);
    setFeedback(null);

    const token = requireToken();
    if (!token) return;

    const finalName = name.trim();
    const finalSlug = slugifyMaterial(slug);

    if (finalName.length === 0) {
      setError("Informe o nome do material.");
      return;
    }

    if (finalSlug.length === 0) {
      setError("Informe um slug válido (letras, números e hífens).");
      return;
    }

    setCreating(true);

    try {
      const created = await createMaterial({ name: finalName, slug: finalSlug }, token);
      setMaterials((prev) => sortByName([...prev.filter((item) => item.id !== created.id), created]));
      setName("");
      setSlug("");
      setSlugTouched(false);
      setFeedback(`Material "${created.name}" criado com sucesso.`);
    } catch (err) {
      setError(errorMessage(err, "Não foi possível criar o material."));
    } finally {
      setCreating(false);
    }
  };

  const startEdit = (material: MaterialDto) => {
    setEditingId(material.id);
    setEditName(material.name);
    setEditSlug(material.slug);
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
    const finalSlug = slugifyMaterial(editSlug);

    if (finalName.length === 0 || finalSlug.length === 0) {
      setError("Informe o nome e um slug válido para o material.");
      return;
    }

    setSavingEdit(true);

    try {
      await updateMaterial(editingId, { name: finalName, slug: finalSlug }, token);
      setMaterials((prev) =>
        sortByName(
          prev.map((material) =>
            material.id === editingId ? { ...material, name: finalName, slug: finalSlug } : material
          )
        )
      );
      setFeedback(`Material "${finalName}" atualizado com sucesso.`);
      cancelEdit();
    } catch (err) {
      setError(errorMessage(err, "Não foi possível atualizar o material."));
    } finally {
      setSavingEdit(false);
    }
  };

  const handleToggle = async (material: MaterialDto) => {
    setError(null);
    setFeedback(null);

    const token = requireToken();
    if (!token) return;

    setBusyId(material.id);

    try {
      if (material.isActive) {
        await deactivateMaterial(material.id, token);
      } else {
        await activateMaterial(material.id, token);
      }

      setMaterials((prev) =>
        prev.map((item) =>
          item.id === material.id ? { ...item, isActive: !material.isActive } : item
        )
      );
      setFeedback(
        `Material "${material.name}" ${material.isActive ? "desativado" : "ativado"} com sucesso.`
      );
    } catch (err) {
      setError(
        errorMessage(
          err,
          `Não foi possível ${material.isActive ? "desativar" : "ativar"} o material.`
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
          <h1 className="text-3xl font-bold text-slate-800">Materiais</h1>
          <p className="mt-1 text-sm text-slate-500">
            {materials.length} {materials.length === 1 ? "material cadastrado" : "materiais cadastrados"} ·
            materiais inativos saem da seleção de novos produtos.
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
          <Plus className="size-4 text-yellow-600" /> Novo material
        </h2>

        <form onSubmit={handleCreate} className="grid gap-4 sm:grid-cols-2">
          <div>
            <label htmlFor="material-nome" className="block text-sm font-medium text-slate-700">
              Nome do material
            </label>
            <input
              id="material-nome"
              type="text"
              value={name}
              onChange={(event) => handleNameChange(event.target.value)}
              placeholder="Prata 925"
              className="mt-1 block w-full rounded-md border border-slate-300 p-2"
            />
          </div>

          <div>
            <label htmlFor="material-slug" className="block text-sm font-medium text-slate-700">
              Slug (URL amigável)
            </label>
            <input
              id="material-slug"
              type="text"
              value={slug}
              onChange={(event) => {
                setSlugTouched(true);
                setSlug(event.target.value);
              }}
              placeholder="prata-925"
              className="mt-1 block w-full rounded-md border border-slate-300 p-2"
            />
          </div>

          <div className="sm:col-span-2">
            <button
              type="submit"
              disabled={isBusy}
              className="inline-flex items-center gap-2 rounded-md bg-slate-900 px-4 py-2 text-sm font-medium text-white transition-colors hover:bg-slate-800 disabled:opacity-50"
            >
              <Plus className="size-4" /> Criar material
            </button>
          </div>
        </form>
      </section>

      <section className="rounded-lg border border-slate-200 bg-white shadow-sm">
        {loading ? (
          <div className="flex items-center gap-3 p-6 text-slate-500">
            <Spinner size="md" />
            <p className="text-sm font-medium">A carregar materiais...</p>
          </div>
        ) : materials.length === 0 ? (
          <p className="p-6 text-sm text-slate-500">Nenhum material cadastrado ainda.</p>
        ) : (
          <table aria-label="Materiais cadastrados" className="min-w-full divide-y divide-gray-200">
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
              {materials.map((material) => {
                const isEditing = editingId === material.id;

                return (
                  <tr key={material.id}>
                    <td className="px-6 py-4 text-sm font-medium text-slate-800">
                      {isEditing ? (
                        <input
                          aria-label={`Nome de ${material.name}`}
                          type="text"
                          value={editName}
                          onChange={(event) => setEditName(event.target.value)}
                          className="w-full rounded-md border border-slate-300 p-2 text-sm"
                        />
                      ) : (
                        material.name
                      )}
                    </td>
                    <td className="px-6 py-4 text-sm text-slate-600">
                      {isEditing ? (
                        <input
                          aria-label={`Slug de ${material.name}`}
                          type="text"
                          value={editSlug}
                          onChange={(event) => setEditSlug(event.target.value)}
                          className="w-full rounded-md border border-slate-300 p-2 text-sm"
                        />
                      ) : (
                        <code className="rounded bg-slate-100 px-2 py-1 text-xs">{material.slug}</code>
                      )}
                    </td>
                    <td className="px-6 py-4 text-sm">
                      <span
                        className={
                          material.isActive
                            ? "rounded-full bg-emerald-100 px-3 py-1 text-xs font-semibold text-emerald-700"
                            : "rounded-full bg-slate-200 px-3 py-1 text-xs font-semibold text-slate-600"
                        }
                      >
                        {material.isActive ? "Ativo" : "Inativo"}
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
                            aria-label={`Editar ${material.name}`}
                            onClick={() => startEdit(material)}
                            disabled={isBusy}
                            className="inline-flex items-center gap-1 rounded-md border border-slate-300 px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-100 disabled:opacity-50"
                          >
                            <Pencil className="size-3" /> Editar
                          </button>
                          <button
                            type="button"
                            aria-label={`${material.isActive ? "Desativar" : "Ativar"} ${material.name}`}
                            onClick={() => handleToggle(material)}
                            disabled={isBusy}
                            className="inline-flex items-center gap-1 rounded-md border border-slate-300 px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-100 disabled:opacity-50"
                          >
                            <Power className="size-3" />
                            {material.isActive ? "Desativar" : "Ativar"}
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
