package de.ct.manager.schedule.flightprep.aviation;

/** The layers of the airspaces on the map (check constraint of {@code flight_prep_airspace}). */
public enum AirspaceGroup {
    /** Needs a clearance: control zones, class A to D. */
    CONTROLLED,
    /** Prohibited, restricted, danger and temporarily reserved areas. */
    RESTRICTED,
    /** Radio or transponder mandatory, traffic zones of airfields. */
    ZONE,
    /** Gliding sectors and other air sports. */
    GLIDING,
    /** Nearly everywhere, so it covers the others. */
    CLASS_E,
    /** Whole regions without any duty for a glider: flight information regions and sectors. */
    INFORMATION,
    /** Everything else, also what openAIP may add later: shown rather than hidden. */
    OTHER;

    static AirspaceGroup of(String type, String airspaceClass) {
        return switch (type) {
            case "RESTRICTED", "DANGER", "PROHIBITED", "TRA", "TSA", "TFR", "MTA", "MTR", "MRT", "ALERT", "WARNING", "ADIZ" -> RESTRICTED;
            case "TMZ", "RMZ", "TRP", "ATZ", "MATZ", "HTZ", "TIZ", "TIA" -> ZONE;
            case "GLIDING_SECTOR", "AERIAL_SPORT" -> GLIDING;
            case "FIR", "UIR", "ACC", "FIS", "VFR_SECTOR" -> INFORMATION;
            case "CTR", "MCTR" -> CONTROLLED;
            default -> switch (airspaceClass) {
                case "A", "B", "C", "D" -> CONTROLLED;
                case "E" -> CLASS_E;
                default -> switch (type) {
                    case "TMA", "CTA", "AIRWAY", "LTA", "UTA" -> CONTROLLED;
                    default -> OTHER;
                };
            };
        };
    }
}
