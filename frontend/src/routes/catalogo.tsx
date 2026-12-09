import { useEffect, useMemo, useState } from "react";
import { createFileRoute, useNavigate } from "@tanstack/react-router";
import { SlidersHorizontal } from "lucide-react";
import { getProducts, type ProductsQuery } from "@/services/productService";
import { getCategories } from "@/services/categoryService";
import type { Product } from "@/types/product";
import { ProductCard } from "@/components/product-card";
import { Button } from "@/components/ui/button";
import { Checkbox } from "@/components/ui/checkbox";
import { Label } from "@/components/ui/label";
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@/components/ui/select";
import { Sheet, SheetContent, SheetHeader, SheetTitle, SheetTrigger } from "@/components/ui/sheet";
import { formatCurrency } from "@/lib/format";
import { ApiHttpError } from "@/lib/http";
import { Spinner, LoadingOverlay } from "@/components/ui/spinner";

interface CategoryOption {
  label: string;
  slug: string;
}

/**
 * Fallback usado apenas se a API de categorias falhar (ou devolver lista vazia),
 * para que o catálogo continue funcional mesmo com a rede indisponível.
 */
const DEFAULT_CATEGORIES: CategoryOption[] = [
  { label: "Anéis", slug: "aneis" },
  { label: "Colares", slug: "colares" },
  { label: "Brincos", slug: "brincos" },
  { label: "Pulseiras", slug: "pulseiras" },
];

const MAX_PRICE_CENTS = 100000;
const PAGE_SIZE = 50;

/** Aceita qualquer slug bem formado vindo da URL (categorias agora são dinâmicas). */
const SLUG_PATTERN = /^[a-z0-9]+(?:-[a-z0-9]+)*$/;

interface CatalogoSearch {
  busca?: string | undefined;
  categoria?: string | undefined;
}

const parseCategorias = (value: string | undefined): string[] => {
  if (!value) return [];

  return Array.from(
    new Set(
      value
        .split(",")
        .map((slug) => slug.trim().toLowerCase())
        .filter((slug) => SLUG_PATTERN.test(slug))
    )
  );
};

const categoryLabel = (slug: string, categories: CategoryOption[]): string =>
  categories.find((category) => category.slug === slug)?.label ?? slug;

export const Route = createFileRoute("/catalogo")({
  validateSearch: (search: Record<string, unknown>): CatalogoSearch => {
    const result: CatalogoSearch = {};

    const rawBusca = search["busca"];
    if (typeof rawBusca === "string" && rawBusca.trim().length > 0) {
      result.busca = rawBusca.trim();
    }

    const rawCategoria = search["categoria"];
    if (typeof rawCategoria === "string" && rawCategoria.trim().length > 0) {
      result.categoria = rawCategoria;
    }

    return result;
  },
  head: () => ({ meta: [{ title: "Coleção de Joias em Prata — MARÉ" }, { name: "description", content: "Explore anéis, colares, brincos e pulseiras em prata 925." }, { property: "og:title", content: "Coleção de Joias em Prata — MARÉ" }, { property: "og:description", content: "Joias autorais em prata 925 para usar do seu jeito." }, { property: "og:type", content: "website" }, { name: "twitter:card", content: "summary_large_image" }] }),
  component: CatalogPage,
});

interface FiltersProps {
  idPrefix: string;
  categories: CategoryOption[];
  selected: string[];
  toggle: (slug: string) => void;
  maxPriceCents: number;
  onMaxPriceChange: (value: number) => void;
}

function Filters({
  idPrefix,
  categories,
  selected,
  toggle,
  maxPriceCents,
  onMaxPriceChange,
}: FiltersProps) {
  return (
    <div>
      <p className="mb-5 text-[11px] font-bold uppercase tracking-widest">Categoria</p>
      <div className="space-y-4">
        {categories.map((category) => (
          <div key={category.slug} className="flex items-center gap-3">
            <Checkbox
              id={`${idPrefix}-categoria-${category.slug}`}
              checked={selected.includes(category.slug)}
              onCheckedChange={() => toggle(category.slug)}
            />
            <Label
              htmlFor={`${idPrefix}-categoria-${category.slug}`}
              className="cursor-pointer font-normal text-foreground font-[family-name:var(--font-detail)]"
            >
              {category.label}
            </Label>
          </div>
        ))}
      </div>
      <div className="mt-9 border-t pt-7">
        <div className="mb-4 flex items-center justify-between gap-2">
          <p className="text-[11px] font-bold uppercase tracking-widest">Preço</p>
          <p className="text-xs text-foreground font-[family-name:var(--font-detail)]">até {formatCurrency(maxPriceCents / 100)}</p>
        </div>
        <input
          type="range"
          min={0}
          max={MAX_PRICE_CENTS}
          step={1000}
          value={maxPriceCents}
          onChange={(event) => onMaxPriceChange(Number(event.target.value))}
          aria-label="Preço máximo"
          className="w-full accent-primary"
        />
        <div className="mt-2 flex justify-between text-[11px] text-foreground font-[family-name:var(--font-detail)]">
          <span>R$ 0</span>
          <span>R$ 1.000</span>
        </div>
      </div>
    </div>
  );
}

