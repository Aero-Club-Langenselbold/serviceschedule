import type { Aircraft, AircraftSchema, Defect, SchemaPin } from '~/types/maintenance'
import { schemaDrawing } from '~/composables/useAircraftSchema'

/**
 * The schema of an aircraft and its open defects as pins, for marking a new defect (the others show, so nobody marks the same
 * place twice) and for the damage map. Only aircraft of the category AIRCRAFT have a schema.
 */
export const useDefectLocations = () => {
    const { locationLabel } = useAircraftSchema()
    const { isDefectOpen, priorityColor } = useMaintenance()

    /** Open defects with a location as pins in the colour of their priority. */
    const defectPins = (defects: Defect[], schema: AircraftSchema | null | undefined): SchemaPin[] => {
        const drawing = schema ? schemaDrawing(schema) : null
        return defects
            .filter(defect => isDefectOpen(defect) && defect.location)
            .map(defect => ({
                id: defect.id,
                location: defect.location!,
                color: priorityColor(defect.priority) as SchemaPin['color'],
                label: `${defect.title} – ${locationLabel(defect.location!, drawing)}`
            }))
    }

    const schema = ref<AircraftSchema | null>(null)
    const name = ref('')
    const others = ref<SchemaPin[]>([])

    /** Loads the schema (from the given aircraft if it is among them) and the open defects of the aircraft. */
    const load = async (aircraftId: string | null | undefined, known: Aircraft[] = []) => {
        schema.value = null
        others.value = []
        if (!aircraftId) {
            return
        }
        let aircraft: Aircraft | null = known.find(candidate => candidate.id === aircraftId) ?? null
        if (!aircraft) {
            const { data } = await useAPI<Aircraft>(`/maintenance/aircraft/${encodeURIComponent(aircraftId)}`, { method: 'GET' })
            aircraft = data.value ?? null
        }
        if (aircraft?.category !== 'AIRCRAFT' || !aircraft.schema) {
            return
        }
        schema.value = aircraft.schema
        name.value = aircraft.registration
        const { data } = await useAPI<Defect[]>(`/maintenance/defects?aircraftId=${encodeURIComponent(aircraftId)}`, { method: 'GET' })
        others.value = defectPins(data.value ?? [], aircraft.schema)
    }

    return { schema, name, others, load, defectPins }
}
