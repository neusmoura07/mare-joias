import { httpGet, httpPatch, httpPost, httpPut } from "@/lib/http";

/** Alinhado ao CategoryResponseDTO do backend. */
export interface CategoryDto {
  id: string;
  name: string;
  slug: string;
  isActive: boolean;
}

/** Payload aceito por `POST /categories` e `PUT /categories/{id}`. */
export interface CategoryPayload {
  name: string;
  slug: string;
}

const toArray = (data: CategoryDto[] | null | undefined): CategoryDto[] =>
  Array.isArray(data) ? data : [];

/** Categorias ativas (endpoint público usado pelo catálogo). */
export async function getCategories(): Promise<CategoryDto[]> {
  const data = await httpGet<CategoryDto[]>("/categories", {
    errorMessage: "Não foi possível carregar as categorias.",
  });

  return toArray(data);
}

/** Todas as categorias (ativas e inativas) para o painel administrativo. */
export async function getAdminCategories(token: string): Promise<CategoryDto[]> {
  const data = await httpGet<CategoryDto[]>("/categories/todos", {
    auth: true,
    token,
    errorMessage: "Não foi possível carregar as categorias.",
  });

  return toArray(data);
}

export async function createCategory(
  payload: CategoryPayload,
  token: string
): Promise<CategoryDto> {
  return httpPost<CategoryDto>("/categories", payload, {
    auth: true,
    token,
    errorMessage: "Não foi possível criar a categoria.",
  });
}

export async function updateCategory(
  id: string,
  payload: CategoryPayload,
  token: string
): Promise<void> {
  await httpPut<void>(`/categories/${encodeURIComponent(id)}`, payload, {
    auth: true,
    token,
    errorMessage: "Não foi possível atualizar a categoria.",
  });
}

export async function activateCategory(id: string, token: string): Promise<void> {
  await httpPatch<void>(`/categories/${encodeURIComponent(id)}/activate`, undefined, {
    auth: true,
    token,
    errorMessage: "Não foi possível ativar a categoria.",
  });
}

export async function deactivateCategory(id: string, token: string): Promise<void> {
  await httpPatch<void>(`/categories/${encodeURIComponent(id)}/deactivate`, undefined, {
    auth: true,
    token,
    errorMessage: "Não foi possível desativar a categoria.",
  });
}
