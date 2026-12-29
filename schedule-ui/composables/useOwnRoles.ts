/** Rights a member was granted, by the role they stand for in `app.roles.*`. */
const ROLE_OF_PERMISSION: Record<string, string> = {
  PERMISSION_SCHEDULE_MANAGE: 'schedule',
  PERMISSION_MEMBER_MANAGE: 'members',
  PERMISSION_MAINTENANCE_MANAGE: 'maintenance',
  PERMISSION_OPERATIONS_MANAGE: 'operations',
  PERMISSION_EVENT_MANAGE: 'events',
  PERMISSION_FLIGHT_PREPARATION_MANAGE: 'flightPreparation',
  PERMISSION_ALARM_MANAGE: 'alarm'
}

/**
 * The roles of the signed in user, as keys of `app.roles.*`: of the account (administrators hold every right, so these
 * are not listed for them), of the operations and of the winch. Who has none of them is a member.
 */
export const useOwnRoles = () => {
  const { isSuperAdmin, isAdmin, user, operationsAccess, winchRoles } = storeToRefs(useUserStore())
  const { uses } = useClubsStore()

  return computed(() => {
    const roles = [
      ...(isSuperAdmin.value ? ['superAdmin'] : []),
      ...(isAdmin.value ? ['admin'] : Object.entries(ROLE_OF_PERMISSION).filter(([permission]) => user.value?.permissions?.includes(permission)).map(([, role]) => role)),
      ...(uses('CHECKLISTS', 'WINCH') && operationsAccess.value?.flightDirector ? ['flightDirector'] : []),
      ...(uses('CHECKLISTS', 'WINCH') && operationsAccess.value?.flightInstructor ? ['flightInstructor'] : []),
      ...(uses('WINCH') && winchRoles.value?.driver ? ['winchDriver'] : []),
      ...(uses('WINCH') && winchRoles.value?.instructor ? ['winchInstructor'] : []),
      ...(uses('WINCH') && winchRoles.value?.student ? ['winchStudent'] : [])
    ]
    return roles.length ? roles : ['member']
  })
}
