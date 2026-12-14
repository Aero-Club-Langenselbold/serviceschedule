<template>
  <AppPage :title="$t('achievements.title')" :description="$t('achievements.description')" :error-message="errorMessage" width="lg">
    <div class="mb-6 grid gap-4 sm:grid-cols-3" data-achievement-summary>
      <div class="rounded-xl border border-default bg-default p-4">
        <p class="text-sm text-muted">{{ $t('achievements.summary.unlocked') }}</p>
        <p class="mt-1 text-2xl font-semibold text-highlighted" data-summary-unlocked>
          {{ $t('achievements.summary.unlockedValue', { unlocked: overview?.unlocked ?? 0, total: overview?.total ?? 0 }) }}
        </p>
        <UProgress :model-value="overview?.unlocked ?? 0" :max="Math.max(overview?.total ?? 0, 1)" size="sm" class="mt-3" />
      </div>
      <div class="rounded-xl border border-default bg-default p-4">
        <p class="text-sm text-muted">{{ $t('achievements.summary.points') }}</p>
        <p class="mt-1 text-2xl font-semibold text-highlighted" data-summary-points>{{ overview?.points ?? 0 }}</p>
        <p class="mt-1 text-xs text-muted">{{ $t('achievements.summary.pointsHint') }}</p>
      </div>
      <div class="rounded-xl border border-default bg-default p-4">
        <p class="text-sm text-muted">{{ $t('achievements.summary.rank') }}</p>
        <p class="mt-1 text-2xl font-semibold text-highlighted" data-summary-rank>
          {{ leaderboard?.ownRank ? $t('achievements.summary.rankValue', { rank: leaderboard.ownRank, users: leaderboard.userCount }) : '–' }}
        </p>
        <UButton
          v-if="tab !== 'leaderboard'" color="primary" variant="link" size="sm" class="mt-1 -ml-2.5" trailing-icon="i-lucide-arrow-right"
          :label="$t('achievements.summary.showLeaderboard')" @click="tab = 'leaderboard'"
        />
      </div>
    </div>

    <UTabs v-model="tab" :items="tabItems" :content="false" variant="link" class="mb-6" />

    <div v-if="tab === 'trophies'" data-achievement-list>
      <p v-if="loaded && !overview?.items.length" class="rounded-xl border border-dashed border-default p-8 text-center text-muted" data-achievements-empty>
        {{ $t('achievements.empty') }}
      </p>

      <section v-for="group in groups" :key="group.category" class="mb-8" :data-achievement-group="group.category">
        <div class="mb-3 flex items-baseline justify-between gap-2">
          <h2 class="text-lg font-semibold text-highlighted">{{ $t(`achievements.categories.${group.category}`) }}</h2>
          <span class="text-sm text-muted">{{ group.unlocked }} / {{ group.items.length }}</span>
        </div>
        <ul class="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
          <li
            v-for="item in group.items" :key="item.position" :data-achievement="item.key ?? 'locked'"
            class="flex gap-4 rounded-xl border p-4"
            :class="item.unlocked ? 'border-default bg-default' : 'border-dashed border-default bg-muted'"
          >
            <span
              class="flex size-14 shrink-0 items-center justify-center rounded-full ring-2"
              :class="item.unlocked ? rarityMedal(item.rarity) : 'bg-elevated text-dimmed ring-default'"
            >
              <UIcon :name="item.unlocked ? (item.icon ?? 'i-lucide-trophy') : 'i-lucide-lock'" class="size-7" />
            </span>
            <div class="min-w-0 flex-1">
              <p class="font-semibold" :class="item.unlocked ? 'text-highlighted' : 'text-muted'">
                {{ item.unlocked ? item.name : $t('achievements.hidden.name') }}
              </p>
              <p class="mt-0.5 text-sm text-muted">{{ item.unlocked ? item.description : $t('achievements.hidden.description') }}</p>
              <p v-if="item.unlockedAt" class="mt-1 text-xs text-muted">{{ $t('achievements.unlockedAt', { date: formatDate(item.unlockedAt) }) }}</p>
              <div class="mt-2 flex flex-wrap items-center gap-x-2 gap-y-1">
                <UBadge :color="rarityColor(item.rarity)" variant="subtle" size="sm" :label="rarityLabel(item.rarity)" data-rarity />
                <span class="text-xs text-muted" data-percent>{{ $t('achievements.percentOfUsers', { percent: formatPercent(item.percent) }) }}</span>
                <span class="text-xs text-muted">· {{ $t('achievements.points', item.points) }}</span>
              </div>
            </div>
          </li>
        </ul>
      </section>

      <div v-if="overview?.items.length" class="rounded-xl border border-default bg-default p-4" data-rarity-legend>
        <h2 class="text-sm font-semibold text-highlighted">{{ $t('achievements.legend.title') }}</h2>
        <p class="mt-1 text-sm text-muted">{{ $t('achievements.legend.description', { users: overview.userCount }) }}</p>
        <ul class="mt-3 flex flex-wrap gap-x-5 gap-y-2">
          <li v-for="rarity in RARITIES" :key="rarity" class="flex items-center gap-2 text-sm">
            <UBadge :color="rarityColor(rarity)" variant="subtle" size="sm" :label="rarityLabel(rarity)" />
            <span class="text-muted">{{ $t(`achievements.legend.${rarity}`) }}</span>
          </li>
        </ul>
      </div>
    </div>

    <div v-else data-leaderboard>
      <p class="mb-4 text-sm text-muted">{{ $t('achievements.leaderboard.description') }}</p>
      <ol class="divide-y divide-default overflow-hidden rounded-xl border border-default bg-default">
        <li class="hidden grid-cols-[4rem_1fr_6rem_6rem] gap-3 bg-elevated/50 px-4 py-2 text-xs font-medium text-muted sm:grid" aria-hidden="true">
          <span>{{ $t('achievements.leaderboard.rank') }}</span>
          <span>{{ $t('achievements.leaderboard.member') }}</span>
          <span class="text-right">{{ $t('achievements.leaderboard.achievements') }}</span>
          <span class="text-right">{{ $t('achievements.leaderboard.points') }}</span>
        </li>
        <li
          v-for="(row, index) in leaderboard?.rows ?? []" :key="index"
          class="grid grid-cols-[3rem_1fr_auto] items-center gap-3 px-4 py-2.5 text-sm sm:grid-cols-[4rem_1fr_6rem_6rem]"
          :class="row.me ? 'bg-primary/10 font-semibold text-highlighted' : 'text-default'"
          :data-leaderboard-row="row.rank" :data-leaderboard-me="row.me ? '' : undefined"
          :aria-current="row.me ? 'true' : undefined"
        >
          <span class="flex items-center gap-1.5 tabular-nums">
            <UIcon v-if="row.rank <= 3 && row.points > 0" name="i-lucide-medal" class="size-4 text-warning" />
            {{ row.rank }}.
          </span>
          <span class="flex items-center gap-2">
            <UIcon :name="row.me ? 'i-lucide-user-round' : 'i-lucide-user-round-search'" class="size-4 shrink-0" :class="row.me ? 'text-primary' : 'text-dimmed'" />
            {{ row.me ? $t('achievements.leaderboard.you') : $t('achievements.leaderboard.anonymous') }}
          </span>
          <span class="hidden text-right tabular-nums sm:block">{{ row.achievements }}</span>
          <span class="text-right tabular-nums">{{ $t('achievements.points', row.points) }}</span>
        </li>
      </ol>
    </div>
  </AppPage>
