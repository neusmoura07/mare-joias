import { useState, useEffect, useMemo } from "react";
import { createFileRoute, Link, notFound } from "@tanstack/react-router";
import { ChevronLeft, ChevronRight, Minus, Plus, ShieldCheck, Truck } from "lucide-react";
import { useCart } from "@/contexts/cart-context";
import { formatCurrency } from "@/lib/format";
import { Button } from "@/components/ui/button";
import { getProductBySlug, getProducts } from "@/services/productService";
import { getShippingConfig, type ShippingConfigDto } from "@/services/shippingService";
import { ProductCard } from "@/components/product-card";
import type { Product, ProductSize } from "@/types/product";

export const Route = createFileRoute("/produto/$slug")({ 
  loader: async ({ params }) => { 
    try {
      // 1. Tenta buscar o produto principal. Se falhar, vai direto pro catch e mostra 404.
      const product = await getProductBySlug(params.slug);
      
      // 2. Tenta buscar os produtos sugeridos de forma isolada e segura.
      let relatedProducts = [];
      try {
        const relatedPage = await getProducts(0, 4);
        // Garante que pega a lista de produtos, quer o backend devolva uma Page ou uma Lista direta
        relatedProducts = Array.isArray(relatedPage) ? relatedPage : (relatedPage?.content || []);
      } catch (suggestionError) {
        console.error("Aviso: Falha ao carregar a vitrine de sugestões.", suggestionError);
      }

      return { product, relatedProducts };
      
    } catch (error) {
      console.error("Erro Crítico: Produto principal não encontrado ou erro de API.", error);
      throw notFound(); 
    }
  }, 
  head: ({ loaderData }) => ({ 
    meta: [
      { title: loaderData ? `${loaderData.product.name} — MARÉ` : "Produto não encontrado — MARÉ" }, 
      { name: "description", content: loaderData?.product.description ?? "Peça indisponível." }, 
      { property: "og:title", content: loaderData ? `${loaderData.product.name} — MARÉ` : "Produto não encontrado — MARÉ" }, 
      { property: "og:description", content: loaderData?.product.description ?? "Peça indisponível." }, 
      { property: "og:type", content: "website" }, 
      { name: "twitter:card", content: "summary_large_image" }
    ] 
  }), 
  component: ProductPage, 
  notFoundComponent: () => (
    <div className="px-6 py-32 text-center">
      <h1 className="font-serif text-5xl">Joia não encontrada</h1>
      <Button asChild className="mt-8"><Link to="/catalogo">Voltar à coleção</Link></Button>
    </div>
  ) 
});

const DEFAULT_SHIPPING_CONFIG: ShippingConfigDto = {
  freeShippingEnabled: true,
  freeShippingMinCents: 19999,
};

const isPrata925Product = (product: Product): boolean => {
  const candidate = product as Product & { materialName?: string | null };
  const fields = [candidate.categoryName, candidate.materialName, candidate.material];

  return fields.some(
    (value) => typeof value === "string" && value.toLowerCase().includes("prata 925")
  );
};

const getMetallicSwatchClass = (color: string): string => {
  const normalized = color.toLowerCase();

  if (normalized.includes("prata")) {
    return "bg-gradient-to-br from-slate-100 via-slate-300 to-slate-500";
  }
  if (normalized.includes("dourado") || normalized.includes("ouro")) {
    return "bg-gradient-to-br from-yellow-100 via-amber-400 to-amber-600";
  }
  if (normalized.includes("ros")) {
    return "bg-gradient-to-br from-rose-100 via-rose-300 to-rose-500";
  }

  return "bg-gradient-to-br from-slate-200 to-slate-400";
};

const normalizeColor = (color?: string | null): string | null => color?.trim() || null;

