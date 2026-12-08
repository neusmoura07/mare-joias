import { useMemo, useState } from 'react'
import { Link } from '@tanstack/react-router'
import { Search, X } from 'lucide-react'

export interface Product {
  id: string;
  name: string;
  sku: string;
  priceCents: number;
  stockQuantity: number;
  imageUrl: string | null;
  isActive: boolean;
  isFeatured?: boolean;
  categoryName: string | null;
}

interface ProductTableProps {
  produtos: Product[];
  loading: boolean;
  onActivate: (id: string) => void;
  onDeactivate: (id: string) => void;
}

type StatusFilter = 'all' | 'active' | 'inactive'

const STATUS_OPTIONS: { value: StatusFilter; label: string }[] = [
  { value: 'all', label: 'Todos' },
  { value: 'active', label: 'Ativos' },
  { value: 'inactive', label: 'Inativos' },
]

const normalize = (value: string): string => value.trim().toLowerCase()

export function ProductTable({ produtos, loading, onActivate, onDeactivate }: ProductTableProps) {
  const [search, setSearch] = useState('')
  const [statusFilter, setStatusFilter] = useState<StatusFilter>('all')

  const filteredProducts = useMemo(() => {
    const term = normalize(search)

    return produtos.filter((produto) => {
      const matchesStatus =
        statusFilter === 'all' ||
        (statusFilter === 'active' ? produto.isActive : !produto.isActive)

      if (!matchesStatus) return false
      if (term.length === 0) return true

      return (
        produto.name.toLowerCase().includes(term) ||
        produto.sku.toLowerCase().includes(term)
      )
    })
  }, [produtos, search, statusFilter])

  const hasActiveFilters = search.trim().length > 0 || statusFilter !== 'all'

  const clearFilters = () => {
    setSearch('')
    setStatusFilter('all')
  }

  if (loading) {
    return (
      <div className="bg-white rounded-lg shadow border border-slate-200 overflow-hidden p-6">
        <p className="text-slate-500">A carregar catálogo...</p>
      </div>
    )
  }

  return (
    <div className="bg-white rounded-lg shadow border border-slate-200 overflow-hidden">
      <div className="flex flex-col gap-3 border-b border-slate-200 p-4 lg:flex-row lg:items-center lg:justify-between">
        <div className="relative w-full lg:max-w-md">
          <Search className="pointer-events-none absolute left-3 top-1/2 size-4 -translate-y-1/2 text-slate-400" />
          <input
            type="search"
            value={search}
            onChange={(event) => setSearch(event.target.value)}
            placeholder="Buscar por nome ou SKU"
            aria-label="Buscar por nome ou SKU"
            className="w-full rounded-md border border-slate-300 py-2 pl-9 pr-3 text-sm text-slate-800 shadow-sm focus:border-slate-500 focus:outline-none"
          />
        </div>

        <div className="flex flex-wrap items-center gap-3">
          <div className="flex items-center gap-2">
            <label
              htmlFor="filtro-status-produtos"
              className="text-xs font-semibold uppercase tracking-wider text-slate-500"
            >
              Status
            </label>
            <select
              id="filtro-status-produtos"
              value={statusFilter}
              onChange={(event) => setStatusFilter(event.target.value as StatusFilter)}
              className="rounded-md border border-slate-300 px-3 py-2 text-sm text-slate-800 shadow-sm focus:border-slate-500 focus:outline-none"
            >
              {STATUS_OPTIONS.map((option) => (
                <option key={option.value} value={option.value}>
                  {option.label}
                </option>
              ))}
            </select>
          </div>

          {hasActiveFilters && (
            <button
              type="button"
              onClick={clearFilters}
              className="inline-flex items-center gap-1 rounded-md border border-slate-300 px-3 py-2 text-xs font-medium text-slate-600 transition-colors hover:bg-slate-100"
            >
              <X className="size-3" /> Limpar filtros
            </button>
          )}
        </div>
      </div>

      <p className="px-4 pt-3 text-xs text-slate-500">
        {filteredProducts.length} de {produtos.length} joia{produtos.length === 1 ? '' : 's'} ·
        busca por nome ou SKU
      </p>

      <div className="overflow-x-auto">
        <table className="min-w-full divide-y divide-gray-200">
          <thead className="bg-gray-50">
            <tr>
              <th className="px-6 py-3 text-left text-xs font-medium text-gray-500 uppercase">Joia</th>
              <th className="px-6 py-3 text-left text-xs font-medium text-gray-500 uppercase">SKU</th>
              <th className="px-6 py-3 text-left text-xs font-medium text-gray-500 uppercase">Categoria</th>
              <th className="px-6 py-3 text-left text-xs font-medium text-gray-500 uppercase">Preço</th>
              <th className="px-6 py-3 text-left text-xs font-medium text-gray-500 uppercase">Status</th>
              <th className="px-6 py-3 text-right text-xs font-medium text-gray-500 uppercase">Ações</th>
            </tr>
          </thead>
          <tbody className="bg-white divide-y divide-gray-200">
            {filteredProducts.map((produto) => (
              <tr key={produto.id} className="hover:bg-slate-50">
                <td className="px-6 py-4 whitespace-nowrap">
                  <div className="flex items-center">
                    <div className="h-10 w-10 flex-shrink-0">
                      <img className="h-10 w-10 rounded-full object-cover border" src={produto.imageUrl || 'https://via.placeholder.com/40'} alt="" />
                    </div>
                    <div className="ml-4">
                      <div className="text-sm font-medium text-gray-900">{produto.name}</div>
                      <div className={`text-sm font-medium ${produto.stockQuantity > 0 ? 'text-gray-500' : 'text-red-500'}`}>
                        Estoque Total: {produto.stockQuantity}
                      </div>
                    </div>
                  </div>
                </td>
                <td className="px-6 py-4 whitespace-nowrap text-sm text-gray-500">
                  <code className="rounded bg-slate-100 px-2 py-1 text-xs">{produto.sku}</code>
                </td>
                <td className="px-6 py-4 whitespace-nowrap text-sm text-gray-500">{produto.categoryName || 'Sem categoria'}</td>
                <td className="px-6 py-4 whitespace-nowrap text-sm text-gray-900">
                  R$ {(produto.priceCents / 100).toFixed(2).replace('.', ',')}
                </td>
                <td className="px-6 py-4 whitespace-nowrap">
                  <div className="flex items-center gap-1.5">
                    <span className={`px-2 py-1 text-xs font-semibold rounded-full ${produto.isActive ? 'bg-green-100 text-green-800' : 'bg-red-100 text-red-800'}`}>
                      {produto.isActive ? 'Ativo' : 'Inativo'}
                    </span>
                    {produto.isFeatured && (
                      <span className="px-2 py-1 text-xs font-semibold rounded-full bg-amber-100 text-amber-800">
                        Lançamento
                      </span>
                    )}
                  </div>
                </td>
                <td className="px-6 py-4 whitespace-nowrap text-right text-sm font-medium">
                  <div className="flex items-center justify-end gap-2">
                    <Link
                      to="/admin/produtos/$id/editar"
                      params={{ id: produto.id }}
                      className="inline-flex items-center rounded-md border border-indigo-200 bg-indigo-50 px-3 py-1.5 text-xs font-semibold text-indigo-700 transition-colors hover:bg-indigo-100"
                    >
                      Editar
                    </Link>
                    {produto.isActive ? (
                      <button
                        type="button"
                        onClick={() => onDeactivate(produto.id)}
                        className="inline-flex items-center rounded-md border border-red-200 bg-red-50 px-3 py-1.5 text-xs font-semibold text-red-700 transition-colors hover:bg-red-100"
                      >
                        Inativar
                      </button>
                    ) : (
                      <button
                        type="button"
                        onClick={() => onActivate(produto.id)}
                        className="inline-flex items-center rounded-md border border-green-200 bg-green-50 px-3 py-1.5 text-xs font-semibold text-green-700 transition-colors hover:bg-green-100"
                      >
                        Ativar
                      </button>
                    )}
                  </div>
                </td>
              </tr>
            ))}
            {filteredProducts.length === 0 && (
              <tr>
                <td colSpan={6} className="px-6 py-4 text-center text-sm text-gray-500">
                  {produtos.length === 0
                    ? 'Nenhuma joia encontrada.'
                    : 'Nenhuma joia corresponde aos filtros selecionados.'}
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </div>
    </div>
  )
}
