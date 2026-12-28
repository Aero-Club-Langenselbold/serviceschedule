<template>
  <form class="space-y-6" novalidate data-event-settings @submit.prevent="save">
    <Messages :error-message="errorMessage" :success-message="successMessage" />
    <template v-if="settings">
      <div v-show="shows('voting')" class="space-y-6">
        <section class="rounded-xl border border-default bg-default p-4" data-voting-statuses>
          <div class="flex items-center gap-1">
            <h2 class="text-lg font-semibold text-highlighted">{{ $t('settings.events.statuses') }}</h2>
            <HelpButton topic="events/settings#voting" />
          </div>
          <p class="mt-1 text-sm text-muted">{{ $t('settings.events.statusesHint') }}</p>
          <UAlert
            v-if="!form.votingStatuses.length" class="mt-4" :description="$t('settings.events.noStatus')" icon="i-lucide-triangle-alert" color="warning" variant="subtle"
            data-no-voting-status
          />
          <ul class="mt-4 divide-y divide-default rounded-lg border border-default">
            <li v-for="status in settings.statuses" :key="status.name" class="px-3 py-2.5">
              <USwitch
                :model-value="form.votingStatuses.includes(status.name)" :label="status.name" :description="$t('settings.memberStatuses.members', status.members)"
                :data-voting-status="status.name" @update:model-value="toggle(status.name, $event)"
              />
            </li>
          </ul>
        </section>

        <section class="rounded-xl border border-default bg-default p-4">
          <h2 class="text-lg font-semibold text-highlighted">{{ $t('settings.events.waiting') }}</h2>
          <p class="mt-1 text-sm text-muted">{{ $t('settings.events.waitingHint') }}</p>
          <UFormField :label="$t('settings.events.waitingMonths')" class="mt-4 sm:max-w-xs" :error="invalid.waitingMonths ? $t('settings.events.range', { min: 0, max: 120 }) : undefined">
            <UInput v-model="form.waitingMonths" type="number" min="0" max="120" class="w-full" data-waiting-months />
          </UFormField>
          <!-- as saved: the names come from the backend -->
          <UAlert
            v-if="settings.withoutEntryDate.length" class="mt-4" icon="i-lucide-triangle-alert" color="warning" variant="subtle"
            :title="$t('settings.events.withoutEntryDate', settings.withoutEntryDate.length)" data-without-entry-date
          >
            <template #description>
              {{ settings.withoutEntryDate.join(' · ') }}
              <span class="mt-1 block">{{ $t('settings.events.withoutEntryDateHint') }}
                <ULink v-if="canManageMembers" to="/members/list" class="underline">{{ $t('nav.members.list') }}</ULink></span>
            </template>
          </UAlert>
        </section>

        <section class="rounded-xl border border-default bg-default p-4">
          <h2 class="text-lg font-semibold text-highlighted">{{ $t('settings.events.youth') }}</h2>
          <p class="mt-1 text-sm text-muted">{{ $t('settings.events.youthHint') }}</p>
          <USwitch v-model="form.youth" class="mt-4" :label="$t('settings.events.youthRule')" data-youth-rule />
          <div v-if="form.youth" class="mt-4 space-y-4">
            <UFormField :label="$t('settings.events.youthAge')" class="sm:max-w-xs" :error="invalid.youthAge ? $t('settings.events.range', { min: 1, max: 99 }) : undefined">
              <UInput v-model="form.youthAge" type="number" min="1" max="99" class="w-full" data-youth-age />
            </UFormField>
            <UFormField :label="$t('settings.events.youthVote')">
              <URadioGroup v-model="form.youthVote" :items="youthVotes" data-youth-vote />
            </UFormField>
          </div>
        </section>
        <p class="text-sm text-muted" data-votes>{{ $t('settings.events.votes', settings.votes) }}</p>
      </div>

      <div v-show="shows('eventData')" class="space-y-6">
        <section class="rounded-xl border border-default bg-default p-4">
          <div class="flex items-center gap-1">
            <h2 class="text-lg font-semibold text-highlighted">{{ $t('settings.events.retention') }}</h2>
            <HelpButton topic="events/settings#data" />
          </div>
          <p class="mt-1 text-sm text-muted">{{ $t('settings.events.retentionHint') }}</p>
          <USwitch v-model="form.deletes" class="mt-4" :label="$t('settings.events.deletes')" data-event-deletes />
          <UFormField
            v-if="form.deletes" :label="$t('settings.events.retentionDays')" class="mt-4 sm:max-w-xs"
            :error="invalid.retentionDays ? $t('settings.events.range', { min: 1, max: 3650 }) : undefined"
          >
            <UInput v-model="form.retentionDays" type="number" min="1" max="3650" class="w-full" data-retention-days />
          </UFormField>
        </section>
        <section class="rounded-xl border border-default bg-default p-4">
          <h2 class="text-lg font-semibold text-highlighted">{{ $t('settings.events.activityRetention') }}</h2>
          <p class="mt-1 text-sm text-muted">{{ $t('settings.events.activityRetentionHint') }}</p>
          <USwitch v-model="form.deletesActivities" class="mt-4" :label="$t('settings.events.deletesActivities')" data-activity-deletes />
          <UFormField
            v-if="form.deletesActivities" :label="$t('settings.events.activityRetentionDays')" class="mt-4 sm:max-w-xs"
            :error="invalid.activityRetentionDays ? $t('settings.events.range', { min: 1, max: 3650 }) : undefined"
          >
            <UInput v-model="form.activityRetentionDays" type="number" min="1" max="3650" class="w-full" data-activity-retention-days />
          </UFormField>
        </section>
        <section class="rounded-xl border border-default bg-default p-4">
          <h2 class="text-lg font-semibold text-highlighted">{{ $t('settings.events.privacy') }}</h2>
          <p class="mt-1 text-sm text-muted">{{ $t('settings.events.privacyHint') }}</p>
          <UFormField :label="$t('settings.events.privacyUrl')" class="mt-4" :error="invalid.privacyUrl ? $t('settings.events.privacyInvalid') : undefined">
            <UInput v-model="form.privacyUrl" type="url" inputmode="url" maxlength="2000" class="w-full" placeholder="https://" data-privacy-url />
          </UFormField>
        </section>
      </div>
      <div class="flex justify-end">
        <UButton type="submit" icon="i-lucide-save" :label="$t('common.save')" :loading="saving" :disabled="Object.values(invalid).some(Boolean)" data-save-event-settings />
      </div>
    </template>
  </form>
