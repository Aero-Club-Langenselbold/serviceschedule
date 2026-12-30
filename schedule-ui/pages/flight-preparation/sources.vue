<template>
  <AppPage :title="$t('flightPrep.sources.title')" :description="$t('flightPrep.sources.description')" width="md" back="/flight-preparation" :back-label="$t('flightPrep.title')">
    <div class="space-y-6 rounded-xl border border-default bg-default p-4 sm:p-6" data-flight-sources>
      <section v-for="source in sources" :key="source.key" class="space-y-1" :data-source="source.key">
        <h2 class="text-lg font-semibold text-highlighted">{{ $t(`flightPrep.sources.${source.key}.title`) }}</h2>
        <p>{{ $t(`flightPrep.sources.${source.key}.text`) }}</p>
        <p v-if="source.loadedAt" class="text-sm text-muted" data-source-loaded>{{ $t('flightPrep.sources.loaded', { time: formatTimes(source.loadedAt, $t('app.dateLocale')) }) }}</p>
        <ul class="list-disc pl-5 text-sm"><li v-for="link in source.links" :key="link.url"><ULink :to="link.url" target="_blank" rel="noopener noreferrer" class="underline">{{ link.name }}</ULink><template v-if="link.licence"> ({{ link.licence }})</template></li></ul>
      </section>
      <p class="font-medium">{{ $t('flightPrep.disclaimer') }}</p>
      <p><ULink to="/flight-preparation/privacy" class="underline">{{ $t('flightPrep.privacy.link') }}</ULink></p>
    </div>
  </AppPage>
</template>

<script lang="ts" setup>
import type { MapInfo } from '~/types/flight-preparation'

/** Where maps, airspaces, weather and calculations come from and under which licences. Another source has to be added here. */
definePageMeta({
  help: 'operations/flight-preparation',
  modules: ['FLIGHT_PREPARATION'],
  middleware: ['authenticated']
})

type Link = { name: string, url: string, licence?: string }

const { data } = await useAPI<MapInfo>('/flight-preparation/map', { method: 'GET' })
const info = data.value ?? null
const uses = (address: string | null | undefined, host: string) => !info || !!address?.includes(host)
/** An administrator may have chosen other maps, then only their server is known. */
const own = (address: string | null | undefined, known: boolean): Link[] => address && !known ? [{ name: new URL(address).host, url: new URL(address).origin }] : []

const openFreeMap = uses(info?.baseMap, 'openfreemap.org')
const mapterhorn = uses(info?.terrain, 'mapterhorn.com')
const sources: { key: 'aviation' | 'thermals' | 'forecast' | 'reports' | 'baseMap' | 'terrain' | 'magnetic', links: Link[], loadedAt?: string | null }[] = [
  { key: 'aviation', loadedAt: info?.aviation.loadedAt, links: [{ name: 'openAIP', url: 'https://www.openaip.net', licence: 'CC BY-NC 4.0' }] },
  { key: 'thermals', links: [{ name: 'Deutscher Wetterdienst', url: 'https://www.dwd.de/', licence: 'CC BY 4.0' }] },
  { key: 'forecast', links: [{ name: 'Open-Meteo', url: 'https://open-meteo.com/', licence: 'CC BY 4.0' }, { name: 'Deutscher Wetterdienst', url: 'https://www.dwd.de/', licence: 'CC BY 4.0' }] },
  { key: 'reports', links: [{ name: 'Aviation Weather Center (NOAA)', url: 'https://aviationweather.gov/' }] },
  { key: 'baseMap', links: openFreeMap ? [{ name: 'OpenFreeMap', url: 'https://openfreemap.org' }, { name: 'OpenMapTiles', url: 'https://www.openmaptiles.org/' }, { name: 'OpenStreetMap', url: 'https://www.openstreetmap.org/copyright', licence: 'ODbL' }] : own(info?.baseMap, false) },
  { key: 'terrain', links: mapterhorn ? [{ name: 'Mapterhorn', url: 'https://mapterhorn.com/attribution/' }] : own(info?.terrain, false) },
  { key: 'magnetic', links: [{ name: 'World Magnetic Model 2025 (NOAA/NCEI, British Geological Survey)', url: 'https://www.ncei.noaa.gov/products/world-magnetic-model' }] }
]
</script>
