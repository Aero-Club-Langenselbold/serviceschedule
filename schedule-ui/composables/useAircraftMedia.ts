import type { EquipmentCategory } from '~/types/maintenance'

/** Largest manual the backend accepts (PDF). */
export const MANUAL_MAX_BYTES = 50 * 1024 * 1024

/** The photo of an aircraft; the id of the photo makes a replaced one load anew instead of from the cache. */
export const aircraftPhotoPath = (aircraftId: string, photoId: string) => `/maintenance/aircraft/${aircraftId}/photo?v=${encodeURIComponent(photoId)}`

/** Photo and manual (flight manual, operating instructions) of an aircraft or other equipment. */
export function useAircraftMedia() {
    const { t, locale } = useI18n()
    const toast = useToast()

    /** Flight manual for aircraft, operating instructions for everything else. */
    const manualLabel = (category: EquipmentCategory | null | undefined) => t(`maintenance.media.manual.${category === 'AIRCRAFT' || !category ? 'AIRCRAFT' : 'OTHER'}`)

    const formatSize = (bytes: number | null | undefined) => {
        const value = bytes ?? 0
        return value >= 1024 * 1024
            ? `${(value / 1024 / 1024).toLocaleString(locale.value, { maximumFractionDigits: 1 })} MB`
            : `${Math.max(1, Math.round(value / 1024)).toLocaleString(locale.value)} KB`
    }

    /**
     * Opens the uploaded manual in a new tab. It needs the token, so it is loaded as blob; the tab is opened before
     * loading, browsers block it afterwards. Without a tab it is downloaded instead.
     */
    const openManual = async (aircraftId: string, fileName?: string | null) => {
        const target = window.open('', '_blank')
        const { data, error } = await useAPI<Blob>(`/maintenance/aircraft/${aircraftId}/manual`, { method: 'GET', responseType: 'blob' })
        if (error.value || !(data.value instanceof Blob)) {
            target?.close()
            toast.add({ title: t('maintenance.media.manualOpenError'), icon: 'i-lucide-bomb', color: 'error' })
            return
        }
        const url = URL.createObjectURL(new Blob([data.value], { type: 'application/pdf' }))
        if (target) {
            target.location.href = url
        } else {
            const link = document.createElement('a')
            link.href = url
            link.download = fileName ?? 'manual.pdf'
            link.click()
        }
        setTimeout(() => URL.revokeObjectURL(url), 60_000)
    }

    return { manualLabel, formatSize, openManual }
}