</template>

<script lang="ts" setup>
import type { AchievementItem, AchievementOverview, Leaderboard } from '~/types/achievement'

/**
 * The own trophies, grouped by area: locked ones only show how rare they are, never what to do. The leaderboard lists
 * every member by points without names, only the own line is marked. The tab lives in the URL (?tab=).
 */
definePageMeta({
  help: 'start/achievements',
  modules: ['ACHIEVEMENTS'],
  middleware: ['authenticated']
})

type Tab = 'trophies' | 'leaderboard'

const { t, locale } = useI18n()
const route = useRoute()
const router = useRouter()
const { rarityColor, rarityMedal, rarityLabel, formatPercent, formatDate } = useAchievements()

const errorMessage = ref<string | null>(null)
const overview = ref<AchievementOverview | null>(null)
const leaderboard = ref<Leaderboard | null>(null)
const loaded = ref(false)
const tab = ref<Tab>(route.query.tab === 'leaderboard' ? 'leaderboard' : 'trophies')

const tabItems = computed(() => [
  { label: t('achievements.tabs.trophies'), icon: 'i-lucide-trophy', value: 'trophies' },
  { label: t('achievements.tabs.leaderboard'), icon: 'i-lucide-list-ordered', value: 'leaderboard' }
])

watch(tab, value => router.replace({ query: { ...route.query, tab: value === 'trophies' ? undefined : value } }))

const groups = computed(() => ACHIEVEMENT_CATEGORIES
  .map((category) => {
    const items = overview.value?.items.filter(item => item.category === category) ?? []
    return { category, items, unlocked: items.filter((item: AchievementItem) => item.unlocked).length }
  })
  .filter(group => group.items.length))

const load = async () => {
  errorMessage.value = null
  const [overviewResponse, leaderboardResponse] = await Promise.all([
    useAPI<AchievementOverview>('/achievements', { method: 'GET' }),
    useAPI<Leaderboard>('/achievements/leaderboard', { method: 'GET' })
  ])
  if (overviewResponse.error.value || leaderboardResponse.error.value) {
    errorMessage.value = t('achievements.loadError')
  }
  overview.value = overviewResponse.data.value ?? null
  leaderboard.value = leaderboardResponse.data.value ?? null
  loaded.value = true
}

onMounted(load)
// names and conditions come in the language of the UI
watch(locale, load)
</script>
