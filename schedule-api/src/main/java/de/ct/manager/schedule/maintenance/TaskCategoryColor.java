package de.ct.manager.schedule.maintenance;

/**
 * The colours a task category can have, in the order new categories get them (the least used first), so neighbours differ
 * clearly. The UI draws them as shades of the Tailwind colour of the same name; teal is left out (primary colour).
 * Stored as the name (check constraint of V4.32).
 */
public enum TaskCategoryColor {
    BLUE, ORANGE, EMERALD, VIOLET, AMBER, PINK, CYAN, RED, LIME, INDIGO, FUCHSIA, STONE
}
