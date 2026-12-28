// The operations settings ("Betriebseinstellungen") and the flight operations ("Flugbetrieb"); backend package
// operations (settings, roles) and flightops (the day).

/** What the signed in user may do in the operations (GET /operations/access). */
type OperationsAccess = {
    /** flight directors and operations administrators */
    flightOperations: boolean
    /** flight instructors and operations administrators */
    checklistApproval: boolean
    /** operations administrators */
    settings: boolean
    /** the roles of the member themselves, without what administrators may do anyway */
    flightDirector: boolean
    flightInstructor: boolean
}

type ServiceRef = { id: string, name: string }

/** The services that give the roles of the operations, and every service to choose from. */
type OperationsRoleSettings = {
    flightDirectorServices: ServiceRef[]
    flightInstructorServices: ServiceRef[]
    services: ServiceRef[]
}

type ContactKind = 'CONTACT' | 'EMERGENCY'

/** Where a rope lies; positionId null: nowhere. */
type RopeAssignment = { ropeId: string, positionId: string | null }

type OperationsDirection = { id: string, name: string, ropes: RopeAssignment[] }
type OperationsSector = { id: string, name: string, description: string | null }
type OperationsContact = { id: string, kind: ContactKind, name: string, phone: string | null, note: string | null }
type OperationsDocument = {
    id: string
    title: string
    fileName: string
    contentType: string
    sizeBytes: number
    uploadedBy: { id: string, name: string | null } | null
    uploadedAt: string
}
type RopePosition = { id: string, name: string }
/** A rope in use with its fixed position, which its launches and incidents belong to. */
type OperationsRope = { id: string, name: string, positionId: string | null }

/** GET /operations/settings, also the answer of every change. */
type OperationsSettings = {
    ropePositionsFollowDirection: boolean
    directions: OperationsDirection[]
    sectors: OperationsSector[]
    contacts: OperationsContact[]
    documents: OperationsDocument[]
    ropePositions: RopePosition[]
    ropes: OperationsRope[]
}

type AltitudeUnit = 'FT_MSL' | 'FL'
/** An altitude; a lower limit of null is the ground (GND). */
type Altitude = { value: number, unit: AltitudeUnit }

type FlightOpsEventType = 'STARTED' | 'DIRECTOR_TAKEN_OVER' | 'INSTRUCTOR_SET' | 'SECOND_INSTRUCTOR_SET' | 'DIRECTION_SET' | 'SECTOR_GRANTED' | 'SECTOR_WITHDRAWN' | 'CORRECTED' | 'ENDED' | 'AUTO_ENDED'

/** An event as it was entered; the names are those of the moment it happened. */
type FlightOpsEvent = {
    id: string
    seq: number
    type: FlightOpsEventType
    occurredAt: string
    recordedAt: string
    /** null: the application (the end of the day) */
    recordedBy: string | null
    director: string | null
    /** null of a change of the instructors: nobody any more */
    instructor: string | null
    direction: string | null
    sector: string | null
    lower: Altitude | null
    upper: Altitude | null
    contact: string | null
    /** the release a withdrawal ends, the event a correction corrects */
    refersToId: string | null
    voided: boolean
    automatic: boolean
    comment: string | null
    /** the latest correction of this event */
    correctedById: string | null
}

type OpenRelease = { grantId: string, sectorId: string, sector: string, lower: Altitude | null, upper: Altitude | null, contact: string | null, since: string }

/** A rope with its position ("links") and its name in the direction of now; position null: nowhere. */
type RopeNow = { ropeId: string, name: string, position: string | null }

type OpsPerson = { id: string | null, name: string | null }

/** GET /operations/flight/today and /days/{date}, also the answer of every change. */
type FlightOpsDay = {
    date: string
    today: boolean
    /** whether there are operations that day */
    exists: boolean
    running: boolean
    director: OpsPerson | null
    /** the flight instructor of the day, whom the checklists are assigned to */
    instructor: OpsPerson | null
    /** another one who may give flight orders */
    secondInstructor: OpsPerson | null
    direction: string | null
    directionId: string | null
    openReleases: OpenRelease[]
    events: FlightOpsEvent[]
    ropes: RopeNow[]
    /** the user runs flight operations (flight director or operations administrator), only today */
    operable: boolean
    /** the user is the responsible flight director */
    isDirector: boolean
    /** the user may correct the events of the day */
    correctable: boolean
    directions: RopePosition[]
    sectors: RopePosition[]
    /** only for flight directors and operations administrators */
    contacts: OperationsContact[] | null
    documents: OperationsDocument[] | null
    /** the direction the winch driver set today, it goes before `direction` for the ropes; null without */
    winchDirection: string | null
    /** the flight instructors to choose from; empty for who may neither enter nor correct anything */
    instructors: OpsPerson[]
}

/** The sections of the tab "Betrieb" of the settings. */
type OperationsSettingsSection = 'roles' | 'directions' | 'contacts' | 'documents' | 'ropePositions'

export type {
  Altitude, AltitudeUnit, FlightOpsDay, FlightOpsEvent, FlightOpsEventType, OpenRelease, RopeNow,
  ContactKind, OperationsAccess, OperationsContact, OperationsDirection, OperationsDocument, OperationsRope, OperationsRoleSettings, OperationsSector,
  OperationsSettings, OperationsSettingsSection, RopeAssignment, RopePosition, ServiceRef
}
