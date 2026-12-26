<template>
  <AppPage :title="$t('maintenance.templates.title')" :description="$t('maintenance.templates.description')" back="/maintenance" :back-label="$t('nav.maintenance.overview')" :error-message="errorMessage" width="md">
    <template #actions>
      <UButton icon="i-lucide-plus" :label="$t('maintenance.templates.add')" @click="openForm(null)" />
    </template>

    <MaintenanceTaskCategories class="mb-6" @changed="fetchTemplates" />

    <p v-if="loaded && !templates.length" class="rounded-xl border border-dashed border-default bg-default p-6 text-center text-muted">{{ $t('maintenance.templates.empty') }}</p>
    <div v-else class="space-y-6">
      <section v-for="group in groups" :key="group.category?.id ?? 'none'" :data-template-group="group.category?.id ?? 'none'" :style="taskCategoryStyle(group.category)">
        <div v-if="categories.length" class="mb-2 flex items-center gap-2">
          <h2 class="flex items-center gap-1.5 font-semibold text-highlighted">
            <span class="size-3 rounded-full" :class="group.category ? 'bg-(--category-500)' : 'bg-accented'" />{{ group.category?.name ?? $t('maintenance.taskCategories.without') }}
          </h2>
          <span class="text-sm text-muted">{{ group.items.length }}</span>
          <UButton
            v-if="group.category" class="ms-auto" size="sm" color="neutral" variant="ghost" icon="i-lucide-plus"
            :aria-label="$t('maintenance.taskCategories.addInCategory', { name: group.category.name })" data-add-in-category @click="openForm(null, group.category.id)"
          />
        </div>
        <ul class="divide-y divide-default overflow-hidden rounded-xl border border-default bg-default" :class="{ 'border-l-4 border-l-(--category-500)': group.category }">
          <li v-for="template in group.items" :key="template.id" class="flex items-start gap-3 p-4">
            <div class="min-w-0 flex-1 space-y-1.5">
              <div class="flex flex-wrap items-center gap-2">
                <span class="font-medium text-highlighted">{{ template.title }}</span>
                <UBadge :color="levelColor(template.level)" variant="outline" size="sm">{{ levelLabel(template.level) }}</UBadge>
              </div>
              <p v-if="template.description" class="line-clamp-2 text-sm text-muted">{{ template.description }}</p>
              <p class="flex flex-wrap gap-x-3 gap-y-1 text-xs text-muted">
                <span class="inline-flex items-center gap-1" data-testid="template-applies"><UIcon :name="categoryIcon(template.category)" class="size-3.5" />{{ appliesToLabel(template) }}</span>
                <span v-if="template.durationMinutes" class="inline-flex items-center gap-1"><UIcon name="i-lucide-clock" class="size-3.5" />{{ formatDuration(template.durationMinutes) }}</span>
                <span class="inline-flex items-center gap-1"><UIcon name="i-lucide-list-checks" class="size-3.5" />{{ $t('maintenance.templates.steps', template.checklist.length) }}</span>
                <a
                  v-for="(link, index) in template.documents" :key="index" :href="link.url" target="_blank" rel="noopener noreferrer" data-testid="template-document"
                  class="inline-flex items-center gap-1 text-primary hover:underline"
                ><UIcon name="i-lucide-file-text" class="size-3.5" />{{ link.title ?? $t('maintenance.documents.open') }}</a>
              </p>
              <p v-if="template.prerequisites.length" class="flex items-start gap-1 text-xs text-muted" data-template-prerequisites>
                <UIcon name="i-lucide-list-ordered" class="size-3.5 shrink-0" />{{ $t('maintenance.templates.after', { templates: template.prerequisites.map(other => other.title).join(', ') }) }}
              </p>
            </div>
            <div class="flex shrink-0 gap-1">
              <UButton color="neutral" variant="ghost" icon="i-lucide-pencil" :aria-label="$t('maintenance.templates.edit')" @click="openForm(template)" />
              <ConfirmationDialog
                variant="ghost" color="error" icon="i-lucide-trash-2" :loading="false" :button-label="undefined" button-class=""
                :tooltip="$t('maintenance.templates.delete')" :modal-title="$t('maintenance.templates.deleteConfirm')"
                :confirm-label="$t('common.delete')" :abort-label="$t('common.cancel')" :on-confirm="() => remove(template)"
              />
            </div>
          </li>
        </ul>
      </section>
    </div>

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
const { levelLabel, levelColor, formatDuration, appliesToLabel } = useMaintenance()

const templates = ref<TaskTemplate[]>([])
const aircraftTypes = ref<AircraftTypeOption[]>([])
const loaded = ref(false)
const errorMessage = ref<string | null>(null)
const formOpen = ref(false)
const edited = ref<TaskTemplate | null>(null)

const { categories, load: loadCategories } = useTaskCategories()

// the templates of a category together, in the order of the categories, the ones without last
const groups = computed(() => categories.value.length ? groupByTaskCategory(templates.value, categories.value) : [{ category: null, items: templates.value }])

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
