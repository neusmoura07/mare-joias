import { useEffect, useState } from "react";
import { createFileRoute, Link } from "@tanstack/react-router";
import { ArrowRight, Instagram } from "lucide-react";
import heroSilver from "@/assets/hero-silver.jpg";

// Importações atualizadas para usar a sua API
import { getProducts } from "@/services/productService";
import { getHeroConfig, type HeroConfigDto } from "@/services/heroService";
import type { Product } from "@/types/product";
import { ProductCard } from "@/components/product-card";
import { Button } from "@/components/ui/button";

/** Textos padrão usados enquanto o banner configurável não carrega. */
const DEFAULT_HERO: HeroConfigDto = {
  collectionLabel: "Coleção 01 · Estado líquido",
  title: "Prata em movimento.",
  subtitle: "Formas livres, brilho intenso e peças que acompanham cada versão de você.",
  imageUrl: null,
};

/** Ícone da marca WhatsApp (o lucide não inclui ícones de marcas). */
function WhatsAppIcon({ className }: { className?: string }) {
  return (
    <svg
      viewBox="0 0 24 24"
      fill="currentColor"
      aria-hidden="true"
      focusable="false"
      className={className}
    >
      <path d="M17.472 14.382c-.297-.149-1.758-.867-2.03-.967-.273-.099-.471-.148-.67.15-.197.297-.767.966-.94 1.164-.173.199-.347.223-.644.075-.297-.15-1.255-.463-2.39-1.475-.883-.788-1.48-1.761-1.653-2.059-.173-.297-.018-.458.13-.606.134-.133.298-.347.446-.52.149-.174.198-.298.298-.497.099-.198.05-.371-.025-.52-.075-.149-.669-1.612-.916-2.207-.242-.579-.487-.5-.669-.51-.173-.008-.371-.01-.57-.01-.198 0-.52.074-.792.372-.272.297-1.04 1.016-1.04 2.479 0 1.462 1.065 2.875 1.213 3.074.149.198 2.096 3.2 5.077 4.487.709.306 1.262.489 1.694.625.712.227 1.36.195 1.872.118.571-.085 1.758-.719 2.006-1.413.248-.694.248-1.289.173-1.413-.074-.124-.272-.198-.57-.347m-5.421 7.403h-.004a9.87 9.87 0 0 1-5.031-1.378l-.361-.214-3.741.982.998-3.648-.235-.374a9.86 9.86 0 0 1-1.51-5.26c.001-5.45 4.436-9.884 9.888-9.884 2.64 0 5.122 1.03 6.988 2.898a9.825 9.825 0 0 1 2.893 6.994c-.003 5.45-4.437 9.884-9.885 9.884m8.413-18.297A11.815 11.815 0 0 0 12.05 0C5.495 0 .16 5.335.157 11.892c0 2.096.547 4.142 1.588 5.945L.057 24l6.305-1.654a11.882 11.882 0 0 0 5.683 1.448h.005c6.554 0 11.89-5.335 11.893-11.893a11.821 11.821 0 0 0-3.48-8.413" />
    </svg>
  );
}

export const Route = createFileRoute("/")({
  head: () => ({
    meta: [
      { title: "PRATA — Joias em Prata 925" },
      {
        name: "description",
        content: "Joias de prata autorais, marcantes e feitas para usar do seu jeito.",
      },
      { property: "og:title", content: "PRATA — Joias em Prata 925" },
      { property: "og:description", content: "Prata que acompanha seu ritmo e expressa quem você é." },
      { property: "og:type", content: "website" },
      { name: "twitter:card", content: "summary_large_image" },
    ],
  }),
  component: Index,
});

