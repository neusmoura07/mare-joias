import { httpGet, httpPost, httpPut } from "@/lib/http";

/** Alinhado ao HeroConfigDTO do backend. */
export interface HeroConfigDto {
  collectionLabel: string;
  title: string;
  subtitle: string;
  imageUrl: string | null;
}

/** Payload aceito por `PUT /admin/storefront/hero`. */
export interface HeroConfigPayload {
  collectionLabel: string;
  title: string;
  subtitle: string;
  imageUrl?: string | null;
}

/** Banner principal da home (endpoint público). */
export async function getHeroConfig(): Promise<HeroConfigDto> {
  return httpGet<HeroConfigDto>("/storefront/hero", {
    errorMessage: "Não foi possível carregar o banner da home.",
  });
}

/** Atualiza os textos do banner (exclusivo para administradores). */
export async function updateHeroConfig(
  payload: HeroConfigPayload,
  token: string
): Promise<HeroConfigDto> {
  return httpPut<HeroConfigDto>("/admin/storefront/hero", payload, {
    auth: true,
    token,
    errorMessage: "Não foi possível salvar o banner da home.",
  });
}

/** Envia a imagem de fundo do banner para o Cloudinary via backend. */
export async function uploadHeroImage(file: File, token: string): Promise<HeroConfigDto> {
  const formData = new FormData();
  formData.append("file", file);

  return httpPost<HeroConfigDto>("/admin/storefront/hero/image", formData, {
    auth: true,
    token,
    errorMessage: "Não foi possível enviar a imagem do banner.",
  });
}
