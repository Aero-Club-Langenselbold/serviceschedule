<template>
  <div class="space-y-3" data-member-search>
    <UInput v-model="search" icon="i-lucide-search" class="w-full" :placeholder="$t('events.attendance.search')" :aria-label="$t('events.attendance.search')" data-member-search-field />
    <p v-if="failed" class="text-sm text-error" role="alert">{{ $t('events.loadError') }}</p>
    <p v-else-if="found && !found.length" class="text-sm text-muted" data-no-candidates>{{ $t('events.attendance.noneFound') }}</p>
    <ul v-if="found?.length" class="max-h-72 divide-y divide-default overflow-y-auto rounded-lg border border-default">
      <li v-for="member in found" :key="member.id" class="flex items-center justify-between gap-3 px-3 py-2" :data-candidate="member.id">
        <div class="min-w-0 text-sm">
          <p class="font-medium text-highlighted wrap-anywhere">{{ member.name }}</p>
          <p v-if="member.memberStatus" class="text-muted">{{ member.memberStatus }}</p>
        </div>
        <UBadge v-if="entering && member.present" color="success" variant="subtle">{{ $t(activity ? 'events.activity.onList' : 'events.attendance.present') }}</UBadge>
        <UButton
          v-else size="sm" variant="outline" :label="$t(entering ? 'events.attendance.enter' : 'events.attendance.choose')" :loading="busy === member.id" :disabled="!!busy"
          :aria-label="`${$t(entering ? 'events.attendance.enter' : 'events.attendance.choose')}: ${member.name}`" data-choose-candidate @click="emit('choose', member)"
        />
      </li>
    </ul>
  </div>
</template>

<script lang="ts" setup>
import type { EventCandidate } from '~/types/event'

/** Finds members by name; `entering`: who is present already (`activity`: on its list) cannot be chosen. `busy`: the member being saved. */
const props = defineProps<{ eventId: string, entering?: boolean, activity?: boolean, busy?: string | null }>()
const emit = defineEmits<{ choose: [member: EventCandidate] }>()

const search = ref('')
const found = ref<EventCandidate[] | null>(null)
const failed = ref(false)
let timer: ReturnType<typeof setTimeout> | undefined

const load = async () => {
  const wanted = search.value.trim()
  if (!wanted) {
    found.value = null
    return
  }
  const { data, error } = await useAPI<EventCandidate[]>(`/events/${props.eventId}/${props.activity ? 'members' : 'candidates'}`, { method: 'GET', query: { search: wanted } })
  // an answer for something typed in before
  if (wanted !== search.value.trim()) return
  failed.value = !!error.value
  found.value = data.value ?? null
}
watch(search, () => {
  clearTimeout(timer)
  timer = setTimeout(load, 250)
})
onBeforeUnmount(() => clearTimeout(timer))

/** The next name; after somebody was entered. */
defineExpose({ clear: () => { search.value = '' } })
</script>
