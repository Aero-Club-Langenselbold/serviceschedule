<template>
  <UModal
    v-model:open="open" :title="$t('participants.range.bulk.title')" :description="$t('participants.range.bulk.description')"
    :ui="{ content: 'sm:max-w-lg' }"
  >
    <template #actions>
      <HelpButton topic="members/list#ranges" dialog />
    </template>
    <template #body>
      <form id="service-range-bulk" class="space-y-4" data-service-range-bulk @submit.prevent="onSubmit">
        <UFormField :label="$t('participants.range.bulk.service')" required>
          <USelect
            v-model="serviceId" :items="serviceItems" value-key="value" class="w-full" :placeholder="$t('participants.range.bulk.servicePlaceholder')"
            data-bulk-service
          />
        </UFormField>
        <USwitch
          v-model="onlyOnRequest" :label="$t('participants.range.onlyOnRequest')" :description="$t('participants.range.onlyOnRequestHint')"
          data-bulk-only-on-request
        />
        <div v-if="!onlyOnRequest" class="flex flex-wrap items-center gap-2 text-sm">
          <span class="text-muted">{{ $t('participants.range.perPlan') }}</span>
          <UInput
            v-model="minText" inputmode="numeric" class="w-16" :color="rangeError ? 'error' : 'primary'" :highlight="!!rangeError"
            :aria-label="$t('participants.range.min')" data-bulk-min
          />
          <span class="text-muted">{{ $t('participants.range.to') }}</span>
          <UInput
            v-model="maxText" inputmode="numeric" class="w-16" placeholder="∞" :color="rangeError ? 'error' : 'primary'" :highlight="!!rangeError"
            :aria-label="$t('participants.range.max')" data-bulk-max
          />
        </div>
        <p v-if="rangeError" class="text-xs text-error" data-bulk-range-error>
          {{ $t(`participants.range.errors.${rangeError}`, { limit: SERVICE_RANGE_LIMIT }) }}
        </p>
        <p class="flex items-start gap-2 rounded-lg bg-warning/10 p-3 text-sm text-default">
          <UIcon name="i-lucide-triangle-alert" class="mt-0.5 size-4 shrink-0 text-warning" />
          {{ $t('participants.range.bulk.warning') }}
        </p>
        <p v-if="errorMessage" class="text-sm text-error" data-bulk-error>{{ errorMessage }}</p>
      </form>
    </template>
    <template #footer>
      <div class="flex w-full flex-col-reverse gap-3 sm:flex-row sm:justify-end">
        <UButton color="neutral" variant="outline" :label="$t('common.cancel')" @click="open = false" />
        <UButton
          type="submit" form="service-range-bulk" icon="i-lucide-check" :label="$t('participants.range.bulk.apply')" :loading="loading"
          :disabled="!serviceId || !!rangeError" data-bulk-apply
        />
      </div>
    </template>
  </UModal>
</template>

<script lang="ts" setup>
import type { Service } from '~/types/service'

/**
 * Sets the range of services per plan of one service for every member who has it (`PUT /participant/service-range`),
 * e.g. after the club agreed on new numbers. Starts with the default range of the settings; emits `saved` with the
 * number of members changed.
 */
const props = defineProps<{ services: Service[] }>()
const open = defineModel<boolean>('open', { default: false })
const emit = defineEmits<{ saved: [updated: number] }>()

const { t } = useI18n()
const { load: loadDefaults } = useServiceRangeDefaults()

const serviceId = ref<string | undefined>(undefined)
const onlyOnRequest = ref(false)
const minText = ref('')
const maxText = ref('')
const loading = ref(false)
const errorMessage = ref<string | null>(null)

const serviceItems = computed(() => props.services.map(service => ({ value: service.id, label: service.servicename })))

const range = computed(() => onlyOnRequest.value
  ? { minAssignments: 0, maxAssignments: 0 }
  : { minAssignments: parseRangeInput(minText.value), maxAssignments: parseRangeInput(maxText.value) })
const rangeError = computed(() => serviceRangeError(range.value.minAssignments, range.value.maxAssignments))

// every time it opens: no service chosen, the default range
watch(open, async (isOpen) => {
  if (!isOpen) {
    return
  }
  serviceId.value = undefined
  onlyOnRequest.value = false
  errorMessage.value = null
  const defaults = await loadDefaults()
  minText.value = String(defaults.minAssignments)
  maxText.value = defaults.maxAssignments === null ? '' : String(defaults.maxAssignments)
}, { immediate: true })

const onSubmit = async () => {
  if (!serviceId.value || rangeError.value) {
    return
  }
  errorMessage.value = null
  loading.value = true
  try {
    const { data, error } = await useAPI<{ updated: number }>('/participant/service-range', {
      method: 'PUT', body: { serviceId: serviceId.value, ...range.value }
    })
    if (error.value) {
      errorMessage.value = t('participants.range.bulk.error')
      return
    }
    emit('saved', data.value?.updated ?? 0)
    open.value = false
  } finally {
    loading.value = false
  }
}
</script>
