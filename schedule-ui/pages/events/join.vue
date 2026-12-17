<template>
  <AppPage :title="$t('events.join.title')" width="sm" back="/events" :back-label="$t('events.title')">
    <section class="rounded-xl border border-default bg-default p-4">
      <div v-if="otherClub && !working" class="space-y-4" data-other-club>
        <p class="text-sm text-default">{{ otherClub.name ? $t('events.join.otherClub', { club: otherClub.name }) : $t('events.join.unknownClub') }}</p>
        <UButton icon="i-lucide-building-2" :label="$t(otherClub.open ? 'events.join.changeClub' : 'events.join.signIn')" data-change-club @click="changeClub(otherClub, route.fullPath)" />
      </div>
      <template v-else>
        <p v-if="!code" class="mb-4 text-sm text-muted">{{ $t('events.join.codeHint') }}</p>
        <EventJoinForm :code="code" @joined="joined" />
      </template>
    </section>
  </AppPage>
</template>

<script lang="ts" setup>
import type { EventDetail } from '~/types/event'

/**
 * Target of the QR code (`?club=<id>&code=<code>`). Scanned without a session the sign in comes first and leads back here;
 * the session may also belong to another club. Without module in the metadata, as the one of the link decides.
 */
const { t } = useI18n()
const route = useRoute()
const toast = useToast()
const userStore = useUserStore()
const clubs = useClubsStore()
const changeClub = useClubChange()

definePageMeta({
  help: 'events/overview#join',
  middleware: ['authenticated']
})

const single = (value: unknown) => String((Array.isArray(value) ? value[0] : value) ?? '')
const code = formatJoinCode(single(route.query.code))
const club = single(route.query.club)
// as somebody else the club cannot be changed; the form says what to do
const working = computed(() => userStore.isImpersonating || userStore.isAsClub)

const otherClub = ref<{ id: string, name: string | null, open: boolean } | null>(null)
if (club && club !== clubOfToken(userStore.session?.token) && !working.value) {
  await clubs.fetchOwn()
  const own = clubs.own.find(candidate => candidate.id === club)
  otherClub.value = { id: club, name: own?.name ?? null, open: !!own?.open }
} else {
  await clubs.ensureProfile()
  if (!clubs.uses('EVENTS')) await navigateTo('/permission-denied')
}

const joined = async (event: EventDetail) => {
  toast.add({ title: t('events.join.done'), icon: 'i-lucide-circle-check', color: 'primary' })
  // the code does not stay in the history
  await navigateTo(`/events/${event.id}`, { replace: true })
}
</script>
