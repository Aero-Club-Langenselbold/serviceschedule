<template>
  <section class="rounded-xl border border-default bg-default p-4" data-activity-details>
    <h2 class="text-lg font-semibold text-highlighted">{{ $t('events.details') }}</h2>
    <p v-if="activity.description" class="mt-3 text-sm whitespace-pre-line text-default wrap-anywhere" data-event-description>{{ activity.description }}</p>
    <dl class="mt-4 grid gap-4 text-sm sm:grid-cols-2">
      <div v-if="activity.type">
        <dt class="text-muted">{{ $t('events.activity.type') }}</dt>
        <dd class="text-default">{{ activity.type.name }}</dd>
      </div>
      <div data-organizers>
        <dt class="text-muted">{{ $t('events.activity.organizers') }}</dt>
        <dd class="text-default">{{ activity.organizers.length ? activity.organizers.map(person => person.name ?? $t('common.unknownUser')).join(' · ') : $t('events.activity.noOrganizers') }}</dd>
      </div>
      <div>
        <dt class="text-muted">{{ $t('events.activity.registration') }}</dt>
        <dd class="text-default">
          {{ $t(activity.selfRegistration ? 'events.activity.everybody' : 'events.activity.byInvitation') }}
          <span v-if="activity.registrationUntil" class="block text-muted">{{ $t('events.activity.until', { date: formatDay(activity.registrationUntil, locale) }) }}</span>
        </dd>
      </div>
      <div v-if="activity.maxParticipants !== null" data-places>
        <dt class="text-muted">{{ $t('events.activity.maxParticipants') }}</dt>
        <dd class="text-default">{{ activity.maxParticipants }} <span class="text-muted">({{ $t('events.activity.placesLeft', placesLeft(activity)!) }})</span></dd>
      </div>
    </dl>
    <slot />
  </section>
</template>

<script lang="ts" setup>
import type { EventDetail } from '~/types/event'

/** What every member may know of an activity. */
const props = defineProps<{ event: EventDetail }>()
const { locale } = useI18n()
const activity = computed(() => props.event.activity!)
</script>
