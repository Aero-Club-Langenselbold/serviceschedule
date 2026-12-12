<template>
  <UModal v-model:open="open" :title="$t('achievements.admin.title', { user: userLabel })" :description="$t('achievements.admin.description')">
    <template #actions>
      <HelpButton topic="members/users#achievements" dialog />
    </template>
    <UButton color="neutral" variant="outline" icon="i-lucide-trophy" :label="$t('achievements.admin.button')" :data-achievements-user="userId" />

    <template #body>
      <Messages :error-message="errorMessage" :success-message="null" class="mb-4" />
      <p v-if="loaded && !items.length" class="py-6 text-center text-sm text-muted">{{ $t('achievements.empty') }}</p>
      <ul class="divide-y divide-default" data-admin-achievements>
        <li v-for="item in items" :key="item.key" class="flex items-start gap-3 py-3" :data-admin-achievement="item.key">
          <span class="flex size-10 shrink-0 items-center justify-center rounded-full ring-2" :class="rarityMedal(item.rarity)">
            <UIcon :name="item.icon" class="size-5" />
          </span>
          <div class="min-w-0 flex-1">
            <p class="font-medium text-highlighted">{{ item.name }}</p>
            <p class="text-sm text-muted">{{ item.description }}</p>
            <div class="mt-1 flex flex-wrap items-center gap-x-2 gap-y-1 text-xs text-muted">
              <UBadge :color="rarityColor(item.rarity)" variant="subtle" size="sm" :label="rarityLabel(item.rarity)" />
              <span>{{ $t('achievements.percentOfUsers', { percent: formatPercent(item.percent) }) }}</span>
              <span v-if="item.unlocked" data-admin-achievement-state>
                · {{ item.grantedBy
                  ? $t('achievements.admin.grantedBy', { date: formatDate(item.unlockedAt), name: item.grantedBy.name ?? $t('common.unknownUser') })
                  : $t('achievements.admin.earned', { date: formatDate(item.unlockedAt) }) }}
              </span>
            </div>
          </div>
          <USwitch
            :model-value="item.unlocked" :disabled="saving" :aria-label="item.name" :data-admin-achievement-switch="item.key"
            @update:model-value="(value: boolean) => toggle(item, value)"
          />
        </li>
      </ul>
    </template>
  </UModal>
</template>

<script lang="ts" setup>
import type { AdminAchievement } from '~/types/achievement'

/**
 * Administrators grant a trophy by hand (e.g. for something done before it existed) or take one back that was granted
 * by mistake. They see every achievement with its condition; a granted one reaches the user as toast.
 */
const props = defineProps<{
  userId: string
  userLabel: string
}>()

const { t, locale } = useI18n()
const toast = useToast()
const { rarityColor, rarityMedal, rarityLabel, formatPercent, formatDate } = useAchievements()

const open = ref(false)
const loaded = ref(false)
const saving = ref(false)
const errorMessage = ref<string | null>(null)
const items = ref<AdminAchievement[]>([])

const load = async () => {
  errorMessage.value = null
  const { data, error } = await useAPI<AdminAchievement[]>(`/achievements/users/${props.userId}`, { method: 'GET' })
  if (error.value) {
    errorMessage.value = t('achievements.admin.loadError')
  } else {
    items.value = data.value ?? []
  }
  loaded.value = true
}

const toggle = async (item: AdminAchievement, granted: boolean) => {
  saving.value = true
  const { data, error } = await useAPI<AdminAchievement[]>(`/achievements/users/${props.userId}/${item.key}`, { method: granted ? 'PUT' : 'DELETE' })
  saving.value = false
  if (error.value) {
    toast.add({ title: t('achievements.admin.error'), icon: 'i-lucide-bomb', color: 'error' })
    return
  }
  items.value = data.value ?? items.value
  toast.add({
    title: t(granted ? 'achievements.admin.grantSuccess' : 'achievements.admin.revokeSuccess', { name: item.name }),
    icon: 'i-lucide-circle-check',
    color: 'primary'
  })
}

watch(open, (isOpen) => {
  if (isOpen) {
    load()
  }
})

// names and conditions come in the language of the UI
watch(locale, () => {
  if (open.value) {
    load()
  }
})
</script>
