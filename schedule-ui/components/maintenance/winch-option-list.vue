<template>
  <section class="rounded-xl border border-default bg-default p-4" :data-option-list="kind">
    <h2 class="text-lg font-semibold text-highlighted">{{ title }}</h2>
    <p class="mt-1 text-sm text-muted">{{ hint }}</p>

    <ul class="mt-4 space-y-2">
      <li
        v-for="(option, index) in options" :key="option.id" class="flex flex-wrap items-center gap-2 rounded-lg border border-default p-2"
        :class="option.active ? '' : 'bg-elevated'" :data-option="option.id"
      >
        <div class="flex shrink-0 flex-col">
          <UButton
            icon="i-lucide-chevron-up" color="neutral" variant="ghost" size="xs" :disabled="index === 0 || busy"
            :aria-label="$t('winch.settings.moveUp')" data-move-up @click="move(index, -1)"
          />
          <UButton
            icon="i-lucide-chevron-down" color="neutral" variant="ghost" size="xs" :disabled="index === options.length - 1 || busy"
            :aria-label="$t('winch.settings.moveDown')" data-move-down @click="move(index, 1)"
          />
        </div>
        <UInput
          v-model="names[option.id]" class="min-w-40 flex-1" :aria-label="$t('winch.settings.name')" maxlength="100" data-option-name
          @keydown.enter.prevent="save(option)"
        />
        <UBadge v-if="!option.active" color="neutral" variant="subtle" :label="$t('winch.inactive')" data-inactive />
        <div class="flex shrink-0 items-center gap-1">
          <UButton
            v-if="(names[option.id] ?? '').trim() !== option.name" icon="i-lucide-save" :label="$t('common.save')" size="sm" :loading="busy"
            data-save-option @click="save(option)"
          />
          <UButton
            v-if="!option.active" icon="i-lucide-rotate-ccw" color="neutral" variant="outline" size="sm" :label="$t('winch.settings.activate')"
            :disabled="busy" data-activate @click="save(option, true)"
          />
          <ConfirmationDialog
            v-else variant="ghost" color="error" :icon="option.used ? 'i-lucide-archive' : 'i-lucide-trash-2'" :loading="false" :button-label="undefined"
            button-class="" :tooltip="option.used ? $t('winch.settings.deactivate') : $t('common.delete')"
            :modal-title="option.used ? $t('winch.settings.deactivateConfirm', { name: option.name }) : $t('winch.settings.deleteConfirm', { name: option.name })"
            :confirm-label="option.used ? $t('winch.settings.deactivate') : $t('common.delete')" :abort-label="$t('common.cancel')"
            :on-confirm="() => remove(option)"
          />
        </div>
        <!-- incident types: the questions the winch driver answers -->
        <div v-if="kind === 'incident-types'" class="flex w-full flex-wrap items-center gap-2 pl-9 text-sm" data-questions>
          <span class="min-w-0 flex-1 truncate text-muted">
            {{ option.questions?.length ? option.questions.map(question => question.question).join(' · ') : $t('winch.questions.none') }}
          </span>
          <UButton
            icon="i-lucide-list-checks" color="neutral" variant="outline" size="sm" :disabled="busy"
            :label="$t('winch.questions.edit', option.questions?.length ?? 0)" data-edit-questions @click="questionsOf = option"
          />
        </div>
        <!-- incident types: the material that may be used to fix it (none = every item) -->
        <div v-if="kind === 'incident-types' && uses('INVENTORY')" class="flex w-full flex-wrap items-center gap-2 pl-9 text-sm" data-type-material-row>
          <span class="min-w-0 flex-1 truncate text-muted">
            {{ option.materials?.length ? option.materials.map(material => material.name).join(' · ') : $t('winch.typeMaterials.all') }}
          </span>
          <UButton
            icon="i-lucide-package" color="neutral" variant="outline" size="sm" :disabled="busy"
            :label="$t('winch.typeMaterials.edit', option.materials?.length ?? 0)" data-edit-type-materials @click="materialsOf = option"
          />
        </div>
        <!-- ropes: the total of launches, set or reset (0) here -->
        <form
          v-if="kind === 'ropes'" class="flex w-full flex-wrap items-center gap-2 pl-9 text-sm" data-launch-total
          @submit.prevent="saveTotal(option)"
        >
          <span class="text-muted" data-launch-total-label>
            {{ option.ropePosition ? $t('winch.settings.launchTotalAt', { position: option.ropePosition }) : $t('winch.settings.launchTotal') }}
          </span>
          <UInput
            v-model="totals[option.id]" type="number" inputmode="numeric" min="0" :max="MAX_TOTAL" step="1" size="sm" class="w-28"
            :aria-label="$t('winch.settings.launchTotalOf', { name: option.name })" data-launch-total-input
          />
          <UButton
            v-if="totalChanged(option)" type="submit" icon="i-lucide-save" :label="$t('common.save')" size="sm" :loading="busy"
            :disabled="parsedTotal(option) === null" data-save-launch-total
          />
          <!-- a worn out rope: archived with its totals, a new one with the same name takes its place -->
          <UButton
            icon="i-lucide-archive" color="neutral" variant="outline" size="sm" class="ml-auto" :label="$t('winch.retire.action')" :disabled="busy"
            :aria-label="$t('winch.retire.titleOf', { name: option.name })" data-retire-rope @click="retireOf = option"
          />
        </form>
      </li>
    </ul>
    <p v-if="!options.length" class="mt-4 text-sm text-muted">{{ $t('winch.settings.empty') }}</p>

    <form class="mt-4 flex gap-2" data-add-option @submit.prevent="add">
      <UInput v-model="newName" class="flex-1" :placeholder="placeholder" :aria-label="placeholder" maxlength="100" data-new-option />
      <UButton type="submit" icon="i-lucide-plus" :label="$t('winch.settings.add')" :disabled="!newName.trim()" :loading="busy" />
    </form>

    <MaintenanceWinchRopeRetire
      v-if="kind === 'ropes'" :open="!!retireOf" :rope="retireOf" @update:open="retireOf = $event ? retireOf : null"
      @retired="emit('update', $event)"
    />
    <MaintenanceWinchQuestionEditor
      v-if="kind === 'incident-types'" :type="questionsOf" @close="questionsOf = null" @update="emit('update', $event)"
    />
    <MaintenanceWinchMaterialEditor
      v-if="kind === 'incident-types'" :type="materialsOf" @close="materialsOf = null" @update="emit('update', $event)"
    />
  </section>
