<template>
  <div class="relative" data-place-search>
    <UInput
      v-model="search" type="search" icon="i-lucide-search" size="lg" class="w-full" maxlength="100" autocomplete="off" :placeholder="$t('flightPrep.search.placeholder')" :aria-label="$t('flightPrep.search.label')"
      @keydown.esc="search = ''"
    />
    <div v-if="failed || found" class="absolute inset-x-0 top-full z-20 mt-1 max-h-80 overflow-y-auto rounded-lg border border-default bg-default shadow-lg">
      <p v-if="failed" class="p-3 text-sm text-error" role="alert">{{ $t('flightPrep.search.error') }}</p>
      <p v-else-if="!found?.length" class="p-3 text-sm text-muted" role="status" data-nothing-found>{{ $t('flightPrep.search.none') }}</p>
      <ul v-else>
        <li v-for="place in found" :key="place.id">
          <button type="button" class="flex min-h-11 w-full items-center gap-3 px-3 py-2 text-left text-sm hover:bg-elevated focus-visible:bg-elevated" :data-place="place.id" @click="choose(place)">
            <UIcon :name="place.kind === 'AIRFIELD' ? 'i-lucide-plane' : 'i-lucide-map-pin'" class="size-4 shrink-0 text-muted" />
            <span class="min-w-0">
              <span class="block font-medium text-highlighted wrap-anywhere">{{ place.name }}</span>
              <span class="block text-muted">{{ [$t(`flightPrep.search.kinds.${place.kind}`), place.detail, place.country].filter(Boolean).join(' · ') }}</span>
            </span>
          </button>
        </li>
      </ul>
    </div>
  </div>
</template>

<script lang="ts" setup>
import type { Place } from '~/types/flight-preparation'

/** Finds airfields and reporting points in the data of the own server. */
const emit = defineEmits<{ choose: [place: Place] }>()

const search = ref('')
const found = ref<Place[] | null>(null)
const failed = ref(false)
let timer: ReturnType<typeof setTimeout> | undefined

const load = async () => {
  const query = search.value.trim()
  if (query.length < 2) {
    found.value = null
    failed.value = false
    return
  }
  const { data, error } = await useAPI<Place[]>('/flight-preparation/search', { method: 'GET', query: { query } })
  // an answer for something typed in before
  if (query !== search.value.trim()) return
  failed.value = !!error.value
  found.value = data.value ?? null
}
watch(search, () => {
  clearTimeout(timer)
  timer = setTimeout(load, 250)
})
onBeforeUnmount(() => clearTimeout(timer))

const choose = (place: Place) => {
  search.value = ''
  found.value = null
  emit('choose', place)
}
</script>
