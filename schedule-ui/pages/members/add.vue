<template>
  <AppPage :title="$t('participants.add')" back="/members/list" :back-label="$t('nav.members.list')" width="sm">
    <UCard :ui="{ root: 'rounded-xl' }">
      <form class="space-y-5" @submit.prevent="onSubmit">
        <Messages :errorMessage="errorMessage" :successMessage="successMessage" />
        <div class="grid gap-5 sm:grid-cols-2">
          <UFormField :label="$t('participants.firstname')">
            <UInput v-model="participant.firstname" type="text" autocomplete="off" class="w-full" />
          </UFormField>
          <UFormField :label="$t('participants.lastname')">
            <UInput v-model="participant.lastname" type="text" autocomplete="off" class="w-full" />
          </UFormField>
        </div>
        <UFormField :label="$t('participants.email')">
          <UInput v-model="participant.email" type="email" autocomplete="off" class="w-full" />
        </UFormField>
        <div class="grid gap-5 sm:grid-cols-2">
          <UFormField v-for="field in (['mobileNumber', 'phoneNumber'] as const)" :key="field" :label="$t(`participants.${field}`)">
            <UInput :model-value="participant[field] ?? ''" type="tel" maxlength="50" autocomplete="off" class="w-full" :data-phone-input="field" @update:model-value="participant[field] = String($event).trim() || null" />
          </UFormField>
        </div>
        <UFormField :label="$t('participants.dateOfBirth')">
          <UPopover>
            <UButton color="neutral" variant="outline" icon="i-lucide-calendar" class="w-full justify-start">
              {{ dateOfBirth ? df.format(dateOfBirth.toDate(getLocalTimeZone())) : $t('participants.dateOfBirth') }}
            </UButton>

            <template #content>
              <UCalendar v-model="dateOfBirth" class="p-2" />
            </template>
          </UPopover>
        </UFormField>
        <div class="grid gap-5" :class="{ 'sm:grid-cols-2': uses('SCHEDULE') }">
          <UFormField :label="$t('participants.status')">
            <UInput v-model="memberStatus" list="member-status-options" :placeholder="$t('participants.statusPlaceholder')" class="w-full" data-member-status />
            <datalist id="member-status-options">
              <option v-for="status in memberStatuses" :key="status.name" :value="status.name" />
            </datalist>
          </UFormField>
          <UFormField v-if="uses('SCHEDULE')" :label="$t('participants.schedule')" :help="$t('participants.scheduleInfo')">
            <USelect v-model="override" :items="overrideItems" class="w-full" data-availability-override />
          </UFormField>
        </div>
        <fieldset v-if="services.length">
          <legend class="mb-2 text-sm font-medium text-default">{{ $t('participants.services') }}</legend>
          <MemberServiceRanges v-model="participantServices" :services="services" />
        </fieldset>
        <UButton block size="lg" :label="$t('participants.save')" type="submit" />
      </form>
    </UCard>
  </AppPage>
</template>

<script lang="ts" setup>
import type { DateValue } from '@internationalized/date'
import { CalendarDate, DateFormatter, getLocalTimeZone } from '@internationalized/date'
import type { MemberStatus } from '~/types/memberStatus'
import type { DefaultAvailability, Participant } from '~/types/participant'
import type { ParticipantService } from '~/types/participantService'
import type { Service } from '~/types/service'
const { t } = useI18n()
const { uses } = useClubsStore()

const df = new DateFormatter(t('app.dateLocale'), {
  dateStyle: 'short'
})

const participant = ref<Participant> ({
  id: '',
  firstname: '',
  lastname: '',
  fullname: '',
  email: '',
  dateOfBirth: undefined,
  mobileNumber: null,
  phoneNumber: null,
  memberStatus: null,
  availabilityOverride: null,
  registrationKey: '',
  participantServices: [],
  services: undefined
})

const dateOfBirth = shallowRef<CalendarDate | DateValue | undefined>(undefined)
// member status (free text, known ones suggested) and the default answer: the one of the status unless overridden
const STATUS_DEFAULT = 'DEFAULT'
const memberStatus = ref('')
const override = ref<string>(STATUS_DEFAULT)
const memberStatuses = ref<MemberStatus[]>([])
const overrideItems = computed(() => [
  {
    value: STATUS_DEFAULT,
    label: t('participants.statusDefault', {
      value: t(statusDefaultAvailability(memberStatuses.value, memberStatus.value) === 'AVAILABLE' ? 'participants.available' : 'participants.unavailable')
    })
  },
  { value: 'AVAILABLE', label: t('participants.available') },
  { value: 'UNAVAILABLE', label: t('participants.unavailable') }
])

const errorMessage = ref<string | null>(null)
const successMessage = ref<string | null>(null)
const services = ref<Service[]>([])
const participantServices = ref<ParticipantService[]>([])

const onSubmit = async () => {
  errorMessage.value = null
  successMessage.value = null

  participant.value.dateOfBirth = dateOfBirth.value?.toString()
  participant.value.memberStatus = memberStatus.value.trim() || null
  participant.value.availabilityOverride = override.value === STATUS_DEFAULT ? null : override.value as DefaultAvailability
  if (!participantServicesValid(participantServices.value)) {
    errorMessage.value = t('participants.range.invalid')
    return
  }
  participant.value.participantServices = participantServices.value

  await useAPI('/participant/save', { method: 'POST', body: JSON.stringify(participant.value) })
  .then(async (response) => {
    if (response.error?.value?.statusCode === 409) {
      errorMessage.value = t('participants.exists')
    } else if (response.error?.value) {
      errorMessage.value = t('participants.error')
    } else {
      successMessage.value = t('participants.success')
      errorMessage.value = null

      participant.value.firstname = ''
      participant.value.lastname = ''
      participant.value.email = ''
      participant.value.dateOfBirth = undefined
      participant.value.mobileNumber = null
      participant.value.phoneNumber = null
      memberStatus.value = ''
      override.value = STATUS_DEFAULT
    }
  })
  .catch((error) => {
    console.log(error)
  })
}

try {
  const [serviceList, statuses] = await Promise.all([
    uses(...SERVICE_MODULES) ? useAPI<Service[]>(`/service/list`, { method: 'GET' }) : null,
    useAPI<MemberStatus[]>('/settings/member-statuses', { method: 'GET' })
  ])
  memberStatuses.value = statuses.data.value ?? []
  if (serviceList?.error.value) {
    errorMessage.value = serviceList.error.value.message
  } else {
    services.value = serviceList?.data.value ?? []
  }
} catch (err) {
  errorMessage.value = 'An error occurred while fetching the data.'
}

definePageMeta({
  help: 'members/list#add',
  middleware: ['authenticated', 'member-admin']
})
</script>
