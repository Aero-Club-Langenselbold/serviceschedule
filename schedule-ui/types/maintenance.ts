/** What a maintained object is; templates and spare parts apply to exactly one category. */
type EquipmentCategory = 'AIRCRAFT' | 'VEHICLE' | 'OTHER'
type SkillLevel = 'BEGINNER' | 'EXPERIENCED' | 'WORKSHOP_LEAD'
type TaskStatus = 'OPEN' | 'IN_PROGRESS' | 'DONE'
type DefectPriority = 'LOW' | 'NORMAL' | 'HIGH'
type DefectStatus = 'OPEN' | 'IN_PROGRESS' | 'DONE' | 'REJECTED'
type DefectEventAction = 'REPORTED' | 'UPDATED' | 'COMMENTED' | 'STARTED' | 'DONE' | 'REJECTED' | 'REOPENED' | 'ASSIGNED' | 'UNASSIGNED' | 'SIGNED' | 'UNSIGNED'
    | 'LOGBOOK_LINKED' | 'LOGBOOK_UNLINKED' | 'MATERIAL_ADDED' | 'MATERIAL_CHANGED' | 'MATERIAL_REMOVED' | 'PHOTO_ADDED' | 'PHOTO_REMOVED'
    | 'LOCATION_SET' | 'LOCATION_CHANGED' | 'LOCATION_REMOVED'
type TaskHistoryAction = 'CREATED' | 'UPDATED' | 'STARTED' | 'RESET' | 'FINISHED' | 'REOPENED' | 'SIGNED' | 'UNSIGNED' | 'NOTE_ADDED' | 'NOTE_DELETED'
    | 'MATERIAL_ADDED' | 'MATERIAL_CHANGED' | 'MATERIAL_REMOVED'

/**
 * A user as the API names them: participant name if known, otherwise the last known name or the username;
 * null for a deleted user whose name is unknown (shown as "unknown user").
 */
type Person = {
    id: string
    name: string | null
}

/** An aircraft, vehicle or other equipment (e.g. the winch), see `category`. */
type Aircraft = {
    id: string
    category: EquipmentCategory
    type: string
    registration: string
    /** The workshop period running today or else the next one, with its progress. */
    workshop: WorkshopSlot | null
    /** Tasks on the board without workshop period. */
    unscheduledTaskCount: number
    openDefectCount: number
    /** Id of the photo, changes with every upload (GET /maintenance/aircraft/{id}/photo); null without. */
    photoId: string | null
    manual: AircraftManual | null
    /** The schema defects are marked on (only aircraft of the category AIRCRAFT), null without. */
    schema?: AircraftSchema | null
}

type SchemaEngine = 'NONE' | 'RETRACTABLE' | 'FES' | 'NOSE'
type SchemaTail = 'T' | 'CROSS' | 'CONVENTIONAL' | 'V'
type SchemaWingPosition = 'HIGH' | 'MID' | 'LOW'
type SchemaWingSpan = 'LONG' | 'MEDIUM' | 'SHORT'
type SchemaSeats = 'SINGLE' | 'TANDEM' | 'SIDE_BY_SIDE'
type SchemaLandingGear = 'CENTRAL' | 'CENTRAL_NOSE' | 'TRICYCLE' | 'TAILDRAGGER'

/** What the uniform schematic drawing of an aircraft is drawn from (composables/useAircraftSchema.ts). */
type AircraftSchema = {
    engine: SchemaEngine
    tail: SchemaTail
    wingPosition: SchemaWingPosition
    wingSpan: SchemaWingSpan
    seats: SchemaSeats
    landingGear: SchemaLandingGear
    winglets: boolean
    flaps: boolean
    airbrakes: boolean
    wingStruts: boolean
}

type SchemaView = 'TOP' | 'BOTTOM' | 'LEFT' | 'RIGHT'

