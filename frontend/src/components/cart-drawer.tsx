import { useEffect, useState } from "react";
import { Link } from "@tanstack/react-router";
import { Minus, Plus, ShoppingBag, Trash2 } from "lucide-react";
import { useCart } from "@/contexts/cart-context";
import { formatCurrency } from "@/lib/format";
import { getShippingConfig, type ShippingConfigDto } from "@/services/shippingService";
import { Button } from "@/components/ui/button";
import { Sheet, SheetContent, SheetDescription, SheetHeader, SheetTitle } from "@/components/ui/sheet";

const DEFAULT_SHIPPING_CONFIG: ShippingConfigDto = {
  freeShippingEnabled: true,
  freeShippingMinCents: 19999,
};

export function CartDrawer() {
  const { items, isOpen, setIsOpen, subtotal, updateQuantity, removeItem } = useCart();
  const [shippingConfig, setShippingConfig] = useState<ShippingConfigDto>(DEFAULT_SHIPPING_CONFIG);

  useEffect(() => {
    let active = true;

    getShippingConfig()
      .then((config) => {
        if (active) setShippingConfig(config);
      })
      .catch(() => {
        if (active) setShippingConfig(DEFAULT_SHIPPING_CONFIG);
      });

    return () => {
      active = false;
    };
  }, []);

  const subtotalCents = Math.round(subtotal * 100);
  const freeShippingMinCents = shippingConfig.freeShippingMinCents;
  const freeShippingEligible =
    shippingConfig.freeShippingEnabled && subtotalCents > freeShippingMinCents;
  const missingForFreeShippingCents = Math.max(0, freeShippingMinCents - subtotalCents);
  const freeShippingProgress =
    freeShippingMinCents > 0
      ? Math.min(100, Math.max(0, (subtotalCents / freeShippingMinCents) * 100))
      : 100;
  
  return (
    <Sheet open={isOpen} onOpenChange={setIsOpen}>
      <SheetContent className="flex w-full flex-col p-0 sm:max-w-md">
        <SheetHeader className="border-b px-6 py-6 text-left">
          <SheetTitle className="font-serif text-3xl font-medium">Sua seleção</SheetTitle>
          <SheetDescription>{items.length ? `${items.length} peça${items.length > 1 ? "s" : ""} reservada${items.length > 1 ? "s" : ""}` : "Seu carrinho está vazio"}</SheetDescription>
        </SheetHeader>
        
        {items.length === 0 ? (
          <div className="flex flex-1 flex-col items-center justify-center px-8 text-center">
            <ShoppingBag className="mb-5 size-10 stroke-1 text-gold" />
            <h3 className="font-serif text-2xl">Encontre sua próxima peça</h3>
            <p className="mt-2 text-sm text-muted-foreground">Joias feitas para marcar todos os seus momentos.</p>
            <Button asChild className="mt-6" onClick={() => setIsOpen(false)}><Link to="/catalogo">Explorar coleção</Link></Button>
          </div>
        ) : (
          <>
            <div className="min-h-0 flex-1 space-y-5 overflow-y-auto px-6 py-5">
              {items.map((item) => (
                <div key={`${item.product.id}-${item.sizeId}-${item.color ?? "sem-cor"}`} className="flex gap-4 border-b pb-5">
                  {/* ATUALIZADO: item.product.imageUrl */}
                  <img src={item.product.imageUrl} alt={item.product.name} width={112} height={112} className="size-28 object-cover bg-ivory rounded-md" />
                  
                  <div className="flex min-w-0 flex-1 flex-col">
                    <div className="flex justify-between gap-2">
                      <div>
                        <h3 className="font-serif text-xl leading-none">{item.product.name}</h3>
                        <p className="mt-2 text-[11px] uppercase tracking-widest text-muted-foreground">
                          Tamanho {item.size}
                          {item.color ? ` · Cor ${item.color}` : ""}
                        </p>
                      </div>
                      <Button variant="ghost" size="icon" aria-label={`Remover ${item.product.name}`} onClick={() => removeItem(item.product.id, item.size, item.color)}><Trash2 /></Button>
                    </div>
                    
                    <div className="mt-auto flex items-center justify-between">
                      <div className="flex h-8 items-center border">
                        <Button variant="ghost" size="icon" className="size-8" aria-label="Diminuir quantidade" onClick={() => updateQuantity(item.product.id, item.size, item.quantity - 1, item.color)}><Minus /></Button>
                        <span className="w-7 text-center text-xs">{item.quantity}</span>
                        <Button variant="ghost" size="icon" className="size-8" aria-label="Aumentar quantidade" onClick={() => updateQuantity(item.product.id, item.size, item.quantity + 1, item.color)}><Plus /></Button>
                      </div>
                      {/* ATUALIZADO: priceCents / 100 na linha do item */}
                      <strong className="text-sm">{formatCurrency((item.product.priceCents / 100) * item.quantity)}</strong>
                    </div>
                  </div>
                </div>
              ))}
            </div>
            
            <div className="shrink-0 border-t bg-ivory p-6">
              <div className="mb-2 flex justify-between font-semibold">
                <span>Subtotal</span>
                <span>{formatCurrency(subtotal)}</span>
              </div>
              {shippingConfig.freeShippingEnabled ? (
                <div className="mb-5">
                  {freeShippingEligible ? (
                    <p className="text-xs font-semibold text-emerald-700">
                      Você ganhou frete grátis nesta compra!
                    </p>
                  ) : (
                    <p className="text-xs text-muted-foreground">
                      Faltam {formatCurrency(missingForFreeShippingCents / 100)} para frete grátis
                      (acima de {formatCurrency(freeShippingMinCents / 100)}).
                    </p>
                  )}
                  <div
                    role="progressbar"
                    aria-label="Progresso para frete grátis"
                    aria-valuemin={0}
                    aria-valuemax={100}
                    aria-valuenow={Math.round(freeShippingProgress)}
                    className="mt-2 h-1.5 w-full overflow-hidden rounded-full bg-muted"
                  >
                    <div
                      className="h-full rounded-full bg-gold transition-all"
                      style={{ width: `${freeShippingProgress}%` }}
                    />
                  </div>
                </div>
              ) : (
                <p className="mb-5 text-xs text-muted-foreground">Frete calculado no checkout.</p>
              )}
              <Button asChild size="lg" className="w-full">
                <Link to="/checkout" onClick={() => window.setTimeout(() => setIsOpen(false), 50)}>Ir para checkout</Link>
              </Button>
            </div>
          </>
        )}
      </SheetContent>
    </Sheet>
  );
}