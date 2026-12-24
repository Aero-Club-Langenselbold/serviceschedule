<template>
  <UModal v-model:open="open" :title="$t('maintenance.classification.title')" :description="$t('maintenance.classification.description')" :ui="{ content: 'sm:max-w-xl' }">
    <template #actions>
      <HelpButton topic="maintenance/defects#classification" dialog />
    </template>
    <template #body>
      <form id="defect-classifications-form" class="space-y-3" @submit.prevent="save">
        <p v-if="!rows.length" class="text-sm text-muted">{{ $t('maintenance.classification.empty') }}</p>
        <ul class="space-y-2" data-classification-rows>
          <li v-for="(row, index) in rows" :key="row.key" class="flex flex-wrap items-center gap-2 sm:flex-nowrap" data-classification-row>
            <UInput
              v-model="row.name" maxlength="100" class="min-w-0 flex-1 basis-40" :placeholder="$t('maintenance.classification.namePlaceholder')"
              :aria-label="$t('maintenance.classification.name')" data-classification-name
            />
            <USelect
              v-model="row.priority" :items="priorityItems" class="w-32" :aria-label="$t('maintenance.priority.name')" data-classification-priority
            />
            <UButton
              color="neutral" variant="ghost" icon="i-lucide-arrow-up" :disabled="index === 0" :aria-label="$t('maintenance.classification.up')"
              @click="move(index, -1)"
            />
            <UButton
              color="neutral" variant="ghost" icon="i-lucide-arrow-down" :disabled="index === rows.length - 1" :aria-label="$t('maintenance.classification.down')"
              @click="move(index, 1)"
            />
            <UButton
              color="error" variant="ghost" icon="i-lucide-trash-2" :aria-label="$t('maintenance.classification.remove', { name: row.name })"
              data-remove-classification @click="rows.splice(index, 1)"
            />
            <p v-if="row.defectCount" class="w-full text-xs text-muted">{{ $t('maintenance.classification.used', row.defectCount) }}</p>
          </li>
        </ul>
        <UButton color="neutral" variant="outline" size="sm" icon="i-lucide-plus" :label="$t('maintenance.classification.add')" data-add-classification @click="add" />
        <p v-if="error" class="text-sm text-error" data-classification-error>{{ error }}</p>
        <p class="text-xs text-muted">{{ $t('maintenance.classification.removeHint') }}</p>
      </form>
    </template>
    <template #footer>
      <div class="flex w-full flex-col-reverse gap-3 sm:flex-row sm:justify-end">
        <UButton color="neutral" variant="outline" :label="$t('common.cancel')" @click="open = false" />
        <UButton type="submit" form="defect-classifications-form" :label="$t('common.save')" :loading="saving" :disabled="!!error" />
      </div>
    </template>
  </UModal>
</template>

<script lang="ts" setup>
import type { DefectClassification, DefectPriority } from '~/types/maintenance'

/** Maintenance administrators keep the classifications of defects; the whole list is saved at once in its order. */
const open = defineModel<boolean>('open', { default: false })

const { t } = useI18n()
const toast = useToast()
const { priorityItems } = useMaintenance()
const { classifications, load } = useDefectClassifications()

type Row = { key: number, id: string | null, name: string, priority: DefectPriority, defectCount: number }
const rows = ref<Row[]>([])
const saving = ref(false)
let nextKey = 0

watch(open, async (isOpen) => {
  if (isOpen) {
    await load(true)
    rows.value = classifications.value.map(classification => ({ key: nextKey++, id: classification.id, name: classification.name, priority: classification.priority, defectCount: classification.defectCount }))
  }
}, { immediate: true })

// the same rules as the server: a name each, at most once ignoring case
const error = computed(() => {
  const names = rows.value.map(row => row.name.trim().toLowerCase())
  if (names.some(name => !name)) {
    return t('maintenance.classification.nameMissing')
  }
  return new Set(names).size === names.length ? null : t('maintenance.classification.duplicate')
})

const add = () => {
  rows.value.push({ key: nextKey++, id: null, name: '', priority: 'NORMAL', defectCount: 0 })
}

const move = (index: number, by: number) => {
  const [row] = rows.value.splice(index, 1)
  rows.value.splice(index + by, 0, row!)
}

const save = async () => {
  if (error.value) {
    return
  }
  saving.value = true
  const body = { classifications: rows.value.map(row => ({ id: row.id, name: row.name.trim(), priority: row.priority })) }
  const { data, error: saveError } = await useAPI<DefectClassification[]>('/maintenance/defect-classifications', { method: 'PUT', body })
  saving.value = false
  if (saveError.value) {
    toast.add({ title: t('maintenance.saveError'), icon: 'i-lucide-bomb', color: 'error' })
    return
  }
  classifications.value = data.value ?? []
  toast.add({ title: t('maintenance.classification.saved'), icon: 'i-lucide-circle-check', color: 'primary' })
  open.value = false
}
</script>