/** A part of the drawing; the same names as DefectZone of the backend. */
type DefectZone = 'WING_LEFT' | 'WING_RIGHT' | 'AILERON_LEFT' | 'AILERON_RIGHT' | 'FLAP_LEFT' | 'FLAP_RIGHT' | 'AIRBRAKE_LEFT' | 'AIRBRAKE_RIGHT'
    | 'WINGLET_LEFT' | 'WINGLET_RIGHT' | 'STRUT_LEFT' | 'STRUT_RIGHT'
    | 'STABILIZER_LEFT' | 'STABILIZER_RIGHT' | 'ELEVATOR_LEFT' | 'ELEVATOR_RIGHT' | 'FIN' | 'RUDDER'
    | 'VTAIL_LEFT' | 'VTAIL_RIGHT' | 'RUDDERVATOR_LEFT' | 'RUDDERVATOR_RIGHT'
    | 'NOSE' | 'COCKPIT' | 'CANOPY' | 'FUSELAGE' | 'TAIL_BOOM' | 'COWLING' | 'PROPELLER' | 'ENGINE_BAY'
    | 'MAIN_WHEEL' | 'NOSE_WHEEL' | 'TAIL_WHEEL' | 'MAIN_GEAR_LEFT' | 'MAIN_GEAR_RIGHT'

/** A pin on the drawing: a location with its colour (priority, or primary for the one being marked) and what it stands for. */
type SchemaPin = { id: string, location: DefectLocation, color: 'primary' | 'error' | 'warning' | 'info' | 'neutral', label: string }

/** Where a defect is: view, part and the point within the part (u, v from 0 to 1 in the frame of the part). */
type DefectLocation = {
    view: SchemaView
    zone: DefectZone
    u: number
    v: number
}

/** The manual of an aircraft/equipment: an uploaded PDF (fileName, sizeBytes) or a link (url). */
type AircraftManual = {
    fileName: string | null
    sizeBytes: number | null
    url: string | null
}

/** A type in use and the category of its aircraft/equipment (suggestions for templates and spare parts). */
type AircraftTypeOption = {
    category: EquipmentCategory
    type: string
}

type AircraftInput = {
    category: EquipmentCategory
    type: string
    registration: string
}

/** A workshop visit: a period in which an aircraft is planned into the workshop; dates as YYYY-MM-DD, both inclusive. Every visit has its own board. */
type WorkshopSlot = {
    id: string
    aircraftId: string
    startDate: string
    endDate: string
    note: string | null
    taskCount: number
    doneCount: number
    signedCount: number
    /** Checklist steps of the tasks of the visit; a task without checklist counts as one step. */
    stepCount: number
    stepDoneCount: number
}

type WorkshopSlotInput = Pick<WorkshopSlot, 'aircraftId' | 'startDate' | 'endDate' | 'note'>

type InventoryKind = 'CONSUMABLE' | 'SPARE_PART'
/** COUNT: number of units; LEVEL: 0 = empty, 1 = low, 2 = enough. */
type InventoryCounting = 'COUNT' | 'LEVEL'
type InventoryStockStatus = 'OK' | 'LOW' | 'EMPTY'
type InventoryHistoryAction = 'CREATED' | 'UPDATED' | 'COUNTED' | 'LOGBOOK_CONSUMED' | 'LOGBOOK_RETURNED'
    | 'TASK_CONSUMED' | 'TASK_RETURNED' | 'DEFECT_CONSUMED' | 'DEFECT_RETURNED' | 'WINCH_CONSUMED' | 'WINCH_RETURNED' | 'STOCKTAKEN' | 'RECEIVED'

/** Material of the inventory used for a task or a defect. counting null: the item was deleted. */
type MaterialUsage = {
    id: string
    itemId: string | null
    name: string
    unit: string | null
    counting: InventoryCounting | null
    /** Units booked out of the stock (COUNT), null for LEVEL items. */
    quantity: number | null
    usedBy: Person | null
    usedAt: string
    /** The caller may change the quantity or remove the line. */
    editable: boolean
}

/** The stock of an item in one storage location (always 0 for fill levels). */
type InventoryStock = {
    location: string
    quantity: number
}

