import { httpGet, httpPatch, httpPost, httpPut } from "@/lib/http";

export type DiscountType = "PERCENTAGE" | "FIXED";

/** Alinhado ao CouponDTO do backend. */
export interface CouponDto {
  id: string;
  code: string;
  discountType: DiscountType;
  discountValue: number;
  firstPurchaseOnly: boolean;
  minOrderCents: number;
  maxUses: number | null;
  currentUses: number;
  expiresAt: string | null;
  isActive: boolean;
  createdAt: string;
}

/** Payload aceito por `POST /admin/coupons` e `PUT /admin/coupons/{id}`. */
export interface CouponPayload {
  code: string;
  discountType: DiscountType;
  discountValue: number;
  firstPurchaseOnly: boolean;
  minOrderCents: number;
  maxUses: number | null;
  expiresAt: string | null;
  isActive: boolean;
}

/** Alinhado ao CouponValidationResponseDTO do backend. */
export interface CouponValidationResponseDto {
  valid: boolean;
  code: string;
  discountCents: number;
  finalTotalCents: number;
  message: string;
}

/** Valida o cupom para o cliente autenticado (rota exige autenticação). */
export async function validateCoupon(
  code: string,
  subtotalCents: number,
  token: string
): Promise<CouponValidationResponseDto> {
  const params = new URLSearchParams({
    code: code.trim().toUpperCase(),
    subtotalCents: String(Math.max(0, Math.round(subtotalCents))),
  });

  return httpGet<CouponValidationResponseDto>(`/coupons/validate?${params.toString()}`, {
    auth: true,
    token,
    errorMessage: "Não foi possível validar o cupom.",
  });
}

/** Todos os cupons (ativos e inativos) para o painel administrativo. */
export async function getAdminCoupons(token: string): Promise<CouponDto[]> {
  const data = await httpGet<CouponDto[]>("/admin/coupons", {
    auth: true,
    token,
    errorMessage: "Não foi possível carregar os cupons.",
  });

  return Array.isArray(data) ? data : [];
}

export async function createAdminCoupon(
  payload: CouponPayload,
  token: string
): Promise<CouponDto> {
  return httpPost<CouponDto>("/admin/coupons", payload, {
    auth: true,
    token,
    errorMessage: "Não foi possível criar o cupom.",
  });
}

export async function updateAdminCoupon(
  id: string,
  payload: CouponPayload,
  token: string
): Promise<CouponDto> {
  return httpPut<CouponDto>(`/admin/coupons/${encodeURIComponent(id)}`, payload, {
    auth: true,
    token,
    errorMessage: "Não foi possível atualizar o cupom.",
  });
}

export async function activateAdminCoupon(id: string, token: string): Promise<void> {
  await httpPatch<void>(`/admin/coupons/${encodeURIComponent(id)}/activate`, undefined, {
    auth: true,
    token,
    errorMessage: "Não foi possível ativar o cupom.",
  });
}

export async function deactivateAdminCoupon(id: string, token: string): Promise<void> {
  await httpPatch<void>(`/admin/coupons/${encodeURIComponent(id)}/deactivate`, undefined, {
    auth: true,
    token,
    errorMessage: "Não foi possível desativar o cupom.",
  });
}
