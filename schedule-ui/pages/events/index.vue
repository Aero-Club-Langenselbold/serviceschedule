<template>
  <AppPage :title="$t('events.title')" :description="$t('events.description')" :error-message="errorMessage" width="md">
    <template v-if="canManageEvents" #actions>
      <UButton icon="i-lucide-plus" :label="$t('events.add')" data-add-event @click="formOpen = true" />
    </template>

    <div v-if="loaded && !groups.length" class="rounded-xl border border-dashed border-default bg-default p-8 text-center" data-no-events>
      <UIcon name="i-lucide-calendar-x" class="mx-auto mb-2 size-8 text-dimmed" />
      <p class="font-medium text-highlighted">{{ $t('events.empty') }}</p>
      <p class="mt-1 text-sm text-muted">{{ $t(canManageEvents ? 'events.emptyAdminHint' : 'events.emptyHint') }}</p>
    </div>

    <div class="space-y-8">
      <section v-if="running" class="rounded-xl border border-default bg-default p-4" data-event-join>
        <h2 class="text-lg font-semibold text-highlighted">{{ $t('events.join.title') }}</h2>
        <EventJoinForm class="mt-3" @joined="event => navigateTo(`/events/${event.id}`)" />
      </section>
      <section v-for="group in groups" :key="group.status" :data-event-group="group.status">
        <h2 class="mb-3 text-lg font-semibold text-highlighted">{{ $t(`events.groups.${group.status}`) }}</h2>
        <ul class="space-y-3">
          <li v-for="event in group.events" :key="event.id">
            <article
              class="flex flex-col gap-3 rounded-xl border border-default bg-default p-4 sm:flex-row sm:items-center" :class="{ 'border-dashed': event.status === 'DRAFT' }"
              :data-event="event.id"
            >
              <div class="min-w-0 flex-1 space-y-1">
                <div class="flex flex-wrap items-center gap-2">
                  <h3 class="font-semibold text-highlighted wrap-anywhere">
                    <ULink :to="`/events/${event.id}`" class="hover:underline" data-open-event>{{ event.name }}</ULink>
                  </h3>
                  <UBadge :color="statusColor(event.status)" variant="subtle" size="sm">{{ statusLabel(event.status) }}</UBadge>
                </div>
                <p class="flex items-center gap-1.5 text-sm text-default">
                  <UIcon name="i-lucide-clock" class="size-4 shrink-0 text-muted" />
                  {{ formatPeriod(event) }}
                </p>
                <p v-if="event.location" class="flex items-center gap-1.5 text-sm text-muted">
                  <UIcon name="i-lucide-map-pin" class="size-4 shrink-0" />
                  <span class="wrap-anywhere">{{ event.location }}</span>
                </p>
              </div>
              <UButton
                v-if="canManageEvents" :to="`/events/${event.id}/manage`" color="neutral" variant="outline" icon="i-lucide-settings-2" :label="$t('events.manage')"
                :aria-label="`${$t('events.manage')}: ${event.name}`" data-manage-event
              />
            </article>
          </li>
        </ul>
      </section>
    </div>

    <EventForm v-if="canManageEvents" v-model:open="formOpen" @saved="event => navigateTo(`/events/${event.id}/manage`)" />
  </AppPage>
</template>

<script lang="ts" setup>
import type { EventStatus, EventSummary } from '~/types/event'

/** Every event of the club: name, time and place; drafts only for event administrators (the backend leaves them out). */
const { t } = useI18n()
const { canManageEvents } = storeToRefs(useUserStore())
const { statusLabel, statusColor, formatPeriod } = useEvents()

definePageMeta({
  help: 'events/overview',
  modules: ['EVENTS'],
  middleware: ['authenticated']
})

const events = ref<EventSummary[]>([])
const loaded = ref(false)
const errorMessage = ref<string | null>(null)
const formOpen = ref(false)

// what matters now comes first; the past ones the other way round, the latest at the top
const ORDER: EventStatus[] = ['RUNNING', 'PLANNED', 'DRAFT', 'ENDED']
const running = computed(() => events.value.some(event => event.status === 'RUNNING'))
const groups = computed(() => ORDER.map((status) => {
  const found = events.value.filter(event => event.status === status)
  return { status, events: status === 'ENDED' ? found.reverse() : found }
}).filter(group => group.events.length))

onMounted(async () => {
  const { data, error } = await useAPI<EventSummary[]>('/events', { method: 'GET' })
  if (error.value) {
    errorMessage.value = t('events.loadError')
    return
  }
  events.value = data.value ?? []
  loaded.value = true
})
</script>
