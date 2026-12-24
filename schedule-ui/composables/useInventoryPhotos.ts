import type { InventoryItem } from '~/types/maintenance'

/** Longest side of the small version of an inventory photo, shown in the selection lists and the inventory list. */
export const INVENTORY_THUMBNAIL_SIDE = 160

/** The photo of an inventory item; the id of the photo makes a replaced one load anew instead of from the cache. */
export const inventoryPhotoPath = (itemId: string, photoId: string) => `/maintenance/inventory/${itemId}/photo?v=${encodeURIComponent(photoId)}`

export const inventoryThumbnailPath = (itemId: string, photoId: string) => `/maintenance/inventory/${itemId}/photo/thumbnail?v=${encodeURIComponent(photoId)}`

/**
 * The small versions already loaded, by photo id, for the whole session: a selection list shows the same pictures every time
 * it opens. They need the token, so they are loaded as blob; null = could not be loaded.
 */
const thumbnails = new Map<string, Promise<string | null>>()

export function loadInventoryThumbnail(itemId: string, photoId: string): Promise<string | null> {
    let url = thumbnails.get(photoId)
    if (!url) {
        url = useAPI<Blob>(inventoryThumbnailPath(itemId, photoId), { method: 'GET', responseType: 'blob' }).then(({ data, error }) => {
            if (error.value || !(data.value instanceof Blob)) {
                thumbnails.delete(photoId)
                return null
            }
            try {
                return URL.createObjectURL(data.value)
            } catch {
                return null
            }
        })
        thumbnails.set(photoId, url)
    }
    return url
}

/**
 * The small version of a photo as JPEG (longest side INVENTORY_THUMBNAIL_SIDE); null when the browser cannot decode the
 * photo, the backend then shows the photo itself in the lists.
 */
export async function makeInventoryThumbnail(file: File): Promise<File | null> {
    try {
        const bitmap = await createImageBitmap(file)
        const scale = Math.min(1, INVENTORY_THUMBNAIL_SIDE / Math.max(bitmap.width, bitmap.height))
        const canvas = document.createElement('canvas')
        canvas.width = Math.max(1, Math.round(bitmap.width * scale))
        canvas.height = Math.max(1, Math.round(bitmap.height * scale))
        canvas.getContext('2d')!.drawImage(bitmap, 0, 0, canvas.width, canvas.height)
        bitmap.close()
        const blob = await new Promise<Blob | null>(resolve => canvas.toBlob(resolve, 'image/jpeg', 0.8))
        return blob ? new File([blob], 'thumbnail.jpg', { type: 'image/jpeg' }) : null
    } catch {
        return null
    }
}


/**
 * Uploads the photo of an item (scaled down like every photo) with its small version; answers the item as the server
 * has it now. errorKey: the text to show when it failed.
 */
export async function uploadInventoryPhoto(itemId: string, original: File): Promise<{ item: InventoryItem | null, errorKey: string | null }> {
    const file = await scalePhoto(original)
    if (!isAcceptedPhoto(file)) {
        return { item: null, errorKey: 'maintenance.inventory.photo.notAccepted' }
    }
    const body = new FormData()
    body.append('file', file, file.name)
    const thumbnail = await makeInventoryThumbnail(file)
    if (thumbnail) {
        body.append('thumbnail', thumbnail, thumbnail.name)
    }
    const { data, error } = await useAPI<InventoryItem>(`/maintenance/inventory/${itemId}/photo`, { method: 'PUT', body })
    if (error.value) {
        return { item: null, errorKey: error.value.statusCode === 413 ? 'maintenance.inventory.photo.tooLarge' : 'maintenance.inventory.photo.error' }
    }
    return { item: data.value as InventoryItem, errorKey: null }
}
