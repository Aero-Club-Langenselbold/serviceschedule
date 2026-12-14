<template>
  <UCard :ui="{ root: 'rounded-xl' }" class="max-w-xl" data-club-settings>
    <div class="space-y-5">
      <div class="space-y-1">
        <div class="flex items-center gap-1">
          <h2 class="text-lg font-semibold text-highlighted">{{ $t('settings.club.title') }}</h2>
          <HelpButton topic="settings/administration#club" />
        </div>
        <p class="text-sm text-muted">{{ $t('settings.club.description') }}</p>
      </div>
      <Messages :error-message="errorMessage" :success-message="successMessage" />

      <template v-if="profile">
        <form class="space-y-5" data-club-form @submit.prevent="save">
          <UFormField :label="$t('settings.club.name')" required>
            <UInput v-model="form.name" maxlength="100" class="w-full" data-club-input="name" />
          </UFormField>
          <UFormField :label="$t('settings.club.shortName')" :help="$t('settings.club.shortNameHint')" required>
            <UInput v-model="form.shortName" maxlength="30" class="w-full" data-club-input="shortName" />
          </UFormField>
          <fieldset>
            <legend class="mb-2 text-sm font-medium text-default">{{ $t('settings.club.color') }}</legend>
            <div class="flex flex-wrap gap-2">
              <label
                v-for="color in CLUB_COLORS" :key="color" :title="$t(`settings.club.colors.${color}`)"
                class="relative flex size-11 cursor-pointer items-center justify-center rounded-full ring-offset-2 ring-offset-white has-checked:ring-2 has-checked:ring-inverted has-focus-visible:outline-2 has-focus-visible:outline-offset-4 has-focus-visible:outline-inverted"
                :style="{ backgroundColor: `var(--color-${color}-700)` }"
              >
                <input v-model="form.primaryColor" type="radio" name="club-color" :value="color" class="sr-only" :aria-label="$t(`settings.club.colors.${color}`)" :data-club-color="color">
                <UIcon v-if="form.primaryColor === color" name="i-lucide-check" class="size-5 text-white" />
              </label>
            </div>
          </fieldset>
          <UButton block size="lg" :label="$t('settings.save')" type="submit" :loading="saving" :disabled="!complete" />
        </form>

        <USeparator />

        <div v-for="picture in PICTURES" :key="picture.kind" class="space-y-2" :data-club-picture="picture.kind">
          <h3 class="font-semibold text-highlighted">{{ $t(`settings.club.${picture.kind}`) }}</h3>
          <div class="flex flex-wrap items-center gap-4">
            <img
              :src="clubPictureUrl(profile, picture.kind) ?? picture.delivered" alt=""
              class="w-auto max-w-full rounded-md border border-default p-1" :class="picture.kind === 'logo' ? 'h-16' : 'h-10'"
            >
            <div class="flex flex-wrap gap-2">
              <UButton color="neutral" variant="outline" icon="i-lucide-image-up" :label="$t('settings.club.upload')" :loading="uploading === picture.kind" :data-club-upload="picture.kind" @click="inputs[picture.kind]?.click()" />
              <UButton
                v-if="profile[picture.kind]" color="error" variant="ghost" icon="i-lucide-trash-2" :label="$t('settings.club.removePicture')"
                :disabled="uploading !== null" :data-club-remove="picture.kind" @click="removePicture(picture.kind)"
              />
            </div>
          </div>
          <p class="text-sm text-muted">{{ $t(`settings.club.${picture.kind}Hint`) }}</p>
          <input :ref="element => { inputs[picture.kind] = element as HTMLInputElement }" type="file" class="hidden" :accept="picture.accept" :data-club-file="picture.kind" @change="upload(picture.kind, $event)">
        </div>

        <USeparator />

        <div class="space-y-2" data-club-modules>
          <h3 class="font-semibold text-highlighted">{{ $t('settings.club.modules') }}</h3>
          <ul class="flex flex-wrap gap-2">
            <li v-for="module in profile.modules" :key="module"><UBadge color="neutral" variant="subtle" size="lg" :label="$t(`settings.club.moduleNames.${module}`)" /></li>
          </ul>
          <p class="text-sm text-muted">{{ $t('settings.club.modulesHint') }}</p>
        </div>
      </template>
    </div>
  </UCard>
</template>

<script lang="ts" setup>
import logo from '~/assets/logo.png'
import type { ClubProfile } from '~/stores/clubs'

/** How the club presents itself (administrators): names, colour, logo and favicon. Changes show at once. */
type Picture = 'logo' | 'favicon'
const PICTURES: { kind: Picture, accept: string, delivered: string }[] = [
  { kind: 'logo', accept: 'image/png,image/jpeg,image/webp,image/svg+xml', delivered: logo },
  { kind: 'favicon', accept: 'image/png,image/svg+xml,image/x-icon,image/vnd.microsoft.icon', delivered: '/favicon.ico' }
]

const { t } = useI18n()
const clubsStore = useClubsStore()
const { profile } = storeToRefs(clubsStore)

const errorMessage = ref<string | null>(null)
const successMessage = ref<string | null>(null)
const saving = ref(false)
const uploading = ref<Picture | null>(null)
const inputs = reactive<Record<Picture, HTMLInputElement | null>>({ logo: null, favicon: null })

const form = reactive({ name: '', shortName: '', primaryColor: DEFAULT_CLUB_COLOR as string })
const complete = computed(() => !!form.name.trim() && !!form.shortName.trim())

const fill = () => Object.assign(form, { name: profile.value?.name ?? '', shortName: profile.value?.shortName ?? '', primaryColor: profile.value?.primaryColor ?? DEFAULT_CLUB_COLOR })

const clearMessages = () => {
  errorMessage.value = null
  successMessage.value = null
}

const applied = (saved: ClubProfile) => {
  clubsStore.setProfile(saved)
  successMessage.value = t('settings.success')
}

const save = async () => {
  if (!complete.value || saving.value) {
    return
  }
  clearMessages()
  saving.value = true
  const { data, error } = await useAPI<ClubProfile>('/tenant/current', { method: 'PUT', body: { ...form } })
  saving.value = false
  if (error.value || !data.value) {
    errorMessage.value = t(error.value?.statusCode === 409 ? 'settings.club.nameTaken' : 'settings.error')
    return
  }
  applied(data.value)
  fill()
}

const upload = async (kind: Picture, event: Event) => {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  // the same file can be chosen again after an error
  input.value = ''
  if (!file) {
    return
  }
  clearMessages()
  uploading.value = kind
  const body = new FormData()
  body.append('file', file)
  const { data, error } = await useAPI<ClubProfile>(`/tenant/current/${kind}`, { method: 'PUT', body })
  uploading.value = null
  if (error.value || !data.value) {
    const status = error.value?.statusCode
    errorMessage.value = status === 400 || status === 413 ? t(`settings.club.${kind}Refused`) : t('settings.error')
    return
  }
  applied(data.value)
}

const removePicture = async (kind: Picture) => {
  clearMessages()
  uploading.value = kind
  const { data, error } = await useAPI<ClubProfile>(`/tenant/current/${kind}`, { method: 'DELETE' })
  uploading.value = null
  if (error.value || !data.value) {
    errorMessage.value = t('settings.error')
    return
  }
  applied(data.value)
}

onMounted(async () => {
  await clubsStore.fetchProfile()
  if (!profile.value) {
    errorMessage.value = t('settings.loadError')
  }
  fill()
})
</script>
