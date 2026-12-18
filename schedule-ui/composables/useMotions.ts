import type { Motion } from '~/types/poll'

/** What can be uploaded as the file of a motion (backend: MotionService#TYPES), at most 10 MB. */
export const MOTION_FILE_TYPES = ['application/pdf', 'image/png', 'image/jpeg', 'text/plain', 'application/msword',
  'application/vnd.openxmlformats-officedocument.wordprocessingml.document', 'application/vnd.oasis.opendocument.text']
export const MOTION_FILE_ACCEPT = ['.pdf', '.png', '.jpg', '.jpeg', '.txt', '.doc', '.docx', '.odt', ...MOTION_FILE_TYPES].join(',')
export const MOTION_FILE_MAX_BYTES = 10 * 1024 * 1024

/** Texts and the download of the motions of an event. */
export function useMotions() {
  const { t } = useI18n()
  const toast = useToast()

  /** "Antrag 2: Neue Winde", numbered in their order as in the minutes. */
  const motionLabel = (motions: Motion[], id: string | null) => {
    const index = motions.findIndex(motion => motion.id === id)
    return index < 0 ? null : t('events.motions.label', { n: index + 1, title: motions[index]!.title })
  }

  /** Through the API, which needs the token; always saved as a file, never opened in the page. */
  const downloadMotion = async (eventId: string, motions: Motion[], motion: Motion) => {
    const { data, error } = await useAPI<Blob>(`/events/${eventId}/motions/${motion.id}/file`, { method: 'GET', responseType: 'blob' })
    if (error.value || !data.value) {
      toast.add({ title: t('events.motions.downloadError'), icon: 'i-lucide-bomb', color: 'error' })
      return
    }
    const url = window.URL.createObjectURL(data.value)
    const link = document.createElement('a')
    link.href = url
    link.download = motion.file?.name ?? t('events.motions.fileName', { n: motions.indexOf(motion) + 1 })
    link.click()
    window.URL.revokeObjectURL(url)
  }

  return { motionLabel, downloadMotion }
}
