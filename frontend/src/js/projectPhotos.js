/**
 * Optional photos on a project request.
 *
 * New photos are resized here and saved with the project in PostgreSQL.
 * loadPhotos reads legacy browser photos for explicit import without deleting them.
 */

export const MAX_PHOTOS = 4;
export const MAX_FILE_BYTES = 8 * 1024 * 1024;
export const ALLOWED_TYPES = ['image/jpeg', 'image/png', 'image/webp'];

const MAX_EDGE = 900;
const JPEG_QUALITY = 0.72;

const storageKey = (projectId) => `trademon-project-photos-${projectId}`;

/** Returns an error message for a file that cannot be used, or '' if it is fine. */
export function checkPhotoFile(file) {
  if (!ALLOWED_TYPES.includes(file.type)) {
    return `${file.name} is not a JPG, PNG or WebP image.`;
  }
  if (file.size > MAX_FILE_BYTES) {
    return `${file.name} is larger than 8 MB.`;
  }
  return '';
}

/** Reads an image file and returns a smaller JPEG as a data URL. */
export function shrinkPhoto(file) {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onerror = () => reject(new Error(`${file.name} could not be read.`));
    reader.onload = () => {
      const image = new Image();
      image.onerror = () => reject(new Error(`${file.name} is not a readable image.`));
      image.onload = () => {
        const scale = Math.min(1, MAX_EDGE / Math.max(image.width, image.height));
        const canvas = document.createElement('canvas');
        canvas.width = Math.max(1, Math.round(image.width * scale));
        canvas.height = Math.max(1, Math.round(image.height * scale));

        const context = canvas.getContext('2d');
        // JPEG has no transparency, so a transparent PNG would turn black.
        context.fillStyle = '#ffffff';
        context.fillRect(0, 0, canvas.width, canvas.height);
        context.drawImage(image, 0, 0, canvas.width, canvas.height);

        resolve(canvas.toDataURL('image/jpeg', JPEG_QUALITY));
      };
      image.src = reader.result;
    };
    reader.readAsDataURL(file);
  });
}

export function loadPhotos(projectId) {
  try {
    const saved = JSON.parse(window.localStorage.getItem(storageKey(projectId)) || '[]');
    return Array.isArray(saved) ? saved : [];
  } catch {
    return [];
  }
}

