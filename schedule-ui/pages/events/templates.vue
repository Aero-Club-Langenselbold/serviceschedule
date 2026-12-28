<template>
  <AppPage :title="$t('events.templates.title')" :description="$t('events.templates.description')" back="/events" :back-label="$t('events.title')" :error-message="errorMessage" width="md">
    <template #actions>
      <UButton icon="i-lucide-plus" :label="$t('maintenance.templates.add')" data-add-template @click="openForm(null)" />
    </template>

    <MaintenanceTaskCategories class="mb-6" scope="events" @changed="fetchTemplates" />

    <p v-if="loaded && !templates.length" class="rounded-xl border border-dashed border-default bg-default p-6 text-center text-muted">{{ $t('events.templates.empty') }}</p>
    <MaintenanceTemplateList v-else :templates="templates" :categories="categories" @edit="openForm" @add="openForm(null, $event)" @remove="remove">
      <template #applies="{ template }">
        <span class="inline-flex items-center gap-1" data-testid="template-applies">
          <UIcon name="i-lucide-tent" class="size-3.5" />{{ template.types?.length ? template.types.map(type => type.name).join(', ') : $t('events.templates.allTypes') }}
        </span>
      </template>
    </MaintenanceTemplateList>

    <MaintenanceTemplateForm v-model:open="formOpen" :template="edited" :task-category-id="presetCategory" :event-types="types" :templates="templates" @saved="onSaved" />
  </AppPage>
</template>

<script lang="ts" setup>
import type { EventTypeRef } from '~/types/event'
import type { TaskTemplate } from '~/types/maintenance'

/** Templates and task areas for the boards of the activities, for event administrators. */
definePageMeta({
  help: 'events/templates',
  modules: ['EVENTS'],
  middleware: ['authenticated', 'event-admin']
})

const { t } = useI18n()
const toast = useToast()

const templates = ref<TaskTemplate[]>([])
const types = ref<EventTypeRef[]>([])
const loaded = ref(false)
const errorMessage = ref<string | null>(null)
const formOpen = ref(false)
const edited = ref<TaskTemplate | null>(null)
const presetCategory = ref<string | null>(null)
const { categories, load: loadCategories } = useTaskCategories('events')

// a renamed or deleted category shows on the templates at once
const fetchTemplates = async () => {
  const { data, error } = await useAPI<TaskTemplate[]>('/events/task-templates', { method: 'GET' })
  errorMessage.value = error.value ? t('maintenance.loadError') : null
  templates.value = data.value ?? templates.value
  loaded.value ||= !error.value
}
const fetchData = async () => {
  const [{ data }] = await Promise.all([useAPI<EventTypeRef[]>('/events/types', { method: 'GET' }), fetchTemplates(), loadCategories()])
  types.value = data.value ?? types.value
}

const openForm = (template: TaskTemplate | null, taskCategoryId: string | null = null) => {
  edited.value = template
  presetCategory.value = taskCategoryId
  formOpen.value = true
}
const onSaved = async () => {
  toast.add({ title: t('maintenance.saved'), icon: 'i-lucide-circle-check', color: 'primary' })
  await fetchData()
}
const remove = async (template: TaskTemplate) => {
  const { error } = await useAPI(`/events/task-templates/${template.id}`, { method: 'DELETE' })
  toast.add(error.value
    ? { title: t('maintenance.saveError'), icon: 'i-lucide-bomb', color: 'error' }
    : { title: t('maintenance.deleted'), icon: 'i-lucide-circle-check', color: 'primary' })
  await fetchData()
}

onMounted(fetchData)
</script>