function Index() {
  // Estado para armazenar as joias que vêm do banco de dados
  const [recentProducts, setRecentProducts] = useState<Product[]>([]);

  // Banner configurável pelo admin (fallback nos textos padrão da marca)
  const [hero, setHero] = useState<HeroConfigDto>(DEFAULT_HERO);
  const [heroImageFailed, setHeroImageFailed] = useState(false);

  // Busca as 4 joias marcadas como lançamento ao abrir a página
  useEffect(() => {
    getProducts({ page: 0, size: 4, featured: true })
      .then((page) => setRecentProducts(page.content))
      .catch((err) => console.error("Erro ao carregar lançamentos:", err));
  }, []);

  // Busca o banner principal configurado no painel administrativo
  useEffect(() => {
    getHeroConfig()
      .then((config) => setHero({ ...DEFAULT_HERO, ...config }))
      .catch((err) => console.error("Erro ao carregar o banner da home:", err));
  }, []);

  const heroImage =
    !heroImageFailed && hero.imageUrl && hero.imageUrl.trim().length > 0
      ? hero.imageUrl
      : heroSilver;

  return (
    <main>
      <section className="relative min-h-[calc(100svh-7rem)] overflow-hidden bg-primary text-primary-foreground">
        <img
          src={heroImage}
          alt="Mulher usando colares e brincos de prata"
          width={1200}
          height={1504}
          onError={() => setHeroImageFailed(true)}
          className="absolute inset-0 h-full w-full object-cover object-center sm:object-[center_32%] lg:left-auto lg:w-[58%]"
        />
        <div className="absolute inset-0 bg-gradient-to-r from-primary via-primary/75 to-transparent lg:right-[42%]" />
        <div className="relative mx-auto flex min-h-[calc(100svh-7rem)] max-w-[1440px] items-end px-5 pb-16 pt-24 sm:px-8 lg:items-center lg:px-12 lg:pb-20">
          <div className="max-w-2xl">
            <p className="mb-5 text-[11px] font-bold uppercase tracking-[0.3em] text-gold">
              {hero.collectionLabel}
            </p>
            <h1 className="text-balance text-7xl font-medium leading-[0.82] sm:text-8xl lg:text-[9rem]">
              {hero.title}
            </h1>
            <p className="mt-7 max-w-md text-base leading-7 text-primary-foreground/75">
              {hero.subtitle}
            </p>
            <Button asChild variant="gold" size="lg" className="mt-8">
              <Link to="/catalogo">
                Conhecer coleção <ArrowRight />
              </Link>
            </Button>
          </div>
        </div>
      </section>
      <section className="mx-auto max-w-[1440px] px-5 py-20 sm:px-8 lg:px-12 lg:py-28">
        <div className="mb-12 flex items-end justify-between gap-6">
          <div>
            <p className="text-[11px] font-bold uppercase tracking-[0.25em] text-gold">
              Chegaram agora
            </p>
            <h2 className="mt-3 text-5xl font-medium sm:text-7xl">Lançamentos</h2>
          </div>
          <Link
            to="/catalogo"
            className="hidden items-center gap-2 text-xs font-bold uppercase tracking-widest sm:flex"
          >
            Ver tudo <ArrowRight className="size-4" />
          </Link>
        </div>
        <div className="grid grid-cols-2 gap-x-4 gap-y-10 lg:grid-cols-4 lg:gap-6">
          {/* Loop usando os produtos reais vindos do estado recentProducts */}
          {recentProducts.map((product, index) => (
            <ProductCard key={product.id} product={product} priority={index < 2} />
          ))}
        </div>
      </section>
      <section className="bg-primary text-primary-foreground">
        <div className="mx-auto flex max-w-[1440px] flex-col gap-10 px-5 py-20 sm:px-8 lg:flex-row lg:items-end lg:justify-between lg:px-12 lg:py-28">
          <div>
            <p className="text-[11px] font-bold uppercase tracking-[0.3em] text-gold">
              Atendimento
            </p>
            <h2 className="mt-4 text-balance text-5xl leading-[0.95] sm:text-6xl">
              Entre em contato
            </h2>
            <p className="mt-6 max-w-md leading-7 text-primary-foreground/65">
              Tire dúvidas sobre peças, tamanhos e entrega. Fale com a gente pelo WhatsApp ou
              acompanhe as novidades no Instagram.
            </p>
          </div>
          <div className="flex flex-wrap items-center gap-3">
            <Button asChild variant="gold" size="lg">
              <a href="https://wa.me/5582999999999" target="_blank" rel="noopener noreferrer">
                <WhatsAppIcon />
                Falar no WhatsApp
              </a>
            </Button>
            <Button
              asChild
              variant="outline"
              size="lg"
              className="border-primary-foreground/30 bg-transparent text-primary-foreground hover:bg-primary-foreground/10 hover:text-primary-foreground"
            >
              <a href="https://instagram.com" target="_blank" rel="noopener noreferrer">
                <Instagram />
                Instagram
              </a>
            </Button>
          </div>
        </div>
      </section>
    </main>
  );
}