</template>

<script lang="ts" setup>
import { isWebsite } from '~/composables/useMaintenance'
import type { EventSettings, EventSettingsSection, YouthVote } from '~/types/event'

/** Who may vote at events, how long they are kept and the privacy notice; for event administrators. Both sections are saved together. */
const props = defineProps<{ section?: string }>()
const shows = (section: EventSettingsSection) => !props.section || props.section === section

const { t } = useI18n()
const { canManageMembers } = storeToRefs(useUserStore())

const settings = ref<EventSettings | null>(null)
const errorMessage = ref<string | null>(null)
const successMessage = ref<string | null>(null)
const saving = ref(false)
const form = ref({
  votingStatuses: [] as string[], waitingMonths: 0 as string | number, youth: false, youthAge: 18 as string | number, youthVote: 'JOINT' as YouthVote, deletes: true,
  retentionDays: 90 as string | number, deletesActivities: false, activityRetentionDays: 730 as string | number, privacyUrl: ''
})
const youthVotes = computed(() => (['JOINT', 'NONE'] as const).map(value => ({ value, label: t(`settings.events.youthVotes.${value}`) })))

const outside = (value: string | number, min: number, max: number) => value === '' || !Number.isInteger(Number(value)) || Number(value) < min || Number(value) > max
const invalid = computed(() => ({
  waitingMonths: outside(form.value.waitingMonths, 0, 120),
  youthAge: form.value.youth && outside(form.value.youthAge, 1, 99),
  retentionDays: form.value.deletes && outside(form.value.retentionDays, 1, 3650),
  activityRetentionDays: form.value.deletesActivities && outside(form.value.activityRetentionDays, 1, 3650),
  privacyUrl: !!form.value.privacyUrl.trim() && !isWebsite(form.value.privacyUrl.trim())
}))

const toggle = (name: string, on: boolean) => {
  form.value.votingStatuses = on ? [...form.value.votingStatuses, name] : form.value.votingStatuses.filter(status => status !== name)
}

const show = (loaded: EventSettings) => {
  settings.value = loaded
  form.value = {
    votingStatuses: loaded.statuses.filter(status => status.voting).map(status => status.name),
    waitingMonths: loaded.waitingMonths,
    youth: loaded.youthAge !== null,
    youthAge: loaded.youthAge ?? 18,
    youthVote: loaded.youthVote,
    deletes: loaded.retentionDays !== null,
    retentionDays: loaded.retentionDays ?? 90,
    deletesActivities: !!loaded.activityRetentionDays,
    activityRetentionDays: loaded.activityRetentionDays ?? 730,
    privacyUrl: loaded.privacyUrl ?? ''
  }
}

const save = async () => {
  if (Object.values(invalid.value).some(Boolean)) return
  errorMessage.value = null
  successMessage.value = null
  saving.value = true
  const { votingStatuses, waitingMonths, youth, youthAge, youthVote, deletes, retentionDays, deletesActivities, activityRetentionDays, privacyUrl } = form.value
  const { data, error } = await useAPI<EventSettings>('/events/settings', {
    method: 'PUT',
    body: {
      votingStatuses, waitingMonths: Number(waitingMonths), youthAge: youth ? Number(youthAge) : null, youthVote,
      retentionDays: deletes ? Number(retentionDays) : null, activityRetentionDays: deletesActivities ? Number(activityRetentionDays) : null, privacyUrl: privacyUrl.trim() || null
    }
  })
  saving.value = false
  if (error.value || !data.value) {
    errorMessage.value = t('settings.error')
    return
  }
  show(data.value)
  successMessage.value = t('settings.events.saved')
}

onMounted(async () => {
  const { data, error } = await useAPI<EventSettings>('/events/settings', { method: 'GET' })
  if (error.value || !data.value) {
    errorMessage.value = t('settings.loadError')
    return
  }
  show(data.value)
})
</script>
