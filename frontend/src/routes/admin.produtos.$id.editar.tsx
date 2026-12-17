import { createFileRoute, Link, useNavigate } from '@tanstack/react-router'
import { useEffect, useState, type ChangeEvent, type FormEvent, type ReactNode } from 'react'
import { Image, Layers, Sparkles, Tag, type LucideIcon } from 'lucide-react'
import { ProductImageUpload } from '../components/admin/ProductImageUpload'
import { ProductSizesManager } from '../components/admin/ProductSizesManager'
import { httpGet, httpPut } from '@/lib/http'
import { LoadingOverlay } from '@/components/ui/spinner'
import { getStoredToken } from '@/lib/auth'
import { getAdminCategories, type CategoryDto } from '@/services/categoryService'
import { getAdminMaterials, type MaterialDto } from '@/services/materialService'
import type { ProductImageItem, ProductSize } from '@/types/product'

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
  images?: ProductImageItem[] | null
}

function FormSection({
  number,
  title,
  description,
  icon: Icon,
  children,
}: {
  number: number
  title: string
  description: string
  icon: LucideIcon
  children: ReactNode
}) {
  return (
    <section className="rounded-lg border border-slate-200 bg-white p-5 shadow-sm">
      <div className="flex items-start gap-3">
        <div className="flex size-9 flex-shrink-0 items-center justify-center rounded-md bg-yellow-50 text-yellow-700">
          <Icon className="size-4" />
        </div>
        <div>
          <h2 className="text-lg font-semibold text-slate-800">
            {number}. {title}
          </h2>
          <p className="mt-1 text-sm text-slate-500">{description}</p>
        </div>
      </div>
      <div className="mt-5 grid gap-4">{children}</div>
    </section>
  )
}

