<template>
  <AppPage :title="$t('flightPrep.privacy.title')" :description="$t('flightPrep.privacy.description')" width="md" back="/flight-preparation" :back-label="$t('flightPrep.title')" :error-message="errorMessage">
    <div class="space-y-6 rounded-xl border border-default bg-default p-4 sm:p-6" data-flight-privacy>
      <section class="space-y-2">
        <h2 class="text-lg font-semibold text-highlighted">{{ $t('flightPrep.privacy.controller.title') }}</h2>
        <p>{{ $t('flightPrep.privacy.controller.text') }} <ULink :to="privacyPolicy" target="_blank" rel="noopener" class="underline">{{ $t('flightPrep.privacy.general') }}</ULink></p>
      </section>
      <section v-for="part in PARTS" :key="part" class="space-y-2" :data-privacy="part">
        <h2 class="text-lg font-semibold text-highlighted">{{ $t(`flightPrep.privacy.${part}.title`) }}</h2>
        <p>{{ $t(`flightPrep.privacy.${part}.text`) }}</p>
        <template v-if="part === 'maps' && info">
          <ul v-if="hosts.length" class="list-disc pl-5" data-map-hosts><li v-for="host in hosts" :key="host">{{ host }}</li></ul>
          <p v-else>{{ $t('flightPrep.privacy.noMaps') }}</p>
          <p>{{ $t('flightPrep.privacy.maps.more') }}</p>
          <div v-if="agreedBefore">
            <UButton color="neutral" variant="outline" icon="i-lucide-undo-2" :label="$t('flightPrep.privacy.withdraw')" data-withdraw @click="withdrawConsent" />
          </div>
          <p v-if="withdrawn" class="text-success" role="status">{{ $t('flightPrep.privacy.withdrawn') }}</p>
        </template>
      </section>
    </div>
  </AppPage>
</template>

<script lang="ts" setup>
import { LEGAL_LINKS } from '~/legal-links'
import type { MapInfo } from '~/types/flight-preparation'

/** The privacy notice of the module, beside the one of the application; readable before any map is loaded. */
const PARTS = ['maps', 'server', 'device', 'routes', 'rights'] as const

const privacyPolicy = LEGAL_LINKS.find(link => link.key === 'privacy')!.url

const { t } = useI18n()

definePageMeta({
  help: 'operations/flight-preparation',
  modules: ['FLIGHT_PREPARATION'],
  middleware: ['authenticated']
})

const info = ref<MapInfo | null>(null)
const errorMessage = ref<string | null>(null)
const { hosts, given, withdraw } = useMapConsent(info)
const withdrawn = ref(false)
const agreedBefore = computed(() => given.value && hosts.value.length > 0)
const withdrawConsent = () => {
  withdraw()
  withdrawn.value = true
}

const { data, error } = await useAPI<MapInfo>('/flight-preparation/map', { method: 'GET' })
if (error.value || !data.value) {
  errorMessage.value = t('flightPrep.loadError')
} else {
  info.value = data.value
}
</script>
