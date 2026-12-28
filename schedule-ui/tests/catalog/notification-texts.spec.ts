import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { expect, it } from 'vitest'
import de from '~/i18n/locales/de-DE'

// The backend sends the notifications by WhatsApp (of the events only the ones about activities) with texts of its own; they have to say
// the same as the bell.
const OF_ACTIVITIES = ['EVENT_INVITED', 'EVENT_ORGANIZER_ADDED', 'EVENT_CANCELLED', 'EVENT_TASK_ASSIGNED']
const file = readFileSync(resolve(__dirname, '../../../schedule-api/src/main/resources/notification/messages_de.properties'), 'utf8')
const backend = Object.fromEntries(file.split('\n').filter(line => line && !line.startsWith('#')).map((line) => {
  const at = line.indexOf('=')
  return [line.slice(0, at), line.slice(at + 1)]
}))

it('sends the same texts by WhatsApp as the bell shows', async () => {
  const texts = await (de as any)({})
  const { notifications, request, operations } = (texts.default ?? texts) as any
  const kinds = Object.entries(notifications).filter(([key]) => key === 'someone' || (key === key.toUpperCase() && (!key.startsWith('EVENT_') || OF_ACTIVITIES.includes(key))))
  const lower = (group: Record<string, string>, prefix: string, keys: string[]) => keys.map(key => [`${prefix}.${key}`, group[key.toLowerCase()]])
  expect(backend).toEqual(Object.fromEntries([
    ...kinds,
    ...Object.entries(operations.kind).map(([key, text]) => [`kind.${key}`, text]),
    ...lower(request.type, 'type', ['BUG', 'FEATURE']),
    ...lower(request.status, 'status', ['OPEN', 'IN_PROGRESS', 'CLOSED', 'REJECTED'])
  ]))
})
