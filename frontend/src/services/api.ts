import { ApiHttpError, httpDelete, httpGet, httpPost } from "../lib/http";

export { ApiHttpError };

export interface AddressCreatePayload {
  zipCode: string;
  street: string;
}

/** Alinhado ao AddressResponseDTO do backend. */
export interface AddressDto {
  id: string;
  zipCode: string;
  street: string;
}

export interface CheckoutRequestPayload {
  addressId: string;
  items: {
    sizeId: string;
    quantity: number;
  }[];
  couponCode?: string | null;
}

export type CheckoutRequestDto = CheckoutRequestPayload;

export interface CheckoutResponseData {
  orderId: string;
  paymentUrl: string;
}

export interface LoginPayload {
  email: string;
  password: string;
}

export interface LoginResponseData {
  token: string;
}

/** Alinhado ao RegisterDTO do backend (sem `role` — o servidor sempre cria CUSTOMER). */
export interface RegisterPayload {
  name: string;
  email: string;
  password: string;
  cpf: string;
}

export interface OrderItemDto {
  id: string;
  productNameSnapshot: string;
  unitPriceCentsSnapshot: number;
  size: string;
  color?: string | null;
  quantity: number;
}

/** Alinhado ao OrderHistoryDTO do backend. */
export interface OrderDto {
  id: string;
  status: string;
  totalAmountCents: number;
  shippingFeeCents: number;
  discountCents?: number;
  couponCode?: string | null;
  shippingAddress: string;
  createdAt: string;
  items: OrderItemDto[];
}

/** Alinhado ao OrderPaymentSyncDTO do backend. */
export interface OrderPaymentSyncDto {
  orderId: string;
  status: string;
  paymentGatewayId?: string | null;
}

/** Alinhado ao ProductSummaryDTO do backend (campos opcionais podem vir `null`). */
export interface ProductSummaryDto {
  id: string;
  sku: string;
  name: string;
  slug: string;
  description: string;
  material: string;
  priceCents: number;
  imageUrl: string | null;
  stockQuantity: number;
  isActive: boolean;
  categoryName: string | null;
  categorySlug: string | null;
}

/** Página padrão do Spring Data (`Page<T>`). */
export interface PageDto<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
}

export async function getCustomerAddresses(token: string): Promise<AddressDto[]> {
  const data = await httpGet<AddressDto[]>("/customers/me/addresses", {
    auth: true,
    token,
    errorMessage: "Não foi possível carregar seus endereços.",
  });

  return Array.isArray(data) ? data : [];
}

export async function deleteCustomerAddress(addressId: string, token: string): Promise<void> {
  await httpDelete<void>(`/customers/me/addresses/${addressId}`, {
    auth: true,
    token,
    errorMessage: "Não foi possível remover o endereço.",
  });
}

export async function createCustomerAddress(
  payload: AddressCreatePayload,
  token: string
): Promise<string> {
  const data = await httpPost<{ addressId?: string; id?: string }>(
    "/customers/me/addresses",
    payload,
    {
      auth: true,
      token,
      errorMessage: "Erro ao salvar o endereço de entrega.",
    }
  );

  // Suporta tanto { addressId: "..." } quanto { id: "..." }
  const createdId = data?.addressId || data?.id;

  if (!createdId) {
    throw new Error("ID do endereço não retornado pelo servidor.");
  }

  return createdId;
}

export async function createCheckoutSession(
  payload: CheckoutRequestPayload,
  token: string
): Promise<CheckoutResponseData> {
  return httpPost<CheckoutResponseData>("/checkout", payload, {
    auth: true,
    token,
    errorMessage: "Erro ao iniciar o pagamento com o Mercado Pago.",
  });
}

export async function loginUser(payload: LoginPayload): Promise<LoginResponseData> {
  const data = await httpPost<{ token?: string }>("/auth/login", payload, {
    errorMessage: "E-mail ou senha inválidos.",
  });

  const token = data?.token;

  if (typeof token !== "string" || token.trim().length === 0) {
    throw new ApiHttpError("Resposta de autenticação inválida.", 200);
  }

  return { token };
}

export async function registerUser(payload: RegisterPayload): Promise<void> {
  await httpPost<void>("/auth/register", payload, {
    errorMessage: "Não foi possível concluir o cadastro.",
  });
}

export async function getMyOrders(token: string): Promise<OrderDto[]> {
  const data = await httpGet<OrderDto[]>("/orders/my-orders", {
    auth: true,
    token,
    errorMessage: "Não foi possível carregar seus pedidos.",
  });

  return Array.isArray(data) ? data : [];
}

export async function syncOrderPayment(
  orderId: string,
  token: string,
  paymentId?: string
): Promise<OrderPaymentSyncDto> {
  return httpPost<OrderPaymentSyncDto>(
    `/payments/orders/${orderId}/sync`,
    paymentId ? { paymentId } : undefined,
    {
      auth: true,
      token,
      errorMessage: "Não foi possível verificar o pagamento.",
    }
  );
}

export async function getAdminOrders(token: string): Promise<OrderDto[]> {
  const data = await httpGet<OrderDto[]>("/admin/orders", {
    auth: true,
    token,
    errorMessage: "Não foi possível carregar os pedidos.",
  });

  return Array.isArray(data) ? data : [];
}

export async function getAdminProducts(token: string): Promise<ProductSummaryDto[]> {
  const data = await httpGet<PageDto<ProductSummaryDto> | ProductSummaryDto[]>(
    "/products/todos?size=50",
    {
      auth: true,
      token,
      errorMessage: "Não foi possível carregar o catálogo.",
    }
  );

  if (Array.isArray(data)) return data;

  return data?.content ?? [];
}
