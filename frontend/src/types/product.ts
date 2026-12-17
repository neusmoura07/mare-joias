// Mapeia o ProductSizeDTO do Java
export interface ProductSize {
  id: string;
  sizeName: string;
  stockQuantity: number;
  color?: string | null;
}

// Mapeia o ProductSummaryDTO do Java (Usado no Catálogo/Página Inicial)
export interface Product {
  id: string;
  sku: string;
  name: string;
  slug: string;
  description: string;
  material: string;
  priceCents: number;
  imageUrl: string;
  stockQuantity: number;
  isActive: boolean;
  isFeatured?: boolean;
  categoryName: string;
  categorySlug: string;
}

// Mapeia o ProductImageDTO do Java
export interface ProductImageItem {
  id: string;
  imageUrl: string;
  displayOrder: number;
}

// Mapeia o ProductDetailDTO do Java (Usado na Página de Detalhes da Joia)
export interface ProductDetail extends Product {
  materialId?: string | null;
  sizes: ProductSize[];
  images?: ProductImageItem[];
}

// Interface genérica para mapear o Page<T> do Spring Boot
export interface Page<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  size: number;
  number: number;
}