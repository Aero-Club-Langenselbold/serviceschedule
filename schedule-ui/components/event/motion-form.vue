<template>
  <UModal v-model:open="open" :title="$t(base ? 'events.motions.form.edit' : 'events.motions.form.add')" :ui="{ content: 'sm:max-w-2xl' }">
    <template #actions>
      <HelpButton topic="events/manage#motions" dialog />
    </template>
    <template #body>
      <form id="motion-form" class="space-y-5" novalidate @submit.prevent="save">
        <UAlert v-if="errorMessage" :description="errorMessage" icon="i-lucide-circle-alert" color="error" variant="subtle" role="alert" data-motion-form-error />
        <UFormField :label="$t('events.motions.form.title')" required>
          <UInput v-model="form.title" :maxlength="300" autofocus class="w-full" :placeholder="$t('events.motions.form.titlePlaceholder')" data-motion-title-field />
        </UFormField>
        <UFormField :label="$t('events.motions.form.description')">
          <UTextarea v-model="form.description" :rows="3" :maxlength="5000" autoresize class="w-full" data-motion-description-field />
        </UFormField>

        <fieldset class="space-y-3" data-motion-movers-field>
          <legend class="mb-1 text-sm font-medium text-default">{{ $t('events.motions.form.movers') }}</legend>
          <p class="text-sm text-muted">{{ $t('events.motions.form.moversHint') }}</p>
          <ul v-if="form.movers.length" class="flex flex-wrap gap-2">
            <li v-for="(mover, index) in form.movers" :key="mover.participantId ?? `name-${index}`" class="flex items-center gap-1 rounded-md border border-default py-0.5 pr-0.5 pl-2 text-sm" data-mover>
              <UIcon :name="mover.participantId ? 'i-lucide-user' : 'i-lucide-users'" class="size-4 text-muted" />
              <span class="wrap-anywhere">{{ mover.name }}</span>
              <UButton
                icon="i-lucide-x" size="xs" color="neutral" variant="ghost" :aria-label="$t('events.motions.form.removeMover', { name: mover.name })" data-remove-mover
                @click="form.movers.splice(index, 1)"
              />
            </li>
          </ul>
          <EventMemberSearch v-if="form.movers.length < MAX_MOVERS" ref="search" :event-id="eventId" @choose="addMember" />
          <div v-if="form.movers.length < MAX_MOVERS" class="flex gap-2">
            <UInput
              v-model="form.name" :maxlength="150" class="w-full" :placeholder="$t('events.motions.form.namePlaceholder')" :aria-label="$t('events.motions.form.name')" data-mover-name
              @keydown.enter.prevent="addName"
            />
            <UButton color="neutral" variant="outline" icon="i-lucide-plus" :label="$t('events.motions.form.addName')" :disabled="!form.name.trim()" data-add-mover-name @click="addName" />
          </div>
        </fieldset>

        <UFormField :label="$t('events.motions.form.url')" :help="$t('events.motions.form.urlHint')" :error="urlInvalid ? $t('events.motions.form.urlInvalid') : undefined">
          <UInput v-model="form.url" type="url" inputmode="url" :maxlength="2000" class="w-full" placeholder="https://" data-motion-url />
        </UFormField>

        <UFormField :label="$t('events.motions.form.file')" :help="$t('events.motions.form.fileHint')" :error="fileError ?? undefined">
          <div class="space-y-2">
            <p v-if="base?.file && !form.removeFile && !form.file" class="flex flex-wrap items-center gap-2 text-sm text-default" data-motion-current-file>
              <UIcon name="i-lucide-file" class="size-4 text-muted" />
              <span class="wrap-anywhere">{{ base.file.name ?? $t('events.motions.download') }}</span>
              <UButton size="xs" color="neutral" variant="ghost" icon="i-lucide-trash-2" :label="$t('events.motions.form.removeFile')" data-remove-motion-file @click="form.removeFile = true" />
            </p>
            <p v-if="form.file" class="flex flex-wrap items-center gap-2 text-sm text-default" data-motion-new-file>
              <UIcon name="i-lucide-file-up" class="size-4 text-muted" />
              <span class="wrap-anywhere">{{ form.file.name }}</span>
              <UButton size="xs" color="neutral" variant="ghost" icon="i-lucide-x" :label="$t('common.cancel')" @click="form.file = null" />
            </p>
            <input ref="picker" type="file" class="hidden" :accept="MOTION_FILE_ACCEPT" data-motion-file-input @change="pick">
            <UButton
              size="sm" color="neutral" variant="outline" icon="i-lucide-upload" :label="$t(base?.file || form.file ? 'events.motions.form.replaceFile' : 'events.motions.form.chooseFile')"
              data-choose-motion-file @click="picker?.click()"
            />
          </div>
        </UFormField>
      </form>
    </template>
    <template #footer>
      <div class="flex w-full flex-col-reverse gap-3 sm:flex-row sm:justify-end">
        <UButton color="neutral" variant="outline" :label="$t('common.cancel')" @click="open = false" />
        <UButton type="submit" form="motion-form" :label="$t('common.save')" :loading="saving" :disabled="!valid" data-save-motion />
      </div>
    </template>
  </UModal>
