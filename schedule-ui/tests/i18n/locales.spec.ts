import { describe, expect, it } from 'vitest'
import de from '~/i18n/locales/de-DE'
import en from '~/i18n/locales/en-US'

type Messages = { [key: string]: string | Messages }

const flatten = (messages: Messages, prefix = '', result: Record<string, string> = {}) => {
  for (const [key, value] of Object.entries(messages)) {
    const path = prefix ? `${prefix}.${key}` : key
    if (typeof value === 'string') {
      result[path] = value
    } else {
      flatten(value, path, result)
    }
  }
  return result
}

const load = async (locale: unknown) => flatten(await (locale as (code: string) => Promise<Messages>)('') as Messages)

/**
 * Texts that read the same in both languages on purpose. Anything else with the German text in the English file was
 * forgotten (e.g. 'Antwort auf Sicherheitsfrage').
 */
const SAME_IN_BOTH = new Set([
  'profile.whatsApp.title',
  'events.board.title', 'settings.operations.contactName', 'settings.operations.position', 'flightOps.altitude.ground', 'flightOps.altitude.FL', 'flightOps.altitude.FT_MSL', 'flightOps.units.FT_MSL', 'events.polls.duration.minutes', 'events.polls.result.percent', 'maintenance.media.manualLinkPlaceholder', 'maintenance.media.uploaded', 'events.motions.form.name', 'events.motions.form.url', 'app.name', 'app.shortName', 'app.roles.admin', 'maintenance.schema.fields.winglets',
  'general.april', 'general.august', 'general.september', 'general.november',
  'login.modes.kiosk', 'kiosk.title', 'kiosk.badge', 'nav.about', 'settings.club.name', 'settings.club.logo', 'settings.club.colors.orange', 'settings.club.colors.cyan', 'settings.club.colors.indigo', 'settings.club.colors.fuchsia', 'settings.club.colors.pink', 'maintenance.taskCategories.colors.ORANGE', 'maintenance.taskCategories.colors.CYAN', 'maintenance.taskCategories.colors.INDIGO', 'maintenance.taskCategories.colors.FUCHSIA', 'maintenance.taskCategories.colors.PINK', 'winch.settings.logbookTexts.optional', 'winch.retire.optional', 'maintenance.inventory.supplierWebsite', 'maintenance.logbook.changes.fields.status',
  // only placeholders: the stock found and the difference
  'maintenance.inventory.countedChange', 'maintenance.inventory.stockAtLocation', 'participants.range.between',
  // the rarity scale is English in both languages, as requested
  'achievements.rarity.COMMON', 'achievements.rarity.UNCOMMON', 'achievements.rarity.RARE',
  'alarm.detailMessage', 'alarm.sabotage', 'alarm.alarm',
  'alarm.zone1', 'alarm.zone2', 'alarm.zone3', 'alarm.zone4', 'alarm.zone5', 'alarm.zone6', 'alarm.zone7', 'alarm.zone8',
  'participants.filter', 'participants.fullname', 'participants.email', 'participants.status',
  'plan.editDetails', 'plan.actionLabels.details', 'plan.actionLabels.pdf', 'plan.actionLabels.csv',
  'settings.states.badenwürttemberg', 'settings.states.berlin', 'settings.states.brandenburg', 'settings.states.bremen',
  'settings.states.hamburg', 'settings.states.mecklenburgvorpommern', 'settings.states.saarland', 'settings.states.schleswigholstein',
  'request.status.name', 'request.type.bug', 'request.type.feature', 'maintenance.status.name', 'maintenance.priority.NORMAL',
  'maintenance.logbook.details', 'maintenance.inventory.minimum', 'operations.archive.status', 'profile.kiosk.pin',
  'users.roleNames.ROLE_ADMIN', 'statistics.person', 'statistics.period.showing', 'statistics.inventory.status',
  'statistics.alarm.zone', 'statistics.alarm.zoneName', 'statistics.schedule.plan',
  // the product name
  'settings.vf.title', 'settings.whatsapp.title', 'settings.sections.whatsapp', 'flightPrep.route.name', 'flightPrep.sheet.wind', 'flightPrep.sheet.qnh', 'flightPrep.drawing.wind', 'flightPrep.drawing.scale', 'flightPrep.weather.wind', 'flightPrep.weather.distance', 'flightPrep.weather.aboveGround', 'flightPrep.settings.kinds.OPENAIP.name', 'flightPrep.settings.kinds.OPEN_METEO.name', 'flightPrep.settings.kinds.AVIATION_WEATHER.name'
])

describe('translations', () => {
  it('have the same keys in German and English', async () => {
    const [german, english] = await Promise.all([load(de), load(en)])
    expect(Object.keys(english).sort()).toEqual(Object.keys(german).sort())
  })

  it('translate every German text into English', async () => {
    const [german, english] = await Promise.all([load(de), load(en)])
    const untranslated = Object.keys(german)
      .filter(key => english[key] === german[key] && /\p{L}{3}/u.test(german[key]!) && !SAME_IN_BOTH.has(key))
    expect(untranslated).toEqual([])
  })

  it('have no German umlauts left in English texts', async () => {
    const english = await load(en)
    // the names of German federal states keep their spelling
    const withUmlauts = Object.entries(english).filter(([key, text]) => /[äöüÄÖÜß]/.test(text) && !key.startsWith('settings.states.'))
    expect(withUmlauts).toEqual([])
  })
})
