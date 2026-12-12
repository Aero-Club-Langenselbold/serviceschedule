import { helpTopics } from '~/help/topics'
import { HELP_SECTIONS, type HelpLanguage, type HelpTopic } from '~/types/help'

/**
 * The help topics in the language of the user interface that the reader may open: all once signed in, else only the ones
 * about signing in. Imports every text, so use it only in what is loaded with the help (pages/help, panel-body.vue).
 */
export function useHelpTopics() {
  const { locale } = useI18n()
  const { isLoggedIn } = storeToRefs(useUserStore())
  const language = computed<HelpLanguage>(() => locale.value === 'en' ? 'en' : 'de')
  const topics = computed(() => helpTopics(language.value).filter(topic => isLoggedIn.value || topic.public))

  const find = (id: string) => topics.value.find(topic => topic.id === id)
  const bySection = (items: HelpTopic[]) => HELP_SECTIONS
    .map(section => ({ section, topics: items.filter(topic => topic.section === section) }))
    .filter(group => group.topics.length)

  return { language, topics, find, bySection }
}
