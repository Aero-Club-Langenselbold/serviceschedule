<template>
  <section class="rounded-xl border border-default bg-default p-4" data-task-categories>
    <div class="flex flex-wrap items-center gap-2">
      <h2 class="font-semibold text-highlighted">{{ $t('maintenance.taskCategories.title') }}</h2>
      <HelpButton :topic="scope === 'events' ? 'events/templates#categories' : 'maintenance/templates#categories'" />
      <UButton
        v-if="categories.length" class="ms-auto" size="sm" color="neutral" variant="outline" :icon="editing ? 'i-lucide-check' : 'i-lucide-pencil'"
        :label="editing ? $t('maintenance.taskCategories.done') : $t('maintenance.taskCategories.edit')" data-edit-categories @click="editing = !editing"
      />
    </div>

    <template v-if="!editing && categories.length">
      <ul class="mt-3 flex flex-wrap gap-2" data-category-chips>
        <li v-for="category in categories" :key="category.id">
          <MaintenanceTaskCategoryBadge :category="category" size="md" :data-category-chip="category.id">
            <span class="font-normal opacity-75">· {{ $t('maintenance.taskCategories.templateCount', category.templateCount) }}</span>
          </MaintenanceTaskCategoryBadge>
        </li>
      </ul>
    </template>

    <template v-else>
      <p class="mt-1 text-sm text-muted">{{ $t(scope === 'events' ? 'events.templates.categoriesHint' : 'maintenance.taskCategories.hint') }}</p>
      <ul v-if="categories.length" class="mt-4 space-y-2">
        <li v-for="(category, index) in categories" :key="category.id" class="flex flex-wrap items-center gap-2 rounded-lg border border-default p-2" :data-task-category="category.id">
          <div class="flex shrink-0 flex-col">
            <UButton
              icon="i-lucide-chevron-up" color="neutral" variant="ghost" size="xs" :disabled="index === 0 || busy"
              :aria-label="$t('maintenance.taskCategories.moveUp')" data-move-up @click="move(index, -1)"
            />
            <UButton
              icon="i-lucide-chevron-down" color="neutral" variant="ghost" size="xs" :disabled="index === categories.length - 1 || busy"
              :aria-label="$t('maintenance.taskCategories.moveDown')" data-move-down @click="move(index, 1)"
            />
          </div>
          <UPopover>
            <button
              type="button" class="size-8 shrink-0 rounded-md bg-(--category-500) ring-2 ring-(--category-200) ring-offset-1 focus-visible:outline-2 focus-visible:outline-primary"
              :style="taskCategoryStyle(category)" :aria-label="$t('maintenance.taskCategories.color', { name: category.name })" :disabled="busy" data-category-color
            />
            <template #content>
              <div class="grid grid-cols-6 gap-1.5 p-2" data-color-choices>
                <button
                  v-for="color in TASK_CATEGORY_COLORS" :key="color" type="button"
                  class="size-7 rounded-md bg-(--category-500) focus-visible:outline-2 focus-visible:outline-primary"
                  :class="color === category.color ? 'ring-2 ring-(--category-800) ring-offset-2' : ''"
                  :style="taskCategoryStyle({ color })" :aria-label="$t(`maintenance.taskCategories.colors.${color}`)" :aria-pressed="color === category.color"
                  :data-color-choice="color" @click="recolor(category, color)"
                />
              </div>
            </template>
          </UPopover>
          <UInput
            v-model="names[category.id]" class="min-w-40 flex-1" :aria-label="$t('maintenance.taskCategories.name')" maxlength="100" data-category-name
            @keydown.enter.prevent="rename(category)"
          />
          <span class="text-xs text-muted" data-category-usage>{{ $t('maintenance.taskCategories.usage', { tasks: category.taskCount, templates: category.templateCount }) }}</span>
          <div class="flex shrink-0 items-center gap-1">
            <UButton
              v-if="(names[category.id] ?? '').trim() && (names[category.id] ?? '').trim() !== category.name" icon="i-lucide-save" :label="$t('common.save')" size="sm"
              :loading="busy" data-save-category @click="rename(category)"
            />
            <ConfirmationDialog
              variant="ghost" color="error" icon="i-lucide-trash-2" :loading="false" :button-label="undefined" button-class=""
              :tooltip="$t('common.delete')"
              :modal-title="category.taskCount || category.templateCount
                ? $t('maintenance.taskCategories.deleteUsed', { name: category.name, tasks: category.taskCount, templates: category.templateCount })
                : $t('maintenance.taskCategories.deleteConfirm', { name: category.name })"
              :confirm-label="$t('common.delete')" :abort-label="$t('common.cancel')" :on-confirm="() => remove(category)"
            />
          </div>
        </li>
      </ul>
      <p v-else class="mt-4 text-sm text-muted">{{ $t('maintenance.taskCategories.empty') }}</p>

      <form class="mt-4 flex gap-2" data-add-category @submit.prevent="add">
        <UInput
          v-model="newName" class="flex-1" :placeholder="placeholder" :aria-label="placeholder"
          maxlength="100" data-new-category
        />
        <UButton type="submit" icon="i-lucide-plus" :label="$t('maintenance.taskCategories.add')" :disabled="!newName.trim()" :loading="busy" />
      </form>
    </template>
  </section>
