export const MAX_PROFILE_PHOTO_DIMENSION = 512;
export const MAX_PROFILE_PHOTO_BYTES = 200 * 1024;

export class ProfilePhotoError extends Error {
  constructor(message: string, cause?: unknown) {
    super(message, cause === undefined ? undefined : { cause });
    this.name = "ProfilePhotoError";
  }
}

export function getProfilePhotoDimensions(
  width: number,
  height: number,
): { width: number; height: number } {
  if (!Number.isFinite(width) || !Number.isFinite(height) || width < 1 || height < 1) {
    throw new ProfilePhotoError("The selected image has invalid dimensions.");
  }
  const scale = Math.min(1, MAX_PROFILE_PHOTO_DIMENSION / Math.max(width, height));
  return {
    width: Math.max(1, Math.round(width * scale)),
    height: Math.max(1, Math.round(height * scale)),
  };
}

function canvasToBlob(canvas: HTMLCanvasElement, quality: number): Promise<Blob> {
  return new Promise((resolve, reject) => {
    canvas.toBlob((blob) => {
      if (blob) resolve(blob);
      else reject(new ProfilePhotoError("The selected image could not be compressed."));
    }, "image/jpeg", quality);
  });
}

function blobToBase64(blob: Blob): Promise<string> {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onerror = () => reject(
      new ProfilePhotoError("The compressed image could not be read.", reader.error),
    );
    reader.onload = () => {
      if (typeof reader.result !== "string") {
        reject(new ProfilePhotoError("The compressed image could not be read."));
        return;
      }
      const separator = reader.result.indexOf(",");
      if (separator < 0) {
        reject(new ProfilePhotoError("The compressed image has an invalid format."));
        return;
      }
      resolve(reader.result.slice(separator + 1));
    };
    reader.readAsDataURL(blob);
  });
}

export async function compressProfilePhoto(file: File): Promise<string> {
  if (!file.type.startsWith("image/") || file.size === 0) {
    throw new ProfilePhotoError("Choose a valid image file.");
  }

  let image: ImageBitmap;
  try {
    image = await createImageBitmap(file, { imageOrientation: "from-image" });
  } catch (error) {
    throw new ProfilePhotoError("This image could not be opened. Choose another image.", error);
  }

  const canvas = document.createElement("canvas");
  try {
    const size = getProfilePhotoDimensions(image.width, image.height);
    canvas.width = size.width;
    canvas.height = size.height;
    const context = canvas.getContext("2d");
    if (!context) throw new ProfilePhotoError("Image processing is unavailable in this browser.");
    context.drawImage(image, 0, 0, size.width, size.height);

    for (let quality = 90; quality >= 45; quality -= 5) {
      const blob = await canvasToBlob(canvas, quality / 100);
      if (blob.size <= MAX_PROFILE_PHOTO_BYTES) return blobToBase64(blob);
    }
    throw new ProfilePhotoError("The image is too large after compression. Choose another image.");
  } finally {
    image.close();
    canvas.width = 0;
    canvas.height = 0;
  }
}
