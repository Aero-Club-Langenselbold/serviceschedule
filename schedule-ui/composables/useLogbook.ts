import type { LogbookEntry } from '~/types/maintenance'

/** Photos of logbook entries: scaled down in the browser (see scalePhoto) and uploaded one by one. */
export function useLogbookPhotos() {
    const { t } = useI18n()
    const toast = useToast()

    /**
     * Uploads the files to the entry and calls onUploaded with the entry after every photo; stops at the first failure.
     * Files that cannot be uploaded at all are skipped with a message.
     */
    const uploadPhotos = async (entryId: string, files: File[], onUploaded: (entry: LogbookEntry) => void) => {
        for (const original of files) {
            const file = await scalePhoto(original)
            if (!isAcceptedPhoto(file)) {
                toast.add({ title: t('winch.photos.notAccepted', { name: original.name }), icon: 'i-lucide-bomb', color: 'error' })
                continue
            }
            const body = new FormData()
            body.append('file', file, file.name)
            const { data, error } = await useAPI<LogbookEntry>(`/maintenance/logbook/${entryId}/photos`, { method: 'POST', body })
            if (error.value) {
                toast.add({ title: t(error.value.statusCode === 413 ? 'winch.photos.tooLarge' : 'maintenance.logbook.photoError'), icon: 'i-lucide-bomb', color: 'error' })
                return
            }
            onUploaded(data.value as LogbookEntry)
        }
    }

    return { uploadPhotos }
}
