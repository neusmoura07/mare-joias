import { createFileRoute, useNavigate } from '@tanstack/react-router'
import { useEffect, useState, type ChangeEvent, type FormEvent, type ReactNode } from 'react'
import { Image, Layers, Sparkles, Tag, type LucideIcon } from 'lucide-react'
import { httpPost } from '@/lib/http'
import { LoadingOverlay } from '@/components/ui/spinner'
import { getCategories, type CategoryDto } from '@/services/categoryService'
import { getMaterials, type MaterialDto } from '@/services/materialService'

export const Route = createFileRoute('/admin/produtos/novo')({
  component: NovoProdutoAdmin,
})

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

  const handleChange = (e: ChangeEvent<HTMLInputElement | HTMLTextAreaElement | HTMLSelectElement>) => {
    const { name, value } = e.target
    setFormData((prev) => ({
      ...prev,
      [name]: name === 'priceCents' || name === 'stockQuantity' ? Number(value) : value,
    }))
  }

  const handleSubmit = async (e: FormEvent) => {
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
    <div className="mx-auto mt-10 mb-10 max-w-3xl px-4 sm:px-6">
      <div className="mb-6">
        <h1 className="text-2xl font-bold text-slate-800">Adicionar Nova Joia</h1>
        <p className="mt-2 text-sm text-slate-500">
          Passo 1 de 2: preencha as informações básicas em cada secção. Poderá fazer o upload da
          foto e adicionar a grelha de tamanhos no próximo ecrã.
        </p>
      </div>

      <form onSubmit={handleSubmit} className="space-y-5">
        <FormSection
          number={1}
          title="Dados básicos"
          description="Identificação da joia na loja: nome, URL amigável e descrição."
          icon={Tag}
        >
          <div className="grid gap-4 sm:grid-cols-2">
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
              <label htmlFor="produto-slug" className="block text-sm font-medium text-gray-700">
                Slug (URL amigável)
              </label>
              <input
                id="produto-slug"
                required
                type="text"
                name="slug"
                value={formData.slug}
                onChange={handleChange}
                placeholder="anel-sol-lua"
                className="mt-1 block w-full rounded-md border-gray-300 shadow-sm border p-2"
              />
            </div>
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
          description="Defina a classificação da peça e se ela aparece na montra de lançamentos."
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

            <div>
              <label htmlFor="produto-material" className="block text-sm font-medium text-gray-700">
                Material
              </label>
              <select
                id="produto-material"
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
          title="Preço, SKU & Estoque"
          description="Código interno, valor de venda e quantidade inicial disponível."
          icon={Sparkles}
        >
          <div className="grid gap-4 sm:grid-cols-3">
            <div>
              <label htmlFor="produto-sku" className="block text-sm font-medium text-gray-700">
                SKU
              </label>
              <input
                id="produto-sku"
                required
                type="text"
                name="sku"
                value={formData.sku}
                onChange={handleChange}
                className="mt-1 block w-full rounded-md border-gray-300 shadow-sm border p-2"
              />
            </div>
            <div>
              <label htmlFor="produto-preco" className="block text-sm font-medium text-gray-700">
                Preço (em cêntimos)
              </label>
              <input
                id="produto-preco"
                required
                type="number"
                name="priceCents"
                value={formData.priceCents}
                onChange={handleChange}
                placeholder="12990"
                className="mt-1 block w-full rounded-md border-gray-300 shadow-sm border p-2"
              />
            </div>
            <div>
              <label htmlFor="produto-estoque" className="block text-sm font-medium text-gray-700">
                Quantidade Inicial
              </label>
              <input
                id="produto-estoque"
                required
                type="number"
                name="stockQuantity"
                value={formData.stockQuantity}
                onChange={handleChange}
                className="mt-1 block w-full rounded-md border-gray-300 shadow-sm border p-2"
              />
            </div>
          </div>
        </FormSection>

        <FormSection
          number={4}
          title="Imagem do produto"
          description="A foto é enviada no passo seguinte, depois de a joia ser criada."
          icon={Image}
        >
          <div className="flex flex-col items-center justify-center gap-2 rounded-md border-2 border-dashed border-slate-300 bg-slate-50 px-6 py-8 text-center">
            <Image className="size-8 text-slate-400" />
            <p className="text-sm font-medium text-slate-600">
              Nenhuma imagem selecionada ainda
            </p>
            <p className="max-w-md text-xs text-slate-500">
              Ao criar a joia será redirecionado para o ecrã de edição, onde poderá enviar a imagem
              e gerir os tamanhos e o estoque.
            </p>
          </div>
        </FormSection>

        <div className="rounded-lg border border-slate-200 bg-white p-5 shadow-sm">
          <button
            type="submit"
            className="w-full flex justify-center py-3 px-4 border border-transparent rounded-md shadow-sm text-sm font-bold text-white bg-slate-900 hover:bg-slate-800 focus:outline-none focus:ring-2 focus:ring-offset-2 focus:ring-slate-900"
          >
            Criar Joia e Avançar
          </button>
          {status && <p className="mt-4 text-center font-medium text-slate-700">{status}</p>}
        </div>
      </form>
      <LoadingOverlay show={saving} />
    </div>
  )
}
