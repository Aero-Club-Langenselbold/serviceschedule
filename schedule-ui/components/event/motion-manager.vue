<template>
  <section class="rounded-xl border border-default bg-default p-4" data-motion-manager>
    <div class="flex flex-wrap items-center gap-1">
      <h2 class="text-lg font-semibold text-highlighted">{{ $t('events.motions.title') }}</h2>
      <HelpButton topic="events/manage#motions" />
      <UButton v-if="!ended" class="ml-auto" size="sm" icon="i-lucide-plus" :label="$t('events.motions.add')" data-add-motion @click="edit(null)" />
    </div>
    <p v-if="!motions.length" class="mt-1 text-sm text-muted" data-no-motions>{{ $t(ended ? 'events.motions.noneEnded' : 'events.motions.noneYet') }}</p>
    <ul v-else class="mt-4 space-y-4">
      <li v-for="motion in motions" :key="motion.id" class="rounded-lg border border-default p-4" :data-motion="motion.id">
        <EventMotionItem :event-id="event.id" :motions="motions" :motion="motion" />
        <p v-if="motion.locked && !ended" class="mt-3 text-sm text-muted" data-motion-locked-hint>{{ $t('events.motions.lockedHint') }}</p>
        <div v-else-if="!ended" class="mt-4 flex flex-wrap gap-2">
          <UButton size="sm" color="neutral" variant="outline" icon="i-lucide-pencil" :label="$t('common.edit')" :disabled="busy" data-edit-motion @click="edit(motion)" />
          <UButton size="sm" color="error" variant="outline" icon="i-lucide-trash-2" :label="$t('common.delete')" :disabled="busy" data-delete-motion @click="askDelete(motion)" />
        </div>
      </li>
    </ul>

    <EventMotionForm
      v-model:open="formOpen" :event-id="event.id" :motion="chosen" :motions="motions" :change-motion="changeMotion" :create-motion="createMotion" :upload-motion-file="uploadMotionFile"
    />

    <UModal v-if="chosen" v-model:open="deleteOpen" :title="$t('events.motions.deleteTitle')" :description="chosen.title">
      <template #body>
        <p class="text-sm text-default">{{ $t('events.motions.deleteText') }}</p>
        <div class="mt-5 flex flex-col-reverse gap-3 sm:flex-row sm:justify-end">
          <UButton color="neutral" variant="outline" :label="$t('common.cancel')" @click="deleteOpen = false" />
          <UButton color="error" :label="$t('common.delete')" :loading="busy" data-confirm-delete-motion @click="remove" />
        </div>
      </template>
    </UModal>
  </section>
</template>

<script lang="ts" setup>
import type { EventDetail } from '~/types/event'
import type { Motion, PollChange } from '~/types/poll'

/** The motions for event administrators: adding them with a link or a file, until a poll on them was opened. */
const props = defineProps<{
  event: EventDetail
  motions: Motion[]
  changeMotion: PollChange
  createMotion: (body: object) => Promise<{ id: string | null, refused: number | null }>
  uploadMotionFile: (motionId: string, file: File) => Promise<number | null>
}>()

const { t } = useI18n()
const toast = useToast()
const ended = computed(() => props.event.status === 'ENDED')

// the motion a dialog is about, followed live
const chosenId = ref<string | null>(null)
const chosen = computed(() => props.motions.find(motion => motion.id === chosenId.value) ?? null)
const formOpen = ref(false)
const deleteOpen = ref(false)
const busy = ref(false)

const edit = (motion: Motion | null) => {
  chosenId.value = motion?.id ?? null
  formOpen.value = true
}
const askDelete = (motion: Motion) => {
  chosenId.value = motion.id
  deleteOpen.value = true
}
const remove = async () => {
  busy.value = true
  const refused = await props.changeMotion(`/${chosenId.value}`, 'DELETE')
  busy.value = false
  deleteOpen.value = false
  if (refused !== null) toast.add({ title: t(refused === 409 ? 'events.motions.conflict' : 'events.saveError'), icon: 'i-lucide-bomb', color: 'error' })
}
</script>
