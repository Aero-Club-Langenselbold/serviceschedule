<template>
  <UModal v-model:open="open" :title="title">
    <template #actions>
      <HelpButton topic="operations/winch#incident" dialog />
    </template>
    <template #body>
      <form class="space-y-4" data-incident-form @submit.prevent="submit">
        <p class="text-sm text-muted">{{ $t('winch.incidentHint') }}</p>

        <!-- the questions of the incident type; required ones have to be answered -->
        <UFormField
          v-for="question in type?.questions ?? []" :key="question.id" :label="question.question" :required="question.required"
          :error="showErrors && missing(question) ? $t('winch.questions.required') : undefined" :data-question="question.id"
        >
          <div v-if="question.answerType === 'YES_NO'" class="grid grid-cols-2 gap-2" role="radiogroup" :aria-label="question.question">
            <UButton
              v-for="value in YES_NO" :key="value" block size="lg" :label="$t(`winch.questions.${value === 'YES' ? 'yes' : 'no'}`)"
              :color="answers[question.id] === value ? 'primary' : 'neutral'" :variant="answers[question.id] === value ? 'solid' : 'outline'"
              role="radio" :aria-checked="answers[question.id] === value" :data-answer="value" @click="answers[question.id] = value"
            />
          </div>
          <div v-else-if="question.answerType === 'CHOICE'" class="flex flex-wrap gap-2" role="radiogroup" :aria-label="question.question">
            <UButton
              v-for="option in question.options" :key="option" size="lg" :label="option"
              :color="answers[question.id] === option ? 'primary' : 'neutral'" :variant="answers[question.id] === option ? 'solid' : 'outline'"
              role="radio" :aria-checked="answers[question.id] === option" :data-answer="option" @click="answers[question.id] = option"
            />
          </div>
          <UInput
            v-else-if="question.answerType === 'NUMBER'" v-model="answers[question.id]" inputmode="decimal" class="w-40"
            :aria-label="question.question" data-answer-input
          />
          <UTextarea v-else v-model="answers[question.id]" :rows="2" autoresize class="w-full" :aria-label="question.question" data-answer-input />
          <p v-if="question.answerType === 'NUMBER' && invalidNumber(question)" class="mt-1 text-xs text-error">{{ $t('winch.questions.number') }}</p>
        </UFormField>

        <UFormField :label="$t('winch.comment')">
          <UTextarea v-model="comment" :rows="2" autoresize class="w-full" :placeholder="$t('winch.commentPlaceholder')" data-incident-comment />
        </UFormField>

        <!-- material of the inventory, booked out of the stock with the incident -->
        <section v-if="uses('INVENTORY')" class="space-y-2" data-incident-materials>
          <div class="flex flex-wrap items-center justify-between gap-2">
            <h3 class="text-sm font-medium text-highlighted">{{ $t('winch.materials.title') }}</h3>
            <USelectMenu
              v-model="materialToAdd" :items="itemChoices" value-key="value" class="w-full sm:w-64" :placeholder="$t('winch.materials.add')"
              :search-input="{ placeholder: $t('maintenance.inventory.search') }" icon="i-lucide-package-plus" :loading="loadingItems" data-add-material
            >
              <template #item-leading="{ item }">
                <MaintenanceInventoryThumbnail :item-id="item.value" :photo-id="item.photoId" />
              </template>
            </USelectMenu>
          </div>
          <p class="text-xs text-muted">{{ type?.materialItemIds?.length ? $t('winch.materials.hintOfType') : $t('winch.materials.hint') }}</p>
          <ul v-if="materials.length" class="divide-y divide-default rounded-lg border border-default" data-materials>
            <li
              v-for="(line, index) in materials" :key="line.item.id" class="flex flex-wrap items-center gap-3 px-3 py-2"
              :class="incompatible.has(line.item.id) ? 'bg-warning/10' : ''" :data-incompatible="incompatible.has(line.item.id) || undefined" data-material
            >
              <span class="min-w-0 flex-1">
                <span class="flex items-center gap-1 truncate font-medium text-highlighted">
                  <UIcon v-if="incompatible.has(line.item.id)" name="i-lucide-triangle-alert" class="size-4 shrink-0 text-warning" />{{ line.item.name }}
                </span>
                <span v-if="line.item.counting === 'LEVEL'" class="text-xs text-muted">{{ $t('maintenance.logbook.levelOnly') }}</span>
                <span v-else class="text-xs text-muted">{{ $t('winch.materials.stock', { stock: formatStock(line.item) }) }}</span>
              </span>
              <span v-if="line.item.counting === 'COUNT'" class="flex items-center gap-2">
                <UInputNumber
                  v-model="line.quantity" :min="1" :max="1000000" size="sm" class="w-32"
                  :aria-label="$t('maintenance.logbook.quantityOf', { name: line.item.name })" data-material-quantity
                />
                <span v-if="line.item.unit" class="text-sm text-muted">{{ line.item.unit }}</span>
              </span>
              <UButton
                icon="i-lucide-x" color="neutral" variant="ghost" size="sm" :aria-label="$t('maintenance.logbook.removeMaterial', { name: line.item.name })"
                data-remove-material @click="materials.splice(index, 1)"
              />
            </li>
          </ul>
          <!-- compound material of different compounds: recorded anyway, but marked in the winch book and the logbook -->
          <UAlert
            v-if="incompatible.size" color="warning" variant="subtle" icon="i-lucide-triangle-alert" :title="$t('winch.materials.incompatible')"
            :description="$t('winch.materials.incompatibleHint', { names: incompatibleNames })" data-incompatible-warning
          />
        </section>

        <div class="flex flex-col-reverse gap-3 sm:flex-row sm:justify-end">
          <UButton :label="$t('common.cancel')" color="neutral" variant="outline" @click="open = false" />
          <UButton type="submit" icon="i-lucide-check" :label="$t('winch.record')" :loading="saving" data-confirm-incident />
        </div>
      </form>
    </template>
  </UModal>
