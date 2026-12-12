<template>
  <UModal v-model:open="open" :title="rope ? $t('winch.retire.titleOf', { name: rope.name }) : $t('winch.retire.title')">
    <template #actions>
      <HelpButton topic="operations/winch-settings#retire" dialog />
    </template>
    <template #body>
      <form v-if="rope" id="winch-rope-retire" class="space-y-4" @submit.prevent="retire">
        <p class="text-sm text-default">{{ $t('winch.retire.hint', { name: rope.name }) }}</p>
        <p class="text-sm text-muted" data-retire-total>{{ $t('winch.retire.total', { launches: rope.launchTotal ?? 0 }) }}</p>
        <UFormField :label="$t('winch.retire.comment')" :hint="$t('winch.retire.optional')">
          <UTextarea v-model="comment" :rows="2" maxlength="500" autoresize class="w-full" data-retire-comment />
        </UFormField>
      </form>
    </template>
    <template #footer>
      <div class="flex w-full flex-col-reverse gap-3 sm:flex-row sm:justify-end">
        <UButton color="neutral" variant="outline" :label="$t('common.cancel')" @click="open = false" />
        <UButton
          type="submit" form="winch-rope-retire" color="error" icon="i-lucide-archive" :label="$t('winch.retire.confirm')" :loading="saving"
          data-retire-confirm
        />
      </div>
    </template>
  </UModal>
</template>

<script lang="ts" setup>
import type { WinchSettings } from '~/types/winch'

/**
 * Retires a rope ("Seil ausbuchen", winch book administrators): the rope is archived with its totals (kept for the
 * statistics, its days stay in the book) and a new rope with the same name, no launches and no incidents takes its place.
 */
const props = defineProps<{ rope: { id: string, name: string, launchTotal?: number | null } | null }>()
const emit = defineEmits<{ retired: [settings: WinchSettings] }>()
const open = defineModel<boolean>('open', { default: false })

const { t } = useI18n()
const toast = useToast()

const comment = ref('')
const saving = ref(false)

watch(open, (isOpen) => {
  if (isOpen) {
    comment.value = ''
  }
})

const retire = async () => {
  if (!props.rope) {
    return
  }
  saving.value = true
  const { data, error } = await useAPI<WinchSettings>(`/maintenance/winch/settings/ropes/${props.rope.id}/retire`, {
    method: 'POST', body: { comment: comment.value.trim() || null }
  })
  saving.value = false
  if (error.value || !data.value) {
    toast.add({ title: t('winch.retire.error'), icon: 'i-lucide-bomb', color: 'error' })
    return
  }
  toast.add({ title: t('winch.retire.done', { name: props.rope.name }), icon: 'i-lucide-circle-check', color: 'primary' })
  open.value = false
  emit('retired', data.value)
}
</script>
