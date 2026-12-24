import type { DefectClassification, DefectPriority } from '~/types/maintenance'
import { NO_SELECTION } from '~/composables/useMaintenance'

/**
 * The classifications of defects of the club (e.g. Lackschäden, Unklar, Piloteninfos), kept by maintenance administrators.
 * Choosing one in a defect form presets the priority; the defect keeps its own priority. Shared by the forms of a page,
 * loaded once (load(true) reads them again).
 */
export function useDefectClassifications() {
    const { t } = useI18n()
    const { uses } = useClubsStore()
    const classifications = useState<DefectClassification[]>('defectClassifications', () => [])
    const loaded = useState<boolean>('defectClassificationsLoaded', () => false)

    const load = async (force = false) => {
        if ((loaded.value && !force) || !uses('DEFECTS')) {
            return
        }
        const { data, error } = await useAPI<DefectClassification[]>('/maintenance/defect-classifications', { method: 'GET' })
        if (!error.value) {
            classifications.value = data.value ?? []
            loaded.value = true
        }
    }

    /** For a USelect: "none" first; the one a defect still has is offered even when it is gone from the list. */
    const classificationItems = (current?: { id: string, name: string } | null) => [
        { label: t('maintenance.classification.none'), value: NO_SELECTION },
        ...classifications.value.map(classification => ({
            label: `${classification.name} (${t(`maintenance.priority.${classification.priority}`)})`, value: classification.id
        })),
        ...(current && !classifications.value.some(classification => classification.id === current.id) ? [{ label: current.name, value: current.id }] : [])
    ]

    /** The priority a classification presets; null for none or an unknown one. */
    const presetPriority = (id: string | null | undefined): DefectPriority | null =>
        classifications.value.find(classification => classification.id === id)?.priority ?? null

    return { classifications, load, classificationItems, presetPriority }
}
