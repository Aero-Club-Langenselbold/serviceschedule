import type { ForecastStep, ModelChoice, Timeline, WeatherModel, Wind } from '~/types/flight-preparation'

/** Names of the models, the same in every language. */
export const MODEL_NAMES: Record<WeatherModel, string> = { ICON_D2: 'ICON-D2', ICON_EU: 'ICON-EU' }

export const MODEL_CHOICES: readonly ModelChoice[] = ['AUTO', 'ICON_D2', 'ICON_EU']

type ForecastView = { wind: boolean, height: number, model: ModelChoice }
const VIEW_KEY = 'flightPreparation.forecast'
const DEFAULT_VIEW: ForecastView = { wind: false, height: 0, model: 'AUTO' }

const storedView = (): ForecastView => {
  try {
    const view = { ...DEFAULT_VIEW, ...JSON.parse(localStorage.getItem(VIEW_KEY) ?? 'null') }
    return { wind: view.wind === true, height: Number(view.height) || 0, model: MODEL_CHOICES.includes(view.model) ? view.model : 'AUTO' }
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

/** The hours there is a forecast for, shared by the map and what stands around it; the chosen view stays on the device. */
export function useForecast() {
  const timeline = useState<Timeline | null>('flightForecastTimeline', () => null)
  const failed = useState('flightForecastFailed', () => false)
  const at = useState<string | null>('flightForecastAt', () => null)
  const view = useState<ForecastView>('flightForecastView', storedView)
  watch(view, value => localStorage.setItem(VIEW_KEY, JSON.stringify(value)), { deep: true })

  const steps = computed<ForecastStep[]>(() => timeline.value?.steps ?? [])
  const index = computed(() => Math.max(0, steps.value.findIndex(step => step.at === at.value)))
  const step = computed(() => steps.value[index.value] ?? null)
  const available = computed(() => !!timeline.value && timeline.value.problem !== 'OFF')

  const load = async () => {
    const model = view.value.model
    const { data, error } = await useAPI<Timeline>('/flight-preparation/forecast', { method: 'GET', query: { model } })
    if (model !== view.value.model) return
    failed.value = !!error.value || !data.value
    if (!data.value) return
    timeline.value = data.value
    // an hour that is over or beyond this model: the nearest one that is left
    if (!data.value.steps.some(({ at: other }) => other === at.value)) {
      const wanted = at.value ? Date.parse(at.value) : 0
      at.value = data.value.steps.reduce<string | null>((best, { at: other }) => best !== null && Math.abs(Date.parse(best) - wanted) <= Math.abs(Date.parse(other) - wanted) ? best : other, null)
    }
  }
  return { timeline, failed, at, view, steps, index, step, available, load }
}