</template>

<script lang="ts" setup>
import type { EventCandidate } from '~/types/event'
import type { Motion, MotionInput, PollChange } from '~/types/poll'

/** Adds a motion or changes one: who brought it in, a link, a file. The file is uploaded right after saving. */
const props = defineProps<{
  eventId: string
  motion?: Motion | null
  motions: Motion[]
  changeMotion: PollChange
  createMotion: (body: object) => Promise<{ id: string | null, refused: number | null }>
  uploadMotionFile: (motionId: string, file: File) => Promise<number | null>
}>()
const open = defineModel<boolean>('open', { default: false })

const { t } = useI18n()
const MAX_MOVERS = 20

type Mover = { participantId: string | null, name: string }
const read = (motion?: Motion | null) => ({
  title: motion?.title ?? '', description: motion?.description ?? '', url: motion?.url ?? '',
  movers: (motion?.movers ?? []).map(mover => ({ ...mover })) as Mover[], name: '', file: null as File | null, removeFile: false
})
const form = ref(read())
const saving = ref(false)
const errorMessage = ref<string | null>(null)
const fileError = ref<string | null>(null)
const picker = ref<HTMLInputElement | null>(null)
const search = ref<{ clear: () => void } | null>(null)
// the motion as it was when the form opened (or once it was created): changes of somebody else have to be a conflict
const base = ref<Motion | null>(null)
watch(open, (isOpen) => {
  if (!isOpen) return
  errorMessage.value = null
  fileError.value = null
  base.value = props.motion ?? null
  form.value = read(base.value)
}, { immediate: true })

const addMember = (member: EventCandidate) => {
  if (!form.value.movers.some(mover => mover.participantId === member.id)) form.value.movers.push({ participantId: member.id, name: member.name })
  search.value?.clear()
}
const addName = () => {
  const name = form.value.name.trim()
  if (!name) return
  form.value.movers.push({ participantId: null, name })
  form.value.name = ''
}

const pick = (event: Event) => {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  if (!file) return
  fileError.value = !MOTION_FILE_TYPES.includes(file.type) ? t('events.motions.form.fileType') : file.size > MOTION_FILE_MAX_BYTES ? t('events.motions.fileTooLarge') : null
  if (!fileError.value) {
    form.value.file = file
    form.value.removeFile = false
  }
}

const urlInvalid = computed(() => !!form.value.url.trim() && !isWebsite(form.value.url.trim()))
const valid = computed(() => !!form.value.title.trim() && !urlInvalid.value)

const save = async () => {
  if (!valid.value || saving.value) return
  errorMessage.value = null
  const { title, description, url, movers, file, removeFile } = form.value
  const body: MotionInput = {
    version: base.value?.version ?? null, title: title.trim(), description: description.trim() || null, url: url.trim() || null,
    movers: movers.map(({ participantId, name }) => participantId ? { participantId, name: null } : { participantId: null, name })
  }
  saving.value = true
  let id = base.value?.id ?? null
  let refused: number | null
  if (base.value) {
    refused = await props.changeMotion(`/${base.value.id}`, 'PUT', body)
  } else {
    ({ id, refused } = await props.createMotion(body))
  }
  // created: saving again changes it instead of adding a second one
  if (refused === null && id) base.value = props.motions.find(motion => motion.id === id) ?? base.value
  if (refused === null && id && file) {
    refused = await props.uploadMotionFile(id, file)
    if (refused === null) form.value.file = null
  } else if (refused === null && id && removeFile) {
    refused = await props.changeMotion(`/${id}/file`, 'DELETE')
  }
  saving.value = false
  // stays open with everything that was typed in
  if (refused === null) open.value = false
  else errorMessage.value = t(refused === 409 ? 'events.motions.conflict' : refused === 413 ? 'events.motions.fileTooLarge' : 'events.saveError')
}
</script>
