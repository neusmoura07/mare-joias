import { createFileRoute, Link, useNavigate } from '@tanstack/react-router'
import { useEffect, useState } from 'react'
import { ProductImageUpload } from '../components/admin/ProductImageUpload'
import { ProductSizesManager } from '../components/admin/ProductSizesManager'
import { httpGet, httpPut } from '@/lib/http'
import { LoadingOverlay } from '@/components/ui/spinner'
import { getStoredToken } from '@/lib/auth'
import { getAdminCategories, type CategoryDto } from '@/services/categoryService'
import { getAdminMaterials, type MaterialDto } from '@/services/materialService'
import type { ProductSize } from '@/types/product'

export const Route = createFileRoute('/admin/produtos/$id/editar')({
  component: EditarProdutoAdmin,
})

interface ProdutoAdminDetalhe {
  categoryId: string
  materialId?: string | null
  name: string
  description: string | null
  material: string | null
  priceCents: number
  imageUrl: string | null
  isFeatured?: boolean
  sizes: ProductSize[] | null
}

function EditarProdutoAdmin() {
  const { id } = Route.useParams()
  const navigate = useNavigate()

  const [loading, setLoading] = useState(true)
  const [saving, setSaving] = useState(false)
  const [status, setStatus] = useState('')
  const [initialSizes, setInitialSizes] = useState<ProductSize[]>([])
  const [categories, setCategories] = useState<CategoryDto[]>([])
  const [categoriesError, setCategoriesError] = useState('')
  const [materials, setMaterials] = useState<MaterialDto[]>([])
  const [materialsError, setMaterialsError] = useState('')
  const [legacyMaterial, setLegacyMaterial] = useState('')
  const [formData, setFormData] = useState({
    categoryId: '',
    materialId: '',
    name: '',
    description: '',
    material: '',
    priceCents: 0,
    imageUrl: '', // Mantemos aqui apenas para repassar ao componente de imagem
    isFeatured: false,
  })

  // 1. Carregar Dados da Joia
  useEffect(() => {
    const fetchProduto = async () => {
      try {
        const data = await httpGet<ProdutoAdminDetalhe>(`/products/id/${id}`, {
          auth: true,
          errorMessage: 'Erro ao carregar os dados da joia.',
        })

        setFormData({
          categoryId: data.categoryId,
          materialId: data.materialId ?? '',
          name: data.name,
          description: data.description ?? '',
          material: data.material ?? '',
          priceCents: data.priceCents,
          imageUrl: data.imageUrl ?? '',
          isFeatured: Boolean(data.isFeatured),
        })
        setLegacyMaterial(data.material ?? '')
        setInitialSizes(data.sizes ?? [])
      } catch (error) {
        setStatus(error instanceof Error ? error.message : 'Erro de conexão.')
      } finally {
        setLoading(false)
      }
    }
    fetchProduto()
  }, [id])

  // 2. Carregar categorias (inclui inativas para não perder a categoria atual do produto)
  useEffect(() => {
    let cancelled = false

    const fetchCategories = async () => {
      const token = getStoredToken()

      if (!token) {
        if (!cancelled) setCategoriesError('Sua sessão expirou. Faça login novamente.')
        return
      }

      try {
        const data = await getAdminCategories(token)
        if (!cancelled) setCategories(data)
      } catch (error) {
        if (!cancelled) {
          setCategoriesError(
            error instanceof Error ? error.message : 'Não foi possível carregar as categorias.'
          )
        }
      }
    }

    void fetchCategories()

    return () => {
      cancelled = true
    }
  }, [])

  // 2b. Carregar materiais (inclui inativos para não perder o material atual do produto)
  useEffect(() => {
    let cancelled = false

    const fetchMaterials = async () => {
      const token = getStoredToken()

      if (!token) {
        if (!cancelled) setMaterialsError('Sua sessão expirou. Faça login novamente.')
        return
      }

      try {
        const data = await getAdminMaterials(token)
        if (!cancelled) setMaterials(data)
      } catch (error) {
        if (!cancelled) {
          setMaterialsError(
            error instanceof Error ? error.message : 'Não foi possível carregar os materiais.'
          )
        }
      }
    }

    void fetchMaterials()

    return () => {
      cancelled = true
    }
  }, [])

  // 3. Manipuladores do Formulário Principal
  const handleChange = (e: React.ChangeEvent<HTMLInputElement | HTMLTextAreaElement | HTMLSelectElement>) => {
    const { name, value } = e.target
    setFormData((prev) => ({
      ...prev,
      [name]: name === 'priceCents' ? Number(value) : value,
    }))
  }

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault()
    setStatus('A guardar alterações...')
    setSaving(true)

    try {
      const payload = {
        ...formData,
        materialId: formData.materialId || null,
      }
      await httpPut<void>(`/products/${id}`, payload, {
        auth: true,
        errorMessage: 'Falha ao atualizar a joia.',
      })

      alert('Joia atualizada com sucesso!')
      navigate({ to: '/admin/produtos' })
    } catch (error) {
      setStatus(`Erro: ${error instanceof Error ? error.message : 'Falha ao atualizar'}`)
    } finally {
      setSaving(false)
    }
  }

  if (loading) {
    return (
      <>
        <div className="p-8 text-slate-500">A carregar dados da joia...</div>
        <LoadingOverlay show />
      </>
    )
  }

  const currentCategoryMissing =
    formData.categoryId.length > 0 && !categories.some((category) => category.id === formData.categoryId)
  const currentMaterialMissing =
    formData.materialId.length > 0 && !materials.some((material) => material.id === formData.materialId)

  return (
    <div className="max-w-2xl mx-auto p-6 bg-white rounded-lg shadow-md mt-10 mb-10">
      <div className="flex justify-between items-center mb-6">
        <h1 className="text-2xl font-bold text-slate-800">Editar Joia</h1>
        <Link to="/admin/produtos" className="text-sm text-slate-500 hover:text-slate-800">
          Voltar para Catálogo
        </Link>
      </div>
      
      {/* 1. Formulário de Informações Principais */}
      <form onSubmit={handleSubmit} className="space-y-6">
        <div className="space-y-4">
          <div>
            <label className="block text-sm font-medium text-gray-700">Nome da Joia</label>
            <input required type="text" name="name" value={formData.name} onChange={handleChange} className="mt-1 block w-full rounded-md border-gray-300 shadow-sm border p-2" />
          </div>

          <div>
            <label className="block text-sm font-medium text-gray-700">Categoria</label>
            <select required name="categoryId" value={formData.categoryId} onChange={handleChange} className="mt-1 block w-full rounded-md border-gray-300 shadow-sm border p-2">
              {categories.length === 0 && !currentCategoryMissing && (
                <option value="">
                  {categoriesError ? 'Erro ao carregar categorias' : 'A carregar categorias...'}
                </option>
              )}
              {currentCategoryMissing && (
                <option value={formData.categoryId}>
                  {categoriesError ? 'Categoria atual' : 'A carregar categorias...'}
                </option>
              )}
              {categories.map((category) => (
                <option key={category.id} value={category.id}>
                  {category.name}
                  {category.isActive ? '' : ' (inativa)'}
                </option>
              ))}
            </select>
            {categoriesError && <p className="mt-1 text-xs text-red-600">{categoriesError}</p>}
          </div>

          <div>
            <label className="block text-sm font-medium text-gray-700">Descrição</label>
            <textarea required name="description" value={formData.description} onChange={handleChange} rows={3} className="mt-1 block w-full rounded-md border-gray-300 shadow-sm border p-2" />
          </div>

          <div className="grid grid-cols-2 gap-4">
            <div>
              <label className="block text-sm font-medium text-gray-700">Preço (em cêntimos)</label>
              <input required type="number" name="priceCents" value={formData.priceCents} onChange={handleChange} className="mt-1 block w-full rounded-md border-gray-300 shadow-sm border p-2" />
            </div>
            <div>
              <label className="block text-sm font-medium text-gray-700">Material</label>
              <select
                name="materialId"
                value={formData.materialId}
                onChange={handleChange}
                className="mt-1 block w-full rounded-md border-gray-300 shadow-sm border p-2"
              >
                {formData.materialId === '' && (
                  <option value="">
                    {legacyMaterial
                      ? `Material atual: ${legacyMaterial}`
                      : materialsError
                        ? 'Erro ao carregar materiais'
                        : 'Selecione um material'}
                  </option>
                )}
                {currentMaterialMissing && (
                  <option value={formData.materialId}>
                    {materialsError ? 'Material atual' : 'A carregar materiais...'}
                  </option>
                )}
                {materials.map((material) => (
                  <option key={material.id} value={material.id}>
                    {material.name}
                    {material.isActive ? '' : ' (inativo)'}
                  </option>
                ))}
              </select>
              {materialsError && <p className="mt-1 text-xs text-red-600">{materialsError}</p>}
            </div>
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
          <button type="submit" className="w-full flex justify-center py-3 px-4 border border-transparent rounded-md shadow-sm text-sm font-bold text-white bg-slate-900 hover:bg-slate-800 focus:outline-none focus:ring-2 focus:ring-offset-2 focus:ring-slate-900">
            Salvar Alterações da Joia
          </button>
          {status && <p className="mt-4 text-center font-medium text-red-500">{status}</p>}
        </div>
      </form>

      {/* 2. Componente Isolado de Imagem */}
      <ProductImageUpload 
        productId={id} 
        currentImageUrl={formData.imageUrl} 
      />

      {/* 3. Componente Isolado de Tamanhos e Estoque */}
      <ProductSizesManager 
        productId={id} 
        initialSizes={initialSizes} 
      />
      <LoadingOverlay show={saving} />
    </div>
  )
}
