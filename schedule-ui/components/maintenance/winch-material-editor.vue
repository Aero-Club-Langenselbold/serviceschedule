<template>
  <UModal v-model:open="open" :title="type ? $t('winch.typeMaterials.title', { type: type.name }) : ''" :ui="{ content: 'sm:max-w-2xl' }">
    <template #actions>
      <HelpButton topic="operations/winch-settings#materials" dialog />
    </template>
    <template #body>
      <form class="space-y-4" data-material-editor @submit.prevent="save">
        <p class="text-sm text-muted">{{ $t('winch.typeMaterials.hint') }}</p>
        <UFormField :label="$t('winch.typeMaterials.label')">
          <USelectMenu
            v-model="chosen" :items="choices" value-key="value" multiple class="w-full" :loading="loading"
            :placeholder="$t('winch.typeMaterials.all')" :search-input="{ placeholder: $t('maintenance.inventory.search') }"
            icon="i-lucide-package" data-type-materials
          >
            <template #item-leading="{ item }">
              <MaintenanceInventoryThumbnail :item-id="item.value" :photo-id="item.photoId" />
            </template>
          </USelectMenu>
        </UFormField>
        <!-- compound material offered together that does not work together: allowed, the winch driver is warned -->
        <UAlert
          v-if="incompatible.size" color="warning" variant="subtle" icon="i-lucide-info" :title="$t('winch.typeMaterials.severalCompounds')"
          :description="$t('winch.typeMaterials.severalCompoundsHint')" data-several-compounds
        />
        <div class="flex flex-col-reverse gap-3 sm:flex-row sm:justify-end">
          <UButton :label="$t('common.cancel')" color="neutral" variant="outline" @click="open = false" />
          <UButton type="submit" icon="i-lucide-save" :label="$t('common.save')" :loading="saving" data-save-type-materials />
        </div>
      </form>
    </template>
  </UModal>
</template>

<script lang="ts" setup>
import type { InventoryItem } from '~/types/maintenance'
import type { WinchOption, WinchSettings } from '~/types/winch'
import { incompatibleItems } from '~/composables/useMaintenance'

/**
 * The items of the inventory that may be used to fix an incident of a type; none chosen = every item. Saved all at once.
 */
const props = defineProps<{ type: WinchOption | null }>()
const emit = defineEmits<{ close: [], update: [settings: WinchSettings] }>()

const { t } = useI18n()
const toast = useToast()

const items = ref<InventoryItem[]>([])
const chosen = ref<string[]>([])
const loading = ref(false)
const saving = ref(false)

const open = computed({
  get: () => !!props.type,
  set: (isOpen: boolean) => {
    if (!isOpen) {
      emit('close')
    }
  }
})

const choices = computed(() => items.value.map(item => ({
  label: item.name, value: item.id, description: t(`maintenance.inventory.kinds.${item.kind}`), photoId: item.photoId ?? null
})))
const incompatible = computed(() => incompatibleItems(items.value.filter(item => chosen.value.includes(item.id))))

watch(() => props.type, async (type) => {
  chosen.value = (type?.materials ?? []).map(material => material.id)
  if (!type) {
    return
  }
  loading.value = true
  const { data } = await useAPI<InventoryItem[]>('/maintenance/inventory', { method: 'GET' })
  items.value = data.value ?? []
  loading.value = false
}, { immediate: true })

const save = async () => {
  if (!props.type) {
    return
  }
  saving.value = true
  const { data, error } = await useAPI<WinchSettings>(`/maintenance/winch/settings/incident-types/${props.type.id}/materials`, {
    method: 'PUT', body: { itemIds: chosen.value }
  })
  saving.value = false
  if (error.value) {
    toast.add({ title: t('winch.saveError'), icon: 'i-lucide-bomb', color: 'error' })
    return
  }
  toast.add({ title: t('winch.typeMaterials.saved'), icon: 'i-lucide-circle-check', color: 'primary' })
  emit('update', data.value as WinchSettings)
  emit('close')
}
</script>