function CatalogPage() {
  const { busca, categoria } = Route.useSearch();
  const navigate = useNavigate();

  const [products, setProducts] = useState<Product[]>([]);
  const [categories, setCategories] = useState<CategoryOption[]>(DEFAULT_CATEGORIES);
  const [isLoading, setIsLoading] = useState(true);
  const [hasLoaded, setHasLoaded] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [reloadKey, setReloadKey] = useState(0);
  const [sort, setSort] = useState("featured");
  const [maxPriceCents, setMaxPriceCents] = useState(MAX_PRICE_CENTS);

  const selectedSlugs = useMemo(() => parseCategorias(categoria), [categoria]);

  // Categorias dinâmicas: em caso de falha mantém o fallback estático sem bloquear o catálogo.
  useEffect(() => {
    let cancelled = false;

    const loadCategories = async () => {
      try {
        const data = await getCategories();
        if (cancelled) return;

        const next = data
          .filter((category) => category.isActive !== false)
          .map((category) => ({ label: category.name, slug: category.slug }));

        if (next.length > 0) setCategories(next);
      } catch {
        // Mantém DEFAULT_CATEGORIES.
      }
    };

    void loadCategories();

    return () => {
      cancelled = true;
    };
  }, []);

  useEffect(() => {
    let cancelled = false;

    const load = async () => {
      setIsLoading(true);
      setError(null);

      try {
        const base: ProductsQuery = { page: 0, size: PAGE_SIZE };
        if (busca) base.name = busca;

        let nextProducts: Product[] = [];

        if (selectedSlugs.length === 0) {
          const page = await getProducts(base);
          nextProducts = page?.content ?? [];
        } else if (selectedSlugs.length === 1) {
          const [categorySlug] = selectedSlugs;
          const page = categorySlug
            ? await getProducts({ ...base, categorySlug })
            : await getProducts(base);
          nextProducts = page?.content ?? [];
        } else {
          const pages = await Promise.all(
            selectedSlugs.map((categorySlug) => getProducts({ ...base, categorySlug }))
          );
          const unique = new Map<string, Product>();

          pages.forEach((page) => {
            (page?.content ?? []).forEach((product: Product) => unique.set(product.id, product));
          });

          nextProducts = Array.from(unique.values());
        }

        if (!cancelled) setProducts(nextProducts);
      } catch (err) {
        if (!cancelled) {
          setProducts([]);
          setError(
            err instanceof ApiHttpError
              ? err.message
              : "Não foi possível carregar a coleção. Verifique sua conexão e tente novamente."
          );
        }
      } finally {
        if (!cancelled) {
          setIsLoading(false);
          setHasLoaded(true);
        }
      }
    };

    load();

    return () => {
      cancelled = true;
    };
  }, [busca, selectedSlugs, reloadKey]);

  const toggle = (slug: string) => {
    const next = selectedSlugs.includes(slug)
      ? selectedSlugs.filter((item) => item !== slug)
      : [...selectedSlugs, slug];

    const nextSearch: CatalogoSearch = {};
    if (busca) nextSearch.busca = busca;
    if (next.length > 0) nextSearch.categoria = next.join(",");

    navigate({ to: "/catalogo", search: nextSearch, resetScroll: false });
  };

  const clearAllFilters = () => {
    setMaxPriceCents(MAX_PRICE_CENTS);
    setSort("featured");
    navigate({ to: "/catalogo", search: {}, resetScroll: false });
  };

  const clearSearch = () => {
    const nextSearch: CatalogoSearch = {};
    if (categoria) nextSearch.categoria = categoria;

    navigate({ to: "/catalogo", search: nextSearch, resetScroll: false });
  };

  const hasActiveFilters =
    Boolean(busca) || selectedSlugs.length > 0 || maxPriceCents < MAX_PRICE_CENTS;

  const visible = useMemo(() => {
    const filtered = products.filter((product) => product.priceCents <= maxPriceCents);

    return [...filtered].sort((a, b) => {
      if (sort === "low") return a.priceCents - b.priceCents;
      if (sort === "high") return b.priceCents - a.priceCents;
      return 0; // featured
    });
  }, [products, sort, maxPriceCents]);

  if (isLoading && !hasLoaded) {
    return (
      <div className="flex h-screen flex-col items-center justify-center gap-4 font-serif text-2xl text-gold">
        <Spinner size="lg" />
        <p>A carregar a coleção MARÉ...</p>
        <LoadingOverlay show />
      </div>
    );
  }

  return (
    <main>
      <section className="bg-primary px-5 py-14 text-primary-foreground sm:px-8 sm:py-20 lg:px-12">
        <div className="mx-auto max-w-[1440px]">
          <p className="text-[11px] font-bold uppercase tracking-[0.25em] text-gold">O Ritual MARÉ</p>
          <h1 className="mt-4 max-w-4xl text-6xl font-medium leading-[0.9] sm:text-8xl lg:text-9xl">
            Toda a coleção
          </h1>
        </div>
      </section>
      <section className="mx-auto max-w-[1440px] px-5 py-10 sm:px-8 lg:px-12">
        <div className="mb-8 flex items-center justify-between gap-4 border-b pb-5">
          <div>
            <p className="text-sm text-muted-foreground">{visible.length} peças</p>
            {busca && (
              <p className="mt-1 text-sm text-muted-foreground">
                Resultados para <span className="font-medium text-foreground">“{busca}”</span>
              </p>
            )}
          </div>
          <div className="flex items-center gap-3">
            <Sheet>
              <SheetTrigger asChild>
                <Button variant="outline" className="lg:hidden">
                  <SlidersHorizontal /> Filtrar
                </Button>
              </SheetTrigger>
              <SheetContent side="left">
                <SheetHeader>
                  <SheetTitle className="font-serif text-3xl">Filtros</SheetTitle>
                </SheetHeader>
                <div className="mt-8">
                  <Filters
                    idPrefix="mobile"
                    categories={categories}
                    selected={selectedSlugs}
                    toggle={toggle}
                    maxPriceCents={maxPriceCents}
                    onMaxPriceChange={setMaxPriceCents}
                  />
                </div>
              </SheetContent>
            </Sheet>
            <Select value={sort} onValueChange={setSort}>
              <SelectTrigger className="w-40">
                <SelectValue />
              </SelectTrigger>
              <SelectContent>
                <SelectItem value="featured">Destaques</SelectItem>
                <SelectItem value="low">Menor preço</SelectItem>
                <SelectItem value="high">Maior preço</SelectItem>
              </SelectContent>
            </Select>
          </div>
        </div>

        {hasActiveFilters && (
          <div className="mb-6 flex flex-wrap items-center gap-3 text-sm">
            {selectedSlugs.map((slug) => (
              <span
                key={slug}
                className="rounded-full border bg-secondary px-3 py-1 text-xs font-medium"
              >
                {categoryLabel(slug, categories)}
              </span>
            ))}
            {busca && (
              <span className="rounded-full border bg-secondary px-3 py-1 text-xs font-medium">
                Busca: “{busca}”
              </span>
            )}
            {maxPriceCents < MAX_PRICE_CENTS && (
              <span className="rounded-full border bg-secondary px-3 py-1 text-xs font-medium">
                Até {formatCurrency(maxPriceCents / 100)}
              </span>
            )}
            {busca && (
              <Button variant="ghost" size="sm" onClick={clearSearch}>
                Limpar busca
              </Button>
            )}
            <Button variant="outline" size="sm" onClick={clearAllFilters}>
              Limpar filtros
            </Button>
          </div>
        )}

        {isLoading && (
          <div className="mb-4 flex items-center gap-2 text-xs uppercase tracking-widest text-muted-foreground">
            <Spinner size="sm" />
            <span>A atualizar a coleção...</span>
          </div>
        )}

        <div className="grid gap-10 lg:grid-cols-[220px_1fr]">
          <aside className="hidden lg:block">
            <Filters
              idPrefix="desktop"
              categories={categories}
              selected={selectedSlugs}
              toggle={toggle}
              maxPriceCents={maxPriceCents}
              onMaxPriceChange={setMaxPriceCents}
            />
          </aside>
          <div>
            {error ? (
              <div className="flex flex-col items-center gap-4 border border-dashed p-10 text-center">
                <p className="font-serif text-2xl">Não foi possível carregar a coleção</p>
                <p className="max-w-md text-sm text-muted-foreground">{error}</p>
                <Button onClick={() => setReloadKey((value) => value + 1)}>Tentar novamente</Button>
              </div>
            ) : visible.length === 0 ? (
              <div className="flex flex-col items-center gap-4 border border-dashed p-10 text-center">
                <p className="font-serif text-2xl">Nenhuma peça encontrada</p>
                <p className="max-w-md text-sm text-muted-foreground">
                  {hasActiveFilters
                    ? "Ajuste a busca, as categorias ou o preço máximo para ver outras joias."
                    : "Ainda não há peças disponíveis nesta coleção. Volte em breve."}
                </p>
                {hasActiveFilters && (
                  <Button variant="outline" onClick={clearAllFilters}>
                    Limpar filtros
                  </Button>
                )}
              </div>
            ) : (
              <div className="grid grid-cols-2 gap-x-4 gap-y-10 md:grid-cols-3 lg:gap-x-6">
                {visible.map((product) => (
                  <ProductCard key={product.id} product={product} />
                ))}
              </div>
            )}
          </div>
        </div>
      </section>
      <LoadingOverlay show={isLoading} />
    </main>
  );
}
