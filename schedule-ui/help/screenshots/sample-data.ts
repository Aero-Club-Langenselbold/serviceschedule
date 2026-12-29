import type { Page } from '@playwright/test'
import { MockApi } from '../../e2e/support/mock-api'
import type { HelpLanguage } from '../../types/help'

// Invented data for the pictures of the help: the mock of the e2e tests, filled a bit more, plus the pages it does not
// know. No real names, the sample data of the English pictures is translated.

const ENGLISH: [string, string][] = [
  ['Winterplan', 'Winter plan'], ['Herbstplan', 'Autumn plan'], ['Neujahrsplan', 'New Year plan'],
  ['Dezember 2026', 'December 2026'], ['Oktober 2026', 'October 2026'], ['Januar 2027', 'January 2027'],
  ['Frühdienst', 'Early service'], ['Spätdienst', 'Late service'], ['Windenfahrer', 'Winch driver'],
  ['Vereinsfest – Flugbetrieb erst ab 14 Uhr', 'Club event – flying only from 2 p.m.'],
  ['Wie heißt dein Haustier?', 'What is the name of your pet?'],
  ['Riss in der Haube', 'Crack in the canopy'], ['Seil ausgefranst', 'Rope frayed'], ['Reifen platt', 'Flat tyre'],
  ['Lackabplatzer Nasenkante', 'Paint chip on the leading edge'], ['Kratzer am Rumpf', 'Scratch on the fuselage'], ['Bremsklappe klemmt', 'Airbrake sticks'],
  ['Riss im Höhenleitwerk', 'Crack in the stabilizer'], ['Gelcoat-Risse Unterseite', 'Gelcoat cracks underneath'], ['Hecksporn abgenutzt', 'Tail skid worn'],
  ['Lackschäden', 'Paint damage'], ['Unklar', 'Unclear'],
  ['Motoröl', 'Engine oil'], ['Mehrzweckfett', 'All-purpose grease'], ['Seilfett', 'Rope grease'], ['Haubenpolitur', 'Canopy polish'],
  ['"Dosen"', '"cans"'], ['Regal', 'Shelf'], ['Keller', 'Basement'],
  ['Haube reinigen', 'Clean the canopy'], ['Reifendruck prüfen', 'Check the tyre pressure'], ['Ruder auf freien Lauf prüfen', 'Check the controls for free movement'],
  ['Linker Reifen nachgefüllt', 'Left tyre topped up'],
  ['Sollbruchstellenriss', 'Weak link break'], ['Vorseilriss', 'Strop break'], ['Seilriss', 'Rope break'], ['Schlaufe', 'Loop'], ['Sonstiges', 'Other'],
  ['Seil 1', 'Rope 1'], ['Seil 2', 'Rope 2'], ['Winde 1', 'Winch 1'], ['"Winde"', '"Winch"'], ['· Winde', '· Winch'],
  ['Am Seilende gespleißt', 'Spliced at the end of the rope'], ['Böiger Westwind', 'Gusty west wind'], ['Wurde der Rope break behoben?', 'Was the rope break fixed?'],
  ['Jahresnachprüfung', 'Annual inspection'], ['Lackierung', 'Painting'],
  ['Rumpf waschen und wachsen', 'Wash and wax the fuselage'], ['Batterie laden', 'Charge the battery'], 
  ['Höhenruder-Anschlüsse schmieren', 'Grease the elevator fittings'], ['Haube polieren', 'Polish the canopy'], ['Rumpf', 'Fuselage'], ['Fahrwerk', 'Landing gear'], ['Leitwerk', 'Tail unit'], ['Bremsbeläge wechseln', 'Replace the brake pads'], ['Räder montieren', 'Fit the wheels'],
  ['Reifen Hauptrad gewechselt', 'Replaced the main wheel tyre'], ['Seilführung gefettet', 'Greased the rope guide'],
  ['Musterstadt Turm', 'Sampletown Tower'], ['Musterstadt', 'Sampletown'],
  ['Fliegerlager', 'Camp'], ['Flugplatz Hinterwald', 'Hinterwald airfield'], ['Wir zelten am Platz. Frühstück gibt es um 8 Uhr.', 'We camp at the airfield. Breakfast is at 8 a.m.'],
  ['Verpflegung', 'Catering'], ['Flugbetrieb', 'Flying'], ['Grillabend einkaufen', 'Shop for the barbecue'], ['Frühstück bestellen', 'Order breakfast'], ['Lepo anmelden', 'Register the towing vehicle'], ['Zeltwiese mähen', 'Mow the camping field'],
  ['Jahreshauptversammlung', 'Annual general meeting'], ['Vereinsheim', 'Clubhouse'], ['Sommerfest', 'Summer party'], ['1. Begrüßung', '1. Welcome'],
  ['2. Berichte', '2. Reports'], ['3. Entlastung', '3. Discharge'], ['4. Wahlen', '4. Elections'], ['Soll der Vorstand entlastet werden?', 'Shall the board be discharged?'],
  ['Wer wird Kassenwart?', 'Who becomes treasurer?'], ['Beitrag um 10 Euro erhöhen?', 'Raise the fee by 10 euros?'], ['Beitragserhöhung 2027', 'Fee increase 2027'], ['Vorstand', 'Board'], ['Der Beitrag deckt die Kosten der neuen Winde nicht mehr.', 'The fee no longer covers the costs of the new winch.'], ['beitragserhoehung.pdf', 'fee-increase.pdf'], ['datenschutz', 'privacy'],
  ['Fördernd', 'Supporting'], ['Passiv', 'Passive'], ['Aktiv', 'Active'],
]