type InventoryItem = {
    id: string
    name: string
    kind: InventoryKind
    /** Storage locations in order; for items counted in units their quantities add up to {@link quantity}, fill levels only name them. */
    stocks: InventoryStock[]
    counting: InventoryCounting
    /** The whole stock (the sum of the locations, if there are any) or the fill level. */
    quantity: number
    minQuantity: number | null
    unit: string | null
    comment: string | null
    /** The category the item fits (required for spare parts, null = a consumable for everything) … */
    category: EquipmentCategory | null
    /** … and the types of it, empty means every type of the category. */
    aircraftTypes: string[]
    status: InventoryStockStatus
    /** Compound material: the items this one works with (the link counts for both, wherever it was set). */
    compatibleItemIds: string[]
    // master data ("Artikelstamm"); the website is always http(s)
    supplier?: string | null
    supplierPhone?: string | null
    supplierWebsite?: string | null
    articleNumber?: string | null
    /** Price of one unit (or container) in euro. */
    price?: number | null
    /** Changes with every new photo (added to its address, so a replaced one loads anew); null without photo. */
    photoId?: string | null
}

type InventoryItemInput = Omit<InventoryItem, 'id' | 'status' | 'photoId'>

type InventoryHistoryEntry = {
    id: string
    action: InventoryHistoryAction
    /** The stock after the action. */
    quantity: number | null
    /** What the action changed (negative = taken out), null when the item was created. */
    change: number | null
    actor: Person | null
    createdAt: string
}

/** Link to a document, e.g. a maintenance manual; the server only stores http(s), safe to link. */
type DocumentLink = {
    title: string | null
    url: string
}

/** The colours of task categories (TaskCategoryColor of the backend), drawn as shades of the Tailwind colour of the same name. */
type TaskCategoryColor = 'BLUE' | 'ORANGE' | 'EMERALD' | 'VIOLET' | 'AMBER' | 'PINK' | 'CYAN' | 'RED' | 'LIME' | 'INDIGO' | 'FUCHSIA' | 'STONE'

/** Category of tasks, e.g. "Rumpf"; kept by maintenance administrators. */
type TaskCategory = {
    id: string
    name: string
    color: TaskCategoryColor
    position: number
    /** How many tasks and templates name it, they lose it when it is deleted. */
    taskCount: number
    templateCount: number
}

type TaskCategoryRef = {
    id: string
    name: string
    color: TaskCategoryColor
}

type TaskTemplate = {
    id: string
    title: string
    description: string | null
    documents: DocumentLink[]
    /** The templates of activities (/events/task-templates) have neither level nor category nor aircraftTypes, but types. */
    level: SkillLevel
    durationMinutes: number | null
    /** The template applies to aircraft/equipment of this category … */
    category: EquipmentCategory
    /** … and of these types of it, empty means every type of the category. */
    aircraftTypes: string[]
    /** Only of activities: the types it is for, empty means every type. */
    types?: { id: string, name: string }[]
    checklist: string[]
    /** Optional category, the tasks created from the template take it over. */
    taskCategory: TaskCategoryRef | null
    /** Templates whose tasks have to be done first; tasks created from the template take over the order. */
    prerequisites: { id: string, title: string }[]
}

type TaskTemplateInput = Omit<TaskTemplate, 'id' | 'taskCategory' | 'prerequisites' | 'types'> & { taskCategoryId: string | null, prerequisiteIds: string[] }

/** Another task a task waits for. */
type TaskRef = { id: string, title: string, status: TaskStatus }

/** Tasks of activities (/events/<id>/tasks) have no aircraft, visit, level, defect and sign-off (null), but assignees. */
type TaskSummary = {
    id: string
    aircraftId: string | null
    /** Workshop visit whose board shows the task, null for the board without period. */
    workshopId: string | null
    templateId: string | null
    title: string
    description: string | null
    level: SkillLevel | null
    status: TaskStatus
    durationMinutes: number | null
    deadline: string | null
    fromTemplate: boolean
    defect: { id: string, title: string, status: DefectStatus } | null
    checklistTotal: number
    checklistDone: number
    noteCount: number
    doneBy: Person | null
    doneAt: string | null
    signedBy: Person | null
    signedAt: string | null
    taskCategory: TaskCategoryRef | null
    /** What has to be done first; the task is blocked while one of them is not DONE (isTaskBlocked). */
    prerequisites: TaskRef[]
    /** Only on the boards of activities: organizers who take care of it. */
    assignees?: Person[]
}

