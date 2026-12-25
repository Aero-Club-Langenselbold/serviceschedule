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

/** The sections of the tab "Betrieb" of the settings. */
type OperationsSettingsSection = 'roles'

export type { OperationsAccess, OperationsRoleSettings, OperationsSettingsSection, ServiceRef }
