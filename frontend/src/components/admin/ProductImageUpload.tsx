import { useRef, useState, type ChangeEvent } from "react";
import { Image as ImageIcon, Star, Trash2, Upload } from "lucide-react";
import { getStoredToken } from "@/lib/auth";
import {
  deleteProductGalleryImage,
  setPrimaryProductImage,
  uploadProductGalleryImage,
} from "@/services/productService";
import type { ProductImageItem } from "@/types/product";
import { LoadingOverlay } from "@/components/ui/spinner";

const MAX_GALLERY_IMAGES = 6;

interface ProductImageUploadProps {
  productId: string;
  currentImageUrl: string;
  initialImages?: ProductImageItem[];
  onPrimaryImageChange?: (imageUrl: string) => void;
}

const sortImages = (images: ProductImageItem[]): ProductImageItem[] =>
  [...images].sort((a, b) => a.displayOrder - b.displayOrder);

const reindexImages = (images: ProductImageItem[]): ProductImageItem[] =>
  sortImages(images).map((image, index) => ({ ...image, displayOrder: index }));

export function ProductImageUpload({
  productId,
  currentImageUrl,
  initialImages,
  onPrimaryImageChange,
}: ProductImageUploadProps) {
  const [images, setImages] = useState<ProductImageItem[]>(() =>
    sortImages(initialImages ?? [])
  );
  const [selectedFiles, setSelectedFiles] = useState<File[]>([]);
  const [primaryImageUrl, setPrimaryImageUrl] = useState(currentImageUrl);
  const [busy, setBusy] = useState(false);
  const [busyImageId, setBusyImageId] = useState<string | null>(null);
  const [error, setError] = useState("");
  const [feedback, setFeedback] = useState("");
  const fileInputRef = useRef<HTMLInputElement | null>(null);

  const effectivePrimaryUrl = primaryImageUrl || images[0]?.imageUrl || "";
  const remainingSlots = Math.max(0, MAX_GALLERY_IMAGES - images.length);
  const selectionExceedsLimit = selectedFiles.length > remainingSlots;

  const handleFileChange = (event: ChangeEvent<HTMLInputElement>) => {
    const files = Array.from(event.target.files ?? []);
    setSelectedFiles(files);
    setError("");
    setFeedback("");

    if (files.length > remainingSlots) {
      setError(`Limite máximo de ${MAX_GALLERY_IMAGES} fotos por produto.`);
    }
  };

  const handleUpload = async () => {
    setError("");
    setFeedback("");

    if (selectedFiles.length === 0) return;

    if (selectionExceedsLimit) {
      setError(`Limite máximo de ${MAX_GALLERY_IMAGES} fotos por produto.`);
      return;
    }

    const token = getStoredToken();

    if (!token) {
      setError("Sua sessão expirou. Faça login novamente para gerir a galeria.");
      return;
    }

    setBusy(true);

    try {
      const uploaded: ProductImageItem[] = [];

      for (const file of selectedFiles) {
        const image = await uploadProductGalleryImage(productId, file, token);
        if (image) uploaded.push(image);
      }

      setImages((prev) => sortImages([...prev, ...uploaded]));

      if (!primaryImageUrl && uploaded.length > 0) {
        const firstImage = uploaded[0]!;
        setPrimaryImageUrl(firstImage.imageUrl);
        onPrimaryImageChange?.(firstImage.imageUrl);
      }

      setSelectedFiles([]);
      if (fileInputRef.current) fileInputRef.current.value = "";
      setFeedback(
        uploaded.length > 1
          ? "Imagens adicionadas à galeria com sucesso."
          : "Imagem adicionada à galeria com sucesso."
      );
    } catch (err) {
      setError(
        err instanceof Error ? err.message : "Não foi possível enviar as imagens para a galeria."
      );
    } finally {
      setBusy(false);
    }
  };

  const handleSetPrimary = async (image: ProductImageItem) => {
    setError("");
    setFeedback("");

    const token = getStoredToken();

    if (!token) {
      setError("Sua sessão expirou. Faça login novamente para gerir a galeria.");
      return;
    }

    setBusyImageId(image.id);

    try {
      const updated = await setPrimaryProductImage(productId, image.id, token);
      const nextImages =
        Array.isArray(updated) && updated.length > 0
          ? sortImages(updated)
          : reindexImages([
              image,
              ...images.filter((item) => item.id !== image.id),
            ]);

      setImages(nextImages);
      setPrimaryImageUrl(image.imageUrl);
      onPrimaryImageChange?.(image.imageUrl);
      setFeedback("Foto principal atualizada com sucesso.");
    } catch (err) {
      setError(
        err instanceof Error ? err.message : "Não foi possível definir a imagem principal."
      );
    } finally {
      setBusyImageId(null);
    }
  };

  const handleDelete = async (image: ProductImageItem) => {
    setError("");
    setFeedback("");

    const token = getStoredToken();

    if (!token) {
      setError("Sua sessão expirou. Faça login novamente para gerir a galeria.");
      return;
    }

    setBusyImageId(image.id);

    try {
      await deleteProductGalleryImage(productId, image.id, token);

      const remaining = reindexImages(images.filter((item) => item.id !== image.id));
      setImages(remaining);

      if (image.imageUrl === effectivePrimaryUrl) {
        const nextPrimaryUrl = remaining[0]?.imageUrl ?? "";
        setPrimaryImageUrl(nextPrimaryUrl);
        onPrimaryImageChange?.(nextPrimaryUrl);
      }

      setFeedback("Imagem removida da galeria com sucesso.");
    } catch (err) {
      setError(err instanceof Error ? err.message : "Não foi possível remover a imagem da galeria.");
    } finally {
      setBusyImageId(null);
    }
  };

  const isWorking = busy || busyImageId !== null;

  return (
    <div className="rounded-md border border-slate-200 bg-slate-50 p-4">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div>
          <h3 className="text-sm font-medium text-gray-700">Galeria de fotos</h3>
          <p className="text-xs text-slate-500">
            Adicione até {MAX_GALLERY_IMAGES} fotos. A foto principal é usada como capa do produto.
          </p>
        </div>
        <span className="rounded-full bg-white px-2.5 py-1 text-xs font-semibold text-slate-600 ring-1 ring-slate-200">
          {images.length}/{MAX_GALLERY_IMAGES}
        </span>
      </div>

      {images.length > 0 ? (
        <div className="mt-4 grid grid-cols-2 gap-3 sm:grid-cols-3">
          {images.map((image, index) => {
            const isPrimary = image.imageUrl === effectivePrimaryUrl;

            return (
              <div
                key={image.id}
                className={`overflow-hidden rounded-md border bg-white ${
                  isPrimary ? "border-yellow-500 ring-1 ring-yellow-500" : "border-slate-200"
                }`}
              >
                <div className="relative aspect-square">
                  <img
                    src={image.imageUrl}
                    alt={`Foto ${index + 1} da galeria`}
                    className="h-full w-full object-cover"
                  />
                  {isPrimary && (
                    <span className="absolute left-2 top-2 inline-flex items-center gap-1 rounded-full bg-yellow-500 px-2 py-0.5 text-[10px] font-bold uppercase text-white">
                      <Star className="size-3" /> Principal
                    </span>
                  )}
                </div>
                <div className="flex flex-col gap-1 p-2">
                  {!isPrimary && (
                    <button
                      type="button"
                      onClick={() => void handleSetPrimary(image)}
                      disabled={isWorking}
                      className="inline-flex items-center justify-center gap-1 rounded-md bg-slate-100 px-2 py-1.5 text-xs font-medium text-slate-700 transition-colors hover:bg-slate-200 disabled:opacity-50"
                    >
                      <Star className="size-3" /> Definir como principal
                    </button>
                  )}
                  <button
                    type="button"
                    onClick={() => void handleDelete(image)}
                    disabled={isWorking}
                    className="inline-flex items-center justify-center gap-1 rounded-md px-2 py-1.5 text-xs font-medium text-red-600 transition-colors hover:bg-red-50 disabled:opacity-50"
                  >
                    <Trash2 className="size-3" /> Remover
                  </button>
                </div>
              </div>
            );
          })}
        </div>
      ) : (
        <div className="mt-4 flex flex-col items-center justify-center gap-2 rounded-md border-2 border-dashed border-slate-300 bg-white px-6 py-6 text-center">
          <ImageIcon className="size-7 text-slate-400" />
          <p className="text-sm font-medium text-slate-600">Nenhuma foto na galeria</p>
          <p className="text-xs text-slate-500">
            Envie fotos adicionais para mostrar a joia de diferentes ângulos.
          </p>
        </div>
      )}

      <div className="mt-4 border-t border-slate-200 pt-4">
        <label htmlFor="galeria-fotos" className="block text-sm font-medium text-gray-700">
          Adicionar fotos {remainingSlots > 0 ? `(até ${remainingSlots} restantes)` : ""}
        </label>
        <div className="mt-2 flex flex-col gap-3 sm:flex-row sm:items-center">
          <input
            ref={fileInputRef}
            id="galeria-fotos"
            type="file"
            accept="image/*"
            multiple
            onChange={handleFileChange}
            disabled={isWorking || remainingSlots === 0}
            className="block w-full text-sm text-slate-500 file:mr-4 file:rounded-md file:border-0 file:bg-yellow-50 file:px-4 file:py-2 file:text-sm file:font-semibold file:text-yellow-700 hover:file:bg-yellow-100 disabled:opacity-50"
          />
          <button
            type="button"
            onClick={() => void handleUpload()}
            disabled={isWorking || selectedFiles.length === 0 || selectionExceedsLimit}
            className="inline-flex flex-shrink-0 items-center justify-center gap-2 rounded-md bg-slate-900 px-4 py-2 text-sm font-medium text-white transition-colors hover:bg-slate-800 disabled:opacity-50"
          >
            <Upload className="size-4" /> {busy ? "A enviar..." : "Adicionar à galeria"}
          </button>
        </div>
        {remainingSlots === 0 && (
          <p className="mt-2 text-xs text-slate-500">
            Limite de {MAX_GALLERY_IMAGES} fotos atingido. Remova uma foto para adicionar outra.
          </p>
        )}
        {error && (
          <p role="alert" className="mt-2 text-sm text-red-600">
            {error}
          </p>
        )}
        {feedback && (
          <p role="status" className="mt-2 text-sm text-emerald-700">
            {feedback}
          </p>
        )}
      </div>

      <LoadingOverlay show={busy} />
    </div>
  );
}