type ChecklistItem = {
    id: string
    text: string
    done: boolean
    doneBy: Person | null
    doneAt: string | null
}

type TaskNote = {
    id: string
    content: string
    author: Person | null
    createdAt: string
    deletable: boolean
}

type TaskHistoryEntry = {
    id: string
    action: TaskHistoryAction
    actor: Person | null
    createdAt: string
}

type TaskDetail = Omit<TaskSummary, 'templateId' | 'checklistTotal' | 'checklistDone' | 'noteCount'> & {
    aircraftLabel: string | null
    /** Documents of the template as they are now, changed there only. */
    templateDocuments: DocumentLink[]
    /** Documents of the task itself. */
    documents: DocumentLink[]
    aircraftType: string | null
    aircraftCategory: EquipmentCategory | null
    checklist: ChecklistItem[]
    notes: TaskNote[]
    materials: MaterialUsage[]
    history: TaskHistoryEntry[]
}

type TaskInput = {
    title: string
    description: string | null
    documents: DocumentLink[]
    level: SkillLevel
    durationMinutes: number | null
    deadline: string | null
    defectId: string | null
    workshopId: string | null
    checklist: string[]
    taskCategoryId: string | null
    /** Tasks of the same aircraft that have to be done first. */
    prerequisiteIds: string[]
}

/** Entry of the defect book; belongs to an aircraft or other equipment, not to a workshop visit. */
type Defect = {
    id: string
    aircraftId: string
    /** Registration and type, for lists across all aircraft. */
    aircraftLabel: string
    aircraftType: string
    aircraftCategory: EquipmentCategory
    title: string
    description: string | null
    priority: DefectPriority
    /** Optional; when it was chosen it preset the priority, which stays the defect's own. */
    classification?: { id: string, name: string } | null
    status: DefectStatus
    reportedBy: Person | null
    reportedAt: string
    /** Who closed it (DONE or REJECTED). */
    doneBy: Person | null
    doneAt: string | null
    signedBy: Person | null
    signedAt: string | null
    assignees: Person[]
    assignedToMe: boolean
    commentCount: number
    task: { id: string, title: string, status: TaskStatus } | null
    editable: boolean
    deletable: boolean
    /** Where it is on the schema of the aircraft, null without. */
    location?: DefectLocation | null
    /** The caller may set, change or remove the location (every member until it is signed off). */
    locatable?: boolean
}

type DefectEvent = {
    id: string
    action: DefectEventAction
    content: string | null
    actor: Person | null
    /** The user an assignment is about. */
    subject: Person | null
    createdAt: string
    deletable: boolean
}

type DefectDetail = {
    defect: Defect
    events: DefectEvent[]
    materials: MaterialUsage[]
    photos: DefectPhoto[]
    /** The schema of the aircraft, null without. */
    schema?: AircraftSchema | null
}

/** A photo of a defect; deletable: the uploader and maintenance administrators until it is signed off. */
type DefectPhoto = {
    id: string
    filename: string | null
    contentType: string
    size: number
    uploadedBy: Person | null
    uploadedAt: string
    deletable: boolean
}

type DefectInput = {
    title: string
    description: string | null
    priority: DefectPriority
    /** null keeps the assignees; only maintenance administrators change them. */
    assigneeIds: string[] | null
    /** null = none; replaced like the other fields when editing. */
    classificationId?: string | null
    /** Only when reporting; changed afterwards with PUT/DELETE /maintenance/defects/{id}/location. */
    location?: DefectLocation | null
}

/** A classification of defects kept by maintenance administrators; choosing it presets the priority. */
type DefectClassification = {
    id: string
    name: string
    priority: DefectPriority
    /** Defects that have it (deleting it leaves them without). */
    defectCount: number
}

/**
 * WINCH_BOOK: a day of the winch book, written and kept up to date by the winch book. CHANGE: a record of the equipment
 * that was changed or deleted, written by the application (read only). FLIGHT_OPS: a day of the flight operations,
 * written by them without equipment (read only). INCIDENT is the only kind written by hand without equipment.
 */
type LogbookKind = 'REPAIR' | 'MAINTENANCE' | 'WINCH_BOOK' | 'CHANGE' | 'INCIDENT' | 'FLIGHT_OPS'