</template>

<script lang="ts" setup>
import type { Aircraft, InventoryItem } from '~/types/maintenance'
import type { WinchDay, WinchIncidentType, WinchQuestion, WinchRopeEntries } from '~/types/winch'
import { incompatibleItems } from '~/composables/useMaintenance'

/**
 * Records an incident of a rope: the answers to the questions of its type (required ones first), a comment and the
 * material taken from the inventory: the material of the type (every item if it names none); spare parts only when they
 * fit the winch the winch book is linked to. Compound material that does not work together is warned about, but recorded.
 */
const props = defineProps<{ rope: WinchRopeEntries | null, type: WinchIncidentType | null, winch: WinchDay['winch'] }>()
const emit = defineEmits<{ recorded: [detail: WinchDay], failed: [error: any] }>()
const open = defineModel<boolean>('open', { default: false })

const YES_NO = ['YES', 'NO'] as const
const NUMBER = /^-?\d+([.,]\d+)?$/

const { t } = useI18n()
const toast = useToast()
const { uses } = useClubsStore()
const { formatStock } = useMaintenance()

const answers = reactive<Record<string, string>>({})
const comment = ref('')
const materials = ref<{ item: InventoryItem, quantity: number | null }[]>([])
const materialToAdd = ref<string | undefined>(undefined)
const items = ref<InventoryItem[]>([])
const winchEquipment = ref<Aircraft | null>(null)
const loadingItems = ref(false)
const saving = ref(false)
const showErrors = ref(false)

const title = computed(() => props.rope && props.type ? t('winch.incidentTitle', { type: props.type.name, rope: props.rope.position ? t('winch.ropeAt', { position: props.rope.position, name: props.rope.rope.name }) : props.rope.rope.name }) : '')

const answerOf = (question: WinchQuestion) => (answers[question.id] ?? '').trim()
const missing = (question: WinchQuestion) => question.required && !answerOf(question)
const invalidNumber = (question: WinchQuestion) => !!answerOf(question) && !NUMBER.test(answerOf(question))

/** The items of the type, or every item if it names none; spare parts only when they fit the winch. */
const itemChoices = computed(() => items.value
  .filter(item => !props.type?.materialItemIds?.length || props.type.materialItemIds.includes(item.id))
  .filter(item => itemFits(item, winchEquipment.value))
  .filter(item => !materials.value.some(line => line.item.id === item.id))
  .map(item => ({ label: item.name, value: item.id, photoId: item.photoId ?? null })))

/** Compound material that does not work with another chosen item (checked again by the backend). */
const incompatible = computed(() => incompatibleItems(materials.value.map(line => ({ id: line.item.id, compatibleItemIds: line.item.compatibleItemIds ?? [] }))))
const incompatibleNames = computed(() => materials.value.filter(line => incompatible.value.has(line.item.id)).map(line => line.item.name).join(', '))

watch(materialToAdd, (itemId) => {
  const item = items.value.find(candidate => candidate.id === itemId)
  if (item) {
    materials.value.push({ item, quantity: item.counting === 'COUNT' ? 1 : null })
  }
  nextTick(() => { materialToAdd.value = undefined })
})

/** The inventory and the winch as equipment (category and type decide which spare parts fit). */
const loadItems = async () => {
  if (!uses('INVENTORY')) {
    return
  }
  loadingItems.value = true
  const [itemResult, aircraftResult] = await Promise.all([
    useAPI<InventoryItem[]>('/maintenance/inventory', { method: 'GET' }),
    props.winch ? useAPI<Aircraft[]>('/maintenance/aircraft', { method: 'GET' }) : Promise.resolve(null)
  ])
  items.value = itemResult.data.value ?? []
  winchEquipment.value = aircraftResult?.data.value?.find(aircraft => aircraft.id === props.winch?.id) ?? null
  loadingItems.value = false
}

watch(open, (isOpen) => {
  if (!isOpen) {
    return
  }
  Object.keys(answers).forEach(key => delete answers[key])
  comment.value = ''
  materials.value = []
  showErrors.value = false
  loadItems()
}, { immediate: true })

const submit = async () => {
  if (!props.rope || !props.type) {
    return
  }
  const questions = props.type.questions
  if (questions.some(missing) || questions.some(question => question.answerType === 'NUMBER' && invalidNumber(question))
    || materials.value.some(line => line.item.counting === 'COUNT' && !line.quantity)) {
    showErrors.value = true
    return
  }
  saving.value = true
  const { data, error } = await useAPI<WinchDay>('/maintenance/winch/incidents', {
    method: 'POST',
    body: {
      ropeId: props.rope.rope.id,
      typeId: props.type.id,
      comment: comment.value.trim() || null,
      answers: questions.filter(question => answerOf(question)).map(question => ({ questionId: question.id, answer: answerOf(question) })),
      materials: materials.value.map(line => ({ itemId: line.item.id, quantity: line.quantity }))
    }
  })
  saving.value = false
  if (error.value) {
    emit('failed', error.value)
    return
  }
  open.value = false
  toast.add({ title: t('winch.recorded', { type: props.type.name }), icon: 'i-lucide-circle-check', color: 'primary' })
  emit('recorded', data.value as WinchDay)
}
</script>
