<template>
  <AppPage :title="$t('maintenance.templates.title')" :description="$t('maintenance.templates.description')" back="/maintenance" :back-label="$t('nav.maintenance.overview')" :error-message="errorMessage" width="md">
    <template #actions>
      <UButton icon="i-lucide-plus" :label="$t('maintenance.templates.add')" @click="openForm(null)" />
    </template>

    <MaintenanceTaskCategories class="mb-6" @changed="fetchTemplates" />

    <p v-if="loaded && !templates.length" class="rounded-xl border border-dashed border-default bg-default p-6 text-center text-muted">{{ $t('maintenance.templates.empty') }}</p>
    <MaintenanceTemplateList v-else :templates="templates" :categories="categories" @edit="openForm" @add="openForm(null, $event)" @remove="remove">
      <template #applies="{ template }">
        <span class="inline-flex items-center gap-1" data-testid="template-applies"><UIcon :name="categoryIcon(template.category)" class="size-3.5" />{{ appliesToLabel(template) }}</span>
      </template>
    </MaintenanceTemplateList>

    <MaintenanceTemplateForm v-model:open="formOpen" :template="edited" :task-category-id="presetCategory" :aircraft-types="aircraftTypes" :templates="templates" @saved="onSaved" />
  </AppPage>
</template>

<script lang="ts" setup>
import type { AircraftTypeOption, TaskTemplate } from '~/types/maintenance'

definePageMeta({
  help: 'maintenance/templates',
  modules: ['MAINTENANCE'],
  middleware: ['authenticated', 'maintenance-admin']
})

const { t } = useI18n()
const toast = useToast()
const { appliesToLabel } = useMaintenance()

const templates = ref<TaskTemplate[]>([])
const aircraftTypes = ref<AircraftTypeOption[]>([])
const loaded = ref(false)
const errorMessage = ref<string | null>(null)
const formOpen = ref(false)
const edited = ref<TaskTemplate | null>(null)

const { categories, load: loadCategories } = useTaskCategories()

const fetchData = async () => {
  const [templateResult, typeResult] = await Promise.all([
    useAPI<TaskTemplate[]>('/maintenance/templates', { method: 'GET' }),
    useAPI<AircraftTypeOption[]>('/maintenance/aircraft/types', { method: 'GET' }),
    loadCategories()
  ])
  errorMessage.value = templateResult.error.value ? t('maintenance.loadError') : null
  templates.value = templateResult.data.value ?? []
  aircraftTypes.value = typeResult.data.value ?? []
  loaded.value = !templateResult.error.value
}

// a renamed or deleted category shows on the templates at once
const fetchTemplates = async () => {
  const { data } = await useAPI<TaskTemplate[]>('/maintenance/templates', { method: 'GET' })
  templates.value = data.value ?? templates.value
}

const presetCategory = ref<string | null>(null)

/** A new template from the heading of a category starts in that category. */
const openForm = (template: TaskTemplate | null, taskCategoryId: string | null = null) => {
  edited.value = template
  presetCategory.value = taskCategoryId
  formOpen.value = true
}

const onSaved = async () => {
  toast.add({ title: t('maintenance.saved'), icon: 'i-lucide-circle-check', color: 'primary' })
  // the counts of the categories change with the templates
  await fetchData()
}

const remove = async (template: TaskTemplate) => {
  const { error } = await useAPI(`/maintenance/templates/${template.id}`, { method: 'DELETE' })
  toast.add(error.value
    ? { title: t('maintenance.saveError'), icon: 'i-lucide-bomb', color: 'error' }
    : { title: t('maintenance.deleted'), icon: 'i-lucide-circle-check', color: 'primary' })
  await fetchData()
}

onMounted(fetchData)
</script>