/** What happened to the record of a CHANGE entry; its summary is the subject (title, for checklists the ChecklistKind). */
type LogbookChangeAction = 'CHECKLIST_CHANGED' | 'CHECKLIST_DELETED' | 'CHECKLIST_DISCARDED' | 'DEFECT_DELETED' | 'TASK_DELETED'

/**
 * A line of a change: a field with its value before and after (null = not there). Fields: item (of a checklist; after
 * is its result when a checklist of today or a task was deleted), approvalRequired, description, status, priority.
 */
type LogbookChangeLine = { field: string, before: string | null, after: string | null }

/** Material of the inventory used for an entry; itemId/counting are null once the item was deleted (the name stays). */
type LogbookMaterial = {
    id: string
    itemId: string | null
    name: string
    unit: string | null
    counting: InventoryCounting | null
    /** Units booked out of the stock (items counted as COUNT), null for fill levels. */
    quantity: number | null
}

type LogbookPhoto = {
    id: string
    filename: string | null
    contentType: string
    size: number
    uploadedBy: Person | null
    uploadedAt: string
    deletable: boolean
}

/** An entry of the logbook, of an aircraft or equipment or without (aircraftId null); date as YYYY-MM-DD. */
type LogbookEntry = {
    id: string
    version: number
    aircraftId: string | null
    aircraftLabel: string | null
    date: string
    kind: LogbookKind
    summary: string
    details: string | null
    performers: Person[]
    materials: LogbookMaterial[]
    defects: { id: string, title: string, status: DefectStatus, signed: boolean }[]
    photos: LogbookPhoto[]
    createdBy: Person | null
    createdAt: string
    updatedBy: Person | null
    updatedAt: string | null
    editable: boolean
    deletable: boolean
    /** Written by the winch book: the day (= date) is changed there. */
    winchBook: boolean
    /** Written by the winch book: an incident of the day used material that does not work together. */
    incompatibleMaterial: boolean
    /** Entries of the kind CHANGE: what happened to the record and its lines; null otherwise. */
    change: { action: LogbookChangeAction, lines: LogbookChangeLine[] } | null
    /** Written by the flight operations: their day (yyyy-MM-dd); null otherwise. */
    flightOpsDate: string | null
}

/** A material line: id keeps a line of the entry, itemId adds one; quantity for items counted as COUNT. */
type LogbookMaterialInput = { id: string | null, itemId: string | null, quantity: number | null }

type LogbookEntryInput = {
    /** null: without equipment, incidents only. */
    aircraftId: string | null
    date: string
    kind: LogbookKind
    summary: string
    details: string | null
    performerIds: string[]
    materials: LogbookMaterialInput[]
    defectIds: string[]
    /** Reports the linked defects that are still open as done. */
    markDefectsDone: boolean
    version: number | null
}

export type {
    AircraftManual, DefectPhoto,
    SchemaEngine, SchemaTail, SchemaWingPosition, SchemaWingSpan, SchemaSeats, SchemaLandingGear, AircraftSchema, SchemaView, DefectZone, DefectLocation, SchemaPin,
    LogbookKind, LogbookChangeAction, LogbookChangeLine, LogbookMaterial, LogbookPhoto, LogbookEntry, LogbookMaterialInput, LogbookEntryInput,
    SkillLevel, TaskStatus, DefectPriority, DefectStatus, TaskHistoryAction, Person,
    EquipmentCategory, Aircraft, AircraftInput, AircraftTypeOption, WorkshopSlot, WorkshopSlotInput,
    InventoryKind, InventoryCounting, InventoryStockStatus, InventoryHistoryAction, InventoryStock, InventoryItem, MaterialUsage, InventoryItemInput, InventoryHistoryEntry,
    DocumentLink, TaskCategory, TaskCategoryColor, TaskCategoryRef, TaskTemplate, TaskTemplateInput, TaskSummary, TaskRef, ChecklistItem, TaskNote, TaskHistoryEntry,
    TaskDetail, TaskInput, Defect, DefectInput, DefectEventAction, DefectEvent, DefectDetail, DefectClassification }
