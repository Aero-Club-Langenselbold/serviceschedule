<template>
  <section class="space-y-2" data-photo-queue>
    <div class="flex flex-wrap items-center justify-between gap-2">
      <h3 class="text-sm font-medium text-highlighted">{{ $t('maintenance.defect.photos') }}</h3>
      <PhotoPicker :label="$t('maintenance.defect.addPhotos')" data-pick-photos @files="photos = [...photos, ...$event]" />
    </div>
    <ul v-if="photos.length" class="flex flex-wrap gap-2" data-queued-photos>
      <li v-for="(photo, index) in photos" :key="index">
        <UBadge color="neutral" variant="subtle" class="gap-1">
          <UIcon name="i-lucide-image" class="size-3.5" />{{ photo.name }}
          <UButton
            icon="i-lucide-x" color="neutral" variant="link" size="xs" class="p-0" :aria-label="$t('winch.photos.delete')"
            @click="photos = photos.filter((_, other) => other !== index)"
          />
        </UBadge>
      </li>
    </ul>
    <p v-else class="text-xs text-muted">{{ $t('maintenance.defect.photosAfterSave') }}</p>
  </section>
</template>

<script lang="ts" setup>
/**
 * Photos chosen in a form before the record exists; the form uploads them right after saving. On phones and tablets the
 * camera comes first, the gallery second (PhotoPicker).
 */
const photos = defineModel<File[]>({ default: () => [] })
</script>
