package de.ct.manager.schedule.winch;

/** How a question of an incident type is answered. */
public enum WinchAnswerType {
    /** Free text. */
    TEXT,
    /** Yes or no, stored as YES/NO. */
    YES_NO,
    /** A number (decimals allowed). */
    NUMBER,
    /** One of the options of the question. */
    CHOICE
}
