<template>
  <UModal v-model:open="open" :title="club ? $t('platform.clubs.renameTitle') : $t('platform.clubs.add')" @update:open="value => value && reset()">
    <template #actions>
      <HelpButton topic="settings/super-admin#clubs" dialog />
    </template>
    <UButton v-if="club" color="neutral" variant="outline" icon="i-lucide-pencil" :label="$t('platform.clubs.rename')" :data-rename-club="club.id" />
    <UButton v-else icon="i-lucide-plus" :label="$t('platform.clubs.add')" :disabled="disabled" data-add-club />
    <template #body>
      <form :id="formId" class="space-y-5" @submit.prevent="save">
        <Messages :error-message="errorMessage" :success-message="null" />
        <UFormField :label="$t('settings.club.name')" required>
          <UInput v-model="name" maxlength="100" class="w-full" data-club-name />
        </UFormField>
        <UFormField :label="$t('settings.club.shortName')" :help="$t('settings.club.shortNameHint')" required>
          <UInput v-model="shortName" maxlength="30" class="w-full" data-club-short-name />
        </UFormField>
        <UFormField v-if="!club" :label="$t('platform.clubs.slug')" :help="$t('platform.clubs.slugHint')" :error="slug && !isSlug(slug) ? $t('platform.clubs.slugInvalid') : undefined" required>
          <UInput :model-value="slug" maxlength="50" autocapitalize="none" class="w-full" data-club-slug @update:model-value="value => typedSlug = String(value)" />
        </UFormField>
        <div v-if="!club" class="space-y-2" data-club-form-modules>
          <p class="text-sm font-medium text-default">{{ $t('platform.modules.button') }}<span class="ml-0.5 text-error" aria-hidden="true">*</span></p>
          <p class="text-sm text-muted">{{ $t('platform.clubs.modulesHint') }}</p>
          <PlatformModuleSwitches v-model="modules" />
        </div>
      </form>
    </template>
    <template #footer>
      <div class="flex w-full flex-col-reverse gap-3 sm:flex-row sm:justify-end">
        <UButton color="neutral" variant="outline" :label="$t('common.cancel')" @click="open = false" />
        <UButton type="submit" :form="formId" icon="i-lucide-save" :label="$t('common.save')" :loading="saving" :disabled="!complete" data-save-club />
      </div>
    </template>
  </UModal>
</template>

<script lang="ts" setup>
import type { ClubModule } from '~/composables/useModules'
import type { PlatformClub, PlatformClubList } from '~/types/platform'

/** Creates a club or, with club, changes its names; the short address stays what it was created with. */
const props = defineProps<{ club?: PlatformClub, disabled?: boolean }>()
const emit = defineEmits<{ saved: [list: PlatformClubList] }>()

const { t } = useI18n()
const toast = useToast()
const formId = useId()
const open = ref(false)
const saving = ref(false)
const errorMessage = ref<string | null>(null)
const name = ref('')
const shortName = ref('')
// suggested from the name until somebody types another one
const typedSlug = ref<string | null>(null)
const slug = computed(() => typedSlug.value ?? slugOf(name.value))

// what a new club uses: nothing is preselected, so somebody decides
const modules = ref<ClubModule[]>([])

const complete = computed(() => !!name.value.trim() && !!shortName.value.trim() && (!!props.club || (isSlug(slug.value) && modules.value.length > 0)))

const reset = () => {
  name.value = props.club?.name ?? ''
  shortName.value = props.club?.shortName ?? ''
  typedSlug.value = null
  modules.value = []
  errorMessage.value = null
}

const save = async () => {
  if (!complete.value || saving.value) {
    return
  }
  saving.value = true
  errorMessage.value = null
  const names = { name: name.value.trim(), shortName: shortName.value.trim() }
  const { data, error } = props.club
    ? await useAPI<PlatformClubList>(`/platform/tenants/${props.club.id}`, { method: 'PUT', body: names })
    : await useAPI<PlatformClubList>('/platform/tenants', { method: 'POST', body: { ...names, slug: slug.value, modules: modules.value } })
  saving.value = false
  if (error.value || !data.value) {
    errorMessage.value = t(error.value?.statusCode !== 409 ? 'platform.clubs.saveError' : props.club ? 'platform.clubs.nameTaken' : 'platform.clubs.taken')
    return
  }
  toast.add({ title: t(props.club ? 'platform.clubs.renamed' : 'platform.clubs.created'), icon: 'i-lucide-circle-check', color: 'primary' })
  open.value = false
  emit('saved', data.value)
}
</script>
