import { httpGet, httpPatch, httpPost, httpPut } from "@/lib/http";

/** Alinhado ao ShippingQuoteDTO do backend. */
export interface ShippingQuoteDto {
  zipCode: string;
  cityName: string | null;
  state: string | null;
  available: boolean;
  feeCents: number | null;
  message: string | null;
}

/** Alinhado ao ShippingCityDTO do backend. */
export interface ShippingCityDto {
  id: string;
  cityName: string;
  state: string;
  feeCents: number;
  isActive: boolean;
}

/** Payload aceito por `POST /admin/shipping/cities` e `PUT /admin/shipping/cities/{id}`. */
export interface ShippingCityPayload {
  cityName: string;
  state: string;
  feeCents: number;
}

const toArray = (data: ShippingCityDto[] | null | undefined): ShippingCityDto[] =>
  Array.isArray(data) ? data : [];

/** Consulta a taxa fixa de entrega para um CEP (endpoint público). */
export async function getShippingQuote(zipCode: string): Promise<ShippingQuoteDto> {
  const digits = zipCode.replace(/\D/g, "");
  const params = new URLSearchParams({ zipCode: digits });

  return httpGet<ShippingQuoteDto>(`/shipping/quote?${params.toString()}`, {
    errorMessage: "Não foi possível calcular o frete para este CEP.",
  });
}

/** Todas as cidades atendidas (ativas e inativas) para o painel administrativo. */
export async function getAdminShippingCities(token: string): Promise<ShippingCityDto[]> {
  const data = await httpGet<ShippingCityDto[]>("/admin/shipping/cities", {
    auth: true,
    token,
    errorMessage: "Não foi possível carregar as cidades atendidas.",
  });

  return toArray(data);
}

export async function createShippingCity(
  payload: ShippingCityPayload,
  token: string
): Promise<ShippingCityDto> {
  return httpPost<ShippingCityDto>("/admin/shipping/cities", payload, {
    auth: true,
    token,
    errorMessage: "Não foi possível criar a cidade atendida.",
  });
}

export async function updateShippingCity(
  id: string,
  payload: ShippingCityPayload,
  token: string
): Promise<ShippingCityDto> {
  return httpPut<ShippingCityDto>(`/admin/shipping/cities/${encodeURIComponent(id)}`, payload, {
    auth: true,
    token,
    errorMessage: "Não foi possível atualizar a cidade atendida.",
  });
}

export async function activateShippingCity(id: string, token: string): Promise<void> {
  await httpPatch<void>(`/admin/shipping/cities/${encodeURIComponent(id)}/activate`, undefined, {
    auth: true,
    token,
    errorMessage: "Não foi possível ativar a cidade atendida.",
  });
}

export async function deactivateShippingCity(id: string, token: string): Promise<void> {
  await httpPatch<void>(`/admin/shipping/cities/${encodeURIComponent(id)}/deactivate`, undefined, {
    auth: true,
    token,
    errorMessage: "Não foi possível desativar a cidade atendida.",
  });
}
