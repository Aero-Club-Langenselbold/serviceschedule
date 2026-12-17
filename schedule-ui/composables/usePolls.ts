import type { Poll, PollChange, PollList, PollOption } from '~/types/poll'

/** Time limits to choose from, in seconds; the backend takes 30 seconds to a day. */
export const POLL_DURATIONS = [30, 60, 120, 300, 600, 1800]
/** The result of an anonymous poll with fewer ballots tells a lot about the single votes. */
export const ANONYMITY_MIN_BALLOTS = 3

/** The votes outside of the application have to be entered before the result is known and the event can end. */
export const needsExternalVotes = (poll: Poll) => poll.status === 'CLOSED' ? !poll.result : poll.status === 'OPEN' && !!poll.management?.external

/** Open polls first, then the closed ones, the last one closed on top. Drafts are for the management only. */
export const pollsForParticipants = (polls: Poll[]) => [
  ...polls.filter(poll => poll.status === 'OPEN'),
  ...polls.filter(poll => poll.status === 'CLOSED').sort((a, b) => Date.parse(b.closedAt!) - Date.parse(a.closedAt!))
]

/** Whether so many votes of the answers fit on the ballots: every ballot has one to maxChoices answers or only the abstention (backend: PollService#isPossible). */
export const isPossibleCount = (poll: Poll, ballots: number, votes: number[]) => {
  const abstentions = poll.options.reduce((sum, option, index) => option.kind === 'ABSTAIN' ? sum + votes[index]! : sum, 0)
  const choosing = ballots - abstentions
  const choices = votes.reduce((sum, count) => sum + count, 0) - abstentions
  return choosing >= 0 && choosing <= choices && choices <= choosing * poll.maxChoices && poll.options.every((option, index) => option.kind === 'ABSTAIN' || votes[index]! <= choosing)
}

/** The polls of an event with the time of the server, which the countdowns use as the clock of a device may be wrong. */
export function usePolls(eventId: string) {
  const path = `/events/${eventId}/polls`
  const polls = ref<Poll[]>([])
  /** server time minus the one of the device, in milliseconds */
  const offset = ref(0)
  let latest = 0

  const take = (list: PollList) => {
    const time = Date.parse(list.serverTime)
    // an answer may be overtaken by a later one
    if (time < latest) return
    latest = time
    offset.value = time - Date.now()
    polls.value = list.polls
  }

  const load = async () => {
    const { data, error } = await useAPI<PollList>(path, { method: 'GET' })
    if (!error.value && data.value) take(data.value)
  }

  const change: PollChange = async (url, method, body) => {
    const { data, error } = await useAPI<PollList>(`${path}${url}`, { method, body })
    if (error.value || !data.value) {
      // what is shown is out of date, or the answer got lost on the way after it was saved
      await load()
      return error.value?.statusCode ?? 500
    }
    take(data.value)
    return null
  }

  return { polls, offset, load, change }
}

/** Texts of the polls. */
export function usePollTexts() {
  const { t, locale } = useI18n()

  const optionLabel = (option: PollOption) => option.kind === 'CUSTOM' ? option.label! : t(`events.polls.kind.${option.kind}`)
  const optionLabels = (poll: Poll, ids: string[]) => poll.options.filter(option => ids.includes(option.id)).map(optionLabel).join(', ')

  /** "1 h 30 min" */
  const formatDuration = (seconds: number) => [
    [Math.floor(seconds / 3600), 'hours'], [Math.floor(seconds / 60) % 60, 'minutes'], [seconds % 60, 'seconds']
  ].filter(([n]) => n).map(([n, unit]) => t(`events.polls.duration.${unit}`, { n })).join(' ')

  /** One decimal, as a third would otherwise look like a rounding error. */
  const formatShare = (votes: number, base: number) => t('events.polls.result.percent', {
    value: (base ? votes / base * 100 : 0).toLocaleString(locale.value, { minimumFractionDigits: 1, maximumFractionDigits: 1 })
  })

  return { optionLabel, optionLabels, formatDuration, formatShare }
}
