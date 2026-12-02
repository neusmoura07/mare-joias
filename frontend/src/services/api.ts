

const API_BASE_URL = "http://localhost:8080/api/v1";

/**
 * Erro HTTP tipado com o status da resposta, permitindo decisões de fluxo (401/403/400).
 */
export class ApiHttpError extends Error {
  readonly status: number;

  constructor(message: string, status: number) {
    super(message);
    this.name = "ApiHttpError";
    this.status = status;
  }
}

export interface AddressCreatePayload {
  zipCode: string;
  street: string;
}

export interface CheckoutRequestPayload {
  addressId: string;
  items: {
    sizeId: string;
    quantity: number;
  }[];
}

export interface CheckoutResponseData {
  orderId: string;
  paymentUrl: string;
}

export async function createCustomerAddress(
  payload: AddressCreatePayload,
  token: string
): Promise<string> {
  const response = await fetch(`${API_BASE_URL}/customers/me/addresses`, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      Authorization: `Bearer ${token}`,
    },
    body: JSON.stringify(payload),
  });

  if (!response.ok) {
    throw new Error("Erro ao salvar o endereço de entrega.");
  }

  const data = await response.json();
  // Suporta tanto { addressId: "..." } quanto { id: "..." }
  const createdId = data.addressId || data.id;

  if (!createdId) {
    throw new Error("ID do endereço não retornado pelo servidor.");
  }

  return createdId;
}

export async function createCheckoutSession(
  payload: CheckoutRequestPayload,
  token: string
): Promise<CheckoutResponseData> {
  const response = await fetch(`${API_BASE_URL}/checkout`, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      Authorization: `Bearer ${token}`,
    },
    body: JSON.stringify(payload),
  });

  if (!response.ok) {
    const errorData = await response.json().catch(() => null);
    throw new Error(errorData?.message || "Erro ao iniciar o pagamento com o Mercado Pago.");
  }

  return response.json();
}

// ---------------------------------------------------------------------------
// Autenticação (identity)
// ---------------------------------------------------------------------------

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

// ---------------------------------------------------------------------------
// Pedidos (checkout) e catálogo administrativo
// ---------------------------------------------------------------------------

export interface OrderItemDto {
  id: string;
  productNameSnapshot: string;
  unitPriceCentsSnapshot: number;
  size: string;
  quantity: number;
}

/** Alinhado ao OrderHistoryDTO do backend. */
export interface OrderDto {
  id: string;
  status: string;
  totalAmountCents: number;
  shippingFeeCents: number;
  shippingAddress: string;
  createdAt: string;
  items: OrderItemDto[];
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

const readErrorMessage = async (response: Response, fallback: string): Promise<string> => {
  const data: unknown = await response.json().catch(() => null);

  if (typeof data === "object" && data !== null) {
    const message = (data as Record<string, unknown>)["message"];

    if (typeof message === "string" && message.trim().length > 0) {
      return message;
    }
  }

  return fallback;
};

const authHeaders = (token: string): HeadersInit => ({
  Authorization: `Bearer ${token}`,
});

export async function loginUser(payload: LoginPayload): Promise<LoginResponseData> {
  const response = await fetch(`${API_BASE_URL}/auth/login`, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
    },
    body: JSON.stringify(payload),
  });

  if (!response.ok) {
    throw new ApiHttpError(
      await readErrorMessage(response, "E-mail ou senha inválidos."),
      response.status
    );
  }

  const data: unknown = await response.json();
  const token =
    typeof data === "object" && data !== null
      ? (data as Record<string, unknown>)["token"]
      : undefined;

  if (typeof token !== "string" || token.trim().length === 0) {
    throw new ApiHttpError("Resposta de autenticação inválida.", response.status);
  }

  return { token };
}

export async function registerUser(payload: RegisterPayload): Promise<void> {
  const response = await fetch(`${API_BASE_URL}/auth/register`, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
    },
    body: JSON.stringify(payload),
  });

  if (!response.ok) {
    throw new ApiHttpError(
      await readErrorMessage(response, "Não foi possível concluir o cadastro."),
      response.status
    );
  }
}

export async function getMyOrders(token: string): Promise<OrderDto[]> {
  const response = await fetch(`${API_BASE_URL}/orders/my-orders`, {
    headers: authHeaders(token),
  });

  if (!response.ok) {
    throw new ApiHttpError(
      await readErrorMessage(response, "Não foi possível carregar seus pedidos."),
      response.status
    );
  }

  const data: unknown = await response.json();

  return Array.isArray(data) ? (data as OrderDto[]) : [];
}

export async function getAdminOrders(token: string): Promise<OrderDto[]> {
  const response = await fetch(`${API_BASE_URL}/admin/orders`, {
    headers: authHeaders(token),
  });

  if (!response.ok) {
    throw new ApiHttpError(
      await readErrorMessage(response, "Não foi possível carregar os pedidos."),
      response.status
    );
  }

  const data: unknown = await response.json();

  return Array.isArray(data) ? (data as OrderDto[]) : [];
}

export async function getAdminProducts(token: string): Promise<ProductSummaryDto[]> {
  const response = await fetch(`${API_BASE_URL}/products/todos?size=50`, {
    headers: authHeaders(token),
  });

  if (!response.ok) {
    throw new ApiHttpError(
      await readErrorMessage(response, "Não foi possível carregar o catálogo."),
      response.status
    );
  }

  const data: unknown = await response.json();

  if (Array.isArray(data)) return data as ProductSummaryDto[];

  if (typeof data === "object" && data !== null) {
    const content = (data as Record<string, unknown>)["content"];

    if (Array.isArray(content)) return content as ProductSummaryDto[];
  }

  return [];
}