const translate = <T>(value: T, language: HelpLanguage): T => language === 'de'
  ? value
  : JSON.parse(ENGLISH.reduce((text, [german, english]) => text.split(german).join(english), JSON.stringify(value)))

const isoDay = (offset: number) => {
  const date = new Date()
  date.setDate(date.getDate() + offset)
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`
}

const ANNA = { id: 'u-anna', name: 'Albers, Anna' }
const BEN = { id: 'u-ben', name: 'Becker, Ben' }
const MARIA = { id: 'u-user', name: 'Muster, Maria' }

/** The members besides the ones of the mock, so that tables look like those of a club. */
const MEMBERS = [['Clara', 'Claasen', 'Aktiv'], ['David', 'Dorn', 'Aktiv'], ['Emil', 'Ebert', 'Passiv'], ['Greta', 'Graf', 'Aktiv'], ['Hugo', 'Hahn', 'Aktiv']]

function fill(state: MockApi['state']) {
  const [anna, ben, maria] = state.participants as any[]
  Object.assign(maria, { firstname: 'Maria', lastname: 'Muster', fullname: 'Maria Muster' })
  state.participants.splice(3, 0, ...MEMBERS.map(([firstname, lastname, memberStatus], index) => ({
    ...structuredClone(index % 2 ? ben : anna), id: `m${index}`, firstname: firstname!, lastname: lastname!, fullname: `${firstname} ${lastname}`,
    email: `${firstname!.toLowerCase()}@example.org`, memberStatus: memberStatus!
  })))
  const dates = [...new Set((state.plans[0].serviceDates as any[]).map(entry => entry.date))]
  state.availabilities = [
    { participant: anna, date: dates[0], requestedService: null }, { participant: anna, date: dates[1], requestedService: state.services[0] },
    { participant: state.participants[4], date: dates[1], requestedService: null }, { participant: maria, date: dates[0], requestedService: state.services[0] }
  ]
  const entries = state.plans[1].entries as any[]
  entries.push({ ...entries[0], id: 'e4', participant: maria }, { ...entries[2], id: 'e5', participant: anna })

  Object.assign(state.users.find(user => user.id === 'u-user'), { fullname: 'Muster, Maria' })
  Object.assign(state.users.find(user => user.id === 'u-ben'), { pending: true })
  state.aircraft[0].workshop = visits()[1]
  state.defects.forEach((defect: any) => {
    defect.assignees = defect.assignees.map(() => MARIA)
  })
  // the damage map of the ASK 21: open defects marked on its drawing, only in its own picture (translated with the rest, see SHOTS)
  const ask = { aircraftId: 'a1', aircraftLabel: 'D-1234 · ASK 21', description: null, status: 'OPEN', reportedBy: BEN, reportedAt: `${isoDay(-3)}T10:00:00Z`, doneBy: null, doneAt: null,
    signedBy: null, signedAt: null, assignees: [], assignedToMe: false, commentCount: 0, task: null, editable: true, deletable: false, aircraftCategory: 'AIRCRAFT', locatable: true }
  ;(state as any).damageMap = [
    { ...ask, id: 'd5', title: 'Lackabplatzer Nasenkante', priority: 'LOW', classification: { id: 'dc1', name: 'Lackschäden' }, location: { view: 'TOP', zone: 'WING_RIGHT', u: 0.7, v: 0.05 } },
    { ...ask, id: 'd6', title: 'Kratzer am Rumpf', priority: 'LOW', classification: { id: 'dc1', name: 'Lackschäden' }, location: { view: 'TOP', zone: 'FUSELAGE', u: 0.55, v: 0.5 } },
    { ...ask, id: 'd7', title: 'Bremsklappe klemmt', priority: 'NORMAL', classification: null, location: { view: 'TOP', zone: 'AIRBRAKE_LEFT', u: 0.5, v: 0.5 } },
    { ...ask, id: 'd8', title: 'Riss im Höhenleitwerk', priority: 'HIGH', classification: { id: 'dc2', name: 'Unklar' }, location: { view: 'TOP', zone: 'STABILIZER_LEFT', u: 0.6, v: 0.4 } },
    { ...ask, id: 'd9', title: 'Gelcoat-Risse Unterseite', priority: 'LOW', classification: { id: 'dc1', name: 'Lackschäden' }, location: { view: 'BOTTOM', zone: 'WING_LEFT', u: 0.3, v: 0.6 } },
    { ...ask, id: 'd10', title: 'Hecksporn abgenutzt', priority: 'NORMAL', classification: null, location: null }
  ]
  Object.assign(state.inventory[0], { stocks: [{ location: 'Regal A', quantity: 6 }, { location: 'Keller', quantity: 4 }], minQuantity: 5 })
  Object.assign(state.inventory[3], { stocks: [{ location: 'Regal B', quantity: 3 }], minQuantity: 4, status: 'LOW' })
  state.checklistTemplates[0].items = ['Haube reinigen', 'Reifendruck prüfen', 'Ruder auf freien Lauf prüfen']
  state.checklists.push({
    id: 'cl1', aircraftId: 'a1', registration: 'D-1234', aircraftType: 'ASK 21', kind: 'START', date: isoDay(0), status: 'IN_PROGRESS', approvalRequired: true,
    createdBy: ANNA, createdAt: `${isoDay(0)}T07:00:00Z`, submittedBy: null, submittedAt: null, approvedBy: null, approvedAt: null,
    items: state.checklistTemplates[0].items.map((text: string, position: number) => ({
      id: `item${position}`, position, text, result: position < 2 ? 'OK' : null, comment: position === 1 ? 'Linker Reifen nachgefüllt' : null,
      checkedBy: position < 2 ? ANNA : null, checkedAt: position < 2 ? `${isoDay(0)}T07:10:00Z` : null, defect: null
    }))
  })
  fillEvents(state)
  state.winch.defectAircraft = { id: 'w1', label: 'Winde 1 · Winde' }
  state.winch.directions = [{ id: 'dir-25', name: '25' }, { id: 'dir-07', name: '07' }]
  state.winch.flightDirection = '25'
  state.winch.days[isoDay(0)] = {
    remark: '', remarkVersion: 0, remarkUpdatedBy: null, ropeRemarks: {}, drivers: [MARIA], photos: [],
    launches: { r1: { count: 14, by: MARIA } },
    incidents: [{ id: 'wi1', ropeId: 'r1', typeId: 't2', driver: MARIA, createdAt: `${isoDay(0)}T11:20:00Z`, comment: 'Am Seilende gespleißt' }]
  }
}

/** A meeting going on tonight: one poll closed, one open, one prepared. */
function fillEvents(state: MockApi['state']) {
  const at = (hhmm: string) => new Date(`${isoDay(0)}T${hhmm}:00`).toISOString()
  const attendee = (id: string, name: string, values: Record<string, unknown> = {}) => ({ id, name, memberStatus: 'Aktiv', votingReason: 'ELIGIBLE', eligibleFrom: null,
    joinedAt: at('18:5' + id.slice(-1)), leftAt: null, selfJoined: true, addedBy: null, representsYouth: false, ...values })
  const yesNo = [{ id: 'o0', kind: 'YES', label: null }, { id: 'o1', kind: 'NO', label: null }, { id: 'o2', kind: 'ABSTAIN', label: null }]
  const poll = { description: null, maxChoices: 1, durationSeconds: null, openedAt: null, closesAt: null, closedAt: null, closeReason: null, votes: {}, external: null, limit: 0,
    exclusions: [], version: 0, youthVote: true }
  Object.assign(state.events[0], {
    status: 'RUNNING', startsAt: `${isoDay(0)}T19:00:00`, endsAt: `${isoDay(0)}T22:00:00`, startedAt: at('18:45'), version: 4,
    description: '1. Begrüßung\n2. Berichte\n3. Entlastung\n4. Wahlen', chairperson: 'Anna Albers', minuteTaker: 'Ben Becker', dulyConvened: true, agendaAnnounced: true,
    youthRepresentative: { id: 'p1', name: 'Anna Albers' },
    attendees: [
      attendee('att1', 'Muster, Maria'), attendee('att2', 'Albers, Anna', { representsYouth: true }), attendee('att3', 'Claasen, Clara'), attendee('att4', 'Dorn, David'),
      attendee('att5', 'Ebert, Emil', { memberStatus: 'Passiv', votingReason: 'STATUS' }), attendee('att6', 'Becker, Ben', { selfJoined: false, addedBy: 'Muster, Maria' })
    ],
    polls: [
      { ...poll, id: 'poll1', position: 0, question: 'Soll der Vorstand entlastet werden?', type: 'PUBLIC', answerType: 'YES_NO', options: yesNo, status: 'CLOSED',
        openedAt: at('19:20'), closedAt: at('19:24'), closeReason: 'MANUAL', limit: 1, external: { ballots: 1, o0: 1 },
        votes: { att1: ['o0'], att2: ['o0'], att3: ['o0'], att4: ['o2'], youth: ['o1'] } },
      { ...poll, id: 'poll2', position: 1, question: 'Wer wird Kassenwart?', type: 'ANONYMOUS', answerType: 'CUSTOM', durationSeconds: 300, status: 'OPEN', openedAt: new Date(Date.now() - 60_000).toISOString(),
        closesAt: new Date(Date.now() + 240_000).toISOString(), votes: { att3: ['o0'], att4: ['o1'] },
        options: [{ id: 'o0', kind: 'CUSTOM', label: 'Clara Claasen' }, { id: 'o1', kind: 'CUSTOM', label: 'David Dorn' }, { id: 'o2', kind: 'ABSTAIN', label: null }] },
      { ...poll, id: 'poll3', position: 2, question: 'Beitrag um 10 Euro erhöhen?', type: 'ANONYMOUS', answerType: 'YES_NO', options: yesNo, status: 'DRAFT', motionId: 'motion1' }
    ],
    motions: [
      { id: 'motion1', position: 0, version: 0, title: 'Beitragserhöhung 2027', description: 'Der Beitrag deckt die Kosten der neuen Winde nicht mehr.', url: null,
        file: { name: 'beitragserhoehung.pdf', contentType: 'application/pdf', size: 48_000, data: '%PDF' }, movers: [{ participantId: null, name: 'Vorstand' }] }
    ]
  })
  const answer = (id: string, participantId: string, name: string, status: string, values: Record<string, unknown> = {}) => ({ id, participantId, name, status, companions: 0, invited: true,
    answeredAt: status === 'INVITED' ? null : `${isoDay(-2)}T18:00:00Z`, reachable: true, ...values })
  const areas = [{ id: 'ea1', color: 'EMERALD', name: 'Verpflegung', position: 0, taskCount: 2, templateCount: 0 }, { id: 'ea2', color: 'BLUE', name: 'Flugbetrieb', position: 1, taskCount: 1, templateCount: 0 }]
  state.eventTaskCategories = areas
  const chore = (id: string, title: string, values: Record<string, unknown>) => ({ ...task({ level: null, durationMinutes: null, fromTemplate: false }), aircraftId: null, workshopId: null, id, title, checklist: [], notes: [], history: [], assignees: [], ...values })
  state.events.push({
    id: 'ev3', kind: 'ACTIVITY', name: 'Fliegerlager', startsAt: `${isoDay(40)}T10:00:00`, endsAt: `${isoDay(47)}T16:00:00`, location: 'Flugplatz Hinterwald', status: 'PLANNED', version: 2, typeId: 'et1',
    description: 'Wir zelten am Platz. Frühstück gibt es um 8 Uhr.', selfRegistration: true, registrationUntil: isoDay(25), maxParticipants: 20, cancelledAt: null, organizers: [ANNA, BEN],
    registrations: [
      answer('reg1', 'p1', 'Albers, Anna', 'ACCEPTED'), answer('reg2', 'p2', 'Becker, Ben', 'ACCEPTED', { companions: 2 }), answer('reg3', 'p3', 'Muster, Maria', 'ACCEPTED', { companions: 1 }),
      answer('reg4', 'm0', 'Claasen, Clara', 'MAYBE', { invited: false }), answer('reg5', 'm1', 'Dorn, David', 'INVITED'), answer('reg6', 'm2', 'Ebert, Emil', 'INVITED', { reachable: false })
    ],
    tasks: [
      chore('et1', 'Grillabend einkaufen', { taskCategory: areas[0], assignees: [ANNA], deadline: isoDay(41) }),
      chore('et2', 'Frühstück bestellen', { taskCategory: areas[0], assignees: [ANNA, BEN], status: 'IN_PROGRESS', checklist: [{ id: 's1', text: '1', done: true }, { id: 's2', text: '2', done: false }] }),
      chore('et3', 'Lepo anmelden', { taskCategory: areas[1], assignees: [BEN], status: 'DONE', doneBy: BEN, doneAt: `${isoDay(-1)}T15:00:00Z` }),
      chore('et4', 'Zeltwiese mähen', {})
    ]
  })
  Object.assign(state.eventSettings, { votingStatuses: ['Aktiv'], waitingMonths: 6, youthAge: 18, privacyUrl: 'https://example.org/datenschutz' })
}

const visits = () => [
  { id: 'v1', aircraftId: 'w1', startDate: isoDay(12), endDate: isoDay(26), note: 'Lackierung', taskCount: 0, doneCount: 0, signedCount: 0, stepCount: 0, stepDoneCount: 0 },
  { id: 'v2', aircraftId: 'a1', startDate: isoDay(-5), endDate: isoDay(16), note: 'Jahresnachprüfung', taskCount: 3, doneCount: 1, signedCount: 1, stepCount: 8, stepDoneCount: 5 }
]

const task = (values: Record<string, unknown>) => ({
  aircraftId: 'a1', workshopId: 'v2', templateId: null, description: null, level: 'BEGINNER', status: 'OPEN', durationMinutes: 60, deadline: null, fromTemplate: true,
  defect: null, checklistTotal: 3, checklistDone: 0, noteCount: 0, doneBy: null, doneAt: null, signedBy: null, signedAt: null, taskCategory: null, prerequisites: [], ...values
})

const taskCategories = () => [
  { id: 'c1', color: 'BLUE', name: 'Rumpf', position: 0, taskCount: 1, templateCount: 2 },
  { id: 'c2', color: 'ORANGE', name: 'Fahrwerk', position: 1, taskCount: 1, templateCount: 1 },
  { id: 'c3', color: 'EMERALD', name: 'Leitwerk', position: 2, taskCount: 1, templateCount: 1 }
]

const template = (values: Record<string, unknown>) => ({
  description: null, documents: [], level: 'BEGINNER', durationMinutes: 60, category: 'AIRCRAFT', aircraftTypes: [], checklist: ['1', '2'], taskCategory: null, prerequisites: [], ...values
})

const templates = () => [
  template({ id: 'tp1', title: 'Haube polieren', taskCategory: { id: 'c1', color: 'BLUE', name: 'Rumpf' }, durationMinutes: 30, aircraftTypes: ['ASK 21'], prerequisites: [{ id: 'tp2', title: 'Rumpf waschen und wachsen' }] }),
  template({ id: 'tp2', title: 'Rumpf waschen und wachsen', taskCategory: { id: 'c1', color: 'BLUE', name: 'Rumpf' }, durationMinutes: 120, checklist: ['1', '2', '3'] }),
  template({ id: 'tp3', title: 'Bremsbeläge wechseln', taskCategory: { id: 'c2', color: 'ORANGE', name: 'Fahrwerk' }, level: 'EXPERIENCED', durationMinutes: 180, checklist: ['1', '2', '3', '4'] }),
  template({ id: 'tp4', title: 'Höhenruder-Anschlüsse schmieren', taskCategory: { id: 'c3', color: 'EMERALD', name: 'Leitwerk' } }),
  template({ id: 'tp5', title: 'Batterie laden', category: 'OTHER', checklist: ['1'] })
]

const logbookEntry = (values: Record<string, unknown>) => ({
  version: 0, details: null, materials: [], defects: [], photos: [], createdBy: ANNA, createdAt: `${isoDay(-2)}T16:00:00Z`, updatedBy: null, updatedAt: null,
  editable: true, deletable: true, winchBook: false, winchDay: null, incompatibleMaterial: false, ...values
})

/** Answers of the pages the mock of the e2e tests does not know. */
const answers = (): [RegExp, unknown][] => [
  [/\/maintenance\/workshop(\?|$)/, visits()],
  [/\/maintenance\/aircraft\/a1\/tasks/, [
    task({ id: 't1', title: 'Haube polieren', checklistTotal: 2, taskCategory: { id: 'c1', color: 'BLUE', name: 'Rumpf' } }),
    task({ id: 't4', title: 'Räder montieren', checklistTotal: 2, taskCategory: { id: 'c2', color: 'ORANGE', name: 'Fahrwerk' }, prerequisites: [{ id: 't2', title: 'Bremsbeläge wechseln', status: 'IN_PROGRESS' }] }),
    task({ id: 't2', title: 'Bremsbeläge wechseln', taskCategory: { id: 'c2', color: 'ORANGE', name: 'Fahrwerk' }, level: 'EXPERIENCED', status: 'IN_PROGRESS', durationMinutes: 180, checklistTotal: 4, checklistDone: 3, noteCount: 1 }),
    task({ id: 't3', title: 'Höhenruder-Anschlüsse schmieren', taskCategory: { id: 'c3', color: 'EMERALD', name: 'Leitwerk' }, status: 'DONE', checklistTotal: 2, checklistDone: 2, doneBy: BEN, doneAt: `${isoDay(-1)}T15:00:00Z`,
      signedBy: ANNA, signedAt: `${isoDay(0)}T09:00:00Z` })
  ]],
  [/\/maintenance\/aircraft\/a1\/defects/, []],
  [/\/maintenance\/task-categories$/, taskCategories()],
  [/\/maintenance\/templates$/, templates()],
  [/\/maintenance\/logbook\?/, { totalElements: 2, content: [
    logbookEntry({ id: 'l1', aircraftId: 'a1', aircraftLabel: 'D-1234 · ASK 21', date: isoDay(-2), kind: 'REPAIR', summary: 'Reifen Hauptrad gewechselt', performers: [ANNA, BEN],
      defects: [{ id: 'd3', title: 'Reifen platt', status: 'DONE' }] }),
    logbookEntry({ id: 'l2', aircraftId: 'w1', aircraftLabel: 'Winde 1 · Winde', date: isoDay(-6), kind: 'MAINTENANCE', summary: 'Seilführung gefettet', performers: [MARIA],
      materials: [{ id: 'lm1', itemId: 'i3', name: 'Seilfett', unit: null, counting: 'LEVEL', quantity: null }] })
  ] }],
  [/\/plan\/mine\?/, [
    { id: 'p1', planId: 'plan', planName: 'Winterplan', serviceName: 'Frühdienst', startTime: `${isoDay(8)}T09:00:00`, endTime: `${isoDay(8)}T13:00:00`, colleagues: ['Anna Albers'] },
    { id: 'p2', planId: 'plan', planName: 'Winterplan', serviceName: 'Windenfahrer', startTime: `${isoDay(22)}T13:00:00`, endTime: `${isoDay(22)}T18:00:00`, colleagues: ['David Dorn', 'Greta Graf'] }
  ]],
  [/\/user\/permissions$/, ['PERMISSION_SCHEDULE_MANAGE', 'PERMISSION_ALARM_MANAGE', 'PERMISSION_MAINTENANCE_MANAGE', 'PERMISSION_OPERATIONS_MANAGE', 'PERMISSION_MEMBER_MANAGE']],
  [/\/plan\/[^/]+\/day-comments$/, [{ date: '2026-10-04', comment: 'Vereinsfest – Flugbetrieb erst ab 14 Uhr' }]]
]

/** A neutral picture instead of the logo of the club. */
const LOGO = '<svg xmlns="http://www.w3.org/2000/svg" width="96" height="96"/>'

export async function installSampleData(page: Page, language: HelpLanguage): Promise<MockApi> {
  const api = new MockApi()
  fill(api.state)
  api.state = translate(api.state, language)
  await api.install(page)
  const headers = { 'access-control-allow-origin': '*', 'access-control-allow-headers': '*', 'access-control-allow-methods': '*' }
  // the evaluations are made by the mock itself, also with German names
  const mock = api as unknown as { respond: (method: string, path: string, ...rest: unknown[]) => unknown }
  const respond = mock.respond.bind(api)
  mock.respond = (method, path, ...rest) => {
    const answer = respond(method, path, ...rest)
    if (path === '/maintenance/defects') {
      const aircraftId = (rest[0] as URLSearchParams).get('aircraftId')
      return aircraftId ? (answer as { aircraftId: string }[]).filter(defect => defect.aircraftId === aircraftId) : answer
    }
    return path.startsWith('/statistics/') ? translate(answer, language) : answer
  }
  for (const [path, answer] of answers()) {
    await page.route(url => url.href.includes('/api/v1/') && path.test(url.href), route => route.request().method() === 'OPTIONS'
      ? route.fulfill({ status: 204, headers })
      : route.fulfill({ headers, json: translate(answer, language) }))
  }
  await page.route(/\/api\/v1\/maintenance\/aircraft\/a1$/, route => route.fulfill({ headers, json: api.state.aircraft[0] }))
  await page.route(/\/logo[^/]*\.png$/, route => route.fulfill({ contentType: 'image/svg+xml', body: LOGO }))
  return api
}