function EditarProdutoAdmin() {
  const { id } = Route.useParams()
  const navigate = useNavigate()

  const [loading, setLoading] = useState(true)
  const [saving, setSaving] = useState(false)
  const [status, setStatus] = useState('')
  const [initialSizes, setInitialSizes] = useState<ProductSize[]>([])
  const [galleryImages, setGalleryImages] = useState<ProductImageItem[]>([])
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
  const [priceReais, setPriceReais] = useState('')

  const parseReaisToCents = (raw: string): number => {
    const cleaned = raw.replace(/[^\d.,]/g, '').trim()
    if (!cleaned) return 0
    const normalized = cleaned.includes(',')
      ? cleaned.replace(/\./g, '').replace(',', '.')
      : cleaned
    const parsed = Number(normalized)
    return Number.isFinite(parsed) && parsed >= 0 ? Math.round(parsed * 100) : 0
  }

  const handlePriceReaisChange = (value: string) => {
    setPriceReais(value)
    setFormData((prev) => ({
      ...prev,
      priceCents: parseReaisToCents(value),
    }))
  }

  const handlePriceReaisBlur = () => {
    const cents = parseReaisToCents(priceReais)
    if (cents > 0) {
      setPriceReais((cents / 100).toFixed(2).replace('.', ','))
    }
  }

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
        setPriceReais((data.priceCents / 100).toFixed(2).replace('.', ','))
        setLegacyMaterial(data.material ?? '')
        setInitialSizes(data.sizes ?? [])
        setGalleryImages(data.images ?? [])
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
  const handleChange = (e: ChangeEvent<HTMLInputElement | HTMLTextAreaElement | HTMLSelectElement>) => {
    const { name, value } = e.target
    setFormData((prev) => ({
      ...prev,
      [name]: name === 'priceCents' ? Number(value) : value,
    }))
  }

  const handleSubmit = async (e: FormEvent) => {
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
    <div className="mx-auto mt-10 mb-10 max-w-3xl px-4 sm:px-6">
      <div className="flex justify-between items-center mb-6">
        <div>
          <h1 className="text-2xl font-bold text-slate-800">Editar Joia</h1>
          <p className="mt-2 text-sm text-slate-500">
            Actualize os dados em cada secção, a imagem principal, a galeria e a grelha de tamanhos
            da peça.
          </p>
        </div>
        <Link to="/admin/produtos" className="text-sm text-slate-500 hover:text-slate-800">
          Voltar para Catálogo
        </Link>
      </div>

      <form onSubmit={handleSubmit} className="space-y-5">
        <FormSection
          number={1}
          title="Dados básicos"
          description="Nome e descrição apresentados na loja."
          icon={Tag}
        >
          <div>
            <label htmlFor="produto-nome" className="block text-sm font-medium text-gray-700">
              Nome da Joia
            </label>
            <input
              id="produto-nome"
              required
              type="text"
              name="name"
              value={formData.name}
              onChange={handleChange}
              className="mt-1 block w-full rounded-md border-gray-300 shadow-sm border p-2"
            />
          </div>

          <div>
            <label htmlFor="produto-descricao" className="block text-sm font-medium text-gray-700">
              Descrição
            </label>
            <textarea
              id="produto-descricao"
              required
              name="description"
              value={formData.description}
              onChange={handleChange}
              rows={3}
              className="mt-1 block w-full rounded-md border-gray-300 shadow-sm border p-2"
            />
          </div>
        </FormSection>

        <FormSection
          number={2}
          title="Categoria, Material & Vitrine"
          description="Classificação da peça e visibilidade na montra de lançamentos."
          icon={Layers}
        >
          <div className="grid gap-4 sm:grid-cols-2">
            <div>
              <label htmlFor="produto-categoria" className="block text-sm font-medium text-gray-700">
                Categoria
              </label>
              <select
                id="produto-categoria"
                required
                name="categoryId"
                value={formData.categoryId}
                onChange={handleChange}
                className="mt-1 block w-full rounded-md border-gray-300 shadow-sm border p-2"
              >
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
              <label htmlFor="produto-material" className="block text-sm font-medium text-gray-700">
                Material
              </label>
              <select
                id="produto-material"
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

          <label className="flex items-center gap-3 cursor-pointer select-none rounded-md border border-slate-200 bg-slate-50 px-4 py-3">
            <input
              type="checkbox"
              name="isFeatured"
              checked={formData.isFeatured}
              onChange={(e) => setFormData((prev) => ({ ...prev, isFeatured: e.target.checked }))}
              className="h-4 w-4 rounded border-slate-300 text-slate-900 focus:ring-slate-900"
            />
            <span>
              <span className="block text-sm font-medium text-slate-700">Exibir em Lançamentos</span>
              <span className="block text-xs text-slate-500">
                A joia aparece na montra principal da home.
              </span>
            </span>
          </label>
        </FormSection>

        <FormSection
          number={3}
          title="Preço, SKU & Tamanhos"
          description="Valor de venda e grelha de tamanhos, cores/banhos e estoque por variante."
          icon={Sparkles}
        >
          <div className="max-w-xs">
            <label htmlFor="produto-preco" className="block text-sm font-medium text-gray-700">
              Preço (R$)
            </label>
            <input
              id="produto-preco"
              required
              type="text"
              inputMode="decimal"
              name="priceReais"
              value={priceReais}
              onChange={(e) => handlePriceReaisChange(e.target.value)}
              onBlur={handlePriceReaisBlur}
              placeholder="129,90"
              className="mt-1 block w-full rounded-md border-gray-300 shadow-sm border p-2"
            />
          </div>

          <ProductSizesManager productId={id} initialSizes={initialSizes} />
        </FormSection>

        <FormSection
          number={4}
          title="Imagem principal"
          description="Prévia da foto de capa atual da joia."
          icon={Image}
        >
          <div className="flex flex-wrap items-center gap-4 rounded-md border border-slate-200 bg-slate-50 p-4">
            <div className="flex h-24 w-24 flex-shrink-0 items-center justify-center overflow-hidden rounded-md border border-dashed border-slate-300 bg-white">
              {formData.imageUrl ? (
                <img
                  src={formData.imageUrl}
                  alt="Imagem atual da joia"
                  className="h-full w-full object-cover"
                />
              ) : (
                <Image className="size-8 text-slate-400" />
              )}
            </div>
            <p className="text-xs text-slate-500">
              {formData.imageUrl
                ? 'Foto de capa atual. Para a substituir, defina outra foto como principal na galeria abaixo.'
                : 'Esta joia ainda não tem foto de capa. Envie fotos na galeria abaixo.'}
            </p>
          </div>
        </FormSection>

        <FormSection
          number={5}
          title="Galeria de fotos"
          description="Adicione até 6 fotos, defina a foto principal e remova imagens da galeria."
          icon={Image}
        >
          <ProductImageUpload
            productId={id}
            currentImageUrl={formData.imageUrl}
            initialImages={galleryImages}
            onPrimaryImageChange={(imageUrl) =>
              setFormData((prev) => ({ ...prev, imageUrl }))
            }
          />
        </FormSection>

        <div className="rounded-lg border border-slate-200 bg-white p-5 shadow-sm">
          <button
            type="submit"
            className="w-full flex justify-center py-3 px-4 border border-transparent rounded-md shadow-sm text-sm font-bold text-white bg-slate-900 hover:bg-slate-800 focus:outline-none focus:ring-2 focus:ring-offset-2 focus:ring-slate-900"
          >
            Salvar Alterações da Joia
          </button>
          {status && <p className="mt-4 text-center font-medium text-red-500">{status}</p>}
        </div>
      </form>

      <LoadingOverlay show={saving} />
    </div>
  )
}
