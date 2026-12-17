import { createContext, useContext, useEffect, useMemo, useState, type ReactNode } from "react";
import type { Product } from "@/types/product";

export interface CartItem {
  product: Product;
  size: string;
  sizeId: string;
  quantity: number;
  color?: string | null;
}

const normalizeColor = (color?: string | null): string | null => {
  const trimmed = color?.trim();
  return trimmed ? trimmed : null;
};

const sameColor = (a?: string | null, b?: string | null): boolean =>
  normalizeColor(a) === normalizeColor(b);

interface CartContextValue {
  items: CartItem[];
  isOpen: boolean;
  itemCount: number;
  subtotal: number;
  addItem: (
    product: Product,
    size: string,
    sizeId: string,
    quantity?: number,
    color?: string | null
  ) => void;
  removeItem: (productId: string, size: string, color?: string | null) => void;
  updateQuantity: (
    productId: string,
    size: string,
    quantity: number,
    color?: string | null
  ) => void;
  clearCart: () => void;
  setIsOpen: (open: boolean) => void;
}

const STORAGE_KEY = "mare_cart_items";
const CartContext = createContext<CartContextValue | undefined>(undefined);

export function CartProvider({ children }: { children: ReactNode }) {
  const [items, setItems] = useState<CartItem[]>(() => {
    try {
      const saved = localStorage.getItem(STORAGE_KEY);
      return saved ? JSON.parse(saved) : [];
    } catch {
      return [];
    }
  });
  const [isOpen, setIsOpen] = useState(false);

  useEffect(() => {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(items));
  }, [items]);

  const addItem = (
    product: Product,
    size: string,
    sizeId: string,
    quantity = 1,
    color?: string | null
  ) => {
    const normalizedColor = normalizeColor(color);

    setItems((current) => {
      const match = current.find(
        (item) =>
          item.product.id === product.id &&
          item.sizeId === sizeId &&
          sameColor(item.color, normalizedColor)
      );
      if (match) {
        return current.map((item) =>
          item === match ? { ...item, quantity: item.quantity + quantity } : item
        );
      }
      return [...current, { product, size, sizeId, quantity, color: normalizedColor }];
    });
    setIsOpen(true);
  };

  const removeItem = (productId: string, size: string, color?: string | null) =>
    setItems((current) =>
      current.filter(
        (item) =>
          !(
            item.product.id === productId &&
            item.size === size &&
            sameColor(item.color, color)
          )
      )
    );

  const updateQuantity = (
    productId: string,
    size: string,
    quantity: number,
    color?: string | null
  ) =>
    setItems((current) =>
      current.map((item) =>
        item.product.id === productId && item.size === size && sameColor(item.color, color)
          ? { ...item, quantity: Math.max(1, quantity) }
          : item
      )
    );

  const clearCart = () => {
    setItems([]);
    localStorage.removeItem(STORAGE_KEY);
  };

  const value = useMemo(
    () => ({
      items,
      isOpen,
      itemCount: items.reduce((sum, item) => sum + item.quantity, 0),
      subtotal: items.reduce((sum, item) => sum + (item.product.priceCents / 100) * item.quantity, 0),
      addItem,
      removeItem,
      updateQuantity,
      clearCart,
      setIsOpen,
    }),
    [items, isOpen]
  );

  return <CartContext.Provider value={value}>{children}</CartContext.Provider>;
}

export function useCart() {
  const context = useContext(CartContext);
  if (!context) throw new Error("useCart precisa estar dentro de CartProvider");
  return context;
}