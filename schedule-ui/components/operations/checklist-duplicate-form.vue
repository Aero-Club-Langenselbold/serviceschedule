<template>
  <UModal v-model:open="open" :title="title" :ui="{ content: 'sm:max-w-lg' }">
    <template #actions>
      <HelpButton topic="operations/checklist-admin#duplicate" dialog />
    </template>
    <template #body>
      <form id="checklist-duplicate-form" class="space-y-3" @submit.prevent="save">
        <p v-if="!targets.length" class="text-sm text-muted" data-no-target>{{ $t('operations.template.duplicateNoTarget') }}</p>
        <template v-else>
          <UFormField :label="$t('operations.template.duplicateTarget')" required>
            <USelect v-model="target" :items="targets" class="w-full" data-duplicate-target />
          </UFormField>
          <p class="text-xs text-muted">{{ $t('operations.template.duplicateHint') }}</p>
        </template>
      </form>
    </template>
    <template #footer>
      <div class="flex w-full flex-col-reverse gap-3 sm:flex-row sm:justify-end">
        <UButton color="neutral" variant="outline" :label="$t('common.cancel')" @click="open = false" />
        <UButton
          type="submit" form="checklist-duplicate-form" icon="i-lucide-copy-plus" :label="$t('operations.template.duplicateConfirm')"
          :loading="saving" :disabled="!target"
        />
      </div>
    </template>
  </UModal>
</template>

<script lang="ts" setup>
import type { AircraftChecklists, ChecklistKind, ChecklistTemplate } from '~/types/operations'

/**
 * Copies the checklist of an aircraft and kind to another aircraft/equipment or to the other kind. Only targets without a
 * checklist are offered (the server refuses to replace one); the page opens the copy for editing afterwards.
 */
const props = defineProps<{ aircraft: AircraftChecklists[], source: AircraftChecklists, kind: ChecklistKind }>()
const emit = defineEmits<{ duplicated: [template: ChecklistTemplate] }>()
const open = defineModel<boolean>('open', { default: false })

const { t } = useI18n()
const toast = useToast()
const { kindLabel } = useOperations()

const target = ref<string | undefined>(undefined)
const saving = ref(false)

const title = computed(() => t('operations.template.duplicateTitle', { kind: kindLabel(props.kind), registration: props.source.registration }))

/** "<aircraftId>|<kind>" of every aircraft and kind without a checklist; the other kind of the source first. */
const targets = computed(() => {
  const free = (aircraft: AircraftChecklists) => CHECKLIST_KINDS
    .filter(kind => !(kind === 'START' ? aircraft.startTemplate : aircraft.endTemplate))
    .map(kind => ({ label: `${aircraft.registration} · ${kindLabel(kind)}`, value: `${aircraft.aircraftId}|${kind}` }))
  return [
    ...free(props.source),
    ...props.aircraft.filter(aircraft => aircraft.aircraftId !== props.source.aircraftId).flatMap(free)
  ]
})

watch(open, (isOpen) => {
  if (isOpen) {
    target.value = targets.value[0]?.value
  }
}, { immediate: true })

const save = async () => {
  if (!target.value) {
    return
  }
  const [aircraftId, kind] = target.value.split('|') as [string, ChecklistKind]
  saving.value = true
  const { data, error } = await useAPI<ChecklistTemplate>(`/operations/aircraft/${props.source.aircraftId}/templates/${props.kind}/duplicate`,
    { method: 'POST', body: { aircraftId, kind } })
  saving.value = false

  if (error.value || !data.value) {
    toast.add({ title: t('operations.saveError'), icon: 'i-lucide-bomb', color: 'error' })
    return
  }
  open.value = false
  emit('duplicated', data.value)
}
</script>
