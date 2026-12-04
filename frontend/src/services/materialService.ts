import { httpGet, httpPatch, httpPost, httpPut } from "@/lib/http";

/** Alinhado ao MaterialResponseDTO do backend. */
export interface MaterialDto {
  id: string;
  name: string;
  slug: string;
  isActive: boolean;
}

/** Payload aceito por `POST /materials` e `PUT /materials/{id}`. */
export interface MaterialPayload {
  name: string;
  slug: string;
}

const toArray = (data: MaterialDto[] | null | undefined): MaterialDto[] =>
  Array.isArray(data) ? data : [];

/** Materiais ativos (endpoint público usado pelo catálogo e cadastro de produtos). */
export async function getMaterials(): Promise<MaterialDto[]> {
  const data = await httpGet<MaterialDto[]>("/materials", {
    errorMessage: "Não foi possível carregar os materiais.",
  });

  return toArray(data);
}

/** Todos os materiais (ativos e inativos) para o painel administrativo. */
export async function getAdminMaterials(token: string): Promise<MaterialDto[]> {
  const data = await httpGet<MaterialDto[]>("/materials/todos", {
    auth: true,
    token,
    errorMessage: "Não foi possível carregar os materiais.",
  });

  return toArray(data);
}

export async function createMaterial(
  payload: MaterialPayload,
  token: string
): Promise<MaterialDto> {
  return httpPost<MaterialDto>("/materials", payload, {
    auth: true,
    token,
    errorMessage: "Não foi possível criar o material.",
  });
}

export async function updateMaterial(
  id: string,
  payload: MaterialPayload,
  token: string
): Promise<void> {
  await httpPut<void>(`/materials/${encodeURIComponent(id)}`, payload, {
    auth: true,
    token,
    errorMessage: "Não foi possível atualizar o material.",
  });
}

export async function activateMaterial(id: string, token: string): Promise<void> {
  await httpPatch<void>(`/materials/${encodeURIComponent(id)}/activate`, undefined, {
    auth: true,
    token,
    errorMessage: "Não foi possível ativar o material.",
  });
}

export async function deactivateMaterial(id: string, token: string): Promise<void> {
  await httpPatch<void>(`/materials/${encodeURIComponent(id)}/deactivate`, undefined, {
    auth: true,
    token,
    errorMessage: "Não foi possível desativar o material.",
  });
}
