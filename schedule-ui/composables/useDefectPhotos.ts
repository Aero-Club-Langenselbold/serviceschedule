import type { DefectDetail } from '~/types/maintenance'

/** The image of a photo of a defect (needs the token, loaded as blob). */
export const defectPhotoPath = (photoId: string) => `/maintenance/defects/photos/${photoId}`

/** Photos of defects: scaled down in the browser (see scalePhoto) and uploaded one by one, like the photos of the logbook. */
export function useDefectPhotos() {
    const { t } = useI18n()
    const toast = useToast()

    /**
     * Uploads the files to the defect and answers the defect as the server stored it after the last photo (null if none was
     * uploaded); stops at the first failure. Files that cannot be uploaded at all are skipped with a message.
     */
    const uploadPhotos = async (defectId: string, files: File[]): Promise<DefectDetail | null> => {
        let latest: DefectDetail | null = null
        for (const original of files) {
            const file = await scalePhoto(original)
            if (!isAcceptedPhoto(file)) {
                toast.add({ title: t('winch.photos.notAccepted', { name: original.name }), icon: 'i-lucide-bomb', color: 'error' })
                continue
            }
            const body = new FormData()
            body.append('file', file, file.name)
            const { data, error } = await useAPI<DefectDetail>(`/maintenance/defects/${defectId}/photos`, { method: 'POST', body })
            if (error.value) {
                toast.add({ title: t(error.value.statusCode === 413 ? 'winch.photos.tooLarge' : 'maintenance.defect.photoError'), icon: 'i-lucide-bomb', color: 'error' })
                return latest
            }
            latest = data.value as DefectDetail
        }
        return latest
    }

    return { uploadPhotos }
}
