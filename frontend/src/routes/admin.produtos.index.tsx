import { createFileRoute, Link } from '@tanstack/react-router'
import { useEffect, useState } from 'react'
import { ProductTable, Product } from '../components/admin/ProductTable'
import { httpGet, httpPatch } from '@/lib/http'
import { LoadingOverlay } from '@/components/ui/spinner'

export const Route = createFileRoute('/admin/produtos/')({
  component: ListaProdutosAdmin,
})

function ListaProdutosAdmin() {
  const [produtos, setProdutos] = useState<Product[]>([])
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    const fetchProdutos = async () => {
      try {
        const data = await httpGet<Product[] | { content?: Product[] }>('/products/todos', {
          auth: true,
          errorMessage: 'Erro ao buscar produtos.',
        })

        setProdutos(Array.isArray(data) ? data : data.content ?? [])
      } catch (error) {
        console.error('Erro ao buscar produtos:', error)
      } finally {
        setLoading(false)
      }
    }

    fetchProdutos()
  }, [])

  const handleDeactivate = async (productId: string) => {
    if (!window.confirm('Tem a certeza que deseja inativar esta joia? Ela deixará de aparecer na loja.')) return

    try {
      await httpPatch<void>(`/products/${productId}/deactivate`, undefined, {
        auth: true,
        errorMessage: 'Erro ao inativar a joia.',
      })

      setProdutos(prev => prev.map(p => p.id === productId ? { ...p, isActive: false } : p))
    } catch (error) {
      alert(error instanceof Error ? error.message : 'Erro de comunicação com o servidor.')
    }
  }

  const handleActivate = async (productId: string) => {
    try {
      await httpPatch<void>(`/products/${productId}/activate`, undefined, {
        auth: true,
        errorMessage: 'Erro ao ativar a joia.',
      })

      setProdutos(prev => prev.map(p => p.id === productId ? { ...p, isActive: true } : p))
    } catch (error) {
      alert(error instanceof Error ? error.message : 'Erro de comunicação com o servidor.')
    }
  }

  return (
    <div className="p-4 sm:p-6 lg:p-8">
      <div className="flex flex-wrap justify-between items-center gap-4 mb-6">
        <div>
          <h1 className="text-3xl font-bold text-slate-800">Catálogo de Joias</h1>
          <p className="mt-1 text-sm text-slate-500">
            {produtos.length} joia{produtos.length === 1 ? '' : 's'} · use a busca para localizar por
            nome ou SKU e filtre por status.
          </p>
        </div>
        <Link
          to="/admin/produtos/novo"
          className="bg-slate-900 text-white px-4 py-2 rounded-md hover:bg-slate-800 transition-colors"
        >
          + Nova Joia
        </Link>
      </div>

      {/* O Componente Isolado */}
      <ProductTable 
        produtos={produtos} 
        loading={loading} 
        onActivate={handleActivate} 
        onDeactivate={handleDeactivate} 
      />
      <LoadingOverlay show={loading} />
    </div>
  )
}