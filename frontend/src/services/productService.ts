import { ApiHttpError, httpDelete, httpGet, httpPatch, httpPost } from "@/lib/http";
import type { ProductDetail, ProductImageItem, ProductSize } from "@/types/product";

/**
 * O TanStack Router (`produto.$slug`) acessa `sizes[0]` apenas depois de `sizes.length > 0`.
 * A tupla reflete esse contrato sem alterar o payload real da API.
 */
export type ProductDetailResponse = Omit<ProductDetail, "sizes"> & {
  sizes: [ProductSize, ...ProductSize[]];
};

export interface ProductsQuery {
  page?: number;
  size?: number;
  name?: string;
  categorySlug?: string;
  featured?: boolean;
}

/**
 * `src/routes/produto.$slug.tsx` (fora do escopo das T08/T09) declara
 * `let relatedProducts = []` e atribui o retorno desta função dentro de um
 * `try`. Com retorno fortemente tipado o TypeScript passa a reportar
 * TS7034/TS7005 nessa rota, que não pode ser editada nestas tarefas. Mantemos o
 * retorno deliberadamente sem tipagem (mesmo contrato anterior) para não
 * introduzir erros fora dos arquivos permitidos.
 */
// eslint-disable-next-line @typescript-eslint/no-explicit-any
type ProductsPageResponse = any;

/**
 * Busca produtos paginados.
 *
 * Aceita a assinatura legada `(page, size)` — usada por `index.tsx` e
 * `produto.$slug.tsx` — e a forma com filtros:
 * `{ page?, size?, name?, categorySlug? }`.
 */
export function getProducts(page?: number, size?: number): Promise<ProductsPageResponse>;
export function getProducts(filters: ProductsQuery): Promise<ProductsPageResponse>;
export async function getProducts(
  pageOrFilters: number | ProductsQuery = 0,
  size = 10
): Promise<ProductsPageResponse> {
  const filters: ProductsQuery =
    typeof pageOrFilters === "number"
      ? { page: pageOrFilters, size }
      : pageOrFilters;

  const params = new URLSearchParams();
  params.set("page", String(filters.page ?? 0));
  params.set("size", String(filters.size ?? 10));

  const name = filters.name?.trim();
  if (name) params.set("name", name);

  const categorySlug = filters.categorySlug?.trim();
  if (categorySlug) params.set("categorySlug", categorySlug);

  if (filters.featured !== undefined) {
    params.set("featured", String(filters.featured));
  }

  return httpGet(`/products?${params.toString()}`, {
    errorMessage: "Erro ao carregar o catálogo",
  });
}

export async function getProductBySlug(slug: string): Promise<ProductDetailResponse> {
  try {
    return await httpGet<ProductDetailResponse>(`/products/${encodeURIComponent(slug)}`, {
      errorMessage: "Erro ao buscar a joia",
    });
  } catch (error) {
    if (error instanceof ApiHttpError && error.status === 404) {
      throw new Error("NOT_FOUND");
    }

    throw error;
  }
}

export interface CreateProductSizePayload {
  sizeName: string;
  stockQuantity: number;
  color?: string | null;
}

/** Cria uma variação (tamanho + cor/banho opcional) do produto (exclusivo ADMIN). */
export async function createProductSize(
  productId: string,
  payload: CreateProductSizePayload
): Promise<void> {
  return httpPost<void>(`/products/${productId}/sizes`, payload, {
    auth: true,
    errorMessage: "Erro ao adicionar tamanho.",
  });
}

/** Envia uma imagem para a galeria do produto (exclusivo ADMIN). */
export async function uploadProductGalleryImage(
  productId: string,
  file: File,
  token: string
): Promise<ProductImageItem> {
  const formData = new FormData();
  formData.append("file", file);

  return httpPost<ProductImageItem>(`/products/${productId}/images`, formData, {
    auth: true,
    token,
    errorMessage: "Não foi possível enviar a imagem para a galeria.",
  });
}

/** Remove uma imagem da galeria do produto (exclusivo ADMIN). */
export async function deleteProductGalleryImage(
  productId: string,
  imageId: string,
  token: string
): Promise<void> {
  return httpDelete<void>(`/products/${productId}/images/${imageId}`, {
    auth: true,
    token,
    errorMessage: "Não foi possível remover a imagem da galeria.",
  });
}

/** Define uma imagem da galeria como foto principal/capa (exclusivo ADMIN). */
export async function setPrimaryProductImage(
  productId: string,
  imageId: string,
  token: string
): Promise<ProductImageItem[]> {
  return httpPatch<ProductImageItem[]>(`/products/${productId}/images/${imageId}/primary`, undefined, {
    auth: true,
    token,
    errorMessage: "Não foi possível definir a imagem principal.",
  });
}
