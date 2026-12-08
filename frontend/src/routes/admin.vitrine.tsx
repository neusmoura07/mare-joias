import { createFileRoute } from "@tanstack/react-router";
import { useEffect, useRef, useState, type ChangeEvent, type FormEvent } from "react";
import { ImagePlus, Save } from "lucide-react";

import { LoadingOverlay, Spinner } from "@/components/ui/spinner";
import { getStoredToken } from "@/lib/auth";
import {
  getHeroConfig,
  updateHeroConfig,
  uploadHeroImage,
  type HeroConfigDto,
} from "@/services/heroService";

export const Route = createFileRoute("/admin/vitrine")({
  head: () => ({ meta: [{ title: "Vitrine — MARÉ" }] }),
  component: AdminVitrine,
});

/** Textos padrão da marca, usados enquanto o banner ainda não foi carregado. */
const DEFAULT_HERO: HeroConfigDto = {
  collectionLabel: "Coleção 01 · Estado líquido",
  title: "Prata em movimento.",
  subtitle: "Formas livres, brilho intenso e peças que acompanham cada versão de você.",
  imageUrl: null,
};

const errorMessage = (error: unknown, fallback: string): string =>
  error instanceof Error && error.message.trim().length > 0 ? error.message : fallback;

function AdminVitrine() {
  const [hero, setHero] = useState<HeroConfigDto>(DEFAULT_HERO);
  const [collectionLabel, setCollectionLabel] = useState(DEFAULT_HERO.collectionLabel);
  const [title, setTitle] = useState(DEFAULT_HERO.title);
  const [subtitle, setSubtitle] = useState(DEFAULT_HERO.subtitle);

  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [uploading, setUploading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [feedback, setFeedback] = useState<string | null>(null);

  const fileInputRef = useRef<HTMLInputElement>(null);

  useEffect(() => {
    let cancelled = false;

    const load = async () => {
      try {
        const config = await getHeroConfig();

        if (!cancelled) {
          const normalized = { ...DEFAULT_HERO, ...config };
          setHero(normalized);
          setCollectionLabel(normalized.collectionLabel);
          setTitle(normalized.title);
          setSubtitle(normalized.subtitle);
        }
      } catch (err) {
        if (!cancelled) {
          setError(errorMessage(err, "Não foi possível carregar o banner da home."));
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

  const requireToken = (): string | null => {
    const token = getStoredToken();

    if (!token) {
      setError("Sua sessão expirou. Faça login novamente para editar a vitrine.");
      return null;
    }

    return token;
  };

  const handleSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    setError(null);
    setFeedback(null);

    const token = requireToken();
    if (!token) return;

    const finalCollectionLabel = collectionLabel.trim();
    const finalTitle = title.trim();
    const finalSubtitle = subtitle.trim();

    if (finalCollectionLabel.length === 0) {
      setError("Informe o rótulo da coleção.");
      return;
    }

    if (finalTitle.length === 0) {
      setError("Informe o título do banner.");
      return;
    }

    if (finalSubtitle.length === 0) {
      setError("Informe o subtítulo do banner.");
      return;
    }

    setSaving(true);

    try {
      const updated = await updateHeroConfig(
        {
          collectionLabel: finalCollectionLabel,
          title: finalTitle,
          subtitle: finalSubtitle,
          imageUrl: hero.imageUrl,
        },
        token
      );

      const normalized = { ...DEFAULT_HERO, ...updated };
      setHero(normalized);
      setCollectionLabel(normalized.collectionLabel);
      setTitle(normalized.title);
      setSubtitle(normalized.subtitle);
      setFeedback("Banner da home atualizado com sucesso.");
    } catch (err) {
      setError(errorMessage(err, "Não foi possível salvar o banner da home."));
    } finally {
      setSaving(false);
    }
  };

  const handleImageChange = async (event: ChangeEvent<HTMLInputElement>) => {
    const file = event.target.files?.[0] ?? null;
    if (!file) return;

    setError(null);
    setFeedback(null);

    const token = requireToken();
    if (!token) {
      if (fileInputRef.current) fileInputRef.current.value = "";
      return;
    }

    setUploading(true);

    try {
      const updated = await uploadHeroImage(file, token);

      const normalized = { ...DEFAULT_HERO, ...updated };
      setHero(normalized);
      setCollectionLabel(normalized.collectionLabel);
      setTitle(normalized.title);
      setSubtitle(normalized.subtitle);
      setFeedback("Imagem do banner atualizada com sucesso.");
    } catch (err) {
      setError(errorMessage(err, "Não foi possível enviar a imagem do banner."));
    } finally {
      setUploading(false);
      if (fileInputRef.current) fileInputRef.current.value = "";
    }
  };

  const isBusy = saving || uploading;

  return (
    <div className="p-8">
      <div className="mb-6 flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-3xl font-bold text-slate-800">Vitrine</h1>
          <p className="mt-1 text-sm text-slate-500">
            Personalize o banner principal da home: rótulo da coleção, título, subtítulo e imagem de
            fundo.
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

      <section className="rounded-lg border border-slate-200 bg-white p-5 shadow-sm">
        {loading ? (
          <div className="flex items-center gap-3 p-2 text-slate-500">
            <Spinner size="md" />
            <p className="text-sm font-medium">A carregar o banner da home...</p>
          </div>
        ) : (
          <form onSubmit={handleSubmit} className="grid gap-4">
            <div>
              <label
                htmlFor="vitrine-rotulo"
                className="block text-sm font-medium text-slate-700"
              >
                Rótulo da coleção
              </label>
              <input
                id="vitrine-rotulo"
                type="text"
                value={collectionLabel}
                maxLength={100}
                onChange={(event) => setCollectionLabel(event.target.value)}
                placeholder="Coleção 01 · Estado líquido"
                className="mt-1 block w-full rounded-md border border-slate-300 p-2"
              />
            </div>

            <div>
              <label htmlFor="vitrine-titulo" className="block text-sm font-medium text-slate-700">
                Título do banner
              </label>
              <input
                id="vitrine-titulo"
                type="text"
                value={title}
                maxLength={120}
                onChange={(event) => setTitle(event.target.value)}
                placeholder="Prata em movimento."
                className="mt-1 block w-full rounded-md border border-slate-300 p-2"
              />
            </div>

            <div>
              <label
                htmlFor="vitrine-subtitulo"
                className="block text-sm font-medium text-slate-700"
              >
                Subtítulo do banner
              </label>
              <textarea
                id="vitrine-subtitulo"
                value={subtitle}
                maxLength={255}
                rows={3}
                onChange={(event) => setSubtitle(event.target.value)}
                placeholder="Formas livres, brilho intenso e peças que acompanham cada versão de você."
                className="mt-1 block w-full rounded-md border border-slate-300 p-2"
              />
            </div>

            <div>
              <span className="block text-sm font-medium text-slate-700">Imagem de fundo</span>
              <div className="mt-2 flex flex-wrap items-center gap-4">
                <div className="h-28 w-44 flex-shrink-0 overflow-hidden rounded-md border border-dashed border-slate-300 bg-slate-50">
                  {hero.imageUrl && hero.imageUrl.trim().length > 0 ? (
                    <img
                      src={hero.imageUrl}
                      alt="Prévia do banner da home"
                      className="h-full w-full object-cover"
                    />
                  ) : (
                    <div className="flex h-full items-center justify-center px-3 text-center text-xs text-slate-400">
                      Usando a imagem padrão
                    </div>
                  )}
                </div>

                <div className="flex-1">
                  <label
                    htmlFor="vitrine-imagem"
                    className="block text-sm font-medium text-slate-700"
                  >
                    Enviar nova imagem
                  </label>
                  <input
                    ref={fileInputRef}
                    id="vitrine-imagem"
                    type="file"
                    accept="image/*"
                    disabled={isBusy}
                    onChange={(event) => void handleImageChange(event)}
                    className="mt-1 block w-full text-sm text-slate-500 file:mr-4 file:rounded-md file:border-0 file:bg-yellow-50 file:px-4 file:py-2 file:text-sm file:font-semibold file:text-yellow-700 hover:file:bg-yellow-100"
                  />
                  <p className="mt-1 text-xs text-slate-500">
                    {uploading
                      ? "A enviar imagem para a nuvem..."
                      : "Formatos de imagem aceitos pelo backend (JPG, PNG ou WEBP)."}
                  </p>
                </div>
              </div>
            </div>

            <div>
              <button
                type="submit"
                disabled={isBusy}
                className="inline-flex items-center gap-2 rounded-md bg-slate-900 px-4 py-2 text-sm font-medium text-white transition-colors hover:bg-slate-800 disabled:opacity-50"
              >
                {saving ? (
                  <Spinner size="sm" />
                ) : (
                  <Save className="size-4" />
                )}
                Salvar banner
              </button>
            </div>
          </form>
        )}
      </section>

      <p className="mt-4 inline-flex items-center gap-2 text-xs text-slate-500">
        <ImagePlus className="size-4 text-yellow-600" /> O upload é opcional: sem imagem enviada, a
        home usa a foto padrão da marca.
      </p>

      <LoadingOverlay show={loading || isBusy} />
    </div>
  );
}