function ProductPage() {
  const { product, relatedProducts } = Route.useLoaderData();
  const showPrata925Guarantee = isPrata925Product(product);

  const sizes = useMemo(() => product.sizes ?? [], [product.sizes]);
  const colorOptions = useMemo(() => {
    const seen = new Set<string>();
    const colors: string[] = [];

    for (const sizeObj of sizes) {
      const color = normalizeColor(sizeObj.color);
      if (color && !seen.has(color)) {
        seen.add(color);
        colors.push(color);
      }
    }

    return colors;
  }, [sizes]);
  const hasColorSelector = colorOptions.length > 0;

  const [selectedColor, setSelectedColor] = useState<string | null>(colorOptions[0] ?? null);
  const filteredSizes = useMemo(() => {
    if (!hasColorSelector) return sizes;
    return sizes.filter((sizeObj) => normalizeColor(sizeObj.color) === selectedColor);
  }, [sizes, hasColorSelector, selectedColor]);
  const [selectedSizeId, setSelectedSizeId] = useState<string>(() => filteredSizes[0]?.id ?? "");

  // 1. Lógica de Stock: Encontra o stock da combinação (cor + tamanho) selecionada
  const selectedSizeObj =
    filteredSizes.find((sizeObj) => sizeObj.id === selectedSizeId) ?? filteredSizes[0];
  const selectedSizeName = selectedSizeObj?.sizeName ?? "Único";
  const availableStock = selectedSizeObj ? selectedSizeObj.stockQuantity : 0;

  // 2. Inicia com 1 se tiver stock, 0 se estiver esgotado
  const [quantity, setQuantity] = useState(availableStock > 0 ? 1 : 0);
  const { addItem } = useCart();
  const [shippingConfig, setShippingConfig] = useState<ShippingConfigDto>(DEFAULT_SHIPPING_CONFIG);
  const [selectedImageIndex, setSelectedImageIndex] = useState(0);

  const galleryImages = useMemo(() => {
    const galleryUrls = [...(product.images ?? [])]
      .sort((a, b) => a.displayOrder - b.displayOrder)
      .map((image) => image.imageUrl?.trim())
      .filter((url): url is string => Boolean(url));
    const coverUrl = product.imageUrl?.trim();
    const orderedUrls = coverUrl ? [coverUrl, ...galleryUrls] : galleryUrls;

    return Array.from(new Set(orderedUrls));
  }, [product.imageUrl, product.images]);

  const selectedImageUrl = galleryImages[selectedImageIndex] ?? product.imageUrl;
  const hasMultipleImages = galleryImages.length > 1;

  useEffect(() => {
    setSelectedImageIndex(0);
  }, [product.id]);

  useEffect(() => {
    setSelectedColor(colorOptions[0] ?? null);
    const firstSize =
      colorOptions.length > 0
        ? sizes.find((sizeObj) => normalizeColor(sizeObj.color) === colorOptions[0])
        : sizes[0];
    setSelectedSizeId(firstSize?.id ?? "");
  }, [product.id, colorOptions, sizes]);

  const handleSelectColor = (color: string) => {
    setSelectedColor(color);
    const firstSize = sizes.find((sizeObj) => normalizeColor(sizeObj.color) === color);
    setSelectedSizeId(firstSize?.id ?? "");
  };

  const showPreviousImage = () => {
    setSelectedImageIndex((index) =>
      galleryImages.length > 0 ? (index - 1 + galleryImages.length) % galleryImages.length : 0
    );
  };

  const showNextImage = () => {
    setSelectedImageIndex((index) =>
      galleryImages.length > 0 ? (index + 1) % galleryImages.length : 0
    );
  };

  useEffect(() => {
    let active = true;

    getShippingConfig()
      .then((config) => {
        if (active) setShippingConfig(config);
      })
      .catch(() => {
        if (active) setShippingConfig(DEFAULT_SHIPPING_CONFIG);
      });

    return () => {
      active = false;
    };
  }, []);

  // 3. Atualiza a quantidade limite ao trocar de cor ou tamanho
  useEffect(() => {
    setQuantity(availableStock > 0 ? 1 : 0);
  }, [selectedSizeObj?.id, availableStock]);

  const suggestions = relatedProducts
    .filter((item: Product) => item.id !== product.id)
    .slice(0, 3);
  
  return (
    <main>
      <div className="mx-auto grid max-w-[1440px] lg:grid-cols-[1.15fr_0.85fr]">
        <div className="bg-ivory">
          <div className="relative">
            <img
              src={selectedImageUrl}
              alt={product.name}
              width={1008}
              height={1008}
              className="aspect-square h-full w-full object-cover"
            />
            {hasMultipleImages && (
              <>
                <button
                  type="button"
                  aria-label="Imagem anterior"
                  onClick={showPreviousImage}
                  className="absolute left-4 top-1/2 flex size-10 -translate-y-1/2 items-center justify-center rounded-full bg-white/85 text-foreground shadow-sm transition-colors hover:bg-white"
                >
                  <ChevronLeft className="size-5" />
                </button>
                <button
                  type="button"
                  aria-label="Próxima imagem"
                  onClick={showNextImage}
                  className="absolute right-4 top-1/2 flex size-10 -translate-y-1/2 items-center justify-center rounded-full bg-white/85 text-foreground shadow-sm transition-colors hover:bg-white"
                >
                  <ChevronRight className="size-5" />
                </button>
              </>
            )}
          </div>
          {hasMultipleImages && (
            <div
              role="group"
              aria-label="Miniaturas da galeria"
              className="flex gap-3 overflow-x-auto px-5 pb-5 pt-4 sm:px-12 lg:px-16"
            >
              {galleryImages.map((imageUrl, index) => (
                <button
                  key={`${imageUrl}-${index}`}
                  type="button"
                  aria-label={`Ver imagem ${index + 1}`}
                  aria-pressed={index === selectedImageIndex}
                  onClick={() => setSelectedImageIndex(index)}
                  className={`size-20 flex-shrink-0 overflow-hidden rounded-md border-2 transition-colors ${
                    index === selectedImageIndex
                      ? "border-gold"
                      : "border-transparent opacity-70 hover:opacity-100"
                  }`}
                >
                  <img
                    src={imageUrl}
                    alt={`Miniatura ${index + 1} de ${product.name}`}
                    className="h-full w-full object-cover"
                  />
                </button>
              ))}
            </div>
          )}
        </div>
        <div className="flex items-center px-5 py-12 sm:px-12 lg:px-16">
          <div className="w-full max-w-lg">
            <p className="font-detail text-[11px] font-bold uppercase tracking-[0.25em] text-foreground">{product.material}</p>
            <h1 className="mt-4 text-6xl font-medium leading-none sm:text-7xl">{product.name}</h1>
            
            <p className="mt-5 text-xl font-semibold">{formatCurrency(product.priceCents / 100)}</p>
            
            <p className="mt-8 leading-7 text-muted-foreground">{product.description}</p>
            
            {hasColorSelector && (
              <div className="mt-9">
                <div className="mb-4 flex justify-between">
                  <span className="text-[11px] font-bold uppercase tracking-widest">
                    Escolha a cor
                  </span>
                </div>
                <div
                  role="group"
                  aria-label="Escolha a cor"
                  className="flex flex-wrap gap-2"
                >
                  {colorOptions.map((color) => {
                    const selected = selectedColor === color;

                    return (
                      <button
                        key={color}
                        type="button"
                        aria-pressed={selected}
                        onClick={() => handleSelectColor(color)}
                        className={`inline-flex items-center gap-2 rounded-md border px-3 py-2 text-sm font-medium transition-colors ${
                          selected
                            ? "border-foreground bg-foreground text-background"
                            : "border-input bg-background text-foreground hover:bg-muted"
                        }`}
                      >
                        <span
                          aria-hidden="true"
                          className={`size-3.5 rounded-full border border-black/10 ${getMetallicSwatchClass(color)}`}
                        />
                        {color}
                      </button>
                    );
                  })}
                </div>
              </div>
            )}

            <div className="mt-9">
              <div className="mb-4 flex justify-between">
                <span className="text-[11px] font-bold uppercase tracking-widest">Escolha o tamanho</span>
                <button className="text-xs underline underline-offset-4">Guia de medidas</button>
              </div>
              <div className="flex flex-wrap gap-2">
                {filteredSizes.map((sizeObj: ProductSize) => (
                  <Button
                    key={sizeObj.id}
                    type="button"
                    variant={selectedSizeObj?.id === sizeObj.id ? "default" : "outline"}
                    onClick={() => setSelectedSizeId(sizeObj.id)}
                  >
                    {sizeObj.sizeName}
                  </Button>
                ))}
              </div>
            </div>
            
            <div className="mt-8 flex gap-3">
              <div className="flex h-12 items-center border">
                <Button 
                  variant="ghost" 
                  size="icon" 
                  aria-label="Diminuir quantidade" 
                  onClick={() => setQuantity((value) => Math.max(1, value - 1))}
                  disabled={quantity <= 1 || availableStock === 0}
                >
                  <Minus />
                </Button>
                <span className="w-8 text-center text-sm">{quantity}</span>
                <Button 
                  variant="ghost" 
                  size="icon" 
                  aria-label="Aumentar quantidade" 
                  onClick={() => setQuantity((value) => Math.min(availableStock, value + 1))}
                  disabled={quantity >= availableStock}
                >
                  <Plus />
                </Button>
              </div>
              
              {/* Botão desativa e muda texto se não houver stock */}
              <Button 
                size="lg" 
                className="flex-1" 
                disabled={availableStock === 0}
                onClick={() =>
                  addItem(
                    product,
                    selectedSizeName,
                    selectedSizeObj?.id || "",
                    quantity,
                    hasColorSelector ? selectedColor : null
                  )
                }
              >
                {availableStock === 0 ? "Esgotado" : "Adicionar ao carrinho"}
              </Button>
            </div>
            
            <div className="mt-8 grid gap-4 border-t pt-7 text-xs sm:grid-cols-2">
              <div className="flex items-center gap-3">
                <Truck className="size-5 text-gold" />
                <span>
                  {shippingConfig.freeShippingEnabled
                    ? `Frete grátis acima de ${formatCurrency(shippingConfig.freeShippingMinCents / 100)}`
                    : "Frete calculado no checkout"}
                </span>
              </div>
              {showPrata925Guarantee && (
                <div className="flex items-center gap-3">
                  <ShieldCheck className="size-5 text-gold" />
                  <span>Garantia exclusiva para peças em Prata 925</span>
                </div>
              )}
            </div>
          </div>
        </div>
      </div>
      
      {suggestions.length > 0 && (
        <section className="mx-auto max-w-[1440px] px-5 py-20 sm:px-8 lg:px-12">
          <div className="mb-10 flex items-end justify-between">
            <h2 className="text-4xl sm:text-5xl">Combine com</h2>
            <Link to="/catalogo" className="text-xs font-bold uppercase tracking-widest">Ver coleção</Link>
          </div>
          <div className="grid grid-cols-2 gap-4 md:grid-cols-3">
            {suggestions.map((item: Product) => (
              <ProductCard key={item.id} product={item} />
            ))}
          </div>
        </section>
      )}
    </main>
  );
}