const MAX_IMAGE_SIDE = 1600;

/**
 * Vuelve a dibujar la foto. Así pierde los datos ocultos del teléfono (GPS,
 * modelo, hora), que delatarían dónde vive quien denuncia, y pesa menos.
 * Si no se puede leer, lanza: nunca se sube la original.
 */
export async function withoutMetadata(photo: File): Promise<File> {
  const bitmap = await createImageBitmap(photo).catch(() => {
    throw new Error("No se pudo leer la foto. Prueba con otra en JPG o PNG.");
  });
  const scale = Math.min(
    1,
    MAX_IMAGE_SIDE / Math.max(bitmap.width, bitmap.height),
  );
  const canvas = document.createElement("canvas");
  canvas.width = Math.round(bitmap.width * scale);
  canvas.height = Math.round(bitmap.height * scale);
  canvas.getContext("2d")!.drawImage(bitmap, 0, 0, canvas.width, canvas.height);
  bitmap.close();
  const blob = await new Promise<Blob | null>((resolve) =>
    canvas.toBlob(resolve, "image/jpeg", 0.85),
  );
  if (!blob) throw new Error("No se pudo preparar la foto.");
  return new File([blob], `foto-${Date.now()}.jpg`, { type: "image/jpeg" });
}
