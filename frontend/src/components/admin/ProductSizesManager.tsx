import { useEffect, useState } from 'react'
import { httpPatch } from '@/lib/http'
import { createProductSize } from '@/services/productService'
import type { ProductSize } from '@/types/product'

const QUICK_COLORS = ['Prata', 'Dourado', 'Rosé']

const normalizeColor = (value: string): string | null => {
  const trimmed = value.trim()
  return trimmed.length > 0 ? trimmed : null
}

export function ProductSizesManager({
  productId,
  initialSizes,
}: {
  productId: string
  initialSizes: ProductSize[]
}) {
  const [sizes, setSizes] = useState<ProductSize[]>([])
  const [newSizeName, setNewSizeName] = useState('')
  const [newSizeColor, setNewSizeColor] = useState('')
  const [newSizeStock, setNewSizeStock] = useState(0)

  // Atualiza o estado local caso initialSizes mude
  useEffect(() => setSizes(initialSizes || []), [initialSizes])

  const handleAddSize = async () => {
    if (!newSizeName.trim()) return

    try {
      await createProductSize(productId, {
        sizeName: newSizeName.trim(),
        stockQuantity: newSizeStock,
        color: normalizeColor(newSizeColor),
      })

      window.location.reload()
    } catch (error) {
      alert(error instanceof Error ? error.message : 'Erro de comunicação.')
    }
  }

  const handleUpdateStock = async (sizeId: string, currentStock: number) => {
    const newStock = window.prompt('Digite a nova quantidade em estoque:', currentStock.toString())
    if (newStock === null || isNaN(Number(newStock))) return

    try {
      await httpPatch<void>(
        `/products/${productId}/sizes/${sizeId}/stock`,
        { stockQuantity: Number(newStock) },
        { auth: true, errorMessage: 'Erro ao atualizar estoque.' }
      )

      setSizes(sizes.map((s) => (s.id === sizeId ? { ...s, stockQuantity: Number(newStock) } : s)))
    } catch (error) {
      alert(error instanceof Error ? error.message : 'Erro de comunicação.')
    }
  }

  return (
    <div className="border border-slate-200 rounded-md p-4 bg-slate-50 mt-6 mb-6">
      <h3 className="block text-sm font-medium text-gray-700 mb-4">
        Gestão de Tamanhos, Cores e Estoque
      </h3>
      <div className="grid gap-3 mb-4 sm:grid-cols-[1fr_1fr_6rem_auto] sm:items-end">
        <div>
          <label htmlFor="nova-variacao-tamanho" className="block text-xs font-medium text-gray-600 mb-1">
            Tamanho
          </label>
          <input
            id="nova-variacao-tamanho"
            type="text"
            placeholder="Ex: 14, 16, Único..."
            value={newSizeName}
            onChange={(e) => setNewSizeName(e.target.value)}
            className="w-full rounded-md border-gray-300 shadow-sm border p-2 text-sm"
          />
        </div>
        <div>
          <label htmlFor="nova-variacao-cor" className="block text-xs font-medium text-gray-600 mb-1">
            Cor / Banho (opcional)
          </label>
          <input
            id="nova-variacao-cor"
            type="text"
            list="cores-banho-sugestoes"
            maxLength={50}
            placeholder="Ex: Prata, Dourado..."
            value={newSizeColor}
            onChange={(e) => setNewSizeColor(e.target.value)}
            className="w-full rounded-md border-gray-300 shadow-sm border p-2 text-sm"
          />
          <datalist id="cores-banho-sugestoes">
            {QUICK_COLORS.map((color) => (
              <option key={color} value={color} />
            ))}
          </datalist>
          <div className="mt-1 flex flex-wrap gap-1">
            {QUICK_COLORS.map((color) => (
              <button
                key={color}
                type="button"
                onClick={() => setNewSizeColor(color)}
                className={`rounded-full border px-2 py-0.5 text-[11px] transition-colors ${
                  newSizeColor.trim().toLowerCase() === color.toLowerCase()
                    ? 'border-slate-900 bg-slate-900 text-white'
                    : 'border-slate-300 bg-white text-slate-600 hover:bg-slate-100'
                }`}
              >
                {color}
              </button>
            ))}
          </div>
        </div>
        <div>
          <label htmlFor="nova-variacao-estoque" className="block text-xs font-medium text-gray-600 mb-1">
            Qtd
          </label>
          <input
            id="nova-variacao-estoque"
            type="number"
            min="0"
            placeholder="Qtd"
            value={newSizeStock}
            onChange={(e) => setNewSizeStock(Number(e.target.value))}
            className="w-full rounded-md border-gray-300 shadow-sm border p-2 text-sm"
          />
        </div>
        <button
          type="button"
          onClick={handleAddSize}
          className="bg-slate-900 text-white px-4 py-2 rounded-md text-sm font-medium hover:bg-slate-800 transition-colors"
        >
          Adicionar
        </button>
      </div>

      {sizes.length > 0 ? (
        <div className="border rounded-md overflow-hidden bg-white">
          <table className="min-w-full divide-y divide-gray-200">
            <thead className="bg-gray-50">
              <tr>
                <th className="px-4 py-2 text-left text-xs font-medium text-gray-500 uppercase">Tamanho</th>
                <th className="px-4 py-2 text-left text-xs font-medium text-gray-500 uppercase">Cor / Banho</th>
                <th className="px-4 py-2 text-left text-xs font-medium text-gray-500 uppercase">Em Estoque</th>
                <th className="px-4 py-2 text-right text-xs font-medium text-gray-500 uppercase">Ação</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-gray-200">
              {sizes.map((size) => (
                <tr key={size.id}>
                  <td className="px-4 py-2 whitespace-nowrap text-sm text-gray-900 font-medium">{size.sizeName}</td>
                  <td className="px-4 py-2 whitespace-nowrap text-sm text-gray-500">
                    {size.color ? (
                      <span className="inline-flex items-center gap-1.5">
                        <span
                          aria-hidden="true"
                          className={`size-2.5 rounded-full border border-slate-300 ${
                            size.color.toLowerCase().includes('dourado') ||
                            size.color.toLowerCase().includes('ouro')
                              ? 'bg-amber-400'
                              : size.color.toLowerCase().includes('ros')
                                ? 'bg-rose-300'
                                : 'bg-slate-300'
                          }`}
                        />
                        {size.color}
                      </span>
                    ) : (
                      '—'
                    )}
                  </td>
                  <td className="px-4 py-2 whitespace-nowrap text-sm text-gray-500">
                    <span className={`px-2 py-1 rounded-full text-xs font-semibold ${size.stockQuantity > 0 ? 'bg-green-100 text-green-800' : 'bg-red-100 text-red-800'}`}>
                      {size.stockQuantity} un.
                    </span>
                  </td>
                  <td className="px-4 py-2 whitespace-nowrap text-right text-sm font-medium">
                    <button type="button" onClick={() => handleUpdateStock(size.id, size.stockQuantity)} className="text-indigo-600 hover:text-indigo-900">Ajustar Estoque</button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      ) : (
        <p className="text-sm text-gray-500 text-center py-2">Nenhum tamanho cadastrado para esta joia.</p>
      )}
    </div>
  )
}
