import { ApiHttpError, httpGet } from "@/lib/http";
import type { ProductDetail, ProductSize } from "@/types/product";

/**
 * O TanStack Router (`produto.$slug`) acessa `sizes[0]` apenas depois de `sizes.length > 0`.
 * A tupla reflete esse contrato sem alterar o payload real da API.
 */
export type ProductDetailResponse = Omit<ProductDetail, "sizes"> & {
  sizes: [ProductSize, ...ProductSize[]];
};

/**
 * `src/routes/produto.$slug.tsx` (fora do escopo da T08) declara
 * `let relatedProducts = []` e atribui o retorno desta função dentro de um
 * `try`. Com retorno fortemente tipado o TypeScript passa a reportar
 * TS7034/TS7005 nessa rota, que não pode ser editada nesta tarefa. Mantemos o
 * retorno deliberadamente sem tipagem (mesmo contrato anterior) para não
 * introduzir erros fora dos arquivos permitidos.
 */
// eslint-disable-next-line @typescript-eslint/no-explicit-any
export async function getProducts(page = 0, size = 10): Promise<any> {
  return httpGet(`/products?page=${page}&size=${size}`, {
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
