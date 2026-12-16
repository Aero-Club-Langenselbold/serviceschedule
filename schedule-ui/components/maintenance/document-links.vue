<template>
  <div class="space-y-2">
    <div v-for="(link, index) in links" :key="index" class="space-y-1" data-document-row>
      <div class="flex items-start gap-2">
        <div class="grid min-w-0 flex-1 gap-2 sm:grid-cols-[2fr_3fr]">
          <UInput
            v-model="link.title" icon="i-lucide-tag" maxlength="100" class="w-full"
            :placeholder="$t('maintenance.documents.titlePlaceholder')" :aria-label="$t('maintenance.documents.name')" data-document-title
          />
          <UInput
            v-model="link.url" type="text" inputmode="url" icon="i-lucide-link" maxlength="2000" class="w-full"
            :color="isDocumentInvalid(link) ? 'error' : undefined" :highlight="isDocumentInvalid(link)" :aria-invalid="isDocumentInvalid(link)"
            :placeholder="$t('maintenance.documents.urlPlaceholder')" :aria-label="$t('maintenance.documents.url')" data-document-url
          />
        </div>
        <UButton color="neutral" variant="ghost" icon="i-lucide-x" :aria-label="$t('maintenance.documents.remove')" data-remove-document @click="links.splice(index, 1)" />
      </div>
      <p v-if="isDocumentInvalid(link)" class="text-sm text-error">{{ $t('maintenance.documents.invalid') }}</p>
    </div>
    <UButton
      color="neutral" variant="outline" size="sm" icon="i-lucide-plus" :label="$t('maintenance.documents.add')" data-add-document
      @click="links.push({ title: '', url: '' })"
    />
  </div>
</template>

<script lang="ts" setup>
import type { DocumentDraft } from '~/composables/useMaintenance'

/** The links to documents of a template or task while editing; rows left empty are dropped when saving (`documentsToSave`). */
const links = defineModel<DocumentDraft[]>({ required: true })
</script>
