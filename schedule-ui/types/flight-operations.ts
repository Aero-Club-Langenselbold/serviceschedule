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
/** A rope in use with its fixed position. */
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

/** The sections of the tab "Betrieb" of the settings. */
type OperationsSettingsSection = 'roles' | 'directions' | 'contacts' | 'documents' | 'ropePositions'

export type {
  ContactKind, OperationsAccess, OperationsContact, OperationsDirection, OperationsDocument, OperationsRope, OperationsRoleSettings, OperationsSector,
  OperationsSettings, OperationsSettingsSection, RopeAssignment, RopePosition, ServiceRef
}
