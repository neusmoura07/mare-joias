import { describe, expect, it, vi, beforeEach } from "vitest";
import { render, screen } from "@testing-library/react";
import { getProducts } from "@/services/productService";
import { httpGet } from "@/lib/http";
import { ProductTable } from "@/components/admin/ProductTable";

vi.mock("@/lib/http", async (importOriginal) => {
  const actual = await importOriginal<typeof import("@/lib/http")>();
  return {
    ...actual,
    httpGet: vi.fn(),
  };
});

vi.mock("@tanstack/react-router", () => ({
  Link: ({ children, to }: { children: React.ReactNode; to: string }) => (
    <a href={to}>{children}</a>
  ),
}));

const mockedHttpGet = vi.mocked(httpGet);

describe("Lançamentos (isFeatured)", () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it("envia featured=true na query string quando getProducts recebe { featured: true }", async () => {
    mockedHttpGet.mockResolvedValueOnce({ content: [] });

    await getProducts({ page: 0, size: 4, featured: true });

    expect(mockedHttpGet).toHaveBeenCalledWith(
      "/products?page=0&size=4&featured=true",
      expect.objectContaining({ errorMessage: "Erro ao carregar o catálogo" })
    );
  });

  it("não envia featured na query string quando não informado", async () => {
    mockedHttpGet.mockResolvedValueOnce({ content: [] });

    await getProducts({ page: 0, size: 10 });

    expect(mockedHttpGet).toHaveBeenCalledWith(
      "/products?page=0&size=10",
      expect.objectContaining({ errorMessage: "Erro ao carregar o catálogo" })
    );
  });

  it("exibe badge 'Lançamento' na ProductTable apenas para produtos com isFeatured=true", () => {
    render(
      <ProductTable
        loading={false}
        onActivate={vi.fn()}
        onDeactivate={vi.fn()}
        produtos={[
          {
            id: "1",
            name: "Anel Maré",
            sku: "AN-001",
            priceCents: 19900,
            stockQuantity: 5,
            imageUrl: null,
            isActive: true,
            isFeatured: true,
            categoryName: "Anéis",
          },
          {
            id: "2",
            name: "Brinco Sol",
            sku: "BR-002",
            priceCents: 14900,
            stockQuantity: 3,
            imageUrl: null,
            isActive: true,
            isFeatured: false,
            categoryName: "Brincos",
          },
        ]}
      />
    );

    const badges = screen.getAllByText("Lançamento");
    expect(badges).toHaveLength(1);
    expect(screen.getByText("Anel Maré")).toBeInTheDocument();
    expect(screen.getByText("Brinco Sol")).toBeInTheDocument();
  });
});
