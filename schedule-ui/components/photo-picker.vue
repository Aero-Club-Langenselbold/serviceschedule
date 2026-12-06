<template>
  <div class="flex flex-wrap items-center gap-2" data-photo-picker>
    <!-- phones and tablets: the camera first, the gallery as second choice -->
    <template v-if="touch">
      <UButton
        icon="i-lucide-camera" :size="size" :label="$t('photos.take')" :loading="loading" :disabled="disabled"
        data-take-photo @click="camera?.click()"
      />
      <UButton
        icon="i-lucide-image-up" color="neutral" variant="ghost" :size="size" :label="$t('photos.choose')" :disabled="disabled || loading"
        data-choose-photo @click="gallery?.click()"
      />
    </template>
    <UButton
      v-else icon="i-lucide-image-up" color="neutral" variant="outline" :size="size" :label="label ?? $t('photos.upload')" :loading="loading"
      :disabled="disabled" data-choose-photo @click="gallery?.click()"
    />
    <input ref="camera" type="file" accept="image/*" capture="environment" class="hidden" data-camera-input @change="picked">
    <input ref="gallery" type="file" accept="image/*" :multiple="multiple" class="hidden" data-photo-input @change="picked">
  </div>
</template>

<script lang="ts" setup>
/**
 * Picks photos. On touch devices (phones, tablets) the main button opens the camera directly (capture), choosing a
 * picture from the gallery is the second option; elsewhere there is only the file dialog.
 */
withDefaults(defineProps<{ loading?: boolean, disabled?: boolean, multiple?: boolean, size?: 'xs' | 'sm' | 'md' | 'lg', label?: string }>(), {
  loading: false, disabled: false, multiple: true, size: 'sm', label: undefined
})
const emit = defineEmits<{ files: [files: File[]] }>()

const camera = useTemplateRef<HTMLInputElement>('camera')
const gallery = useTemplateRef<HTMLInputElement>('gallery')

/** A coarse pointer means a finger: phones and tablets, also in the kiosk mode. */
const touch = ref(false)
onMounted(() => {
  touch.value = typeof window.matchMedia === 'function' && window.matchMedia('(pointer: coarse)').matches
})

const picked = (event: Event) => {
  const input = event.target as HTMLInputElement
  const files = [...(input.files ?? [])]
  input.value = ''
  if (files.length) {
    emit('files', files)
  }
}
</script>
