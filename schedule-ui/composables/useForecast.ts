import type { ForecastStep, LegendStep, ModelChoice, ThermalLayer, ThermalTimeline, Timeline, WeatherModel, Wind } from '~/types/flight-preparation'

/** Names of the models, the same in every language. */
export const MODEL_NAMES: Record<WeatherModel, string> = { ICON_D2: 'ICON-D2', ICON_EU: 'ICON-EU' }

export const MODEL_CHOICES: readonly ModelChoice[] = ['AUTO', 'ICON_D2', 'ICON_EU']

export const THERMAL_LAYERS: readonly ThermalLayer[] = ['CLIMB', 'CEILING', 'CLOUD_BASE', 'COVER', 'HINTS']

/** thermal: the thermal map that is shown, null = none. */
type ForecastView = { wind: boolean, height: number, model: ModelChoice, thermal: ThermalLayer | null }
const VIEW_KEY = 'flightPreparation.forecast'
const DEFAULT_VIEW: ForecastView = { wind: false, height: 0, model: 'AUTO', thermal: null }

const storedView = (): ForecastView => {
  try {
    const view = { ...DEFAULT_VIEW, ...JSON.parse(localStorage.getItem(VIEW_KEY) ?? 'null') }
    return { wind: view.wind === true, height: Number(view.height) || 0, model: MODEL_CHOICES.includes(view.model) ? view.model : 'AUTO', thermal: THERMAL_LAYERS.includes(view.thermal) ? view.thermal : null }
  } catch {
    return { ...DEFAULT_VIEW }
  }
}

/** The day of a time on this device, e.g. to put the hours of a day together. */
export function forecastDay(instant: string) {
  return new Date(instant).toDateString()
}

/** "Mi., 30.12." */
export function formatForecastDay(instant: string, locale: string) {
  return new Date(instant).toLocaleDateString(locale, { weekday: 'short', day: '2-digit', month: '2-digit' })
}

/** "14:00" on this device */
export function formatHour(instant: string, locale: string) {
  return new Date(instant).toLocaleTimeString(locale, { hour: '2-digit', minute: '2-digit', hourCycle: 'h23' })
}

/** "240° / 12 kt"; calm has no direction. */
export function formatWind(wind: Wind | null | undefined) {
  if (!wind) return '–'
  const speed = Math.round(wind.speed)
  return speed ? `${formatCourse(wind.from)} / ${speed} kt` : '0 kt'
}

/** "0,5–1 m/s" for a colour of the legend; the first one reaches down to nothing, the last one has no end. */
export function formatLegendRange(legend: LegendStep[], index: number, unit: string, locale: string) {
  const text = (value: number) => value.toLocaleString(locale)
  const from = legend[index]!.from!
  const to = legend[index + 1]?.from
  return `${to == null ? `≥ ${text(from)}` : from < 0.1 ? `< ${text(to)}` : `${text(from)}–${text(to)}`} ${unit}`
}

/** The hours there is a forecast for, shared by the map and what stands around it; the chosen view stays on the device. */
export function useForecast() {
  const timeline = useState<Timeline | null>('flightForecastTimeline', () => null)
  const failed = useState('flightForecastFailed', () => false)
  const thermals = useState<ThermalTimeline | null>('flightThermalTimeline', () => null)
  const thermalsFailed = useState('flightThermalsFailed', () => false)
  const at = useState<string | null>('flightForecastAt', () => null)
  const view = useState<ForecastView>('flightForecastView', storedView)
  watch(view, value => localStorage.setItem(VIEW_KEY, JSON.stringify(value)), { deep: true })

  /** Of the wind and of the thermal maps, which reach further when a single model was chosen for the wind. */
  const steps = computed<ForecastStep[]>(() => {
    const wind = timeline.value?.steps ?? []
    const known = new Set(wind.map(({ at: hour }) => hour))
    const more = (thermals.value?.steps ?? []).filter(({ at: hour }) => !known.has(hour)).map(({ at: hour, model }) => ({ at: hour, model }))
    return more.length ? [...wind, ...more].sort((a, b) => Date.parse(a.at) - Date.parse(b.at)) : wind
  })
  const index = computed(() => Math.max(0, steps.value.findIndex(step => step.at === at.value)))
  const step = computed(() => steps.value[index.value] ?? null)
  const windAvailable = computed(() => !!timeline.value && timeline.value.problem !== 'OFF')
  const thermalsAvailable = computed(() => !!thermals.value && thermals.value.problem !== 'OFF')
  const available = computed(() => windAvailable.value || thermalsAvailable.value)
  /** The thermal map of the chosen hour; none in the evening and at night. */
  const thermalStep = computed(() => thermals.value?.steps.find(({ at: hour }) => hour === step.value?.at) ?? null)

  const load = async () => {
    const model = view.value.model
    const [{ data, error }, thermal] = await Promise.all([
      useAPI<Timeline>('/flight-preparation/forecast', { method: 'GET', query: { model } }),
      useAPI<ThermalTimeline>('/flight-preparation/thermals', { method: 'GET' })
    ])
    if (model !== view.value.model) return
    thermalsFailed.value = !!thermal.error.value || !thermal.data.value
    if (thermal.data.value) thermals.value = thermal.data.value
    failed.value = !!error.value || !data.value
    if (data.value) timeline.value = data.value
    // an hour that is over or beyond this model: the nearest one that is left
    if (!steps.value.some(({ at: other }) => other === at.value)) {
      const wanted = at.value ? Date.parse(at.value) : 0
      at.value = steps.value.reduce<string | null>((best, { at: other }) => best !== null && Math.abs(Date.parse(best) - wanted) <= Math.abs(Date.parse(other) - wanted) ? best : other, null)
    }
  }
  return { timeline, failed, thermals, thermalsFailed, thermalStep, at, view, steps, index, step, available, windAvailable, thermalsAvailable, load }
}
