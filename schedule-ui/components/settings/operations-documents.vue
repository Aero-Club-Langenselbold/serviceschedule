<template>
  <UCard :ui="{ root: 'rounded-xl' }" data-operations-documents>
    <template #header>
      <div class="space-y-1">
        <div class="flex items-center gap-1">
          <h2 class="text-lg font-semibold text-highlighted">{{ $t('settings.operations.documents') }}</h2>
          <HelpButton topic="operations/operations-settings#documents" />
        </div>
        <p class="text-sm text-muted">{{ $t('settings.operations.documentsHint') }}</p>
      </div>
    </template>
    <div class="space-y-4">
      <p v-if="documents.length === 0" class="text-sm text-muted">{{ $t('settings.operations.noDocuments') }}</p>
      <ul v-else class="divide-y divide-default rounded-lg border border-default">
        <li v-for="(document_, index) in documents" :key="document_.id" class="flex flex-wrap items-center gap-2 p-3" :data-operations-document="document_.title">
          <div class="min-w-48 flex-1">
            <UInput v-model="titles[document_.id]" :aria-label="$t('settings.operations.documentTitle')" maxlength="200" class="w-full" data-document-title />
            <p class="mt-1 text-xs text-muted">
              {{ document_.fileName }} · {{ formatSize(document_.sizeBytes) }} · {{ $t('settings.operations.uploaded', { name: document_.uploadedBy?.name ?? $t('common.unknownUser'), date: formatDate(document_.uploadedAt) }) }}
            </p>
          </div>
          <div class="flex gap-1">
            <UButton
              v-if="(titles[document_.id] ?? '').trim() && titles[document_.id]!.trim() !== document_.title"
              icon="i-lucide-save" :label="$t('common.save')" size="sm" :loading="busy" data-document-rename @click="rename(document_)"
            />
            <UButton color="neutral" variant="ghost" icon="i-lucide-download" :aria-label="$t('settings.operations.download')" data-document-download @click="downloadDocument(document_)" />
            <UButton
              color="neutral" variant="ghost" icon="i-lucide-arrow-up" :disabled="index === 0 || busy" :aria-label="$t('settings.operations.up')"
              data-document-up @click="move(index, -1)"
            />
            <UButton
              color="neutral" variant="ghost" icon="i-lucide-arrow-down" :disabled="index === documents.length - 1 || busy" :aria-label="$t('settings.operations.down')"
              data-document-down @click="move(index, 1)"
            />
            <ConfirmationDialog
              variant="ghost" color="error" icon="i-lucide-trash-2" :loading="false" :button-label="undefined" button-class=""
              :tooltip="$t('common.delete')" :modal-title="$t('settings.operations.deleteDocument', { title: document_.title })"
              :confirm-label="$t('common.delete')" :abort-label="$t('common.cancel')" :on-confirm="() => remove(document_)"
            />
          </div>
        </li>
      </ul>
      <form class="space-y-3 rounded-lg border border-dashed border-default p-3" data-document-upload @submit.prevent="upload">
        <UFormField :label="$t('settings.operations.documentTitle')" required>
          <UInput v-model="newTitle" maxlength="200" class="w-full" data-new-document-title />
        </UFormField>
        <UFormField :label="$t('settings.operations.file')" :help="$t('settings.operations.fileHint')" required>
          <input
            ref="fileInput" type="file" :accept="ACCEPT" class="block w-full text-sm" data-new-document-file
            @change="file = ($event.target as HTMLInputElement).files?.[0] ?? null"
          >
        </UFormField>
        <div class="flex justify-end">
          <UButton type="submit" icon="i-lucide-upload" :label="$t('settings.operations.upload')" :loading="busy" :disabled="!newTitle.trim() || !file" data-document-upload-save />
        </div>
      </form>
    </div>
  </UCard>
</template>

<script lang="ts" setup>
import type { OperationsDocument, OperationsSettings } from '~/types/flight-operations'

/**
 * The documents of the operations (manuals, how-tos) for flight directors: upload, rename, order and delete. Every
 * change answers the whole settings.
 */
const props = defineProps<{ documents: OperationsDocument[] }>()
const emit = defineEmits<{ changed: [settings: OperationsSettings] }>()

const ACCEPT = '.pdf,.png,.jpg,.jpeg,.txt,.doc,.docx,.odt'
const MAX_BYTES = 50 * 1024 * 1024

const { t, locale } = useI18n()
const toast = useToast()
const { formatSize } = useAircraftMedia()
const { downloadDocument } = useOperationsDocuments()

const titles = ref<Record<string, string>>({})
const newTitle = ref('')
const file = ref<File | null>(null)
const fileInput = ref<HTMLInputElement | null>(null)
const busy = ref(false)

watch(() => props.documents, (documents) => {
  titles.value = Object.fromEntries(documents.map(document_ => [document_.id, document_.title]))
}, { immediate: true })

const formatDate = (value: string) => new Date(value).toLocaleDateString(locale.value)

const send = async (path: string, options: Record<string, unknown>, failure: string) => {
  busy.value = true
  const { data, error } = await useAPI<OperationsSettings>(path, options)
  busy.value = false
  if (error.value) {
    const status = error.value.statusCode
    toast.add({ title: status === 413 ? t('settings.operations.fileTooLarge') : t(failure), icon: 'i-lucide-bomb', color: 'error' })
    return false
  }
  emit('changed', data.value as OperationsSettings)
  return true
}

const upload = async () => {
  if (!file.value) {
    return
  }
  if (file.value.size > MAX_BYTES) {
    toast.add({ title: t('settings.operations.fileTooLarge'), icon: 'i-lucide-bomb', color: 'error' })
    return
  }
  const body = new FormData()
  body.append('title', newTitle.value.trim())
  body.append('file', file.value)
  if (await send('/operations/settings/documents', { method: 'POST', body }, 'settings.operations.uploadError')) {
    newTitle.value = ''
    file.value = null
    if (fileInput.value) {
      fileInput.value.value = ''
    }
  }
}

const rename = (document_: OperationsDocument) =>
  send(`/operations/settings/documents/${document_.id}`, { method: 'PUT', body: { title: titles.value[document_.id]!.trim() } }, 'settings.operations.saveError')

const move = (index: number, by: number) => {
  const ids = props.documents.map(document_ => document_.id)
  const [id] = ids.splice(index, 1)
  ids.splice(index + by, 0, id!)
  return send('/operations/settings/documents/order', { method: 'PUT', body: { ids } }, 'settings.operations.saveError')
}

const remove = (document_: OperationsDocument) =>
  send(`/operations/settings/documents/${document_.id}`, { method: 'DELETE' }, 'settings.operations.saveError')
</script>
