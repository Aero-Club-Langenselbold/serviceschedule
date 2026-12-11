<template>
  <div class="service-editor space-y-2" data-service-ranges>
    <p class="text-xs text-muted">{{ $t('participants.range.hint') }}</p>
    <ul class="divide-y divide-default rounded-lg border border-default">
      <li v-for="service in services" :key="service.id" class="p-3" :data-service-range="service.id">
        <div class="flex flex-wrap items-center justify-between gap-x-4 gap-y-2">
          <UCheckbox
            :model-value="!!assigned(service)" :label="service.servicename" data-service-toggle
            @update:model-value="toggle(service, $event === true)"
          />
          <USwitch
            v-if="assigned(service)" :model-value="isOnlyOnRequest(assigned(service)!)" size="sm"
            :label="$t('participants.range.onlyOnRequest')" :aria-label="`${service.servicename}: ${$t('participants.range.onlyOnRequest')}`"
            :ui="{ label: 'font-normal text-muted' }" data-only-on-request
            @update:model-value="setOnlyOnRequest(service, $event === true)"
          />
        </div>
        <template v-if="assigned(service)">
          <div v-if="!isOnlyOnRequest(assigned(service)!)" class="mt-2 flex flex-wrap items-center gap-2 text-sm">
            <span class="text-muted">{{ $t('participants.range.perPlan') }}</span>
            <UInput
              :model-value="text(service, 'min')" inputmode="numeric" class="w-16" :color="error(service) ? 'error' : 'primary'"
              :highlight="!!error(service)" :aria-label="`${service.servicename}: ${$t('participants.range.min')}`" data-range-min
              @update:model-value="setValue(service, 'min', $event)"
            />
            <span class="text-muted">{{ $t('participants.range.to') }}</span>
            <UInput
              :model-value="text(service, 'max')" inputmode="numeric" class="w-16" placeholder="∞" :color="error(service) ? 'error' : 'primary'"
              :highlight="!!error(service)" :aria-label="`${service.servicename}: ${$t('participants.range.max')}`" data-range-max
              @update:model-value="setValue(service, 'max', $event)"
            />
          </div>
          <p v-if="error(service)" class="mt-1 text-xs text-error" data-range-error>
            {{ $t(`participants.range.errors.${error(service)}`, { limit: SERVICE_RANGE_LIMIT }) }}
          </p>
          <p v-else-if="isOnlyOnRequest(assigned(service)!)" class="mt-1 text-xs text-muted">{{ $t('participants.range.onlyOnRequestHint') }}</p>
        </template>
      </li>
    </ul>
  </div>
</template>

<script lang="ts" setup>
import type { ParticipantService } from '~/types/participantService'
import type { Service } from '~/types/service'
import type { ServiceRange } from '~/composables/useServiceRanges'

/**
 * The services of a member, each with the number of services per plan ("von … bis …", empty maximum = no limit) or
 * "only on request" (0/0). A newly ticked service starts with the default range of the settings. Used by the member
 * form and the member list. Invalid input stays in the model as `NaN` /
 * `null` minimum, so the parent can refuse to save (`participantServicesValid`).
 */
const props = defineProps<{
  services: Service[]
  modelValue: ParticipantService[]
}>()

const emit = defineEmits<{
  'update:modelValue': [value: ParticipantService[]]
}>()

// what was typed per service and field, shown while it is no number
const drafts = reactive<Record<string, string>>({})
// the range before "only on request" was switched on, restored when it is switched off again
const remembered = reactive<Record<string, ServiceRange>>({})
// the range a newly ticked service starts with (settings of the service plans)
const { defaults, load: loadDefaults } = useServiceRangeDefaults()
onMounted(loadDefaults)

const assigned = (service: Service) => props.modelValue.find(ps => ps.service.id === service.id)

const update = (service: Service, change: (ps: ParticipantService) => ParticipantService) => {
  emit('update:modelValue', props.modelValue.map(ps => ps.service.id === service.id ? change(ps) : ps))
}

const toggle = (service: Service, checked: boolean) => {
  const others = props.modelValue.filter(ps => ps.service.id !== service.id)
  // a new object per member, so the range of one member never changes another one
  emit('update:modelValue', checked ? [...others, newParticipantService(service, defaults.value)] : others)
}

const setOnlyOnRequest = (service: Service, onlyOnRequest: boolean) => {
  update(service, (ps) => {
    if (onlyOnRequest) {
      remembered[service.id] = { minAssignments: ps.minAssignments, maxAssignments: ps.maxAssignments }
      return { ...ps, minAssignments: 0, maxAssignments: 0 }
    }
    const before = remembered[service.id]
    const restored = before && !serviceRangeError(before.minAssignments, before.maxAssignments) && before.maxAssignments !== 0 ? before : defaults.value
    return { ...ps, ...restored }
  })
  delete drafts[`${service.id}|min`]
  delete drafts[`${service.id}|max`]
}

const text = (service: Service, field: 'min' | 'max') => {
  const ps = assigned(service)
  const value = field === 'min' ? ps?.minAssignments : ps?.maxAssignments
  if (value === null || value === undefined || Number.isNaN(value)) {
    return drafts[`${service.id}|${field}`] ?? ''
  }
  return String(value)
}

const setValue = (service: Service, field: 'min' | 'max', input: string | number) => {
  drafts[`${service.id}|${field}`] = String(input ?? '')
  const value = parseRangeInput(input)
  update(service, ps => field === 'min' ? { ...ps, minAssignments: value as number } : { ...ps, maxAssignments: value })
}

const error = (service: Service) => {
  const ps = assigned(service)
  return ps ? serviceRangeError(ps.minAssignments, ps.maxAssignments) : null
}
</script>
