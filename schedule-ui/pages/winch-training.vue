<template>
  <AppPage :title="$t('winchTraining.title')" :description="$t('winchTraining.description')" :error-message="errorMessage">
    <template v-if="overview">
      <UAlert
        v-if="!overview.winchDriverService" color="warning" variant="subtle" icon="i-lucide-triangle-alert" class="mb-6"
        :description="$t('winchTraining.noService')" data-no-service
        :actions="canManageWinch ? [{ label: $t('winchTraining.openSettings'), to: '/settings?tab=winch', color: 'neutral', variant: 'outline' }] : []"
      />
      <!-- grant a role: search a member, then instructor or student -->
      <section class="mb-6 rounded-xl border border-default bg-default p-4" data-grant>
        <h2 class="font-semibold text-highlighted">{{ $t('winchTraining.grant') }}</h2>
        <div class="mt-3 flex flex-col gap-3 sm:flex-row sm:flex-wrap sm:items-start">
          <USelectMenu
            v-model="memberId" :items="memberItems" value-key="value" class="w-full sm:w-72" :placeholder="$t('winchTraining.chooseMember')"
            :search-input="{ placeholder: $t('winchTraining.chooseMember') }" icon="i-lucide-search" :aria-label="$t('winchTraining.member')"
            data-grant-member
          />
          <UButton
            icon="i-lucide-graduation-cap" color="neutral" variant="outline" :label="$t('winchTraining.grantInstructor')"
            :disabled="!chosen || chosen.instructor || !chosen.winchDriver" :loading="saving === 'instructor'" data-grant-instructor
            @click="chosen && setRoles(chosen, { instructor: true }, 'instructor')"
          />
          <UButton
            icon="i-lucide-user-plus" color="neutral" variant="outline" :label="$t('winchTraining.grantStudent')"
            :disabled="!chosen || chosen.student" :loading="saving === 'student'" data-grant-student
            @click="chosen && setRoles(chosen, { student: true }, 'student')"
          />
        </div>
        <p v-if="chosen && grantHint" class="mt-2 text-sm text-muted" data-grant-hint>{{ grantHint }}</p>
      </section>

      <div class="grid gap-6 lg:grid-cols-2">
        <!-- students: launches and days in total, the entries on demand -->
        <section data-students>
          <h2 class="mb-2 font-semibold text-highlighted">{{ $t('winchTraining.students') }}</h2>
          <p v-if="!overview.students.length" class="rounded-xl border border-dashed border-default bg-default p-6 text-center text-muted">
            {{ $t('winchTraining.noStudents') }}
          </p>
          <ul v-else class="space-y-3">
            <li v-for="student in overview.students" :key="student.member.id" class="rounded-xl border border-default bg-default p-4" :data-student="student.member.id">
              <div class="flex flex-wrap items-start gap-3">
                <div class="min-w-0 flex-1">
                  <p class="font-medium text-highlighted">{{ student.member.name }}</p>
                  <p class="text-sm text-default" data-student-totals>
                    <span class="font-semibold tabular-nums">{{ $t('winchTraining.launches', student.launches) }}</span>
                    {{ $t('winchTraining.days', student.days) }}
                  </p>
                  <p v-if="student.lastDate" class="text-xs text-muted">{{ $t('winchTraining.lastDate', { date: formatDay(student.lastDate) }) }}</p>
                  <p v-if="student.totalsSetAt" class="text-xs text-muted" data-totals-set>
                    {{ $t('winchTraining.totals.setAt', { date: formatWhen(student.totalsSetAt), name: student.totalsSetBy?.name ?? $t('common.unknownUser') }) }}
                  </p>
                </div>
                <UTooltip :text="$t('winchTraining.totals.edit')">
                  <UButton
                    icon="i-lucide-pencil-line" color="neutral" variant="ghost" :aria-label="$t('winchTraining.totals.edit')" data-edit-totals
                    @click="totalsOf = student; totalsOpen = true"
                  />
                </UTooltip>
                <ConfirmationDialog
                  variant="ghost" color="error" icon="i-lucide-user-minus" :loading="saving === student.member.id" :button-label="undefined" button-class=""
                  :tooltip="$t('winchTraining.revokeStudent')"
                  :modal-title="$t('winchTraining.revokeStudentConfirm', { name: student.member.name, launches: student.recordedLaunches })"
                  :confirm-label="$t('winchTraining.revokeStudent')" :abort-label="$t('common.cancel')"
                  :on-confirm="() => revoke(student.member.id, { student: false })"
                />
              </div>
              <template v-if="student.entries.length">
                <UButton
                  :label="open[student.member.id] ? $t('winchTraining.hideEntries') : $t('winchTraining.showEntries')"
                  :icon="open[student.member.id] ? 'i-lucide-chevron-up' : 'i-lucide-chevron-down'" color="neutral" variant="link" size="sm"
                  class="mt-1 px-0" data-toggle-entries @click="open[student.member.id] = !open[student.member.id]"
                />
                <ul v-if="open[student.member.id]" class="mt-2 divide-y divide-default rounded-lg border border-default text-sm" data-entries>
                  <li v-for="entry in student.entries" :key="entry.id" class="flex flex-wrap items-center justify-between gap-2 px-3 py-2" data-entry>
                    <!-- the day of the winch book only for those who may open it (winch drivers, winch book administrators) -->
                    <NuxtLink v-if="canUseWinch" :to="`/maintenance/winch/days/${entry.date}`" class="text-primary hover:underline" data-entry-day>{{ formatDay(entry.date) }}</NuxtLink>
                    <span v-else class="text-default" data-entry-day>{{ formatDay(entry.date) }}</span>
                    <span class="text-muted">{{ $t('winchTraining.entryInstructor', { name: entry.instructorName }) }}</span>
                    <span class="font-medium tabular-nums text-highlighted">{{ $t('winchTraining.launches', entry.launches) }}</span>
                  </li>
                </ul>
              </template>
            </li>
          </ul>
        </section>

        <!-- instructors: what they supervised; without the service the role has no effect -->
        <section data-instructors>
          <h2 class="mb-2 font-semibold text-highlighted">{{ $t('winchTraining.instructors') }}</h2>
          <p v-if="!overview.instructors.length" class="rounded-xl border border-dashed border-default bg-default p-6 text-center text-muted">
            {{ $t('winchTraining.noInstructors') }}
          </p>
          <ul v-else class="space-y-3">
            <li
              v-for="instructor in overview.instructors" :key="instructor.member.id" class="rounded-xl border border-default bg-default p-4"
              :data-instructor="instructor.member.id"
            >
              <div class="flex flex-wrap items-start gap-3">
                <div class="min-w-0 flex-1">
                  <p class="font-medium text-highlighted">{{ instructor.member.name }}</p>
                  <p class="text-sm text-muted">
                    {{ $t('winchTraining.supervised', { launches: $t('winchTraining.launches', instructor.launches), days: $t('winchTraining.days', instructor.days) }) }}
                  </p>
                  <UAlert
                    v-if="!instructor.winchDriver" color="warning" variant="subtle" icon="i-lucide-triangle-alert" class="mt-2"
                    :description="overview.winchDriverService ? $t('winchTraining.noWinchDriver', { service: overview.winchDriverService.name }) : $t('winchTraining.noWinchDriverNoService')"
                    data-no-winch-driver
                  />
                </div>
                <ConfirmationDialog
                  variant="ghost" color="error" icon="i-lucide-user-minus" :loading="saving === instructor.member.id" :button-label="undefined" button-class=""
                  :tooltip="$t('winchTraining.revokeInstructor')" :modal-title="$t('winchTraining.revokeInstructorConfirm', { name: instructor.member.name })"
                  :confirm-label="$t('winchTraining.revokeInstructor')" :abort-label="$t('common.cancel')"
                  :on-confirm="() => revoke(instructor.member.id, { instructor: false })"
                />
              </div>
            </li>
          </ul>
        </section>
      </div>
      <MaintenanceWinchTrainingTotals v-model:open="totalsOpen" :student="totalsOf" @saved="overview = $event" />
    </template>
  </AppPage>
