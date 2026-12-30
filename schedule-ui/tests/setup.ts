import { vi } from 'vitest';
import { mockNuxtImport } from '@nuxt/test-utils/runtime';

mockNuxtImport('useI18n', () => () => useNuxtApp().$i18n);

// Workshop periods relative to today, so "current" and "past" stay stable whenever the tests run.
const dayFromToday = (offset: number) => {
    const date = new Date()
    date.setDate(date.getDate() + offset)
    return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`
}
const workshopSlots = () => [
    { id: 's0', aircraftId: 'a1', startDate: dayFromToday(-90), endDate: dayFromToday(-80), note: 'Jahresnachprüfung', taskCount: 2, doneCount: 2, signedCount: 2, stepCount: 5, stepDoneCount: 5 },
    { id: 's1', aircraftId: 'a1', startDate: dayFromToday(-3), endDate: dayFromToday(10), note: null, taskCount: 4, doneCount: 1, signedCount: 1, stepCount: 8, stepDoneCount: 3 },
    { id: 's2', aircraftId: 'a2', startDate: dayFromToday(5), endDate: dayFromToday(30), note: 'Lackierung', taskCount: 0, doneCount: 0, signedCount: 0, stepCount: 0, stepDoneCount: 0 }
]

// Defect book: an open defect assigned to the signed in user, one in progress on the winch, one waiting for sign-off and a signed off one.
// the schema of D-1234 (a two seater glider), on which its defects are marked
const schemaA1 = () => ({ engine: 'NONE', tail: 'T', wingPosition: 'MID', wingSpan: 'LONG', seats: 'TANDEM', landingGear: 'CENTRAL_NOSE', winglets: false, flaps: false, airbrakes: true, wingStruts: false })
const defects = () => {
    const base = { description: null, priority: 'NORMAL', aircraftCategory: 'AIRCRAFT', location: null, locatable: true, reportedBy: { id: 'u1', name: 'Albers, Anna' }, reportedAt: '2026-11-10T10:00:00Z', doneBy: null, doneAt: null, signedBy: null, signedAt: null, assignees: [], assignedToMe: false, commentCount: 0, task: null, editable: false, deletable: false }
    return [
        { ...base, id: 'd1', aircraftId: 'a1', aircraftLabel: 'D-1234 · ASK 21', title: 'Riss in der Haube', priority: 'HIGH', status: 'OPEN', assignees: [{ id: '1', name: 'testuser' }], assignedToMe: true, commentCount: 1, editable: true,
          location: { view: 'TOP', zone: 'WING_LEFT', u: 0.8, v: 0.1 } },
        { ...base, id: 'd2', aircraftId: 'w1', aircraftLabel: 'Winde 1 · Winde', aircraftCategory: 'OTHER', title: 'Seil ausgefranst', priority: 'LOW', status: 'IN_PROGRESS', assignees: [{ id: 'u3', name: 'Becker, Ben' }] },
        { ...base, id: 'd3', aircraftId: 'a1', aircraftLabel: 'D-1234 · ASK 21', title: 'Reifen platt', status: 'DONE', doneBy: { id: 'u3', name: 'Becker, Ben' }, doneAt: '2026-11-12T10:00:00Z' },
        { ...base, id: 'd4', aircraftId: 'a2', aircraftLabel: 'D-5678 · LS 8', title: 'Kratzer', priority: 'LOW', classification: { id: 'dc1', name: 'Lackschäden' }, status: 'REJECTED', doneBy: { id: 'u3', name: 'Becker, Ben' }, doneAt: '2026-11-12T10:00:00Z', signedBy: { id: 'u2', name: 'testadmin' }, signedAt: '2026-11-13T10:00:00Z' }
    ]
}
// a photo of the first defect, uploaded by the member
const defectPhoto = () => ({ id: 'dp1', filename: 'haube.jpg', contentType: 'image/jpeg', size: 4, uploadedBy: { id: '1', name: 'testuser' }, uploadedAt: '2026-11-20T10:30:00Z', deletable: true })
const defectEvents = (defect: { id: string, reportedBy: unknown, reportedAt: string }) => [
    { id: `${defect.id}-e1`, action: 'REPORTED', content: null, actor: defect.reportedBy, subject: null, createdAt: defect.reportedAt, deletable: false },
    ...(defect.id === 'd1' ? [
        { id: 'd1-e2', action: 'ASSIGNED', content: null, actor: { id: 'u2', name: 'testadmin' }, subject: { id: '1', name: 'testuser' }, createdAt: '2026-11-10T11:00:00Z', deletable: false },
        { id: 'd1-e3', action: 'COMMENTED', content: 'Bitte vor dem Wochenende anschauen', actor: { id: 'u2', name: 'testadmin' }, subject: null, createdAt: '2026-11-10T12:00:00Z', deletable: false }
    ] : [])
]

// Operations checklists: D-1234 has both checklists, the start of today is in progress; D-5678 has none.
/** The operations settings: two directions, a sector, an emergency number, a document and two ropes in two positions. */
const operationsSettings = () => ({
    ropePositionsFollowDirection: true,
    directions: [
        { id: 'dir-25', name: '25', ropes: [{ ropeId: 'r1', positionId: 'pos-l' }, { ropeId: 'r2', positionId: 'pos-r' }] },
        { id: 'dir-07', name: '07', ropes: [{ ropeId: 'r2', positionId: 'pos-l' }, { ropeId: 'r1', positionId: 'pos-r' }] }
    ],
    sectors: [{ id: 'sec-n', name: 'Sektor Nord', description: 'bis FL 75' }],
    contacts: [{ id: 'con-1', kind: 'EMERGENCY', name: 'Rettungsdienst', phone: '112', note: null }],
    documents: [{ id: 'doc-1', title: 'Betriebshandbuch', fileName: 'handbuch.pdf', contentType: 'application/pdf', sizeBytes: 2048,
        uploadedBy: { id: 'u1', name: 'Albers, Anna' }, uploadedAt: '2026-11-20T09:00:00Z' }],
    ropePositions: [{ id: 'pos-l', name: 'links' }, { id: 'pos-r', name: 'rechts' }],
    ropes: [{ id: 'r1', name: 'Stoffseil', positionId: 'pos-l' }, { id: 'r2', name: 'Stahlseil', positionId: 'pos-r' }]
})

// The flight operations of today: running with a release; globalThis.__flightOps replaces the day (operable/isDirector
// e.g.), globalThis.__flightOpsStatus is the status of a refused change.
const flightOpsDay = (overrides: Record<string, unknown> = {}) => ({
    date: dayFromToday(0), today: true, exists: true, running: true,
    director: { id: 'u1', name: 'Albers, Anna' }, direction: '25', directionId: 'dir-25',
    openReleases: [{ grantId: 'fe3', sectorId: 'sec-n', sector: 'Sektor Nord', lower: null, upper: { value: 75, unit: 'FL' }, contact: 'Langen Radar', since: '2026-11-27T09:10:00Z' }],
    events: [
        { id: 'fe0', seq: 0, type: 'STARTED', occurredAt: '2026-11-27T09:00:00Z', recordedAt: '2026-11-27T09:00:00Z', recordedBy: 'Albers, Anna', director: null, direction: null, sector: null,
          lower: null, upper: null, contact: null, refersToId: null, voided: false, automatic: false, comment: null, correctedById: null },
        { id: 'fe1', seq: 1, type: 'DIRECTOR_TAKEN_OVER', occurredAt: '2026-11-27T09:00:00Z', recordedAt: '2026-11-27T09:00:00Z', recordedBy: 'Albers, Anna', director: 'Albers, Anna', direction: null, sector: null,
          lower: null, upper: null, contact: null, refersToId: null, voided: false, automatic: false, comment: null, correctedById: null },
        { id: 'fe2', seq: 2, type: 'DIRECTION_SET', occurredAt: '2026-11-27T09:00:00Z', recordedAt: '2026-11-27T09:00:00Z', recordedBy: 'Albers, Anna', director: null, direction: '25', sector: null,
          lower: null, upper: null, contact: null, refersToId: null, voided: false, automatic: false, comment: null, correctedById: null },
        { id: 'fe3', seq: 3, type: 'SECTOR_GRANTED', occurredAt: '2026-11-27T09:10:00Z', recordedAt: '2026-11-27T09:11:00Z', recordedBy: 'Albers, Anna', director: null, direction: null, sector: 'Sektor Nord',
          lower: null, upper: { value: 75, unit: 'FL' }, contact: 'Langen Radar', refersToId: null, voided: false, automatic: false, comment: null, correctedById: null }
    ],
    ropes: [{ ropeId: 'r1', name: 'Stoffseil', position: 'links' }, { ropeId: 'r2', name: 'Stahlseil', position: 'rechts' }],
    operable: true, isDirector: true, correctable: true,
    directions: [{ id: 'dir-25', name: '25' }, { id: 'dir-07', name: '07' }],
    sectors: [{ id: 'sec-n', name: 'Sektor Nord' }, { id: 'sec-s', name: 'Sektor Süd' }],
    contacts: operationsSettings().contacts,
    documents: operationsSettings().documents,
    winchDirection: null,
    instructor: { id: 'u-fi1', name: 'Lehrer, Fritz' }, secondInstructor: null,
    instructors: [{ id: 'u-fi1', name: 'Lehrer, Fritz' }, { id: 'u-fi2', name: 'Otto, Olga' }],
    ...overrides,
    ...((globalThis as any).__flightOps ?? {})
})

const checklistDetail = (overrides: Record<string, unknown> = {}, items?: unknown[]) => {
    const baseItems = [
        { id: 'ci1', position: 0, text: 'Haube reinigen', result: 'OK', comment: null, checkedBy: { id: 'u1', name: 'Albers, Anna' }, checkedAt: '2026-11-27T08:00:00Z', defect: null },
        { id: 'ci2', position: 1, text: 'Reifendruck prüfen', result: null, comment: null, checkedBy: null, checkedAt: null, defect: null }
    ]
    const list = (items ?? baseItems) as { result: string | null }[]
    return {
        checklist: {
            id: 'c1', aircraftId: 'a1', registration: 'D-1234', aircraftType: 'ASK 21', kind: 'START', date: dayFromToday(0), status: 'IN_PROGRESS', approvalRequired: true,
            createdBy: { id: 'u1', name: 'Albers, Anna' }, createdAt: '2026-11-27T07:55:00Z', submittedBy: null, submittedAt: null, instructor: null, approvedBy: null, approvedAt: null,
            itemCount: list.length, checkedCount: list.filter(item => item.result).length, notOkCount: list.filter(item => item.result === 'NOT_OK').length,
            ...overrides
        },
        items: list,
        editable: true,
        submittable: list.every(item => item.result),
        approvable: false,
        reopenable: false,
        dayInstructor: null,
        instructors: []
    }
}
const checklistTemplate = (aircraftId: string, kind: string, items: string[], approvalRequired = true) => ({ id: `tpl-${aircraftId}-${kind}`, aircraftId, kind, items, approvalRequired, updatedAt: '2026-11-01T10:00:00Z' })
const withOperationsCopy = (overview: { today: string, aircraft: any[] }) => {
    const copy = (globalThis as any).__operationsCopy
    if (copy) {
        overview.aircraft = overview.aircraft.map(aircraft => aircraft.aircraftId !== copy.aircraftId ? aircraft
            : { ...aircraft, [copy.kind === 'START' ? 'startTemplate' : 'endTemplate']: copy })
    }
    return overview
}
// A task of the board a1/s1 as the detail dialog loads it: k1 open with two steps, one ticked; k2 done and signed off.
const taskDetail = (id: string) => ({
    id, aircraftId: 'a1', aircraftLabel: 'ASK 21 · D-1234', aircraftType: 'ASK 21', aircraftCategory: 'AIRCRAFT', workshopId: 's1',
    title: id === 'k2' ? 'Haube polieren' : 'Reifen prüfen', description: 'Luftdruck laut Handbuch', templateDocuments: id === 'k1' ? [{ title: 'Handbuch', url: 'https://www.example.com/handbuch.pdf' }] : [],
    documents: id === 'k1' ? [{ title: null, url: 'https://www.example.com/eigenes.pdf' }] : [], level: 'EXPERIENCED',
    status: id === 'k2' ? 'DONE' : 'IN_PROGRESS', durationMinutes: 30, deadline: null, fromTemplate: false, defect: null,
    doneBy: id === 'k2' ? { id: '1', name: 'testuser' } : null, doneAt: id === 'k2' ? '2026-11-10T09:00:00Z' : null,
    signedBy: id === 'k2' ? { id: 'u2', name: 'testadmin' } : null, signedAt: id === 'k2' ? '2026-11-10T10:00:00Z' : null,
    checklist: [
        { id: `${id}-c1`, text: 'Vorne', done: true, doneBy: { id: '1', name: 'testuser' }, doneAt: '2026-11-09T09:00:00Z' },
        { id: `${id}-c2`, text: 'Hinten', done: id === 'k2', doneBy: null, doneAt: null }
    ],
    // globalThis.__prerequisites: what the tasks wait for
    notes: [], materials: [], prerequisites: (globalThis as any).__prerequisites ?? [],
    history: [{ id: 'th1', action: 'CREATED', actor: { id: 'u2', name: 'testadmin' }, createdAt: '2026-11-01T10:00:00Z' }]
})
// A checklist copied in a test (globalThis.__operationsCopy, set by the duplicate endpoint) shows up in the overview.
const operationsOverview = () => withOperationsCopy({
    today: dayFromToday(0),
    aircraft: [
        // with a photo and a link to the flight manual
        { aircraftId: 'a1', registration: 'D-1234', aircraftType: 'ASK 21', category: 'AIRCRAFT', startTemplate: checklistTemplate('a1', 'START', ['Haube reinigen', 'Reifendruck prüfen']),
          endTemplate: checklistTemplate('a1', 'END', ['Abdeckung drauf']), todayStart: checklistDetail().checklist, todayEnd: null,
          photoId: 'ph-a1', manual: { fileName: null, sizeBytes: null, url: 'https://example.com/ask21.pdf' } },
        { aircraftId: 'a2', registration: 'D-5678', aircraftType: 'LS 8', category: 'AIRCRAFT', startTemplate: null, endTemplate: null, todayStart: null, todayEnd: null,
          photoId: null, manual: null },
        // the winch of the winch book: only a start of operations checklist, not started today; its operating instructions uploaded
        { aircraftId: 'w1', registration: 'Winde 1', aircraftType: 'Winde', category: 'OTHER', startTemplate: checklistTemplate('w1', 'START', ['Seile prüfen']),
          endTemplate: null, todayStart: null, todayEnd: null, photoId: null, manual: { fileName: 'winde.pdf', sizeBytes: 2048, url: null } }
    ]
})
// Winch book: two ropes; today Seil 1 has a rope break of the signed in user, a photo and 14 launches (total 1514),
// Seil 2 nothing counted yet (total 230); earlier days are read only.
// "Seilriss" asks whether it was fixed (required) and optionally the new length; "Schlaufe" asks nothing.
const winchQuestions = () => [
    { id: 'q1', question: 'Wurde der Seilriss behoben?', answerType: 'YES_NO', options: [], required: true },
    { id: 'q2', question: 'Wo?', answerType: 'CHOICE', options: ['Seilende', 'Mitte'], required: false },
    { id: 'q3', question: 'Neue Seillänge (m)', answerType: 'NUMBER', options: [], required: false }
]
const winchTypes = () => [{ id: 'wt1', name: 'Seilriss', active: true }, { id: 'wt2', name: 'Schlaufe', active: true }]
// a rope break may only be fixed with Mehrzweckfett, a loop with every item
const winchIncidentTypes = () => [{ id: 'wt1', name: 'Seilriss', questions: winchQuestions(), materialItemIds: ['i2'] },
    { id: 'wt2', name: 'Schlaufe', questions: [], materialItemIds: [] }]
const winchRemark = (text: string | null, version: number | null = text ? 3 : null) =>
    ({ text, version, updatedBy: text ? { id: 'u1', name: 'Albers, Anna' } : null, updatedAt: text ? '2026-11-27T09:00:00Z' : null })
// Winch training: Tina instructs Sven today; Sven and Sara are students. A member who does not instruct sees the
// entries read only (__winchTraining = winchTraining({ addable: false, ... })).
const winchTraining = (overrides: Record<string, unknown> = {}) => ({
    trainings: [{ id: 'wtr1', instructor: { id: 'p-tina', name: 'Test, Tina' }, student: { id: 'p-sven', name: 'Schüler, Sven' }, launches: 4, editable: true }],
    addable: true,
    instructors: [{ id: 'p-tina', name: 'Test, Tina' }],
    students: [{ id: 'p-sara', name: 'Anfang, Sara' }, { id: 'p-sven', name: 'Schüler, Sven' }],
    ...overrides
})
const winchTrainingOverview = () => ({
    students: [
        { member: { id: 'p-sara', name: 'Anfang, Sara' }, launches: 0, days: 0, lastDate: null, since: '2026-11-01T10:00:00Z', entries: [],
            recordedLaunches: 0, recordedDays: 0, totalsSetAt: null, totalsSetBy: null },
        // Sven was taken over from the earlier system with 30 launches on 8 days, the winch book holds 9 on 2 more
        { member: { id: 'p-sven', name: 'Schüler, Sven' }, launches: 39, days: 10, lastDate: '2026-11-27', since: '2026-10-01T10:00:00Z', entries: [
            { id: 'wtr1', date: '2026-11-27', instructorName: 'Test, Tina', launches: 4 },
            { id: 'wtr0', date: '2026-11-20', instructorName: 'Instruktor, Ivo', launches: 5 }
        ], recordedLaunches: 9, recordedDays: 2, totalsSetAt: '2026-10-01T10:30:00Z', totalsSetBy: { id: 'u-ops', name: 'Betrieb, Bea' } }
    ],
    instructors: [
        { member: { id: 'p-ivo', name: 'Instruktor, Ivo' }, winchDriver: false, launches: 5, days: 1, since: '2026-10-01T10:00:00Z' },
        { member: { id: 'p-tina', name: 'Test, Tina' }, winchDriver: true, launches: 4, days: 1, since: '2026-10-01T10:00:00Z' }
    ],
    members: [
        { id: 'p-sara', name: 'Anfang, Sara', winchDriver: false, instructor: false, student: true },
        { id: 'p-ivo', name: 'Instruktor, Ivo', winchDriver: false, instructor: true, student: false },
        { id: 'p-otto', name: 'Other, Otto', winchDriver: false, instructor: false, student: false },
        { id: 'p-sven', name: 'Schüler, Sven', winchDriver: false, instructor: false, student: true },
        { id: 'p-tina', name: 'Test, Tina', winchDriver: true, instructor: true, student: false },
        { id: 'p-wim', name: 'Winde, Wim', winchDriver: true, instructor: false, student: false }
    ],
    // the service of the winch drivers unless a test sets globalThis.__winchNoService
    winchDriverService: (globalThis as any).__winchNoService ? null : { id: 's-winch', name: 'Windenfahrer' }
})
const WINCH_DIRECTIONS = [{ id: 'dir-25', name: '25' }, { id: 'dir-07', name: '07' }]
const winchDirection = (id: string | null) => ({
    id, name: WINCH_DIRECTIONS.find(direction => direction.id === id)?.name ?? null,
    setBy: id ? { id: '1', name: 'testuser' } : null, setAt: id ? '2026-11-27T09:30:00Z' : null, flightDirector: '25', options: WINCH_DIRECTIONS
})
const winchDay = (overrides: Record<string, unknown> = {}) => ({
    date: dayFromToday(0), today: true, exists: true,
    remark: winchRemark('Winde läuft rund'),
    drivers: [{ id: 'u1', name: 'Albers, Anna' }, { id: '1', name: 'testuser' }],
    ropes: [
        { rope: { id: 'r1', name: 'Seil 1', active: true }, remark: winchRemark(null),
          incidents: [{ id: 'wi1', type: winchTypes()[0], driver: { id: '1', name: 'testuser' }, createdAt: '2026-11-27T10:15:00Z', comment: 'am Startplatz',
            answers: [{ question: 'Wurde der Seilriss behoben?', answerType: 'YES_NO', answer: 'YES' }],
            materials: [{ id: 'wm1', itemId: 'i1', name: 'Politur', unit: 'Dosen', quantity: 1, incompatible: false }], deletable: true }],
          photos: [{ id: 'wp1', filename: 'seil.jpg', contentType: 'image/jpeg', size: 1234, uploadedBy: { id: 'u1', name: 'Albers, Anna' }, uploadedAt: '2026-11-27T10:20:00Z', deletable: false }],
          launches: 14, launchTotal: 1514, launchesUpdatedBy: { id: 'u1', name: 'Albers, Anna' }, launchesUpdatedAt: '2026-11-27T11:30:00Z', retiredOn: null },
        { rope: { id: 'r2', name: 'Seil 2', active: true }, remark: winchRemark('Kausch aufgeraut', 1), incidents: [], photos: [],
          launches: 0, launchTotal: 230, launchesUpdatedBy: null, launchesUpdatedAt: null, retiredOn: null }
    ],
    incidentTypes: winchIncidentTypes(),
    editable: true,
    remarksEditable: true,
    winch: (globalThis as any).__winchUnlinked ? null : { id: 'w1', label: 'Winde 1 · Winde' },
    logbookEntryId: (globalThis as any).__winchUnlinked ? null : 'lb-winch',
    training: (globalThis as any).__winchTraining ?? winchTraining(),
    // the flight director set 25 unless a test sets globalThis.__winchDirection
    direction: (globalThis as any).__winchDirection ?? winchDirection(null),
    ...overrides
})
// the logbook texts of the migration, with their placeholders as the backend lists them
const winchLogbookTexts = () => [
    { key: 'SUMMARY', template: 'Windenbetrieb[: {parts}]', required: ['parts'], optional: [], numbers: [] },
    { key: 'SUMMARY_LAUNCHES', template: '{launches} {launches|Start|Starts}', required: ['launches'], optional: [], numbers: ['launches'] },
    { key: 'SUMMARY_INCIDENTS', template: '{incidents} {incidents|Vorfall|Vorfälle}[ ({types})]', required: ['incidents'], optional: ['types'], numbers: ['incidents'] },
    { key: 'DAY_REMARK', template: 'Bemerkung des Tages: {remark}', required: ['remark'], optional: [], numbers: [] },
    { key: 'ROPE', template: '{rope}[ – {launches} {launches|Start|Starts}]', required: ['rope'], optional: ['launches'], numbers: ['launches'] },
    { key: 'INCIDENT', template: '• {time} {type}[ ({driver})][: {comment}]', required: ['type'], optional: ['time', 'driver', 'comment'], numbers: [] },
    { key: 'ANSWER', template: '  {question} {answer}', required: ['question', 'answer'], optional: [], numbers: [] },
    { key: 'ANSWER_YES', template: 'Ja', required: [], optional: [], numbers: [] },
    { key: 'ANSWER_NO', template: 'Nein', required: [], optional: [], numbers: [] },
    { key: 'INCIDENT_MATERIAL', template: '  Material: {material}', required: ['material'], optional: [], numbers: [] },
    { key: 'INCOMPATIBLE_MATERIAL', template: '  ⚠ ACHTUNG – nicht zueinander passendes Material verwendet: {material}', required: ['material'], optional: [], numbers: [] },
    { key: 'ROPE_REMARK', template: '• Bemerkung: {remark}', required: ['remark'], optional: [], numbers: [] },
    { key: 'PHOTOS', template: '• {photos} {photos|Foto|Fotos} im Windenbuch', required: ['photos'], optional: [], numbers: ['photos'] },
    { key: 'TRAINING_HEADER', template: 'Ausbildung', required: [], optional: [], numbers: [] },
    { key: 'TRAINING', template: '• {student} – {launches} {launches|Schlepp|Schlepps}[ (Ausbilder: {instructor})]', required: ['student', 'launches'],
      optional: ['instructor'], numbers: ['launches'] },
    { key: 'ROPE_RETIRED', template: '{rope} ausgebucht[ nach {launches} {launches|Start|Starts}]', required: ['rope'], optional: ['launches'], numbers: ['launches'] },
    { key: 'ROPE_RETIRED_USE', template: 'Im Einsatz[ vom {from}] bis {to}[, an {days} {days|Tag|Tagen}][, {launches} {launches|Start|Starts}]', required: ['to'],
      optional: ['from', 'days', 'launches'], numbers: ['days', 'launches'] },
    { key: 'ROPE_RETIRED_INCIDENTS', template: '{incidents} {incidents|Vorfall|Vorfälle}[: {types}]', required: ['incidents'], optional: ['types'], numbers: ['incidents'] },
    { key: 'ROPE_RETIRED_COMMENT', template: 'Grund: {comment}', required: ['comment'], optional: [], numbers: [] }
]
const winchSettings = () => ({
    ropes: [
        { id: 'r1', name: 'Seil 1', position: 0, active: true, used: true, launchTotal: 1514 },
        { id: 'r2', name: 'Seil 2', position: 1, active: true, used: false, launchTotal: 230, ropePosition: 'left' },
        { id: 'r0', name: 'Altes Seil', position: 2, active: false, used: true, launchTotal: 4210 }
    ],
    incidentTypes: [
        { id: 'wt1', name: 'Seilriss', position: 0, active: true, used: true, launchTotal: null, questions: winchQuestions(), materials: [{ id: 'i2', name: 'Mehrzweckfett' }] },
        { id: 'wt2', name: 'Schlaufe', position: 1, active: true, used: false, launchTotal: null, questions: [], materials: [] }
    ],
    // linked to "Winde 1" of the defect book unless a test sets globalThis.__winchUnlinked
    defectAircraft: (globalThis as any).__winchUnlinked ? null : { id: 'w1', label: 'Winde 1 · Winde' },
    winchDriverService: { id: 's-winch', name: 'Windenfahrer' },
    services: [{ id: 's-fl', name: 'Flugleiter' }, { id: 's-winch', name: 'Windenfahrer' }],
    logbookTexts: winchLogbookTexts()
})
// Logbook: a repair of the ASK 21 by the signed in user (with material, a defect and a photo), a maintenance of the winch
// by somebody else and an old entry whose material was deleted from the inventory.
const logbookEntries = () => {
    const base = { version: 0, details: null, materials: [], defects: [], photos: [], createdAt: '2026-11-20T10:00:00Z', updatedBy: null, updatedAt: null, editable: false, deletable: false,
        incompatibleMaterial: false, change: null }
    // a record of a deleted checklist, only while a test sets globalThis.__logbookChange
    const change = (globalThis as any).__logbookChange
        ? [{ ...base, id: 'lb-change', aircraftId: 'a1', aircraftLabel: 'D-1234 · ASK 21', date: '2026-11-21', kind: 'CHANGE', summary: 'START',
            performers: [{ id: '1', name: 'testuser' }], createdBy: { id: '1', name: 'testuser' },
            change: { action: 'CHECKLIST_DELETED', lines: [{ field: 'item', before: 'Haube prüfen', after: null }] } }]
        : []
    return [...change,
        { ...base, id: 'lb1', aircraftId: 'a1', aircraftLabel: 'D-1234 · ASK 21', date: '2026-11-20', kind: 'REPAIR', summary: 'Haube geklebt', details: 'Mit Acrifix, 24 h aushärten lassen',
          performers: [{ id: '1', name: 'testuser' }], createdBy: { id: '1', name: 'testuser' }, version: 2,
          materials: [{ id: 'm1', itemId: 'i1', name: 'Politur', unit: 'Dosen', counting: 'COUNT', quantity: 1 }],
          defects: [{ id: 'd1', title: 'Riss in der Haube', status: 'OPEN', signed: false }],
          photos: [{ id: 'lp1', filename: 'haube.jpg', contentType: 'image/jpeg', size: 10, uploadedBy: { id: '1', name: 'testuser' }, uploadedAt: '2026-11-20T10:05:00Z', deletable: true }],
          editable: true, deletable: true },
        { ...base, id: 'lb2', aircraftId: 'w1', aircraftLabel: 'Winde 1 · Winde', date: '2026-11-15', kind: 'MAINTENANCE', summary: 'Seil gewechselt',
          performers: [{ id: 'u3', name: 'Becker, Ben' }], createdBy: { id: 'u3', name: 'Becker, Ben' },
          materials: [{ id: 'm2', itemId: 'i2', name: 'Mehrzweckfett', unit: null, counting: 'LEVEL', quantity: null }] },
        { ...base, id: 'lb3', aircraftId: 'a1', aircraftLabel: 'D-1234 · ASK 21', date: '2026-10-01', kind: 'MAINTENANCE', summary: 'Jahresnachprüfung',
          performers: [{ id: 'u1', name: 'Albers, Anna' }], createdBy: { id: 'u1', name: 'Albers, Anna' },
          materials: [{ id: 'm3', itemId: null, name: 'Altes Öl', unit: 'l', counting: null, quantity: 2 }] },
        // a day of the winch book, written by the winch book
        { ...base, id: 'lb-winch', aircraftId: 'w1', aircraftLabel: 'Winde 1 · Winde', date: '2026-09-15', kind: 'WINCH_BOOK',
          summary: 'Windenbetrieb: 14 Starts, 1 Vorfall (Seilriss)', details: 'Seil 1 – 14 Starts\n• 11:15 Seilriss (testuser)',
          performers: [{ id: 'u1', name: 'Albers, Anna' }, { id: '1', name: 'testuser' }], createdBy: { id: '1', name: 'testuser' }, winchBook: true,
          incompatibleMaterial: true }
    ].map(entry => ({ winchBook: false, ...entry }))
}
const logbookFromBody = (body: any, id: string) => ({
    ...logbookEntries()[0]!, id, aircraftId: body.aircraftId, date: body.date, kind: body.kind, summary: body.summary, details: body.details,
    performers: body.performerIds.map((performer: string) => ({ id: performer, name: performer === '1' ? 'testuser' : performer })),
    materials: body.materials.map((line: any, index: number) => ({ id: line.id ?? `new-${index}`, itemId: line.itemId, name: line.itemId ?? line.id, unit: null, counting: line.quantity ? 'COUNT' : 'LEVEL', quantity: line.quantity })),
    defects: body.defectIds.map((defect: string) => ({ id: defect, title: defect, status: body.markDefectsDone ? 'DONE' : 'OPEN', signed: false })),
    photos: []
})
// Trophies: four achievements, two of them unlocked (one granted by an administrator); the toast finds the ones in
// globalThis.__unseenAchievements (none unless a test sets them).
const achievementItems = () => [
    { position: 0, key: 'FIRST_FLIGHT', category: 'GENERAL', unlocked: true, unlockedAt: '2026-11-20T10:00:00Z', icon: 'i-lucide-plane',
      name: 'First flight', description: 'Signed in for the first time', percent: 80, rarity: 'COMMON', points: 10 },
    { position: 1, key: null, category: 'GENERAL', unlocked: false, unlockedAt: null, icon: null, name: null, description: null, percent: 2.5, rarity: 'ULTRA_RARE', points: 100 },
    { position: 2, key: 'DEFECT_HUNTER', category: 'MAINTENANCE', unlocked: true, unlockedAt: '2026-11-25T10:00:00Z', icon: 'i-lucide-search',
      name: 'Defect hunter', description: 'Reported ten defects', percent: 12.5, rarity: 'RARE', points: 50 },
    { position: 3, key: null, category: 'OPERATIONS', unlocked: false, unlockedAt: null, icon: null, name: null, description: null, percent: 30, rarity: 'UNCOMMON', points: 20 }
]
const achievementOverview = () => ({ userCount: 40, total: 4, unlocked: 2, points: 60, items: achievementItems() })
const achievementLeaderboard = () => ({
    userCount: 4,
    ownRank: 2,
    rows: [
        { rank: 1, points: 160, achievements: 3, me: false },
        { rank: 2, points: 60, achievements: 2, me: true },
        { rank: 2, points: 60, achievements: 2, me: false },
        { rank: 4, points: 0, achievements: 0, me: false }
    ]
})
const adminAchievements = () => achievementItems().map((item, index) => ({
    key: item.key ?? `SECRET_${index}`, category: item.category, icon: item.icon ?? 'i-lucide-star',
    name: item.name ?? `Secret ${index}`, description: item.description ?? 'Condition',
    percent: item.percent, rarity: item.rarity, unlocked: item.unlocked, unlockedAt: item.unlockedAt,
    grantedBy: item.key === 'DEFECT_HUNTER' ? { id: 'u2', name: 'testadmin' } : null
}))
const recordedCalls = (): { url: string, options: any }[] => ((globalThis as any).__apiCalls ??= [])
const notifications = () => ({
    unreadCount: 1,
    items: [
        { id: 'n1', type: 'DEFECT_ASSIGNED', createdAt: '2026-11-10T11:00:00Z', read: false, actor: { id: 'u2', name: 'testadmin' }, defect: { id: 'd1', title: 'Riss in der Haube', aircraftId: 'a1', aircraftLabel: 'D-1234', status: 'OPEN' } },
        { id: 'n0', type: 'DEFECT_ASSIGNED', createdAt: '2026-11-01T11:00:00Z', read: true, actor: null, defect: { id: 'd2', title: 'Seil ausgefranst', aircraftId: 'w1', aircraftLabel: 'Winde 1', status: 'IN_PROGRESS' } },
        { id: 'n2', type: 'CHECKLIST_SUBMITTED', createdAt: '2026-10-30T11:00:00Z', read: true, actor: { id: 'u1', name: 'Albers, Anna' }, defect: null, checklist: { id: 'c1', aircraftId: 'a1', registration: 'D-1234', kind: 'START', date: '2026-10-30', status: 'SUBMITTED' } },
        { id: 'n3', type: 'REQUEST_CREATED', createdAt: '2026-10-29T11:00:00Z', read: true, actor: { id: 'u1', name: 'Albers, Anna' }, defect: null, checklist: null,
          request: { id: 'rq2', headline: 'Dunkles Design', type: 'FEATURE', status: 'OPEN' } },
        { id: 'n4', type: 'REQUEST_STATUS_CHANGED', createdAt: '2026-10-28T11:00:00Z', read: true, actor: { id: 'u2', name: 'testadmin' }, defect: null, checklist: null,
          request: { id: 'rq1', headline: 'Login hängt', type: 'BUG', status: 'CLOSED' } }
    ]
})


// Statistics page: one small data set per area, enough to check tables, tiles and chart series.
const statisticsMonths = (keys: string[], values: Record<string, Record<string, number>> = {}) => ['2026-01', '2026-02', '2026-03']
    .map(month => ({ month, counts: Object.fromEntries(keys.map(key => [key, values[month]?.[key] ?? 0])) }))
const statistics = (area: string, params: URLSearchParams) => {
    const period = { from: params.get('from'), to: params.get('to') }
    const tina = { id: 'u1', name: 'Test, Tina' }
    const ben = { id: 'u3', name: 'Becker, Ben' }
    switch (area) {
        case 'winch': return {
            ...period, days: 3, launches: 40,
            incidentTypes: [{ id: 'wt1', name: 'Seilriss', active: true }, { id: 'wt2', name: 'Schlaufe', active: true }],
            incidents: { wt1: 2, wt2: 1 },
            ropes: [
                { rope: { id: 'r1', name: 'Seil 1', active: true }, days: 3, launches: 30, incidents: { wt1: 2, wt2: 0 }, retiredOn: null },
                { rope: { id: 'r2', name: 'Seil 2', active: false }, days: 1, launches: 10, incidents: { wt1: 0, wt2: 1 }, retiredOn: null },
                { rope: { id: 'r0', name: 'Seil 1', active: false }, days: 1, launches: 0, incidents: { wt1: 0, wt2: 0 }, retiredOn: '2026-02-14' }
            ],
            // the first Seil 1, retired in February after 812 launches
            retiredRopes: [{ id: 'r0', name: 'Seil 1', usedFrom: '2025-04-05', usedTo: '2026-02-14', days: 61, launches: 812,
                incidents: [{ typeId: 'wt1', typeName: 'Seilriss', incidents: 6 }, { typeId: 'wt2', typeName: 'Schlaufe', incidents: 2 },
                    { typeId: null, typeName: 'Gelöschte Art', incidents: 1 }],
                comment: 'Verschlissen', retiredBy: tina, retiredAt: '2026-02-14T16:00:00Z' }],
            drivers: [{ driver: tina, days: 3, launches: 40, incidents: { wt1: 2, wt2: 0 } }, { driver: { id: 'u9', name: null }, days: 1, launches: 10, incidents: { wt1: 0, wt2: 1 } }],
            months: ['2026-01', '2026-02', '2026-03'].map((month, index) => ({ month, days: 1, launches: [10, 20, 10][index], incidents: { wt1: index === 0 ? 2 : 0, wt2: index === 2 ? 1 : 0 } }))
        }
        case 'checklists': return {
            ...period, total: 5, completed: 4, approved: 3, inProgress: 1, averageApprovalHours: 2.5,
            aircraft: [{ aircraftId: 'a1', label: 'D-1234 · ASK 21', startCompleted: 2, endCompleted: 2, total: 5, notOkItems: 1 }],
            people: [{ person: tina, started: 3, submitted: 2, checkedItems: 12, approved: 0 }],
            notOkItems: [{ aircraftId: 'a1', label: 'D-1234 · ASK 21', text: 'Reifendruck prüfen', count: 1 }],
            months: statisticsMonths(['START', 'END'], { '2026-01': { START: 2, END: 2 } })
        }
        case 'maintenance': return {
            ...period,
            totals: { visits: 2, workshopDays: 22, averagePlannedDays: 13.5, averageActualDays: 7, tasksDone: 3, averageTaskHours: 33.3, logbookRepairs: 1, logbookMaintenance: 1 },
            aircraft: [{ aircraftId: 'a1', label: 'D-1234 · ASK 21', visits: 1, workshopDays: 10, averagePlannedDays: 10, averageActualDays: 7, tasksDone: 2, averageTaskHours: 49, logbookRepairs: 0, logbookMaintenance: 1 }],
            visits: [
                { id: 's1', aircraftId: 'a1', label: 'D-1234 · ASK 21', startDate: '2026-03-01', endDate: '2026-03-10', plannedDays: 10, actualStart: '2026-03-02', actualEnd: '2026-03-08', actualDays: 7, taskCount: 2, doneCount: 2 },
                { id: 's2', aircraftId: 'a2', label: 'D-5678 · LS 8', startDate: '2026-12-20', endDate: '2027-01-05', plannedDays: 17, actualStart: '2026-12-21', actualEnd: null, actualDays: null, taskCount: 1, doneCount: 0 }
            ],
            taskPeople: [{ person: tina, count: 2 }], logbookPeople: [{ person: ben, count: 1 }],
            months: statisticsMonths(['TASKS_DONE', 'REPAIR', 'MAINTENANCE', 'WORKSHOP_DAYS'], { '2026-03': { TASKS_DONE: 2, WORKSHOP_DAYS: 10 } })
        }
        case 'defects': return {
            ...period, reported: 3, resolved: 2, rejected: 1, signed: 1, openNow: 2, averageResolutionHours: 60, averageSignOffHours: 72,
            reportedByPriority: { LOW: 1, NORMAL: 1, HIGH: 1 }, resolutionHoursByPriority: { LOW: null, NORMAL: 72, HIGH: 48 },
            aircraft: [{ aircraftId: 'a1', label: 'D-1234 · ASK 21', reported: 2, resolved: 1, openNow: 1, averageResolutionHours: 48 }],
            months: statisticsMonths(['REPORTED', 'RESOLVED'], { '2026-02': { REPORTED: 2, RESOLVED: 1 } }),
            openAges: { UNDER_7: 1, UNDER_30: 0, UNDER_90: 0, OVER_90: 1 },
            oldestOpen: [{ id: 'd1', aircraftId: 'a1', label: 'D-1234 · ASK 21', title: 'Riss in der Haube', priority: 'HIGH', status: 'OPEN', reportedAt: '2026-01-10T10:00:00Z', ageDays: 120 }],
            reporters: [{ person: tina, count: 2 }], resolvers: [{ person: ben, count: 2 }]
        }
        case 'inventory': return {
            ...period, items: 3, byStatus: { OK: 1, LOW: 1, EMPTY: 1 },
            shortages: [
                { id: 'i2', name: 'Schrauben', kind: 'SPARE_PART', category: 'AIRCRAFT', counting: 'COUNT', quantity: 0, minQuantity: null, unit: null, status: 'EMPTY' },
                { id: 'i1', name: 'Öl', kind: 'CONSUMABLE', counting: 'COUNT', quantity: 3, minQuantity: 5, unit: 'l', status: 'LOW' }
            ],
            consumption: [{ id: 'i1', name: 'Öl', unit: 'l', consumed: 12, consumedBooked: 1, restocked: 5 }],
            counters: [{ person: tina, count: 3 }],
            months: statisticsMonths(['COUNTED', 'CONSUMED'], { '2026-02': { COUNTED: 1, CONSUMED: 9 } })
        }
        case 'alarm': return {
            ...period, keyEvents: 3, keyEventsByStatus: { UNAUTHORIZED_KEY: 1, AUTHORIZED_KEY: 2, UNKNOWN_KEY: 0, NOT_IMPLEMENTED: 0 },
            armings: 4, disarmings: 5, alarms: 1, sabotages: 0, faults: 2, armedHours: 46,
            zoneAlarms: { zone1: 0, zone2: 0, zone3: 1, zone4: 0, zone5: 0, zone6: 0, zone7: 0, zone8: 0 },
            months: statisticsMonths(['ARMED', 'DISARMED', 'ALARM', 'KEY'], { '2026-01': { ARMED: 4, DISARMED: 5, ALARM: 1, KEY: 3 } }),
            activity: Array.from({ length: 7 }, (_, day) => Array.from({ length: 24 }, (_, hour) => day === 3 && hour === 8 ? 3 : 0)),
            keys: [{ key: 'XXXXXF1234', total: 2, byStatus: { UNAUTHORIZED_KEY: 0, AUTHORIZED_KEY: 2, UNKNOWN_KEY: 0, NOT_IMPLEMENTED: 0 }, lastUsed: '2026-01-03T08:01:00' }]
        }
        default: {
            const published = params.get('publishedOnly') !== 'false'
            const planId = params.get('planId')
            const planOptions = [
                { id: 'pl2', name: 'Entwurf', published: false, from: '2026-07-01', to: '2026-07-31' },
                { id: 'pl1', name: 'Saison 2026', published: true, from: '2026-03-01', to: '2026-10-31' }
            ]
            if (planId) {
                return {
                    from: '2026-03-01', to: '2026-10-31', publishedOnly: false, planId,
                    services: [{ id: 'sv1', name: 'Flugleiter', active: true }, { id: 'sv2', name: 'Windenfahrer', active: true }],
                    entries: 4, activeParticipants: 1, averagePerActiveParticipant: 4,
                    participants: [
                        { id: 'p1', name: 'Test, Tina', active: true, removed: false, total: 4, services: { sv1: 3, sv2: 1 }, first: '2026-05-03', last: '2026-06-04', availabilities: 2, deviation: 0 }
                    ],
                    plans: [{ id: planId, name: planId === 'pl1' ? 'Saison 2026' : 'Entwurf', published: planId === 'pl1', serviceDays: 4, required: 4, assigned: 4, missing: 0 }],
                    planOptions
                }
            }
            return {
                ...period, publishedOnly: published, planId: null,
                services: [{ id: 'sv1', name: 'Flugleiter', active: true }, { id: 'sv2', name: 'Windenfahrer', active: true }],
                entries: published ? 5 : 6, activeParticipants: 3, averagePerActiveParticipant: 1,
                participants: [
                    { id: 'p1', name: 'Test, Tina', active: true, removed: false, total: 2, services: { sv1: 2, sv2: 0 }, first: '2026-05-03', last: '2026-05-04', availabilities: 2, deviation: 1 },
                    { id: null, name: 'Muster, Max', active: false, removed: true, total: 1, services: { sv1: 0, sv2: 1 }, first: '2026-06-07', last: '2026-06-07', availabilities: 0, deviation: null },
                    { id: 'p4', name: 'Null, Nina', active: true, removed: false, total: 0, services: { sv1: 0, sv2: 0 }, first: null, last: null, availabilities: 0, deviation: -1 }
                ],
                plans: [{ id: 'pl1', name: 'Saison 2026', published: true, serviceDays: 5, required: 6, assigned: 5, missing: 1 }]
                    .concat(published ? [] : [{ id: 'pl2', name: 'Entwurf', published: false, serviceDays: 1, required: 1, assigned: 1, missing: 0 }]),
                planOptions
            }
        }
    }
}

// Chart.js needs a canvas, which happy-dom lacks: charts render their data as JSON instead.
vi.mock('vue-chartjs', async () => {
    const { defineComponent, h } = await import('vue')
    const stub = (type: string) => defineComponent({
        props: { data: { type: Object, required: true }, options: { type: Object, default: () => ({}) } },
        setup: props => () => h('div', { 'data-chart': type, 'data-chart-data': JSON.stringify(props.data) })
    })
    return { Bar: stub('bar'), Line: stub('line'), Doughnut: stub('doughnut') }
})

mockNuxtImport('useAPI', () => {
    return async (url: string, options: any) => {
        recordedCalls().push({ url, options })
        if (url === '/auth/signin' && options.body.username === 'unlinked@example.org') {
            // Vereinsflieger account without participant
            return { data: {}, error: { value: Object.assign(new Error('forbidden'), { statusCode: 403 }) } }
        } else if (url === '/auth/signin' && options.body.username === 'unconfigured@example.org') {
            // Vereinsflieger sign in without security question
            return { data: {}, error: { value: Object.assign(new Error('unavailable'), { statusCode: 503 }) } }
        } else if (url === '/auth/signin' && options.body.password === 'wrong') {
            return { data: {}, error: { value: Object.assign(new Error('unauthorized'), { statusCode: 401 }) } }
        } else if (url === '/public/tenants') {
            // a single club unless a test sets globalThis.__clubs (then also __ownClubs)
            return { data: { value: (globalThis as any).__clubs ?? [{ id: 't1', slug: 'club', name: 'Testclub', shortName: 'TC', vfLogin: (globalThis as any).__vfLogin === true }] }, error: {} }
        } else if (url === '/auth/tenants') {
            return { data: { value: (globalThis as any).__ownClubs ?? [{ id: 't1', slug: 'club', name: 'Testclub', shortName: 'TC', current: true, open: true }] }, error: {} }
        } else if (url.startsWith('/auth/switch-tenant/')) {
            return (globalThis as any).__switchFails
                ? { data: {}, error: { value: Object.assign(new Error('conflict'), { statusCode: 409 }) } }
                : { data: { value: { id: '1', username: 'testuser', roles: ['ROLE_USER'], permissions: [], token: 'switchedtoken', type: 'Bearer' } }, error: {} }
        } else if (url === '/tenant/current/export') {
            const status = (globalThis as any).__exportFails
            return status
                ? { data: {}, error: { value: Object.assign(new Error('refused'), { statusCode: status }) } }
                : { data: { value: new Blob(['zip'], { type: 'application/zip' }) }, error: {} }
        } else if (url.startsWith('/tenant/current/audit-log')) {
            // the single accesses only on request
            const entries = ((globalThis as any).__clubLog ?? []) as { action: string }[]
            const content = entries.filter(entry => url.includes('requests=true') || entry.action !== 'CLUB_REQUEST')
            return { data: { value: { content, totalElements: content.length } }, error: {} }
        } else if (url.startsWith('/tenant/current/')) {
            // like the backend: only pictures
            const picture = url.split('/').pop()!
            const file = options.body?.get('file') as File | undefined
            if (file && !file.type.startsWith('image/')) {
                return { data: {}, error: { value: Object.assign(new Error('refused'), { statusCode: 400 }) } }
            }
            const profile = (globalThis as any).__profile
            Object.assign(profile, { [picture]: options.method === 'PUT', brandingVersion: profile.brandingVersion + 1 })
            return { data: { value: { ...profile } }, error: {} }
        } else if (url === '/tenant/current' && (globalThis as any).__profile) {
            const profile = (globalThis as any).__profile
            if (options.body?.name === 'Other club') {
                return { data: {}, error: { value: Object.assign(new Error('taken'), { statusCode: 409 }) } }
            }
            return { data: { value: { ...Object.assign(profile, options.body) } }, error: {} }
        } else if (url === '/tenant/current') {
            return (globalThis as any).__modules
                ? { data: { value: { id: 't1', slug: 'club', name: 'Testclub', shortName: 'TC', primaryColor: null, logo: false, favicon: false, brandingVersion: 0, modules: (globalThis as any).__modules } }, error: {} }
                : { data: {}, error: { value: Object.assign(new Error('not found'), { statusCode: 404 }) } }
        } else if (url === '/auth/signin' && options.body.username === 'several@example.org' && !options.query?.tenant) {
            // an account of two clubs: nothing but the clubs to choose from
            return { data: { value: { tenants: [{ id: 't1', name: 'Alpha Club', shortName: 'A' }, { id: 't2', name: 'Beta Club', shortName: 'B' }] } }, error: {} }
        } else if (url === '/auth/signin') {
            return {
                data: {
                    value: {
                        id: '1',
                        username: options.body.username,
                        // administrators and members; everything a member may administer is a right. The platform
                        // role ROLE_SUPER_ADMIN comes on top and grants nothing in the club.
                        roles: options.body.username === 'testadmin' ? ['ROLE_ADMIN']
                            : options.body.username === 'testsuperadmin' ? ['ROLE_ADMIN', 'ROLE_SUPER_ADMIN']
                            : options.body.username === 'testplatformadmin' ? ['ROLE_USER', 'ROLE_SUPER_ADMIN']
                            // signed in without a club
                            : options.body.username === 'testplatformonly' ? ['ROLE_SUPER_ADMIN']
                            : ['ROLE_USER'],
                        permissions: options.body.username === 'testdelegate'
                            ? ['PERMISSION_SCHEDULE_MANAGE', 'PERMISSION_ALARM_MANAGE']
                            : options.body.username === 'testscheduleadmin'
                            ? ['PERMISSION_SCHEDULE_MANAGE']
                            : options.body.username === 'testalarmadmin'
                            ? ['PERMISSION_ALARM_MANAGE']
                            : options.body.username === 'testmaintenanceadmin' || options.body.username === 'testmaintenancedelegate'
                            ? ['PERMISSION_MAINTENANCE_MANAGE']
                            : options.body.username === 'testoperationsadmin'
                            ? ['PERMISSION_OPERATIONS_MANAGE']
                            : options.body.username === 'testmemberadmin'
                            ? ['PERMISSION_MEMBER_MANAGE']
                            : options.body.username === 'testeventadmin'
                            ? ['PERMISSION_EVENT_MANAGE']
                            : options.body.username === 'testflightprepadmin'
                            ? ['PERMISSION_FLIGHT_PREPARATION_MANAGE']
                            : [],
                        token: 'testtoken',
                        type: 'Bearer'
                    }
                },
                error: {}
            }
        } else if (url === '/auth/kiosk/signin') {
            // PIN 123456 signs in, 999999 stands for a locked account, everything else is wrong
            if (options.body.pin === '999999') {
                return { data: {}, error: { value: Object.assign(new Error('locked'), { statusCode: 429 }) } }
            }
            if (options.body.pin !== '123456') {
                return { data: {}, error: { value: Object.assign(new Error('invalid'), { statusCode: 401 }) } }
            }
            return {
                data: { value: { id: '1', username: options.body.username, roles: ['ROLE_USER'], permissions: [], kiosk: true, token: 'kiosktoken', type: 'Bearer' } },
                error: {}
            }
        } else if (url === '/user/failing/impersonate' || url === '/request/failing/comments') {
            return { data: {}, error: { value: new Error('failed') } }
        } else if (/^\/user\/[^/]+\/impersonate$/.test(url)) {
            return {
                data: { value: { id: url.split('/')[2], username: 'impersonated', roles: ['ROLE_USER'], permissions: [], impersonator: 'testadmin', token: 'impersonationtoken', type: 'Bearer' } },
                error: {}
            }
        } else if (url === '/user/impersonation/stop') {
            return {
                data: { value: { id: '1', username: 'testadmin', roles: ['ROLE_ADMIN'], permissions: [], impersonator: null, token: 'admintoken', type: 'Bearer' } },
                error: {}
            }
        } else if (url === '/user/admins') {
            return { data: { value: [
                { id: 'u0', username: 'testadmin', fullname: null, roles: ['ROLE_ADMIN'], permissions: [], pending: false },
                { id: 'u9', username: 'boss@example.org', fullname: 'Boss, Bea', roles: ['ROLE_ADMIN'], permissions: [], pending: true }
            ] }, error: {} }
        } else if (url === '/user' && options.method === 'POST') {
            const status = options.body.username === 'anna@example.org' ? 409 : options.body.username === 'nobody@example.org' && !options.body.admin ? 400 : null
            return status
                ? { data: {}, error: { value: Object.assign(new Error('refused'), { statusCode: status }) } }
                : { data: { value: { id: 'u-new', username: options.body.username, fullname: null, roles: options.body.admin ? ['ROLE_ADMIN', 'ROLE_USER'] : ['ROLE_USER'], permissions: [], pending: true } }, error: {} }
        } else if (url.startsWith('/user/page')) {
            return {
                data: { value: { content: [
                    { id: 'u1', username: 'anna@example.org', fullname: 'Albers, Anna', roles: ['ROLE_USER'], permissions: ['PERMISSION_ALARM_MANAGE'] },
                    { id: 'u2', username: 'testadmin', fullname: null, roles: ['ROLE_ADMIN'], permissions: [] }
                ], totalElements: 2 } },
                error: {}
            }
        } else if (url === '/service/list' || url.startsWith('/service/fetch/')) {
            // a season service with two settings for Saturdays that overlap on October 1st, and one without settings
            const base = { mandatoryAssignees: 2, saturdays: true, sundays: false, publicHolidays: false, startTime: '09:00:00', endTime: '17:00:00' }
            const season = { id: 'svc1', servicename: 'Flugleiter', addAtImport: true, minimumAge: 16, settings: [
                { ...base, id: 'st2', rangeFrom: '10-01', rangeTo: '03-31', mandatoryAssignees: 1, sundays: true },
                { ...base, id: 'st1', rangeFrom: '04-01', rangeTo: '10-15', publicHolidays: true }
            ] }
            const empty = { id: 'svc2', servicename: 'Windenfahrer', addAtImport: false, minimumAge: 18, settings: [] }
            return { data: { value: url === '/service/list' ? [season, empty] : url.endsWith('/svc1') ? season : empty }, error: {} }
        } else if (url === '/service/save') {
            return { data: { value: options.body }, error: {} }
        } else if (url === '/plan/list') {
            // an open plan with service dates and a published one
            const date = { id: 'sd1', date: '2030-05-01', service: { id: 'svc1', servicename: 'Flugleiter' } }
            return { data: { value: [
                { id: 'p-open', name: 'Winterplan', description: '', dateFrom: '2030-05-01', dateUntil: '2030-05-31', published: false, serviceDates: [date], entries: [] },
                { id: 'p-published', name: 'Herbstplan', description: '', dateFrom: '2030-09-01', dateUntil: '2030-09-30', published: true, closed: !!(globalThis as any).__planClosed, serviceDates: [date], entries: [] }
            ] }, error: {} }
        } else if (url.startsWith('/plan/close/')) {
            ;(globalThis as any).__planClosed = true
            return { data: { value: null }, error: {} }
        } else if (url.startsWith('/plan/generate/')) {
            return { data: { value: null }, error: {} }
        } else if (url.startsWith('/plan/unfilled/')) {
            return { data: { value: [] }, error: {} }
        } else if (/^\/plan\/[^/]+\/day-comments\/[^/]+$/.test(url) && options.method === 'PUT') {
            // sets the comment of a day: blank removes it, answers every comment of the plan
            const date = url.split('/').pop()!
            const comment = (typeof options.body === 'string' ? JSON.parse(options.body) : options.body).comment.trim()
            const comments = { ...(globalThis as any).__dayComments, [date]: comment }
            if (!comment) delete comments[date]
            ;(globalThis as any).__dayComments = comments
            return { data: { value: Object.entries(comments).map(([date, comment]) => ({ date, comment })) }, error: {} }
        } else if (/^\/plan\/[^/]+\/day-comments$/.test(url)) {
            // the plan p-paged has a comment on its second day
            const comments = url === '/plan/p-paged/day-comments' ? { '2030-05-02': 'Vereinsfest am Platz', ...(globalThis as any).__dayComments }
                : url === '/plan/p-details/day-comments' ? { ...(globalThis as any).__dayComments } : {}
            return { data: { value: Object.entries(comments).map(([date, comment]) => ({ date, comment })) }, error: {} }
        } else if (url === '/plan/fetch/p-paged') {
            // eight days with one entry each: two pages of the table (five rows per page)
            const service = { id: 'svc1', servicename: 'Flugleiter', addAtImport: false, settings: [] }
            return { data: { value: { id: 'p-paged', name: 'Saison', description: '', dateFrom: null, dateUntil: null, published: true, closed: !!(globalThis as any).__planClosed, serviceDates: [],
                entries: [1, 2, 3, 4, 5, 6, 7, 8].map(day => ({
                    id: `pe${day}`, date: `2030-05-0${day}`, startTime: `2030-05-0${day}T09:00:00`, endTime: `2030-05-0${day}T17:00:00`, service,
                    participant: { id: `pp${day}`, firstname: `P${day}`, lastname: 'Member', fullname: `Member, P${day}` }
                })) } }, error: {} }
        } else if (url === '/plan/participantAvailability/fetch/p-paged') {
            // every member of the plan may do the service, so the cell editor offers them
            const service = { id: 'svc1', servicename: 'Flugleiter', addAtImport: false, settings: [] }
            return { data: { value: [1, 2, 3, 4, 5, 6, 7, 8].map(day => ({ id: `pa${day}`, date: `2030-05-0${day}`, requestedService: null,
                participant: { id: `pp${day}`, firstname: `P${day}`, lastname: 'Member', fullname: `Member, P${day}`,
                    participantServices: [{ participant: null, service, minAssignments: 2, maxAssignments: 5 }] } })) }, error: {} }
        } else if (url === '/plan/updatePlanEntry/p-paged') {
            const sent = JSON.parse(options.body)
            return { data: { value: sent.map((entry: any, index: number) => ({ ...entry, id: `saved${index}` })) }, error: {} }
        } else if (url === '/plan/fetch/p-details') {
            // an open plan with service dates on two Saturdays
            const service = { id: 'svc1', servicename: 'Flugleiter' }
            return { data: { value: { id: 'p-details', name: 'Maiplan', description: '', dateFrom: '2030-05-01', dateUntil: '2030-05-31', published: false, closed: !!(globalThis as any).__planClosed, entries: [],
                serviceDates: ['2030-05-04', '2030-05-11'].map((day, index) => ({ id: `sd${index}`, date: day, service, mandatoryAssignees: 2, startTime: '09:00', endTime: '17:00' }))
            } }, error: {} }
        } else if (url === '/plan/serviceDates/save/p-details') {
            ;(globalThis as any).__savedServiceDates = options.body
            return { data: { value: null }, error: {} }
        } else if (url === '/plan/fetch/p-removed') {
            // one entry of a participant that was removed (name kept) and one of a still existing participant
            const service = { id: 'svc1', servicename: 'Flugleiter', addAtImport: false, settings: [] }
            const entry = { date: '2030-05-01', startTime: '2030-05-01T09:00:00', endTime: '2030-05-01T17:00:00', service }
            return { data: { value: { id: 'p-removed', name: 'Saison', description: '', dateFrom: null, dateUntil: null, published: true, serviceDates: [], entries: [
                { ...entry, id: 'e1', participant: null, participantName: 'Muster, Max' },
                { ...entry, id: 'e2', participant: { id: 'p2', firstname: 'Anna', lastname: 'Albers', fullname: 'Albers, Anna' } },
                { ...entry, id: 'e3', participant: null, participantName: null }
            ] } }, error: {} }
        } else if (url === '/user/failing' && options.method === 'DELETE') {
            return { data: {}, error: { value: Object.assign(new Error('failed'), { statusCode: 400 }) } }
        } else if (/^\/user\/[^/]+$/.test(url) && options.method === 'DELETE') {
            return { data: { value: null }, error: {} }
        } else if (url === '/user/roles') {
            return { data: { value: ['ROLE_ADMIN'] }, error: {} }
        } else if (/^\/user\/[^/]+\/roles$/.test(url)) {
            // the base role stays, as in the backend
            return { data: { value: { roles: ['ROLE_USER', ...options.body] } }, error: {} }
        } else if (url === '/achievements') {
            return (globalThis as any).__achievementsFailing
                ? { data: {}, error: { value: Object.assign(new Error('failed'), { statusCode: 500 }) } }
                : { data: { value: (globalThis as any).__achievementsEmpty ? { userCount: 40, total: 0, unlocked: 0, points: 0, items: [] } : achievementOverview() }, error: {} }
        } else if (url === '/achievements/privacy-policy') {
            return { data: { value: null }, error: {} }
        } else if (url === '/achievements/leaderboard') {
            return { data: { value: achievementLeaderboard() }, error: {} }
        } else if (url === '/achievements/unseen') {
            return { data: { value: [...((globalThis as any).__unseenAchievements ?? [])] }, error: {} }
        } else if (/^\/achievements\/[^/]+\/seen$/.test(url)) {
            const key = url.split('/')[2]
            ;(globalThis as any).__unseenAchievements = ((globalThis as any).__unseenAchievements ?? []).filter((item: { key: string }) => item.key !== key)
            return { data: { value: null }, error: {} }
        } else if (url === '/achievements/users/failing' || url === '/achievements/users/u1/FIRST_FLIGHT') {
            // loading the trophies of "failing" and taking "First flight" from u1 fail
            return { data: {}, error: { value: Object.assign(new Error('failed'), { statusCode: 500 }) } }
        } else if (/^\/achievements\/users\/[^/]+$/.test(url)) {
            return { data: { value: adminAchievements() }, error: {} }
        } else if (/^\/achievements\/users\/[^/]+\/[^/]+$/.test(url)) {
            const key = url.split('/')[4]
            return { data: { value: adminAchievements().map(item => item.key === key
                ? { ...item, unlocked: options.method === 'PUT', unlockedAt: options.method === 'PUT' ? '2026-12-01T10:00:00Z' : null, grantedBy: options.method === 'PUT' ? { id: '1', name: 'testadmin' } : null }
                : item) }, error: {} }
        } else if (url === '/notifications') {
            return { data: { value: (globalThis as any).__notifications ? { unreadCount: 0, items: (globalThis as any).__notifications } : notifications() }, error: {} }
        } else if (/^\/notifications\/(read-all|[^/]+\/read)$/.test(url)) {
            return { data: { value: null }, error: {} }
        } else if (url.startsWith('/statistics/')) {
            if (url.includes('from=1999')) {
                return { data: {}, error: { value: Object.assign(new Error('failed'), { statusCode: 500 }) } }
            }
            const [path, query] = url.split('?')
            return { data: { value: statistics(path!.split('/')[2]!, new URLSearchParams(query)) }, error: {} }
        } else if (url === '/user/permissions') {
            return { data: { value: ['PERMISSION_SCHEDULE_MANAGE', 'PERMISSION_ALARM_MANAGE', 'PERMISSION_MAINTENANCE_MANAGE', 'PERMISSION_OPERATIONS_MANAGE', 'PERMISSION_MEMBER_MANAGE', 'PERMISSION_EVENT_MANAGE', 'PERMISSION_FLIGHT_PREPARATION_MANAGE'] }, error: {} }
        } else if (/^\/user\/[^/]+\/permissions$/.test(url)) {
            return { data: { value: { permissions: options.body } }, error: {} }
        } else if (/^\/request\/[^/]+\/comments$/.test(url)) {
            return options.method === 'POST'
                ? { data: { value: { id: 'c2', content: options.body.content, createdAt: '2026-11-02T10:00:00Z', author: 'Albers, Anna' } }, error: {} }
                : { data: { value: [{ id: 'c1', content: 'Tritt bei mir auch auf', createdAt: '2026-11-01T10:00:00Z', author: 'Becker, Ben' }] }, error: {} }
        } else if (url === '/participant/service-range') {
            // the range of one service for every member with it
            return { data: { value: { updated: 2 } }, error: {} }
        } else if (url.startsWith('/participant/page')) {
            // Donald is on the plans with the default of his status, Daisy overrides it, Gerd has no service
            const flugleiter = { participant: null, service: { id: 'svc1', servicename: 'Flugleiter' }, minAssignments: 2, maxAssignments: 5 }
            const member = { dateOfBirth: '1934-06-09', memberSince: null, registrationKey: 'key' }
            const content = [
                { ...member, id: 'p1', firstname: 'Donald', lastname: 'Duck', email: 'donald@test.de', memberStatus: 'Aktiv', availabilityOverride: null,
                    defaultAvailability: 'AVAILABLE', participantServices: [flugleiter] },
                { ...member, id: 'p2', firstname: 'Daisy', lastname: 'Duck', email: 'daisy@test.de', memberStatus: 'Passiv', availabilityOverride: 'AVAILABLE',
                    defaultAvailability: 'AVAILABLE', participantServices: [flugleiter] },
                { ...member, id: 'p3', firstname: 'Gerd', lastname: 'Gönner', email: 'gerd@test.de', memberStatus: 'Fördernd', availabilityOverride: null,
                    defaultAvailability: 'UNAVAILABLE', participantServices: [] }
            ]
            // like the backend: hideStatus (repeated, ignoring case) and hideNoStatus
            const query = new URLSearchParams(url.split('?')[1] ?? '')
            const hidden = query.getAll('hideStatus').map(status => status.trim().toLowerCase())
            const shown = content.filter(p => !hidden.includes(p.memberStatus.toLowerCase()))
            return { data: { value: { content: shown, totalElements: shown.length, totalPages: 1, number: 0, size: 20 } }, error: {} }
        } else if (url === '/participant/save') {
            return { data: { value: options.body }, error: {} }
        } else if (url === '/events/settings') {
            const settings = {
                statuses: [{ name: 'Aktiv', members: 12, voting: true }, { name: 'Passiv', members: 3, voting: false }], waitingMonths: 3, youthAge: null, youthVote: 'JOINT',
                retentionDays: 90, activityRetentionDays: null, privacyUrl: null, votes: 11, withoutEntryDate: ['Becker, Ben']
            }
            if (options.method === 'PUT') {
                const { votingStatuses, ...changed } = options.body
                return { data: { value: { ...settings, ...changed, withoutEntryDate: [], statuses: settings.statuses.map(status => ({ ...status, voting: votingStatuses.includes(status.name) })) } }, error: {} }
            }
            return { data: { value: settings }, error: {} }
        } else if (url.startsWith('/events')) {
            // tests with their own events set globalThis.__events, globalThis.__eventsStatus is the status of a refused change
            const management = {
                version: 4, description: 'Tagesordnung folgt', joinMode: 'CODE', joinCode: 'ABCD2345', quorumType: 'PERCENT', quorumValue: 25, votes: 11, quorum: 3, chairperson: 'Anna Albers', minuteTaker: null,
                convocation: null, dulyConvened: true, agendaAnnounced: false, proceedings: null, startedAt: null, endedAt: null, noVotingStatus: false, noPrivacyUrl: true,
                protocolSavedAt: null, protocolWaivedAt: null, deletionDate: null
            }
            const events = (globalThis as any).__events ?? []
            const participation = () => ({ joinedAt: '2027-03-05T18:05:00Z', leftAt: null, description: 'Tagesordnung folgt', present: 12, votingReason: 'ELIGIBLE', eligibleFrom: null,
                youthVote: 'JOINT', youthRepresentative: null, representsYouth: false })
            const [, , id, action] = url.split('/')
            const refused = (globalThis as any).__eventsStatus
            if (refused && options.method !== 'GET') return { data: { value: null }, error: { value: Object.assign(new Error('refused'), { statusCode: refused }) } }
            // activities: every change is in globalThis.__activityCalls; __registrations, __eventTasks, __eventTemplates and __eventCategories are the lists
            const own = globalThis as any
            const call = () => { if (options.method !== 'GET') (own.__activityCalls ??= []).push({ method: options.method, url, body: options.body }) }
            if (id === 'types') {
                call()
                return { data: { value: options.method === 'PUT' ? options.body.types.map((type: any, index: number) => ({ id: type.id ?? `type-${index}`, name: type.name })) : [{ id: 'type-camp', name: 'Camp' }, { id: 'type-party', name: 'Party' }] }, error: {} }
            }
            if (id === 'task-templates' || id === 'task-categories') {
                call()
                return { data: { value: (id === 'task-templates' ? own.__eventTemplates : own.__eventCategories) ?? [] }, error: {} }
            }
            if (id === 'join') {
                if (options.method === 'GET') return { data: { value: { privacyUrl: 'https://verein.de/datenschutz' } }, error: {} }
                return { data: { value: { ...events[0], joinFromList: false, participation: participation(), management: null } }, error: {} }
            }
            if (!id) return { data: { value: options.method === 'POST' ? { id: 'ev-new', status: 'PLANNED', ...options.body, management } : events }, error: {} }
            if (action === 'motions' || action === 'polls') {
                // tests set globalThis.__polls (and __names) and find the last change in globalThis.__pollCall
                if (url.endsWith('/votes')) return { data: { value: (globalThis as any).__names ?? [] }, error: {} }
                if (options.method !== 'GET') (globalThis as any).__pollCall = { url, method: options.method, body: options.body }
                return { data: { value: { serverTime: new Date().toISOString(), polls: (globalThis as any).__polls ?? [], motions: (globalThis as any).__motions ?? [] } }, error: {} }
            }
            const found = events.find((event: any) => event.id === id)
            if (!found) return { data: { value: null }, error: { value: Object.assign(new Error('not found'), { statusCode: 404 }) } }
            const detail = { joinFromList: false, participation: null, activity: null, ...found, management: found.management === null || found.activity ? null : { ...management, ...found.management } }
            if (found.activity) {
                call()
                const rest = url.split('/').slice(4)
                if (action === 'registrations' && rest[0] === 'me') {
                    const answer = options.method === 'PUT' ? { status: options.body.status, companions: options.body.companions, invited: !!found.activity.own?.invited } : null
                    return { data: { value: { ...detail, activity: { ...found.activity, own: answer } } }, error: {} }
                }
                if (action === 'registrations') return { data: { value: own.__registrations ?? [] }, error: {} }
                if (action === 'invitations') return { data: { value: { invited: 2, unreachable: 1 } }, error: {} }
                if (action === 'members') return { data: { value: [{ id: 'p1', name: 'Albers, Anna', memberStatus: null, present: true }, { id: 'p2', name: 'Becker, Ben', memberStatus: null, present: false }] }, error: {} }
                if (action === 'organizer-candidates') return { data: { value: [{ id: '1234', name: 'Albers, Anna' }, { id: 'u-ben', name: 'Becker, Ben' }] }, error: {} }
                if (action === 'task-templates') return { data: { value: own.__eventTemplates ?? [] }, error: {} }
                if (action === 'import-templates') return { data: { value: { created: options.body.templateIds.length } }, error: {} }
                if (action === 'tasks') {
                    const tasks: any[] = own.__eventTasks ?? []
                    if (options.method === 'GET' && !rest.length) return { data: { value: tasks }, error: {} }
                    const task = tasks.find(other => other.id === rest[0]) ?? { id: 'task-new', status: 'OPEN', prerequisites: [], assignees: [], ...options.body }
                    return { data: { value: { templateDocuments: [], documents: [], checklist: [], notes: [], materials: [], history: [], aircraftLabel: null, ...task, ...(rest[1] === 'status' ? options.body : {}) } }, error: {} }
                }
                if (action === 'cancel') return { data: { value: { ...detail, activity: { ...found.activity, cancelledAt: '2027-03-01T10:00:00Z' } } }, error: {} }
                if (action === 'organizers') return { data: { value: { ...detail, activity: { ...found.activity, organizers: options.body.userIds.map((id: string) => ({ id, name: `Name ${id}` })) } } }, error: {} }
                if (options.method === 'PUT') return { data: { value: { ...detail, ...options.body } }, error: {} }
                return { data: { value: detail }, error: {} }
            }
            if (action?.startsWith('protocol')) {
                // the calls are in globalThis.__protocolCalls; globalThis.__protocolStatus is the status of a failed download
                ((globalThis as any).__protocolCalls ??= []).push(`${options.method} ${url}`)
                const failed = (globalThis as any).__protocolStatus
                if (options.method === 'GET') return failed ? { data: { value: null }, error: { value: { statusCode: failed } } } : { data: { value: new Blob(['%PDF']) }, error: {} }
                return { data: { value: { ...detail, management: { ...detail.management, [url.endsWith('/saved') ? 'protocolSavedAt' : 'protocolWaivedAt']: '2027-03-06T10:00:00Z' } } }, error: {} }
            }
            if (action === 'join') return { data: { value: { ...detail, participation: participation() } }, error: {} }
            if (action === 'leave') return { data: { value: { ...detail, participation: { ...detail.participation, leftAt: '2027-03-05T19:30:00Z' } } }, error: {} }
            if (action === 'code') return { data: { value: { ...detail, management: { ...detail.management, joinCode: 'WXYZ6789', version: 5 } } }, error: {} }
            if (action === 'candidates') {
                return { data: { value: [{ id: 'p1', name: 'Albers, Anna', memberStatus: 'Aktiv', present: true }, { id: 'p2', name: 'Becker, Ben', memberStatus: null, present: false }] }, error: {} }
            }
            if (action === 'attendees' || action === 'youth-representative') {
                // tests set globalThis.__attendance and find the last change in globalThis.__attendanceCall
                if (options.method !== 'GET') (globalThis as any).__attendanceCall = { url, method: options.method, body: options.body }
                return { data: { value: { attendees: [], present: 0, presentVotes: 0, votes: 11, quorum: 3, youthVote: false, youthRepresentative: null, ...(globalThis as any).__attendance } }, error: {} }
            }
            if (action) return { data: { value: { ...detail, status: { start: 'RUNNING', end: 'ENDED' }[action] } }, error: {} }
            if (options.method === 'DELETE') return { data: { value: null }, error: {} }
            if (options.method !== 'PUT') return { data: { value: detail }, error: {} }
            const { name, startsAt, endsAt, location, ...rest } = options.body
            return { data: { value: { ...detail, name, startsAt, endsAt, location, management: { ...detail.management, ...rest, version: rest.version + 1 } } }, error: {} }
        } else if (url === '/settings/member-statuses') {
            // like the backend: names once (ignoring case), not blank; "Ehrenmitglied" is a status only members have
            if (options.method === 'PUT') {
                const keys = options.body.statuses.map((status: any) => status.name.trim().toLowerCase())
                if (keys.some((key: string) => !key) || new Set(keys).size !== keys.length) return { data: { value: null }, error: { value: { statusCode: 400 } } }
                return { data: { value: options.body.statuses.map((status: any, index: number) => ({ ...status, id: 'ms' + index, configured: true, members: 0 })) }, error: {} }
            }
            return { data: { value: [
                { id: 'ms1', name: 'Aktiv', addToSchedule: true, defaultAvailable: true, configured: true, members: 12 },
                { id: 'ms2', name: 'Passiv', addToSchedule: true, defaultAvailable: false, configured: true, members: 4 },
                { id: 'ms3', name: 'Fördernd', addToSchedule: false, defaultAvailable: false, configured: true, members: 1 },
                { id: null, name: 'Ehrenmitglied', addToSchedule: false, defaultAvailable: false, configured: false, members: 2 }
            ] }, error: {} }
        } else if (url.startsWith('/plan/availabilities/')) {
            // Anna answered (one date, one with a wish), Ben did not and can by default, Clara did not and cannot
            if ((globalThis as any).__matrixEmpty) return { data: { value: { dates: ['2030-05-04'], participants: [], availabilities: [] } }, error: {} }
            return { data: { value: {
                closed: !!(globalThis as any).__planClosed,
                dates: ['2030-05-04', '2030-05-05'],
                participants: [
                    { id: 'pa', firstname: 'Anna', lastname: 'Albers', serviceIds: ['svc1'], defaultAvailability: 'AVAILABLE' },
                    { id: 'pb', firstname: 'Ben', lastname: 'Becker', serviceIds: ['svc1', 'svc2'], defaultAvailability: 'AVAILABLE' },
                    { id: 'pc', firstname: 'Clara', lastname: 'Christ', serviceIds: ['svc2'], defaultAvailability: 'UNAVAILABLE' }
                ],
                availabilities: [
                    { participantId: 'pa', date: '2030-05-04', requestedServiceId: null },
                    { participantId: 'pa', date: '2030-05-05', requestedServiceId: 'svc1' }
                ]
            } }, error: {} }
        } else if (url.startsWith('/plan/participantAvailability/save/')) {
            return { data: { value: null }, error: {} }
        } else if (url === '/participant/import/accept') {
            return { data: { value: { created: options.body.participants.length, updated: 0, usersCreated: options.body.participants.length + options.body.userEmails.length } }, error: {} }
        } else if (url === '/participant/import/vereinsflieger') {
            // like the backend: the sign in fails for the password 'wrong', an account without the right 'noright' gets 403
            // without credentials the session of the sign in is used; __vfSessionExpired simulates an ended one
            if (!options.body.username && (globalThis as any).__vfSessionExpired) return { data: { value: null }, error: { value: { statusCode: 428 } } }
            if (options.body.password === 'wrong') return { data: { value: null }, error: { value: { statusCode: 400 } } }
            if (options.body.username === 'noright@test.de') return { data: { value: null }, error: { value: { statusCode: 403 } } }
            const flugleiter = { participant: null, service: { id: 'svc1', servicename: 'Flugleiter' }, minAssignments: 2, maxAssignments: 5 }
            const daisy = { id: 'new', firstname: 'Daisy', lastname: 'Duck', email: 'daisy@test.de', dateOfBirth: '1940-01-01', mobileNumber: '0173 1234567', memberSince: '2015-03-01',
                memberStatus: 'Aktiv', availabilityOverride: null, participantServices: [flugleiter] }
            // Donald: status changed in the member list (Passiv, no service), Vereinsflieger says Aktiv; Mickey unchanged; Goofy left
            const donald = { ...daisy, mobileNumber: null, id: 'p1', firstname: 'Donald', email: 'donald@test.de', memberSince: '1950-01-01' }
            const mickey = { ...daisy, id: 'p2', firstname: 'Mickey', lastname: 'Mouse', email: 'mickey@test.de' }
            const goofy = { ...daisy, id: 'p3', firstname: 'Goofy', lastname: 'Goof', email: 'goofy@test.de', memberStatus: 'Passiv' }
            return { data: { value: {
                newParticipants: [daisy], updatedParticipants: [donald], unchangedParticipants: [mickey], missingParticipants: [goofy], usersMissing: (globalThis as any).__usersMissing ?? [],
                changes: [{ email: 'donald@test.de', existing: { ...donald, memberStatus: 'Passiv', participantServices: [] }, fields: ['memberStatus', 'services'] }],
                skippedMembers: [
                    { name: 'Muster, Erika', email: null, reason: 'NO_EMAIL', status: 'Aktiv', participant: null },
                    { name: 'Gönner, Gerd', email: 'gerd@test.de', reason: 'LEFT', status: 'Fördernd', participant: { ...daisy, mobileNumber: null, id: 'gerd', firstname: 'Gerd', lastname: 'Gönner', email: 'gerd@test.de', memberSince: null, memberStatus: 'Fördernd', participantServices: [] } }
                ],
                attributeMappings: [{ kind: 'FUNCTION', value: 'Windenfahrer', members: 3, service: 'Windenfahrer' }, { kind: 'FUNCTION', value: 'Schatzmeister', members: 1, service: null }]
            } }, error: {} }
        } else if (url.startsWith('/request/page')) {
            const entry = { description: 'Text', createdAt: '2026-10-20T10:00:00Z', authorName: null, version: 0 }
            return { data: { value: { totalElements: 2, content: [
                // editable: the caller's own entry (or every entry for super administrators)
                { ...entry, id: 'rq2', headline: 'Dunkles Design', type: 'FEATURE', status: 'OPEN', description: 'Bitte ein dunkles Design', editable: true, clubName: 'Testclub' },
                { ...entry, id: 'rq1', headline: 'Login hängt', type: 'BUG', status: 'CLOSED', description: 'Die Anmeldung hängt', editable: false }
            ] } }, error: {} }
        } else if (url.startsWith('/participant/fetchByMail/')) {
            const username = url.split('/').pop()
            return {
                data: {
                    value: {
                        id: '2',
                        email: username,
                        firstname: 'Lulli',
                        lastname: 'Palooza',
                        memberStatus: 'Aktiv',
                        defaultAvailability: 'AVAILABLE',
                        // a member without service is not on the plans
                        participantServices: (globalThis as any).__participantWithoutServices
                            ? [] : [{ participant: null, service: { id: 'svc1', servicename: 'Flugleiter' }, minAssignments: 2, maxAssignments: 5 }]
                    }
                },
                error: {}
            }
        } else if (url === '/auth/signup' && options.body.includes('refused@example.org')) {
            return { data: {}, error: { value: Object.assign(new Error('refused'), { statusCode: 400 }) } }
        } else if (url === '/auth/signup') {
            return { data: { value: { message: 'Registration successful' } }, error: {} }
        } else if (url === '/settings/countries') {
            return { data: { value: [{ id: 'de', name: 'Germany', states: [] }] }, error: {} }
        } else if (url.startsWith('/settings/states/')) {
            return { data: { value: [{ id: 'be', name: 'Berlin', holidays: [] }, { id: 'he', name: 'Hesse', holidays: [] }] }, error: {} }
        } else if (url === '/settings/selected-state') {
            return { data: { value: options.method === 'POST' ? options.body : { id: 'ss', country: { id: 'de' }, state: { id: 'he' } } }, error: {} }
        } else if (url === '/settings/schedule') {
            // the settings of the service plans; like the backend, the minimum number of days has to be a number
            if (options.method === 'PUT') {
                const formats: Record<string, RegExp> = { min_participation_count: /^\d{1,3}$/, default_min_assignments: /^\d{1,2}$/, default_max_assignments: /^\d{0,2}$/ }
                const invalid = options.body.some((setting: any) => !formats[setting.settingKey]?.test(setting.settingValue))
                return invalid ? { data: { value: null }, error: { value: { statusCode: 400 } } } : { data: { value: options.body }, error: {} }
            }
            return { data: { value: [{ id: 'cs1', settingKey: 'min_participation_count', settingValue: '4' },
                { id: 'cs2', settingKey: 'default_min_assignments', settingValue: '2' }, { id: 'cs3', settingKey: 'default_max_assignments', settingValue: '5' }] }, error: {} }
        } else if (url === '/participant/service-range/defaults') {
            // the range a service newly given to a member starts with (settings of the service plans)
            return { data: { value: (globalThis as any).__serviceRangeDefaults ?? { minAssignments: 2, maxAssignments: 5 } }, error: {} }
        } else if (url === '/auth/login-options') {
            // Vereinsflieger sign in as soon as an API key is set, then with the security question; tests switch it with globalThis.__vfLogin
            // with globalThis.__clubs the club of the query decides, without one nobody signs in through Vereinsflieger
            const clubs = (globalThis as any).__clubs as { id: string, vfLogin: boolean }[] | undefined
            const vfLogin = clubs ? clubs.find(club => club.id === options.query?.tenant)?.vfLogin === true : (globalThis as any).__vfLogin === true
            return { data: { value: { vfLogin, securityQuestion: vfLogin ? 'Test Question' : null, modules: (globalThis as any).__modules ?? null } }, error: {} }
        } else if (url === '/settings/vf-api-key/security-question') {
            const state = ((globalThis as any).__vfApiKey ??= { source: 'NONE', encryptionAvailable: true, unreadable: false, securityQuestion: 'Lieblingsfarbe?', securityAnswer: 'Blau' })
            Object.assign(state, { securityQuestion: options.body.question, securityAnswer: options.body.answer })
            return { data: { value: { ...state } }, error: {} }
        } else if (url.startsWith('/flight-preparation/')) {
            // globalThis.__flightPrep: { map, settings, features, places, status (of a refused change), layerStatus, checkError }
            const state = ((globalThis as any).__flightPrep ??= {})
            if (options.method !== 'GET' && state.status) return { data: { value: null }, error: { value: { statusCode: state.status } } }
            if (state.layerStatus && /airspaces|airfields|points/.test(url)) return { data: { value: null }, error: { value: { statusCode: state.layerStatus } } }
            // routes: details, aircraft: list, check: answer of the airspace check
            const [, , kind, id] = url.split('/')
            if (kind === 'aircraft' || kind === 'club-aircraft' || kind === 'routes' || kind === 'airspace-check') {
                const route = state.routes?.find((item: any) => item.route.id === id)
                const answer = kind === 'aircraft' || kind === 'club-aircraft' ? state.aircraft ?? []
                    : kind === 'airspace-check' ? state.check ?? { available: true, loadedAt: '2026-12-01T03:20:00Z', legs: options.body.legs.map(() => ({ crossings: [], truncated: false })) }
                    : options.method === 'GET' ? (id ? route : (state.routes ?? []).map((item: any) => item.route))
                    : options.method === 'DELETE' ? null
                    : { version: (options.body.version ?? -1) + 1, content: options.body.content, route: { id: id ?? 'new', name: options.body.name, shared: options.body.shared, mine: true, deletable: true, owner: null, updatedAt: '2026-12-01T10:00:00Z', points: [] } }
                if (id && !route && kind === 'routes') return { data: { value: null }, error: { value: { statusCode: 404 } } }
                return { data: { value: JSON.parse(JSON.stringify(answer ?? null)) }, error: {} }
            }
            // weather: { timeline, wind, point, route, airports, thermals, thermalPoint }, a function gets the request
            const weather = ({ '/flight-preparation/forecast': 'timeline', '/flight-preparation/forecast/wind': 'wind', '/flight-preparation/forecast/point': 'point', '/flight-preparation/forecast/route': 'route', '/flight-preparation/airport-weather': 'airports', '/flight-preparation/thermals': 'thermals', '/flight-preparation/thermals/point': 'thermalPoint' } as Record<string, string>)[url]
            if (weather) {
                if (state.weatherStatus) return { data: { value: null }, error: { value: { statusCode: state.weatherStatus } } }
                const off = { problem: 'OFF', runs: [], steps: [], heights: [0], points: [], hours: [], legs: [], airports: [], loadedAt: null, layers: [], ownSink: 1, maxZoom: 7 }
                const answer = state.weather?.[weather] ?? off
                return { data: { value: structuredClone(typeof answer === 'function' ? answer(options.query ?? options.body) : answer) }, error: {} }
            }
            const value = url === '/flight-preparation/map'
                ? state.map ?? { baseMap: 'https://maps.example.org/style', terrain: 'https://relief.example.org/tiles.json', aipLink: 'https://ais.example.org/', aviation: { enabled: true, loadedAt: '2026-12-01T03:20:00Z', outdated: false } }
                : url === '/flight-preparation/search' ? state.places ?? []
                : url.endsWith('/check') ? { error: state.checkError ?? null }
                : url.startsWith('/flight-preparation/settings') ? state.settings ?? { interfaces: [], encryptionAvailable: true }
                : { type: 'FeatureCollection', features: state.features?.[url.split('/').pop()!] ?? [], truncated: false }
            return { data: { value: structuredClone(value) }, error: {} }
        } else if (url === '/settings/whatsapp') {
            const state = ((globalThis as any).__whatsapp ??= { url: null, appUrl: null, keySet: false, encryptionAvailable: true, unreadable: false })
            if (options.method === 'PUT') {
                if (!/^https?:/.test(options.body.url)) return { data: { value: null }, error: { value: { statusCode: 400 } } }
                Object.assign(state, { url: options.body.url, appUrl: options.body.appUrl, keySet: true, unreadable: false })
            } else if (options.method === 'DELETE') {
                Object.assign(state, { url: null, appUrl: null, keySet: false, unreadable: false })
            }
            return { data: { value: { ...state } }, error: {} }
        } else if (url === '/settings/vf-api-key') {
            // like the backend: write only; the test sign in fails for the password 'wrong', 'offline' = not reachable;
            // without security question 428
            const state = ((globalThis as any).__vfApiKey ??= { source: 'NONE', encryptionAvailable: true, unreadable: false, securityQuestion: 'Lieblingsfarbe?', securityAnswer: 'Blau' })
            if (options.method === 'PUT') {
                if (!state.securityQuestion || !state.securityAnswer) return { data: { value: null }, error: { value: { statusCode: 428 } } }
                // without credentials the session of the sign in is used; __vfSessionExpired simulates an ended one
            if (!options.body.username && (globalThis as any).__vfSessionExpired) return { data: { value: null }, error: { value: { statusCode: 428 } } }
            if (options.body.password === 'wrong') return { data: { value: null }, error: { value: { statusCode: 400 } } }
                if (options.body.password === 'offline') return { data: { value: null }, error: { value: { statusCode: 502 } } }
                Object.assign(state, { source: 'DATABASE', unreadable: false })
            } else if (options.method === 'DELETE') {
                state.source = 'NONE'
            }
            return { data: { value: { ...state } }, error: {} }
        } else if (url === '/settings/common-settings') {
            const settings = [{ id: 'cs2', version: 0, settingKey: 'alarm_password', settingValue: 'geheim' }]
            return { data: { value: options.method === 'POST' ? options.body : settings }, error: {} }
        } else if (url.startsWith('/alarm/status/page')) {
            return {
                data: { value: { content: [{ id: '1', timestamp: '2026-05-07T22:38:45', betrieb: 1, scharf: 0, unscharf: 1, sabotage: 0, stoerung: 0, alarm: 0, zone1: 0, zone2: 0, zone3: 0, zone4: 0, zone5: 0, zone6: 0, zone7: 0, zone8: 0 }], totalElements: 1 } },
                error: {}
            }
        } else if (url.startsWith('/alarm/page')) {
            return {
                data: { value: { content: [{ id: '1', timestamp: '2026-05-07T22:38:45', rfidId: 'AABBCC', internalTime: '22:38:45', rawData: 'raw', status: 1 }], totalElements: 1 } },
                error: {}
            }
        } else if (url.startsWith('/plan/mine/ics')) {
            return { data: { value: 'BEGIN:VCALENDAR\r\nEND:VCALENDAR\r\n' }, error: {} }
        } else if (url.startsWith('/plan/mine')) {
            const upcoming = { id: 'e2', planId: 'p1', planName: 'Saison 2099', serviceName: 'Flugleiter', startTime: '2099-04-12T09:00:00', endTime: '2099-04-12T13:30:00', colleagues: ['Kurt Kollege'] }
            const past = { id: 'e1', planId: 'p0', planName: 'Saison 2020', serviceName: 'Windenfahrer', startTime: '2020-05-02T09:00:00', endTime: '2020-05-02T18:00:00', colleagues: [] }
            return { data: { value: url.endsWith('past=true') ? [past, upcoming] : [upcoming] }, error: {} }
        } else if (url === '/maintenance/aircraft') {
            return {
                data: { value: [
                    { id: 'a1', category: 'AIRCRAFT', type: 'ASK 21', registration: 'D-1234', workshop: workshopSlots()[1], unscheduledTaskCount: 0, openDefectCount: 2,
                      photoId: 'ph-a1', manual: { fileName: null, sizeBytes: null, url: 'https://example.com/ask21.pdf' }, schema: schemaA1() },
                    { id: 'a2', category: 'AIRCRAFT', type: 'LS 8', registration: 'D-5678', workshop: null, unscheduledTaskCount: 3, openDefectCount: 0, photoId: null, manual: null }
                ] },
                error: {}
            }
        } else if (url === '/maintenance/defect-classifications') {
            // like the backend: saving answers the whole list and is kept (globalThis.__defectClassifications replaces it)
            const state = globalThis as any
            state.__defectClassifications ??= [
                { id: 'dc1', name: 'Lackschäden', priority: 'LOW', defectCount: 1 },
                { id: 'dc2', name: 'Unklar', priority: 'HIGH', defectCount: 0 },
                { id: 'dc3', name: 'Piloteninfos', priority: 'NORMAL', defectCount: 0 }
            ]
            if (options.method === 'PUT') {
                state.__defectClassifications = options.body.classifications.map((row: any, index: number) => ({ id: row.id ?? `dc-new-${index}`, name: row.name, priority: row.priority, defectCount: 0 }))
            }
            return { data: { value: state.__defectClassifications }, error: {} }
        } else if (url.startsWith('/maintenance/task-categories')) {
            // like the backend: every change answers the whole list and is kept (globalThis.__taskCategories replaces it)
            type Category = { id: string, name: string, color: string, position: number, taskCount: number, templateCount: number }
            const state = globalThis as any
            state.__taskCategories ??= [
                { id: 'c1', name: 'Rumpf', color: 'BLUE', position: 0, taskCount: 1, templateCount: 1 },
                { id: 'c2', name: 'Tragflächen', color: 'ORANGE', position: 1, taskCount: 0, templateCount: 0 }
            ]
            const list: Category[] = state.__taskCategories
            const keep = (next: Category[]) => ({ data: { value: (state.__taskCategories = next) }, error: {} })
            const id = url.split('/')[3]
            const method = options?.method ?? 'GET'
            if (method === 'POST') {
                return keep([...list, { id: 'c-new', name: options.body.name, color: options.body.color ?? 'EMERALD', position: list.length, taskCount: 0, templateCount: 0 }])
            } else if (method === 'PUT' && id === 'order') {
                return keep(options.body.ids.map((categoryId: string) => list.find(category => category.id === categoryId)!))
            } else if (method === 'PUT') {
                return keep(list.map(category => category.id === id ? { ...category, name: options.body.name, color: options.body.color ?? category.color } : category))
            } else if (method === 'DELETE') {
                return keep(list.filter(category => category.id !== id))
            }
            return { data: { value: list }, error: {} }
        } else if (url === '/maintenance/templates') {
            return {
                data: { value: [
                    { id: 't1', title: 'Rumpf reinigen', description: 'Innen und außen', documents: [{ title: 'Handbuch', url: 'https://www.example.com/handbuch.pdf' }], level: 'BEGINNER', durationMinutes: 60, category: 'AIRCRAFT', aircraftTypes: [], checklist: ['Innen', 'Außen'], taskCategory: { id: 'c1', name: 'Rumpf', color: 'BLUE' }, prerequisites: [] },
                    { id: 't2', title: 'Haube polieren', description: null, documents: [], level: 'EXPERIENCED', durationMinutes: null, category: 'AIRCRAFT', aircraftTypes: ['ASK 21'], checklist: [], taskCategory: null, prerequisites: [{ id: 't1', title: 'Rumpf reinigen' }] }
                ] },
                error: {}
            }
        } else if (url === '/maintenance/aircraft/a1') {
            return { data: { value: { id: 'a1', category: 'AIRCRAFT', type: 'ASK 21', registration: 'D-1234', workshop: workshopSlots()[1], unscheduledTaskCount: 0, openDefectCount: 0, photoId: null, manual: null, schema: schemaA1() } }, error: {} }
        } else if (/^\/maintenance\/aircraft\/[^/]+\/schema$/.test(url)) {
            // like the backend: answers the aircraft with its schema (none after DELETE)
            const id = url.split('/')[3]
            return { data: { value: { id, category: 'AIRCRAFT', type: 'ASK 21', registration: id === 'a1' ? 'D-1234' : 'D-5678', workshop: null, unscheduledTaskCount: 0, openDefectCount: 0,
                photoId: null, manual: null, schema: options.method === 'PUT' ? options.body : null } }, error: {} }
        } else if (url === '/maintenance/aircraft/a1/tasks') {
            // the board of the visit s1 (the default), the past visit s0 has one done task
            if (options.query?.workshopId === 's0') {
                return { data: { value: [{ id: 'k0', aircraftId: 'a1', workshopId: 's0', templateId: null, title: 'Reifen wechseln', status: 'DONE', description: null, level: 'BEGINNER', durationMinutes: null, deadline: null, fromTemplate: false, defect: null, checklistTotal: 0, checklistDone: 0, noteCount: 0, doneBy: null, doneAt: null, signedBy: null, signedAt: null, prerequisites: [] }] }, error: {} }
            }
            const task = { aircraftId: 'a1', workshopId: 's1', templateId: null, description: null, level: 'BEGINNER', durationMinutes: null, deadline: null, fromTemplate: false, defect: null, checklistTotal: 0, checklistDone: 0, noteCount: 0, doneBy: null, doneAt: null, signedBy: null, signedAt: null, taskCategory: null, prerequisites: [] }
            return { data: { value: [
                { ...task, id: 'k1', title: 'Reifen prüfen', status: 'OPEN', taskCategory: { id: 'c1', name: 'Rumpf', color: 'BLUE' } },
                { ...task, id: 'k2', title: 'Haube polieren', templateId: 't2', fromTemplate: true, status: 'DONE', signedBy: { id: 'u2', name: 'testadmin' }, signedAt: '2026-11-10T10:00:00Z' },
                ...((globalThis as any).__boardTasks ?? []).map((extra: object) => ({ ...task, ...extra }))
            ] }, error: {} }
        } else if (/^\/maintenance\/tasks\/[^/]+$/.test(url) && options?.method === 'PUT') {
            // a saved task answers with its detail, like the backend
            return { data: { value: { id: url.split('/')[3], aircraftId: 'a1', templateId: null, fromTemplate: false, defect: null, status: 'OPEN',
                checklist: [], notes: [], materials: [], history: [], doneBy: null, doneAt: null, signedBy: null, signedAt: null, prerequisites: [], ...options.body,
                workshopId: options.body?.workshopId ?? null } }, error: {} }
        } else if (/^\/maintenance\/aircraft\/[^/]+\/defects$/.test(url) && options.method === 'POST') {
            const defect = { ...defects()[0]!, id: 'd-new', aircraftId: url.split('/')[3], title: options.body.title, assignees: [], commentCount: 0, location: options.body.location ?? null }
            return { data: { value: { defect, events: [], materials: [], photos: [] } }, error: {} }
        } else if (/^\/maintenance\/defects\/[^/]+\/location$/.test(url)) {
            // like the backend: the detail with the new place and its entry in the activity log
            const defect = defects().find(candidate => candidate.id === url.split('/')[3])!
            const location = options.method === 'PUT' ? options.body : null
            const event = { id: 'ev-location', action: location ? (defect.location ? 'LOCATION_CHANGED' : 'LOCATION_SET') : 'LOCATION_REMOVED',
                content: `${(location ?? defect.location)?.zone}/${(location ?? defect.location)?.view}`, actor: { id: '1', name: 'testuser' }, subject: null, createdAt: '2026-11-20T10:00:00Z', deletable: false }
            return { data: { value: { defect: { ...defect, location }, events: [...defectEvents(defect), event], materials: [], photos: [], schema: defect.aircraftId === 'a1' ? schemaA1() : null } }, error: {} }
        } else if (url === '/maintenance/aircraft/a1/defects') {
            return { data: { value: defects().filter(defect => defect.aircraftId === 'a1') }, error: {} }
        } else if (url.startsWith('/maintenance/defects?aircraftId=')) {
            return { data: { value: defects().filter(defect => defect.aircraftId === url.split('=')[1]) }, error: {} }
        } else if (/^\/maintenance\/aircraft\/[^/]+\/photo(\?.*)?$/.test(url)) {
            const aircraft = { id: url.split('/')[3], category: 'AIRCRAFT', type: 'ASK 21', registration: 'D-1234', workshop: null, unscheduledTaskCount: 0, openDefectCount: 0, manual: null }
            if (options.method === 'GET') return { data: { value: new Blob(['jpeg'], { type: 'image/jpeg' }) }, error: {} }
            return { data: { value: { ...aircraft, photoId: options.method === 'PUT' ? 'ph-new' : null } }, error: {} }
        } else if (/^\/maintenance\/aircraft\/[^/]+\/manual(\/link)?$/.test(url)) {
            const aircraft = { id: url.split('/')[3], category: 'AIRCRAFT', type: 'ASK 21', registration: 'D-1234', workshop: null, unscheduledTaskCount: 0, openDefectCount: 0, photoId: null }
            if (options.method === 'GET') return { data: { value: new Blob(['%PDF'], { type: 'application/pdf' }) }, error: {} }
            const manual = options.method === 'DELETE' ? null
                : url.endsWith('/link') ? { fileName: null, sizeBytes: null, url: options.body.url.startsWith('http') ? options.body.url : `https://${options.body.url}` }
                    : { fileName: (options.body.get('file') as File).name, sizeBytes: 4, url: null }
            return { data: { value: { ...aircraft, manual } }, error: {} }
        } else if (/^\/maintenance\/defects\/photos\/[^/]+$/.test(url)) {
            const defect = defects()[0]!
            return { data: { value: options.method === 'GET' ? new Blob(['jpeg'], { type: 'image/jpeg' }) : { defect, events: defectEvents(defect), materials: [], photos: [] } }, error: {} }
        } else if (/^\/maintenance\/defects\/[^/]+\/photos$/.test(url)) {
            // also a defect reported just now
            const defect = defects().find(candidate => candidate.id === url.split('/')[3]) ?? { ...defects()[0]!, id: url.split('/')[3]! }
            const photo = { id: 'dp-new', filename: (options.body.get('file') as File).name, contentType: 'image/jpeg', size: 4, uploadedBy: { id: '1', name: 'testuser' },
                uploadedAt: '2026-11-20T11:00:00Z', deletable: true }
            return { data: { value: { defect, events: defectEvents(defect), materials: [], photos: [defectPhoto(), photo] } }, error: {} }
        } else if (url === '/maintenance/defects') {
            return { data: { value: defects() }, error: {} }
        } else if (url === '/maintenance/defects/assignable-users') {
            return { data: { value: [{ id: 'u1', name: 'Albers, Anna' }, { id: 'u3', name: 'Becker, Ben' }] }, error: {} }
        } else if (url === '/maintenance/defects/d-deleted' && options.method === 'GET') {
            // reported, worked on and assigned to by a deleted user whose name nobody knows
            const unknown = { id: 'u9', name: null }
            const defect = { ...defects()[2]!, id: 'd-deleted', reportedBy: unknown, doneBy: unknown, assignees: [unknown] }
            return { data: { value: { defect, events: defectEvents(defect) } }, error: {} }
        } else if (url === '/maintenance/defects/missing') {
            return { data: { value: null }, error: { value: Object.assign(new Error('not found'), { statusCode: 404 }) } }
        } else if (/^\/maintenance\/defects\/[^/]+$/.test(url) && options.method === 'GET') {
            const defect = defects().find(candidate => candidate.id === url.split('/')[3])
            return { data: { value: { defect, events: defectEvents(defect!), materials: [], photos: defect?.id === 'd1' ? [defectPhoto()] : [], schema: defect?.aircraftId === 'a1' ? schemaA1() : null } }, error: {} }
        } else if (/^\/maintenance\/defects\/[^/]+\/status$/.test(url)) {
            const defect = defects().find(candidate => candidate.id === url.split('/')[3])!
            const closed = options.body.status === 'DONE' || options.body.status === 'REJECTED'
            const updated = { ...defect, status: options.body.status, doneBy: closed ? { id: '1', name: 'testuser' } : null, doneAt: closed ? '2026-11-20T10:00:00Z' : null }
            const event = { id: 'ev-status', action: { OPEN: 'REOPENED', IN_PROGRESS: 'STARTED', DONE: 'DONE', REJECTED: 'REJECTED' }[options.body.status as string], content: options.body.comment, actor: { id: '1', name: 'testuser' }, subject: null, createdAt: '2026-11-20T10:00:00Z', deletable: false }
            return { data: { value: { defect: updated, events: [...defectEvents(defect), event] } }, error: {} }
        } else if (/^\/maintenance\/defects\/[^/]+\/sign$/.test(url)) {
            const defect = defects().find(candidate => candidate.id === url.split('/')[3])!
            const signed = options.method === 'POST'
            return { data: { value: { defect: { ...defect, signedBy: signed ? { id: 'u2', name: 'testadmin' } : null, signedAt: signed ? '2026-11-21T10:00:00Z' : null }, events: defectEvents(defect) } }, error: {} }
        } else if (/^\/maintenance\/defects\/[^/]+\/comments$/.test(url)) {
            const defect = defects().find(candidate => candidate.id === url.split('/')[3])!
            const comment = { id: 'ev-new', action: 'COMMENTED', content: options.body.content, actor: { id: '1', name: 'testuser' }, subject: null, createdAt: '2026-11-20T11:00:00Z', deletable: true }
            return { data: { value: { defect: { ...defect, commentCount: defect.commentCount + 1 }, events: [...defectEvents(defect), comment] } }, error: {} }
        } else if (/^\/maintenance\/tasks\/[^/]+\/duplicate$/.test(url)) {
            // the copy of a task: on the same board, open, steps unticked, without sign-off and defect
            const original = taskDetail(url.split('/')[3]!)
            return { data: { value: { ...original, id: 'k-copy', title: options.body?.name ?? original.title, status: 'OPEN', defect: null,
                doneBy: null, doneAt: null, signedBy: null, signedAt: null, notes: [], materials: [],
                checklist: original.checklist.map((item: any) => ({ ...item, id: `${item.id}-copy`, done: false, doneBy: null, doneAt: null })),
                history: [{ id: 'th-copy', action: 'CREATED', actor: { id: '1', name: 'testmaintenanceadmin' }, createdAt: '2026-12-08T10:00:00Z' }] } }, error: {} }
        } else if (/^\/maintenance\/tasks\/[^/]+$/.test(url) && options.method === 'GET') {
            return { data: { value: taskDetail(url.split('/')[3]!) }, error: {} }
        } else if (/^\/maintenance\/tasks\/[^/]+\/status$/.test(url)) {
            return { data: { value: { id: url.split('/')[3], status: options.body.status } }, error: {} }
        } else if (url === '/maintenance/workshop') {
            return { data: { value: workshopSlots() }, error: {} }
        } else if (/^\/maintenance\/inventory\/[^/]+\/photo(\/thumbnail)?(\?.*)?$/.test(url)) {
            // the photo of an item and its small version; uploading answers the item with a new photo id
            if (options.method === 'GET') return { data: { value: new Blob(['jpeg'], { type: 'image/jpeg' }) }, error: {} }
            const item = { id: url.split('/')[3], name: 'Politur', kind: 'CONSUMABLE', counting: 'COUNT', quantity: 2, stocks: [], minQuantity: null, unit: null, comment: null,
                category: null, aircraftTypes: [], compatibleItemIds: [], status: 'OK' }
            return { data: { value: { ...item, photoId: options.method === 'PUT' ? 'iph-new' : null } }, error: {} }
        } else if (url === '/maintenance/inventory') {
            // compound material: Politur works with the inner tube, Mehrzweckfett with the battery (so Politur and Mehrzweckfett do not work together)
            const item = { stocks: [], minQuantity: null, unit: null, comment: null, category: null, aircraftTypes: [], compatibleItemIds: [] }
            return { data: { value: [
                { ...item, id: 'i1', name: 'Politur', kind: 'CONSUMABLE', counting: 'COUNT', quantity: 2, minQuantity: 2, unit: 'Dosen', stocks: [{ location: 'Regal A', quantity: 2 }], status: 'LOW',
                  compatibleItemIds: ['i3'], supplier: 'Flugsportbedarf Meier', supplierPhone: '+49 6184 12345-0', supplierWebsite: 'https://www.meier.de/',
                  articleNumber: 'P-100', price: 12.5, photoId: 'iph1' },
                { ...item, id: 'i2', name: 'Mehrzweckfett', kind: 'CONSUMABLE', counting: 'LEVEL', quantity: 2, status: 'OK', compatibleItemIds: ['i4'] },
                { ...item, id: 'i6', name: 'Seilfett', kind: 'CONSUMABLE', category: 'OTHER', aircraftTypes: ['Winde'], counting: 'LEVEL', quantity: 2, status: 'OK' },
                { ...item, id: 'i3', name: 'Reifenschlauch 4.00-4', kind: 'SPARE_PART', category: 'AIRCRAFT', counting: 'COUNT', quantity: 0, unit: 'Stk.', aircraftTypes: ['ASK 21'], status: 'EMPTY', compatibleItemIds: ['i1'] },
                { ...item, id: 'i4', name: 'Batterie 12 V', kind: 'SPARE_PART', category: 'AIRCRAFT', counting: 'COUNT', quantity: 3, unit: 'Stk.', status: 'OK', compatibleItemIds: ['i2'] },
                { ...item, id: 'i5', name: 'Bremsbeläge', kind: 'SPARE_PART', category: 'AIRCRAFT', counting: 'COUNT', quantity: 1, unit: 'Satz', aircraftTypes: ['LS 8'], status: 'OK',
                  stocks: [{ location: 'Keller', quantity: 1 }, { location: 'Werkstattwagen', quantity: 0 }] }
            ] }, error: {} }
        } else if (url === '/maintenance/inventory/stocktaking') {
            const corrected = options.body.counts.filter((count: any) => !(count.itemId === 'i1' && count.quantity === 2)).length
            return { data: { value: { counted: new Set(options.body.counts.map((count: any) => count.itemId)).size, corrected, items: [] } }, error: {} }
        } else if (/^\/maintenance\/inventory\/[^/]+$/.test(url) && options.method === 'PUT') {
            return { data: { value: { ...options.body, id: url.split('/')[3], status: options.body.quantity === 0 ? 'EMPTY' : 'OK' } }, error: {} }
        } else if (/^\/maintenance\/inventory\/[^/]+\/duplicate$/.test(url)) {
            // the copy of an item: everything but the stock
            return { data: { value: { id: 'i-copy', name: options.body?.name ?? 'Politur', kind: 'CONSUMABLE', counting: 'COUNT', quantity: 0, minQuantity: 2,
                unit: 'Dosen', stocks: [{ location: 'Regal A', quantity: 0 }], comment: null, category: null, aircraftTypes: [], status: 'EMPTY' } }, error: {} }
        } else if (/^\/maintenance\/inventory\/[^/]+\/history$/.test(url)) {
            return { data: { value: [
                { id: 'h3', action: 'WINCH_CONSUMED', quantity: 2, change: -3, actor: { id: '1', name: 'testuser' }, createdAt: '2026-11-27T11:00:00Z' },
                { id: 'h2', action: 'COUNTED', quantity: 5, change: 1, actor: { id: 'u1', name: 'Albers, Anna' }, createdAt: '2026-11-20T11:00:00Z' },
                { id: 'h1', action: 'CREATED', quantity: 4, change: null, actor: { id: 'u1', name: 'Albers, Anna' }, createdAt: '2026-11-01T11:00:00Z' }
            ] }, error: {} }
        } else if (/^\/maintenance\/inventory\/i1\/receipt$/.test(url)) {
            const quantity = 2 + options.body.quantity
            return { data: { value: { id: 'i1', name: 'Politur', kind: 'CONSUMABLE', counting: 'COUNT', quantity, minQuantity: 2, unit: 'Dosen', stocks: [{ location: 'Regal A', quantity }], comment: null, category: null, aircraftTypes: [], compatibleItemIds: ['i3'], status: quantity > 2 ? 'OK' : 'LOW' } }, error: {} }
        } else if (/^\/maintenance\/inventory\/[^/]+\/receipt$/.test(url)) {
            return { data: { value: { id: url.split('/')[3], name: 'Mehrzweckfett', kind: 'CONSUMABLE', counting: 'LEVEL', quantity: options.body.quantity, stocks: [], minQuantity: null, unit: null, comment: null, category: null, aircraftTypes: [], status: options.body.quantity === 0 ? 'EMPTY' : options.body.quantity === 1 ? 'LOW' : 'OK' } }, error: {} }
        } else if (url === '/user/me/admin-access/enrolment') {
            return { data: { value: { enrolment: 'v1:own', secret: 'ABCDEFGHIJKLMNOPQRSTUVWXYZ234567', uri: 'otpauth://totp/App:testadmin?secret=ABCDEFGHIJKLMNOPQRSTUVWXYZ234567' } }, error: {} }
        } else if (url === '/user/me/admin-access') {
            // tests switch the state with globalThis.__adminAccess; the password "wrong" is refused
            const status = (globalThis as any).__adminAccess ?? { eligible: true, configured: false, passwordRequired: false, encryptionAvailable: true }
            if (options.method === 'PUT' && options.body.currentPassword === 'wrong') {
                return { data: {}, error: { value: Object.assign(new Error('forbidden'), { statusCode: 403 }) } }
            }
            return { data: { value: options.method === 'PUT' ? { ...status, configured: true, passwordRequired: false } : { ...status } }, error: {} }
        } else if (/^\/user\/[^/]+\/admin-invitation$/.test(url)) {
            return { data: { value: { token: 'one-time-token', expiresAt: '2026-12-15T10:00:00Z' } }, error: {} }
        } else if (url === '/auth/admin/signin') {
            // the password decides about the answer
            const statusCode = ({ wrong: 401, locked: 429, unavailable: 503 } as Record<string, number>)[options.body.password]
            return statusCode
                ? { data: {}, error: { value: Object.assign(new Error('refused'), { statusCode }) } }
                : { data: { value: { id: '2', username: options.body.username, roles: ['ROLE_ADMIN'], permissions: [], token: 'admintoken', type: 'Bearer' } }, error: {} }
        } else if (url === '/auth/admin/setup/check') {
            const enrolment = { enrolment: 'v1:setup', secret: 'ABCDEFGHIJKLMNOPQRSTUVWXYZ234567', uri: 'otpauth://totp/App:new@example.org?secret=ABCDEFGHIJKLMNOPQRSTUVWXYZ234567' }
            switch (options.body.token) {
                case 'setup': return { data: { value: { username: 'new@example.org', reset: false, changeable: true, enrolment } }, error: {} }
                case 'reset': return { data: { value: { username: 'new@example.org', reset: true, changeable: true, enrolment } }, error: {} }
                case 'existing': return { data: { value: { username: 'new@example.org', reset: false, changeable: false, enrolment: null, tenantId: 'club-2' } }, error: {} }
                default: return { data: {}, error: { value: Object.assign(new Error('not found'), { statusCode: 404 }) } }
            }
        } else if (url === '/auth/admin/setup') {
            return options.body.totp === '000000'
                ? { data: {}, error: { value: Object.assign(new Error('wrong code'), { statusCode: 400 }) } }
                : { data: { value: { id: '3', username: 'new@example.org', roles: ['ROLE_ADMIN'], permissions: [], token: 'setuptoken', type: 'Bearer' } }, error: {} }
        } else if (url === '/user/me/settings') {
            return { data: { value: { username: 'testuser', kioskPinSet: false, platformRoleWithheld: !!(globalThis as any).__platformRoleWithheld, whatsAppNotifications: true, whatsAppAvailable: true, ...(globalThis as any).__ownSettings } }, error: {} }
        } else if (url.startsWith('/platform/')) {
            // tests that need other answers set globalThis.__platform (key "<method> <url>": value or status code of a refusal)
            const answer = (globalThis as any).__platform?.[`${options?.method} ${url}`]
            if (typeof answer === 'number' || answer === undefined) {
                return { data: {}, error: { value: Object.assign(new Error('failed'), { statusCode: answer ?? 404 }) } }
            }
            return { data: { value: answer }, error: {} }
        } else if (url === '/user/me/whatsapp-notifications') {
            return (globalThis as any).__whatsAppFails
                ? { data: {}, error: { value: Object.assign(new Error('failed'), { statusCode: 500 }) } }
                : { data: { value: { username: 'testuser', kioskPinSet: false, whatsAppNotifications: options.body.enabled, whatsAppAvailable: true } }, error: {} }
        } else if (url === '/user/me/kiosk-pin') {
            return { data: { value: { username: 'testuser', kioskPinSet: options.method === 'PUT', whatsAppNotifications: true, whatsAppAvailable: true } }, error: {} }
        } else if (url === '/operations/overview') {
            return { data: { value: operationsOverview() }, error: {} }
        } else if (/^\/operations\/aircraft\/[^/]+\/templates\/(START|END)\/duplicate$/.test(url)) {
            // the copy of a template onto an aircraft and kind without one
            const [, , , aircraftId, , kind] = url.split('/')
            const source = operationsOverview().aircraft.find(aircraft => aircraft.aircraftId === aircraftId)!
            const original = kind === 'START' ? source.startTemplate! : source.endTemplate!
            const copy = checklistTemplate(options.body.aircraftId, options.body.kind, original.items, original.approvalRequired)
            ;(globalThis as any).__operationsCopy = copy
            return { data: { value: copy }, error: {} }
        } else if (/^\/operations\/aircraft\/[^/]+\/templates\/(START|END)$/.test(url)) {
            const [, , , aircraftId, , kind] = url.split('/')
            return { data: { value: options.method === 'PUT' ? checklistTemplate(aircraftId!, kind!, options.body.items, options.body.approvalRequired ?? true) : null }, error: {} }
        } else if (/^\/operations\/aircraft\/[^/]+\/checklists\/(START|END)\/today\/items\/\d+(\/defect)?$/.test(url)) {
            // the first item filled in starts the checklist of today (the END one of a1 is not started); globalThis.__todayStatus refuses it
            const status = (globalThis as any).__todayStatus
            if (status) {
                return { data: {}, error: { value: Object.assign(new Error('refused'), { statusCode: status }) } }
            }
            const kind = url.split('/')[5]
            const defect = url.endsWith('/defect')
            return { data: { value: checklistDetail({ id: 'c2', kind, createdBy: { id: '1', name: 'testuser' }, checkedCount: 1, notOkCount: defect || options.body?.result === 'NOT_OK' ? 1 : 0 }, [
                { id: 'ci3', position: 0, text: 'Abdeckung drauf', result: defect ? 'NOT_OK' : options.body?.result ?? null, comment: options.body?.comment ?? null,
                  checkedBy: { id: '1', name: 'testuser' }, checkedAt: '2026-11-27T08:00:00Z', defect: defect ? { id: 'd9', title: options.body.title, status: 'OPEN' } : null }]) }, error: {} }
        } else if (/^\/operations\/aircraft\/[^/]+\/checklists\/(START|END)\/today$/.test(url)) {
            const [, , , aircraftId, , kind] = url.split('/')
            if (aircraftId === 'missing') {
                return { data: { value: null }, error: { value: Object.assign(new Error('not found'), { statusCode: 404 }) } }
            }
            const base = { aircraftId, registration: aircraftId === 'a1' ? 'D-1234' : 'D-5678', aircraftType: aircraftId === 'a1' ? 'ASK 21' : 'LS 8', kind, date: dayFromToday(0), approvalRequired: true }
            if (aircraftId !== 'a1') {
                return { data: { value: { ...base, templateItems: null, checklist: null } }, error: {} }
            }
            return { data: { value: kind === 'START'
                ? { ...base, templateItems: ['Haube reinigen', 'Reifendruck prüfen'], checklist: checklistDetail() }
                : { ...base, templateItems: ['Abdeckung drauf'], checklist: null } }, error: {} }
        } else if (/^\/operations\/checklists\/[^/]+\/items\/[^/]+\/defect$/.test(url)) {
            const detail = checklistDetail()
            detail.items = (detail.items as any[]).map(item => item.id === url.split('/')[5]
                ? { ...item, result: 'NOT_OK', checkedBy: { id: '1', name: 'testuser' }, defect: { id: 'd9', title: options.body.title, status: 'OPEN' } } : item)
            return { data: { value: checklistDetail({}, detail.items) }, error: {} }
        } else if (/^\/operations\/checklists\/[^/]+\/items\/[^/]+$/.test(url)) {
            const items = (checklistDetail().items as any[]).map(item => item.id === url.split('/')[5]
                ? { ...item, result: options.body.result, comment: options.body.comment, checkedBy: options.body.result ? { id: '1', name: 'testuser' } : null } : item)
            return { data: { value: checklistDetail({}, items) }, error: {} }
        } else if (/^\/operations\/checklists\/[^/]+\/(submit|approve|reopen)$/.test(url)) {
            const action = url.split('/')[4]
            const done = checklistDetail().items.map((item: any) => ({ ...item, result: item.result ?? 'OK' }))
            const instructor = action === 'submit' && options.body?.instructorId ? { id: options.body.instructorId, name: 'Otto, Olga' } : null
            const status = { submit: 'SUBMITTED', approve: 'APPROVED', reopen: 'IN_PROGRESS' }[action!]
            return { data: { value: { ...checklistDetail({ status, instructor, submittedBy: status === 'IN_PROGRESS' ? null : { id: '1', name: 'testuser' }, submittedAt: status === 'IN_PROGRESS' ? null : '2026-11-27T09:00:00Z' }, done),
                editable: status === 'IN_PROGRESS', submittable: status === 'IN_PROGRESS', approvable: status === 'SUBMITTED', reopenable: status !== 'IN_PROGRESS' } }, error: {} }
        } else if (url === '/operations/checklists/c-old') {
            return { data: { value: null }, error: { value: Object.assign(new Error('forbidden'), { statusCode: 403 }) } }
        } else if (url === '/operations/checklists/c-submitted') {
            const done = checklistDetail().items.map((item: any) => ({ ...item, result: 'OK' }))
            return { data: { value: { ...checklistDetail({ id: 'c-submitted', status: 'SUBMITTED', submittedBy: { id: 'u1', name: 'Albers, Anna' }, submittedAt: '2026-11-27T09:00:00Z' }, done),
                editable: false, submittable: false, approvable: true, reopenable: true } }, error: {} }
        } else if (/^\/operations\/checklists\/[^/?]+$/.test(url)) {
            return { data: { value: checklistDetail({ id: url.split('/')[3] }) }, error: {} }
        } else if (url.startsWith('/operations/checklists?')) {
            const past = { ...checklistDetail().checklist, id: 'c0', date: '2026-11-20', status: 'APPROVED', checkedCount: 2, notOkCount: 1 }
            return { data: { value: { content: [checklistDetail().checklist, past], totalElements: 2 } }, error: {} }
        } else if (url.startsWith('/operations/flight/') && url.includes('/protocol')) {
            return { data: { value: new Blob(['%PDF-'], { type: 'application/pdf' }) }, error: {} }
        } else if (url.startsWith('/operations/flight/')) {
            const status = (globalThis as any).__flightOpsStatus
            if (status && options.method === 'POST') {
                return { data: {}, error: { value: Object.assign(new Error('refused'), { statusCode: status }) } }
            }
            if (url.startsWith('/operations/flight/days/') && !url.startsWith(`/operations/flight/days/${dayFromToday(0)}`)) {
                return { data: { value: flightOpsDay({ date: url.split('/')[4], today: false, running: false, operable: false, isDirector: false, correctable: false, openReleases: [], contacts: null, documents: null }) }, error: {} }
            }
            return { data: { value: flightOpsDay() }, error: {} }
        } else if (url === '/operations/settings/roles') {
            const services = [{ id: 's-bl', name: 'Betriebsleiter' }, { id: 's-fl', name: 'Fluglehrer' }]
            return { data: { value: { flightDirectorServices: [services[0]], flightInstructorServices: [services[1]], services } }, error: {} }
        } else if (url === '/operations/settings' || url.startsWith('/operations/settings/')) {
            return { data: { value: operationsSettings() }, error: {} }
        } else if (url === '/operations/access') {
            // no role from services unless a test sets globalThis.__operationsAccess (rights count in the store anyway)
            return { data: { value: (globalThis as any).__operationsAccess ?? { flightOperations: false, checklistApproval: false, settings: false, flightDirector: false, flightInstructor: false } }, error: {} }
        } else if (url === '/maintenance/winch/access') {
            // winch driver unless a test sets globalThis.__winchNoAccess
            return { data: { value: { allowed: !(globalThis as any).__winchNoAccess, driver: !(globalThis as any).__winchNoAccess, instructor: false, student: false } }, error: {} }
        } else if (url === '/maintenance/winch/days/today') {
            return { data: { value: winchDay() }, error: {} }
        } else if (url === '/maintenance/winch/direction') {
            return { data: { value: winchDay({ direction: winchDirection(options.body.directionId) }) }, error: {} }
        } else if (url === '/maintenance/winch/days/2026-11-20') {
            // an earlier day as a member sees it
            return { data: { value: winchDay({ date: '2026-11-20', today: false, editable: false, remarksEditable: false, incidentTypes: [],
                direction: { ...winchDirection('dir-07'), flightDirector: null, options: [] },
                training: winchTraining({ addable: false, instructors: [], students: [],
                    trainings: winchTraining().trainings.map(training => ({ ...training, editable: false })) }),
                // Seil 1 of that day was retired since
                ropes: [{ ...winchDay().ropes[0], retiredOn: '2026-12-01', incidents: [{ ...winchDay().ropes[0]!.incidents[0], deletable: false }] }] }) }, error: {} }
        } else if (url === '/maintenance/winch/days/2026-11-21') {
            // an earlier day as a maintenance administrator sees it
            return { data: { value: winchDay({ date: '2026-11-21', today: false, editable: false, remarksEditable: true, incidentTypes: [],
                direction: { ...winchDirection(null), flightDirector: null, options: [] } }) }, error: {} }
        } else if (/^\/maintenance\/winch\/days\/\d{4}-\d{2}-\d{2}$/.test(url)) {
            return { data: { value: null }, error: { value: Object.assign(new Error('not found'), { statusCode: 404 }) } }
        } else if (/^\/maintenance\/winch\/days\/[^/]+(\/ropes\/[^/]+)?\/remark$/.test(url)) {
            if (options.body.text === 'Konflikt') {
                return { data: { value: null }, error: { value: Object.assign(new Error('conflict'), { statusCode: 409 }) } }
            }
            const ropeId = url.split('/')[6]
            const day = winchDay()
            const remark = { ...winchRemark(options.body.text, 4), updatedBy: { id: '1', name: 'testuser' } }
            return { data: { value: ropeId
                ? { ...day, ropes: day.ropes.map(rope => rope.rope.id === ropeId ? { ...rope, remark } : rope) }
                : { ...day, remark } }, error: {} }
        } else if (/^\/maintenance\/winch\/days\/[^/]+\/ropes\/[^/]+\/launches$/.test(url)) {
            // launches entered by hand; the total moves by the difference
            const day = winchDay({ date: url.split('/')[4] })
            const ropeId = url.split('/')[6]
            return { data: { value: { ...day, ropes: day.ropes.map(rope => rope.rope.id === ropeId
                ? { ...rope, launches: options.body.launches, launchTotal: rope.launchTotal - rope.launches + options.body.launches,
                    launchesUpdatedBy: { id: '1', name: 'testuser' }, launchesUpdatedAt: '2026-11-27T12:00:00Z' }
                : rope) } }, error: {} }
        } else if (/^\/maintenance\/winch\/ropes\/[^/]+\/launches$/.test(url)) {
            if ((globalThis as any).__winchCountConflict) {
                return { data: { value: null }, error: { value: Object.assign(new Error('conflict'), { statusCode: 409 }) } }
            }
            const day = winchDay()
            const ropeId = url.split('/')[4]
            return { data: { value: { ...day, ropes: day.ropes.map(rope => rope.rope.id === ropeId
                ? { ...rope, launches: rope.launches + 1, launchTotal: rope.launchTotal + 1, launchesUpdatedBy: { id: '1', name: 'testuser' }, launchesUpdatedAt: '2026-11-27T12:00:00Z' }
                : rope) } }, error: {} }
        } else if (/^\/maintenance\/winch\/days\/[^/]+\/trainings$/.test(url)) {
            const day = winchDay({ date: url.split('/')[4] })
            if (day.training.trainings.some((training: any) => training.student.id === options.body.studentId && training.instructor.id === options.body.instructorId)) {
                return { data: { value: null }, error: { value: Object.assign(new Error('conflict'), { statusCode: 409 }) } }
            }
            const student = day.training.students.find((person: any) => person.id === options.body.studentId)
            const instructor = day.training.instructors.find((person: any) => person.id === options.body.instructorId)
            return { data: { value: { ...day, training: { ...day.training, trainings: [...day.training.trainings,
                { id: 'wtr-new', instructor, student, launches: options.body.launches, editable: true }] } } }, error: {} }
        } else if (/^\/maintenance\/winch\/trainings\/[^/]+$/.test(url)) {
            const day = winchDay()
            const id = url.split('/')[4]
            return { data: { value: { ...day, training: { ...day.training, trainings: options.method === 'DELETE'
                ? day.training.trainings.filter((training: any) => training.id !== id)
                : day.training.trainings.map((training: any) => training.id === id ? { ...training, launches: options.body.launches } : training) } } }, error: {} }
        } else if (url === '/winch-training') {
            return { data: { value: winchTrainingOverview() }, error: {} }
        } else if (/^\/winch-training\/members\/[^/]+\/roles$/.test(url)) {
            // the overview as the backend answers it after the change
            const id = url.split('/')[3]
            const overview = winchTrainingOverview()
            const member = overview.members.find(candidate => candidate.id === id)!
            const person = { id, name: member.name }
            const members = overview.members.map(candidate => candidate.id === id ? { ...candidate, instructor: options.body.instructor, student: options.body.student } : candidate)
            const students = overview.students.filter(student => student.member.id !== id)
            const instructors = overview.instructors.filter(instructor => instructor.member.id !== id)
            if (options.body.student) {
                students.push(overview.students.find(student => student.member.id === id)
                    ?? { member: person, launches: 0, days: 0, lastDate: null, since: '2026-12-06T10:00:00Z', entries: [],
                        recordedLaunches: 0, recordedDays: 0, totalsSetAt: null, totalsSetBy: null })
            }
            if (options.body.instructor) {
                instructors.push(overview.instructors.find(instructor => instructor.member.id === id)
                    ?? { member: person, winchDriver: member.winchDriver, launches: 0, days: 0, since: '2026-12-06T10:00:00Z' })
            }
            return { data: { value: { ...overview, members, students, instructors } }, error: {} }
        } else if (/^\/winch-training\/students\/[^/]+\/totals$/.test(url)) {
            const id = url.split('/')[3]
            const overview = winchTrainingOverview()
            return { data: { value: { ...overview, students: overview.students.map(student => student.member.id === id
                ? { ...student, launches: options.body.launches, days: options.body.days, totalsSetAt: '2026-12-10T09:00:00Z', totalsSetBy: { id: 'u-ops', name: 'Betrieb, Bea' } }
                : student) } }, error: {} }
        } else if (url === '/maintenance/winch/incidents') {
            const day = winchDay()
            const question = (id: string) => winchQuestions().find(candidate => candidate.id === id)!
            const incident = { id: 'wi-new', type: winchTypes().find(type => type.id === options.body.typeId), driver: { id: '1', name: 'testuser' },
                createdAt: '2026-11-27T11:00:00Z', comment: options.body.comment,
                answers: options.body.answers.map((answer: any) => ({ question: question(answer.questionId).question, answerType: question(answer.questionId).answerType, answer: answer.answer })),
                // Politur (i1) and Mehrzweckfett (i2) are compound material of different compounds
                materials: options.body.materials.map((line: any) => ({ id: `wm-${line.itemId}`, itemId: line.itemId, name: line.itemId, unit: null, quantity: line.quantity,
                    incompatible: ['i1', 'i2'].includes(line.itemId) && ['i1', 'i2'].every(id => options.body.materials.some((other: any) => other.itemId === id)) })),
                deletable: true }
            return { data: { value: { ...day, ropes: day.ropes.map(rope => rope.rope.id === options.body.ropeId ? { ...rope, incidents: [...rope.incidents, incident] } : rope) } }, error: {} }
        } else if (/^\/maintenance\/winch\/incidents\/[^/]+$/.test(url)) {
            const day = winchDay()
            return { data: { value: { ...day, ropes: day.ropes.map(rope => ({ ...rope, incidents: rope.incidents.filter(incident => incident.id !== url.split('/')[4]) })) } }, error: {} }
        } else if (/^\/maintenance\/winch\/ropes\/[^/]+\/photos$/.test(url)) {
            const day = winchDay()
            const photo = { id: 'wp-new', filename: (options.body.get('file') as File).name, contentType: 'image/jpeg', size: 10, uploadedBy: { id: '1', name: 'testuser' },
                uploadedAt: '2026-11-27T11:00:00Z', deletable: true }
            return { data: { value: { ...day, ropes: day.ropes.map(rope => rope.rope.id === url.split('/')[4] ? { ...rope, photos: [...rope.photos, photo] } : rope) } }, error: {} }
        } else if (/^\/maintenance\/winch\/photos\/[^/]+$/.test(url)) {
            return { data: { value: options.method === 'GET' ? new Blob(['jpeg'], { type: 'image/jpeg' }) : winchDay() }, error: {} }
        } else if (url === '/maintenance/winch/settings') {
            return { data: { value: winchSettings() }, error: {} }
        } else if (url === '/maintenance/winch/settings/defect-aircraft') {
            const label = options.body.aircraftId === 'a1' ? 'D-1234 · ASK 21' : 'Winde 1 · Winde'
            return { data: { value: { ...winchSettings(), defectAircraft: options.body.aircraftId ? { id: options.body.aircraftId, label } : null } }, error: {} }
        } else if (url === '/maintenance/winch/settings/winch-driver-service') {
            const service = winchSettings().services.find(candidate => candidate.id === options.body.serviceId) ?? null
            return { data: { value: { ...winchSettings(), winchDriverService: service } }, error: {} }
        } else if (url === '/maintenance/winch/settings/logbook-texts') {
            return { data: { value: { ...winchSettings(), logbookTexts: winchLogbookTexts().map(text => ({ ...text, template: options.body.texts[text.key] })) } }, error: {} }
        } else if (url.startsWith('/maintenance/winch/settings/')) {
            const [, , , , kind, id, sub] = url.split('/')
            const settings = winchSettings()
            const key = kind === 'ropes' ? 'ropes' : 'incidentTypes'
            if (sub === 'questions') {
                settings.incidentTypes = settings.incidentTypes.map(option => option.id === id
                    ? { ...option, questions: options.body.questions.map((question: any, index: number) => ({ ...question, id: question.id ?? `q-new-${index}` })) }
                    : option)
            } else if (sub === 'materials') {
                settings.incidentTypes = settings.incidentTypes.map(option => option.id === id
                    ? { ...option, materials: options.body.itemIds.map((itemId: string) => ({ id: itemId, name: itemId })) }
                    : option)
            } else if (sub === 'retire') {
                // a new rope with the same name takes the place of the retired one
                settings.ropes = settings.ropes.map(option => option.id === id ? { ...option, id: `${id}-new`, launchTotal: 0, used: false, active: true } : option)
            } else if (sub === 'launch-total') {
                settings.ropes = settings.ropes.map(option => option.id === id ? { ...option, launchTotal: options.body.launchTotal } : option)
            } else if (options.method === 'POST') {
                if (settings[key].some(option => option.name.toLowerCase() === options.body.name.toLowerCase())) {
                    return { data: { value: null }, error: { value: Object.assign(new Error('conflict'), { statusCode: 409 }) } }
                }
                settings[key].push({ id: 'new', name: options.body.name, position: settings[key].length, active: true, used: false, launchTotal: kind === 'ropes' ? 0 : null })
            } else if (id === 'order') {
                settings[key].sort((a, b) => options.body.ids.indexOf(a.id) - options.body.ids.indexOf(b.id))
            } else if (options.method === 'PUT') {
                settings[key] = settings[key].map(option => option.id === id ? { ...option, name: options.body.name, active: options.body.active } : option)
            } else if (options.method === 'DELETE') {
                settings[key] = settings[key].flatMap(option => option.id !== id ? [option] : option.used ? [{ ...option, active: false }] : [])
            }
            return { data: { value: settings }, error: {} }
        } else if (url.startsWith('/maintenance/logbook?')) {
            const query = new URLSearchParams(url.split('?')[1])
            const entries = logbookEntries().filter(entry => (!query.get('aircraftId') || entry.aircraftId === query.get('aircraftId'))
                && (!query.get('kind') || entry.kind === query.get('kind'))
                && (!query.get('defectId') || entry.defects.some(defect => defect.id === query.get('defectId'))))
            return { data: { value: { content: entries, totalElements: entries.length } }, error: {} }
        } else if (url === '/maintenance/logbook/people') {
            return { data: { value: [{ id: 'u1', name: 'Albers, Anna' }, { id: 'u3', name: 'Becker, Ben' }, { id: '1', name: 'testuser' }] }, error: {} }
        } else if (url === '/maintenance/logbook' && options.method === 'POST') {
            return { data: { value: logbookFromBody(options.body, 'lb-new') }, error: {} }
        } else if (url === '/maintenance/logbook/missing') {
            return { data: { value: null }, error: { value: Object.assign(new Error('not found'), { statusCode: 404 }) } }
        } else if (url === '/maintenance/logbook/lb-stale' && options.method === 'PUT') {
            return { data: { value: null }, error: { value: Object.assign(new Error('conflict'), { statusCode: 409 }) } }
        } else if (/^\/maintenance\/logbook\/photos\/[^/]+$/.test(url)) {
            const entry = logbookEntries()[0]!
            return { data: { value: options.method === 'GET' ? new Blob(['jpeg'], { type: 'image/jpeg' }) : { ...entry, photos: entry.photos.filter(photo => photo.id !== url.split('/')[4]) } }, error: {} }
        } else if (/^\/maintenance\/logbook\/[^/]+\/photos$/.test(url)) {
            const entry = logbookEntries().find(candidate => candidate.id === url.split('/')[3]) ?? logbookEntries()[0]!
            const photo = { id: 'lp-new', filename: (options.body.get('file') as File).name, contentType: 'image/jpeg', size: 10, uploadedBy: { id: '1', name: 'testuser' }, uploadedAt: '2026-11-27T11:00:00Z', deletable: true }
            return { data: { value: { ...entry, id: url.split('/')[3], photos: [...entry.photos, photo] } }, error: {} }
        } else if (/^\/maintenance\/logbook\/[^/]+$/.test(url)) {
            const id = url.split('/')[3]!
            if (options.method === 'PUT') {
                return { data: { value: { ...logbookFromBody(options.body, id), version: options.body.version + 1 } }, error: {} }
            }
            return { data: { value: options.method === 'DELETE' ? null : logbookEntries().find(entry => entry.id === id) }, error: {} }
        } else if (url === '/maintenance/aircraft/types') {
            return { data: { value: [{ category: 'AIRCRAFT', type: 'ASK 21' }, { category: 'AIRCRAFT', type: 'LS 8' }] }, error: {} }
        }
        // Default fallback
        return { data: { value: null }, error: {} }
    }
})