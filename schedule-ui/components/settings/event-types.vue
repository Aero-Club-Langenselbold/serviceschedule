<template>
  <section class="rounded-xl border border-default bg-default p-4" data-event-types>
    <div class="flex items-center gap-1">
      <h2 class="text-lg font-semibold text-highlighted">{{ $t('settings.eventTypes.title') }}</h2>
      <HelpButton topic="events/settings#types" />
    </div>
    <p class="mt-1 text-sm text-muted">{{ $t('settings.eventTypes.hint') }}</p>
    <form class="mt-4 space-y-4" novalidate @submit.prevent="save">
      <Messages :error-message="errorMessage" :success-message="successMessage" />
      <p v-if="loaded && !types.length" class="text-sm text-muted">{{ $t('settings.eventTypes.empty') }}</p>
      <ul v-else class="space-y-2">
        <li v-for="(type, index) in types" :key="type.key" class="flex items-center gap-2" :data-event-type="type.name">
          <UInput v-model="type.name" class="flex-1" maxlength="100" :aria-label="$t('settings.eventTypes.name')" data-event-type-name />
          <UButton
            icon="i-lucide-chevron-up" color="neutral" variant="ghost" :disabled="!index" :aria-label="$t('maintenance.taskCategories.moveUp')" data-move-up @click="move(index, -1)"
          />
          <UButton
            icon="i-lucide-chevron-down" color="neutral" variant="ghost" :disabled="index === types.length - 1" :aria-label="$t('maintenance.taskCategories.moveDown')" data-move-down
            @click="move(index, 1)"
          />
          <UButton icon="i-lucide-trash-2" color="error" variant="ghost" :aria-label="$t('settings.eventTypes.remove', { name: type.name })" data-remove-event-type @click="types.splice(index, 1)" />
        </li>
      </ul>
      <p v-if="duplicate" class="text-sm text-error" role="alert">{{ $t('settings.eventTypes.duplicate') }}</p>
      <div class="flex flex-col-reverse gap-3 sm:flex-row sm:justify-between">
        <UButton color="neutral" variant="outline" icon="i-lucide-plus" :label="$t('settings.eventTypes.add')" data-add-event-type @click="types.push({ key: nextKey++, id: null, name: '' })" />
        <UButton type="submit" icon="i-lucide-save" :label="$t('common.save')" :loading="saving" :disabled="!loaded || duplicate || types.some(type => !type.name.trim())" data-save-event-types />
      </div>
    </form>
  </section>
</template>

<script lang="ts" setup>
import type { EventTypeRef } from '~/types/event'

/** The types of activities of the club (e.g. Fliegerlager, Fest), replaced as a whole; for event administrators. */
type EditedType = { key: number, id: string | null, name: string }

const { t } = useI18n()

let nextKey = 0
const types = ref<EditedType[]>([])
const loaded = ref(false)
const saving = ref(false)
const errorMessage = ref<string | null>(null)
const successMessage = ref<string | null>(null)

const duplicate = computed(() => {
  const names = types.value.map(type => type.name.trim().toLowerCase()).filter(Boolean)
  return new Set(names).size < names.length
})
const show = (list: EventTypeRef[]) => {
  types.value = list.map(({ id, name }) => ({ key: nextKey++, id, name }))
}
const move = (index: number, offset: number) => {
  const [moved] = types.value.splice(index, 1)
  types.value.splice(index + offset, 0, moved!)
}

const save = async () => {
  errorMessage.value = successMessage.value = null
  saving.value = true
  const { data, error } = await useAPI<EventTypeRef[]>('/events/types', { method: 'PUT', body: { types: types.value.map(({ id, name }) => ({ id, name: name.trim() })) } })
  saving.value = false
  if (error.value || !data.value) {
    errorMessage.value = t('settings.error')
    return
  }
  show(data.value)
  successMessage.value = t('settings.eventTypes.saved')
}

onMounted(async () => {
  const { data, error } = await useAPI<EventTypeRef[]>('/events/types', { method: 'GET' })
  if (error.value || !data.value) {
    errorMessage.value = t('settings.loadError')
    return
  }
  show(data.value)
  loaded.value = true
})
</script>
