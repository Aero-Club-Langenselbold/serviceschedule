import type { OperationsDocument } from '~/types/flight-operations'

/** The documents of the operations (manuals, how-tos): read by flight directors and operations administrators. */
export const useOperationsDocuments = () => {
  const { t } = useI18n()
  const toast = useToast()

  /** Through the API, which needs the token; always saved as a file, never opened in the page. */
  const downloadDocument = async (document_: OperationsDocument) => {
    const { data, error } = await useAPI<Blob>(`/operations/documents/${document_.id}`, { method: 'GET', responseType: 'blob' })
    if (error.value || !(data.value instanceof Blob)) {
      toast.add({ title: t('settings.operations.downloadError'), icon: 'i-lucide-bomb', color: 'error' })
      return
    }
    const url = window.URL.createObjectURL(data.value)
    const link = document.createElement('a')
    link.href = url
    link.download = document_.fileName
    link.click()
    window.URL.revokeObjectURL(url)
  }

  return { downloadDocument }
}
