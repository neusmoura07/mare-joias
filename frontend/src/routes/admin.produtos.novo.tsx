import { createFileRoute, useNavigate } from '@tanstack/react-router'
import { useEffect, useState } from 'react'
import { httpPost } from '@/lib/http'
import { LoadingOverlay } from '@/components/ui/spinner'
import { getCategories, type CategoryDto } from '@/services/categoryService'
import { getMaterials, type MaterialDto } from '@/services/materialService'

export const Route = createFileRoute('/admin/produtos/novo')({
  component: NovoProdutoAdmin,
})

function NovoProdutoAdmin() {
  const navigate = useNavigate() // Adicionado para controlar o redirecionamento

  const [categories, setCategories] = useState<CategoryDto[]>([])
  const [categoriesError, setCategoriesError] = useState('')
  const [materials, setMaterials] = useState<MaterialDto[]>([])
  const [materialsError, setMaterialsError] = useState('')

  const [formData, setFormData] = useState({
    categoryId: '',
    materialId: '',
    sku: '',
    name: '',
    slug: '',
    description: '',
    priceCents: 0,
    stockQuantity: 0,
    imageUrl: '', // Vai vazio, a imagem será adicionada no passo 2
    isFeatured: false,
  })

  const [status, setStatus] = useState('')
  const [saving, setSaving] = useState(false)

  // Popula o seletor com as categorias ativas vindas da API.
  useEffect(() => {
    let cancelled = false

    const loadCategories = async () => {
      try {
        const data = await getCategories()
        if (cancelled) return

        setCategories(data)
        setFormData((prev) =>
          prev.categoryId || data.length === 0 ? prev : { ...prev, categoryId: data[0]!.id }
        )
      } catch (error) {
        if (!cancelled) {
          setCategoriesError(
            error instanceof Error ? error.message : 'Não foi possível carregar as categorias.'
          )
        }
      }
    }

    void loadCategories()

    return () => {
      cancelled = true
    }
  }, [])

  // Popula o seletor com os materiais ativos vindos da API.
  useEffect(() => {
    let cancelled = false

    const loadMaterials = async () => {
      try {
        const data = await getMaterials()
        if (cancelled) return

        setMaterials(data)
        setFormData((prev) =>
          prev.materialId || data.length === 0 ? prev : { ...prev, materialId: data[0]!.id }
        )
      } catch (error) {
        if (!cancelled) {
          setMaterialsError(
            error instanceof Error ? error.message : 'Não foi possível carregar os materiais.'
          )
        }
      }
    }

    void loadMaterials()

    return () => {
      cancelled = true
    }
  }, [])

  const handleChange = (e: React.ChangeEvent<HTMLInputElement | HTMLTextAreaElement | HTMLSelectElement>) => {
    const { name, value } = e.target
    setFormData((prev) => ({
      ...prev,
      [name]: name === 'priceCents' || name === 'stockQuantity' ? Number(value) : value,
    }))
  }

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault()
    setStatus('A criar joia...')
    setSaving(true)

    try {
      // Captura o produto recém-criado devolvido pelo Spring Boot
      const payload = {
        ...formData,
        materialId: formData.materialId || null,
      }
      const produtoCriado = await httpPost<{ id: string }>('/products', payload, {
        auth: true,
        errorMessage: 'Falha ao guardar a joia.',
      })

      alert('Joia criada! A redirecionar para adicionar imagem e tamanhos...')

      // Redireciona automaticamente para a tela de edição usando o novo ID
      navigate({
        to: '/admin/produtos/$id/editar',
        params: { id: produtoCriado.id },
      })
    } catch (error) {
      setStatus(`Erro: ${error instanceof Error ? error.message : 'Erro de ligação ao servidor.'}`)
    } finally {
      setSaving(false)
    }
  }

  return (
    <div className="max-w-2xl mx-auto p-6 bg-white rounded-lg shadow-md mt-10">
      <h1 className="text-2xl font-bold mb-2 text-slate-800">Adicionar Nova Joia</h1>
      <p className="text-sm text-slate-500 mb-6">
        Passo 1 de 2: Preencha as informações básicas. Poderá fazer o upload da foto e adicionar a grelha de tamanhos no próximo ecrã.
      </p>
      
      <form onSubmit={handleSubmit} className="space-y-4">
        <div className="grid grid-cols-2 gap-4">
          <div>
            <label className="block text-sm font-medium text-gray-700">Nome da Joia</label>
            <input required type="text" name="name" value={formData.name} onChange={handleChange} className="mt-1 block w-full rounded-md border-gray-300 shadow-sm border p-2" />
          </div>
          <div>
            <label className="block text-sm font-medium text-gray-700">SKU</label>
            <input required type="text" name="sku" value={formData.sku} onChange={handleChange} className="mt-1 block w-full rounded-md border-gray-300 shadow-sm border p-2" />
          </div>
        </div>

        <div className="grid grid-cols-2 gap-4">
          <div>
            <label className="block text-sm font-medium text-gray-700">Slug (URL amigável)</label>
            <input required type="text" name="slug" value={formData.slug} onChange={handleChange} placeholder="anel-sol-lua" className="mt-1 block w-full rounded-md border-gray-300 shadow-sm border p-2" />
          </div>
          <div>
            <label className="block text-sm font-medium text-gray-700">Categoria</label>
            <select required name="categoryId" value={formData.categoryId} onChange={handleChange} className="mt-1 block w-full rounded-md border-gray-300 shadow-sm border p-2">
              {categories.length === 0 && (
                <option value="">
                  {categoriesError ? 'Erro ao carregar categorias' : 'A carregar categorias...'}
                </option>
              )}
              {categories.map((category) => (
                <option key={category.id} value={category.id}>
                  {category.name}
                </option>
              ))}
            </select>
            {categoriesError && <p className="mt-1 text-xs text-red-600">{categoriesError}</p>}
          </div>
        </div>

        <div>
          <label className="block text-sm font-medium text-gray-700">Descrição</label>
          <textarea required name="description" value={formData.description} onChange={handleChange} rows={3} className="mt-1 block w-full rounded-md border-gray-300 shadow-sm border p-2" />
        </div>

        <div className="grid grid-cols-3 gap-4">
          <div>
            <label className="block text-sm font-medium text-gray-700">Preço (em cêntimos)</label>
            <input required type="number" name="priceCents" value={formData.priceCents} onChange={handleChange} placeholder="12990" className="mt-1 block w-full rounded-md border-gray-300 shadow-sm border p-2" />
          </div>
          <div>
            <label className="block text-sm font-medium text-gray-700">Quantidade Inicial</label>
            <input required type="number" name="stockQuantity" value={formData.stockQuantity} onChange={handleChange} className="mt-1 block w-full rounded-md border-gray-300 shadow-sm border p-2" />
          </div>
          <div>
            <label className="block text-sm font-medium text-gray-700">Material</label>
            <select
              required
              name="materialId"
              value={formData.materialId}
              onChange={handleChange}
              className="mt-1 block w-full rounded-md border-gray-300 shadow-sm border p-2"
            >
              {materials.length === 0 && (
                <option value="">
                  {materialsError ? 'Erro ao carregar materiais' : 'A carregar materiais...'}
                </option>
              )}
              {materials.map((material) => (
                <option key={material.id} value={material.id}>
                  {material.name}
                </option>
              ))}
            </select>
            {materialsError && <p className="mt-1 text-xs text-red-600">{materialsError}</p>}
          </div>
        </div>

        <label className="flex items-center gap-3 pt-2 cursor-pointer select-none">
          <input
            type="checkbox"
            name="isFeatured"
            checked={formData.isFeatured}
            onChange={(e) =>
              setFormData((prev) => ({ ...prev, isFeatured: e.target.checked }))
            }
            className="h-4 w-4 rounded border-slate-300 text-slate-900 focus:ring-slate-900"
          />
          <span className="text-sm font-medium text-slate-700">
            Exibir em Lançamentos
          </span>
        </label>

        <div className="pt-4 border-t border-slate-200">
          <button type="submit" className="w-full flex justify-center py-3 px-4 border border-transparent rounded-md shadow-sm text-sm font-bold text-white bg-slate-900 hover:bg-slate-800">
            Criar Joia e Avançar
          </button>
        </div>

        {status && <p className="mt-4 text-center font-medium text-slate-700">{status}</p>}
      </form>
      <LoadingOverlay show={saving} />
    </div>
  )
}