</template>

<script lang="ts" setup>
import type { WinchStudentSummary, WinchTrainingMember, WinchTrainingOverview } from '~/types/winch'

/**
 * Winch training for operations and member administrators: who is winch student or instructor, the launches of the
 * students on how many days, and granting/revoking the roles. Revoking the student role deletes the student's launches.
 * The totals of a student can be set (taken over from an earlier system) or reset to 0 after a long break.
 */
definePageMeta({
  help: 'operations/winch-training',
  modules: ['WINCH'],
  middleware: ['authenticated', 'winch-training']
})

const { t } = useI18n()
const toast = useToast()
const { formatDay, formatWhen } = useMaintenance()
const { canManageWinch, canUseWinch } = storeToRefs(useUserStore())

const overview = ref<WinchTrainingOverview | null>(null)
const errorMessage = ref<string | null>(null)
const memberId = ref<string | undefined>(undefined)
const saving = ref<string | null>(null)
const open = reactive<Record<string, boolean>>({})
// the student whose totals are being set
const totalsOf = ref<WinchStudentSummary | null>(null)
const totalsOpen = ref(false)

const memberItems = computed(() => (overview.value?.members ?? []).map(member => ({ label: member.name, value: member.id })))
const chosen = computed(() => overview.value?.members.find(member => member.id === memberId.value) ?? null)
const grantHint = computed(() => {
  const member = chosen.value
  if (!member || !overview.value) {
    return null
  }
  return [
    member.instructor
      ? t('winchTraining.isInstructor')
      : !member.winchDriver
          ? overview.value.winchDriverService ? t('winchTraining.needsService', { service: overview.value.winchDriverService.name }) : t('winchTraining.noServiceShort')
          : null,
    member.student ? t('winchTraining.isStudent') : null
  ].filter(Boolean).join(' ')
})

const load = async () => {
  const { data, error } = await useAPI<WinchTrainingOverview>('/winch-training', { method: 'GET' })
  errorMessage.value = error.value ? t('winchTraining.loadError') : null
  overview.value = data.value ?? overview.value
}

/** Sends both roles of a member: the changed one, the other as it is. */
const setRoles = async (member: Pick<WinchTrainingMember, 'id' | 'instructor' | 'student'>, change: { instructor?: boolean, student?: boolean }, key: string) => {
  saving.value = key
  const { data, error } = await useAPI<WinchTrainingOverview>(`/winch-training/members/${member.id}/roles`, {
    method: 'PUT', body: { instructor: change.instructor ?? member.instructor, student: change.student ?? member.student }
  })
  saving.value = null
  if (error.value || !data.value) {
    toast.add({ title: t('winchTraining.saveError'), icon: 'i-lucide-bomb', color: 'error' })
    return
  }
  overview.value = data.value
  toast.add({ title: t('winchTraining.saved'), icon: 'i-lucide-circle-check', color: 'primary' })
}

const revoke = (id: string, change: { instructor?: boolean, student?: boolean }) => {
  const member = overview.value?.members.find(candidate => candidate.id === id)
  if (member) {
    return setRoles(member, change, id)
  }
}

onMounted(load)
</script>