</template>

<script lang="ts" setup>
import type { TaskCategory, TaskCategoryColor } from '~/types/maintenance'
import type { TaskCategoryScope } from '~/composables/useTaskCategories'

/**
 * Maintenance or event administrators (scope: the list) keep the categories of tasks here: add, rename, reorder and delete. Deleting one only
 * removes it from the tasks and templates that name it. Every change answers the whole list. Above the templates it
 * is a row of chips with the number of templates; "Bearbeiten" opens the list for changes.
 */
const { scope = 'maintenance' } = defineProps<{ scope?: TaskCategoryScope }>()
const emit = defineEmits<{ changed: [] }>()

const { t } = useI18n()
const toast = useToast()
const { categories } = useTaskCategories(scope)
const placeholder = computed(() => t(scope === 'events' ? 'events.templates.categoryPlaceholder' : 'maintenance.taskCategories.placeholder'))

const busy = ref(false)
// shown as a row of chips above the templates; the editing opens on demand (or at once while there are none)
const editing = ref(false)
const newName = ref('')
const names = reactive<Record<string, string>>({})

watch(categories, (list) => {
  list.forEach((category) => {
    names[category.id] = category.name
  })
}, { immediate: true })

const send = async (path: string, method: 'POST' | 'PUT' | 'DELETE', body?: unknown) => {
  busy.value = true
  const { data, error } = await useAPI<TaskCategory[]>(`/${scope}/task-categories${path}`, { method, body })
  busy.value = false
  if (error.value) {
    toast.add({ title: error.value.statusCode === 409 ? t('maintenance.taskCategories.duplicate') : t('maintenance.saveError'), icon: 'i-lucide-bomb', color: 'error' })
    return false
  }
  categories.value = data.value ?? []
  emit('changed')
  return true
}

const add = async () => {
  if (newName.value.trim() && await send('', 'POST', { name: newName.value.trim() })) {
    newName.value = ''
  }
}

const rename = (category: TaskCategory) => {
  const name = (names[category.id] ?? '').trim()
  if (name && name !== category.name) {
    send(`/${category.id}`, 'PUT', { name })
  }
}

const recolor = (category: TaskCategory, color: TaskCategoryColor) => {
  if (color !== category.color) {
    send(`/${category.id}`, 'PUT', { name: category.name, color })
  }
}

const remove = (category: TaskCategory) => send(`/${category.id}`, 'DELETE')

const move = (index: number, offset: number) => {
  const ids = categories.value.map(category => category.id)
  const [moved] = ids.splice(index, 1)
  ids.splice(index + offset, 0, moved!)
  send('/order', 'PUT', { ids })
}
</script>
