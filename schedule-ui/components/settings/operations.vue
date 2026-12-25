<template>
  <div class="space-y-6" data-operations-settings>
    <p v-if="errorMessage" class="text-sm text-error">{{ errorMessage }}</p>
    <section v-if="roles" v-show="shows('roles')" class="rounded-xl border border-default bg-default p-4" data-operations-roles>
      <h2 class="text-lg font-semibold text-highlighted">{{ $t('settings.operations.roles') }}</h2>
      <p class="mt-1 text-sm text-muted">{{ $t('settings.operations.rolesHint') }}</p>
      <form class="mt-4 space-y-4" @submit.prevent="saveRoles">
        <UFormField :label="$t('settings.operations.flightDirectors')" :help="$t('settings.operations.flightDirectorsHint')">
          <USelectMenu
            v-model="directorIds" :items="serviceItems" value-key="value" multiple class="w-full sm:max-w-md"
            :placeholder="$t('settings.operations.noService')" data-flight-director-services
          />
        </UFormField>
        <UFormField :label="$t('settings.operations.flightInstructors')" :help="$t('settings.operations.flightInstructorsHint')">
          <USelectMenu
            v-model="instructorIds" :items="serviceItems" value-key="value" multiple class="w-full sm:max-w-md"
            :placeholder="$t('settings.operations.noService')" data-flight-instructor-services
          />
        </UFormField>
        <p v-if="!roles.services.length" class="text-sm text-muted">{{ $t('settings.operations.noServices') }}</p>
        <div class="flex justify-end">
          <UButton type="submit" :label="$t('common.save')" :loading="saving" data-save-operations-roles />
        </div>
      </form>
    </section>
  </div>
</template>

<script lang="ts" setup>
import type { OperationsRoleSettings, OperationsSettingsSection } from '~/types/flight-operations'

/**
 * The operations settings ("Betriebseinstellungen", operations administrators): which services make a member a flight
 * director (runs the flight operations) or a flight instructor (approves checklists), like the service of the winch
 * drivers in the winch book settings.
 */
const props = defineProps<{ section?: OperationsSettingsSection }>()
const shows = (section: OperationsSettingsSection) => !props.section || props.section === section

const { t } = useI18n()
const toast = useToast()
const userStore = useUserStore()

const roles = ref<OperationsRoleSettings | null>(null)
const directorIds = ref<string[]>([])
const instructorIds = ref<string[]>([])
const saving = ref(false)
const errorMessage = ref<string | null>(null)

const serviceItems = computed(() => (roles.value?.services ?? []).map(service => ({ label: service.name, value: service.id })))

const showRoles = (value: OperationsRoleSettings) => {
  roles.value = value
  directorIds.value = value.flightDirectorServices.map(service => service.id)
  instructorIds.value = value.flightInstructorServices.map(service => service.id)
}

const saveRoles = async () => {
  saving.value = true
  const { data, error } = await useAPI<OperationsRoleSettings>('/operations/settings/roles', {
    method: 'PUT', body: { flightDirectorServiceIds: directorIds.value, flightInstructorServiceIds: instructorIds.value }
  })
  saving.value = false
  if (error.value) {
    toast.add({ title: t('settings.operations.saveError'), icon: 'i-lucide-bomb', color: 'error' })
    return
  }
  showRoles(data.value as OperationsRoleSettings)
  // the own roles may have changed with it
  await userStore.refreshOperationsAccess()
  toast.add({ title: t('settings.operations.rolesSaved'), icon: 'i-lucide-circle-check', color: 'primary' })
}

onMounted(async () => {
  const { data, error } = await useAPI<OperationsRoleSettings>('/operations/settings/roles', { method: 'GET' })
  if (error.value) {
    errorMessage.value = t('settings.operations.loadError')
    return
  }
  showRoles(data.value as OperationsRoleSettings)
})
</script>