</template>

<script lang="ts" setup>
import type { WinchOption, WinchOptionKind, WinchSettings } from '~/types/winch'

/**
 * One list of the winch book settings (ropes or incident types): add, rename, reorder, remove or reactivate. Ropes also
 * show their total of launches, which is set or reset here, and are retired here (a new rope takes their place); incident types their questions and their material, each
 * edited in a dialog.
 */
const props = defineProps<{ kind: WinchOptionKind, options: WinchOption[], title: string, hint: string, placeholder: string }>()
const emit = defineEmits<{ update: [settings: WinchSettings] }>()

const { t } = useI18n()
const toast = useToast()
const { uses } = useClubsStore()

const busy = ref(false)
const newName = ref('')
const names = reactive<Record<string, string>>({})
const totals = reactive<Record<string, string | number>>({})
/** The incident type whose questions are edited. */
const questionsOf = ref<WinchOption | null>(null)
/** The incident type whose material is edited. */
const materialsOf = ref<WinchOption | null>(null)
/** The rope to retire. */
const retireOf = ref<WinchOption | null>(null)

/** Largest total the backend accepts. */
const MAX_TOTAL = 999999

watch(() => props.options, (options) => {
  options.forEach((option) => {
    names[option.id] = option.name
    totals[option.id] = String(option.launchTotal ?? 0)
  })
}, { immediate: true })

const send = async (path: string, method: 'POST' | 'PUT' | 'DELETE', body?: unknown) => {
  busy.value = true
  const { data, error } = await useAPI<WinchSettings>(`/maintenance/winch/settings/${props.kind}${path}`, { method, body })
  busy.value = false
  if (error.value) {
    toast.add({ title: error.value.statusCode === 409 ? t('winch.settings.duplicate') : t('winch.saveError'), icon: 'i-lucide-bomb', color: 'error' })
    return false
  }
  emit('update', data.value as WinchSettings)
  return true
}

const add = async () => {
  if (await send('', 'POST', { name: newName.value.trim() })) {
    newName.value = ''
  }
}

const save = (option: WinchOption, activate = false) =>
  send(`/${option.id}`, 'PUT', { name: (names[option.id] ?? '').trim() || option.name, active: activate || option.active })

const remove = (option: WinchOption) => send(`/${option.id}`, 'DELETE')

/** The total typed in, null unless a whole number from 0 to MAX_TOTAL. */
const parsedTotal = (option: WinchOption) => {
  const text = String(totals[option.id] ?? '').trim()
  return /^\d+$/.test(text) && Number(text) <= MAX_TOTAL ? Number(text) : null
}

const totalChanged = (option: WinchOption) => String(totals[option.id] ?? '').trim() !== String(option.launchTotal ?? 0)

/** Sets the total of a rope, 0 resets it; counting goes on from there, the launches of the days stay in the book. */
const saveTotal = async (option: WinchOption) => {
  const launchTotal = parsedTotal(option)
  if (launchTotal === null || !totalChanged(option)) {
    return
  }
  if (await send(`/${option.id}/launch-total`, 'PUT', { launchTotal })) {
    toast.add({ title: t('winch.settings.launchTotalSaved'), icon: 'i-lucide-circle-check', color: 'primary' })
  }
}

const move = (index: number, offset: number) => {
  const ids = props.options.map(option => option.id)
  const [moved] = ids.splice(index, 1)
  ids.splice(index + offset, 0, moved!)
  send('/order', 'PUT', { ids })
}
</script>
