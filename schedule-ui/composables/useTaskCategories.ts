import type { TaskCategory, TaskCategoryColor, TaskCategoryRef } from '~/types/maintenance'
import { NO_SELECTION } from '~/composables/useMaintenance'

/** In the order new categories get them (TaskCategoryColor of the backend); teal is the primary colour and left out. */
export const TASK_CATEGORY_COLORS: TaskCategoryColor[] = ['BLUE', 'ORANGE', 'EMERALD', 'VIOLET', 'AMBER', 'PINK', 'CYAN', 'RED', 'LIME', 'INDIGO', 'FUCHSIA', 'STONE']

/**
 * The shades of the colour of a category as CSS variables, for classes like `bg-(--category-50)`: 50 the background of
 * a card, 100 of a badge, 200 lines, 400 hover, 500 the strip and dot, 800 text. The Tailwind colours are all there
 * (`theme(static)` in main.css), so the name can be built here. Without category nothing is set.
 */
export const taskCategoryStyle = (category: { color?: TaskCategoryColor | null } | null | undefined): Record<string, string> => {
  const color = category?.color && TASK_CATEGORY_COLORS.includes(category.color) ? category.color.toLowerCase() : null
  return color
    ? Object.fromEntries([50, 100, 200, 400, 500, 800].map(shade => [`--category-${shade}`, `var(--color-${color}-${shade})`]))
    : {}
}

/** "Rumpf · Reinigen": tasks of different categories often have the same title, so selects name the category first (a long title is cut at its end). */
export const titleWithTaskCategory = (task: { title: string, taskCategory?: { name: string } | null }) =>
  task.taskCategory ? `${task.taskCategory.name} · ${task.title}` : task.title

/** Group of things (templates, tasks) of one category; category null = without category. */
export type TaskCategoryGroup<T> = { category: TaskCategoryRef | null, items: T[] }

/**
 * Groups by category in the order of the categories (as the administrators arranged them), the ones without
 * category last. Empty groups are left out; a category the list does not know (yet) comes after the known ones.
 */
export const groupByTaskCategory = <T extends { taskCategory: TaskCategoryRef | null }>(list: T[], categories: TaskCategory[]): TaskCategoryGroup<T>[] => {
  const order = (category: TaskCategoryRef | null) => {
    if (!category) {
      return Number.MAX_SAFE_INTEGER
    }
    const index = categories.findIndex(known => known.id === category.id)
    return index < 0 ? Number.MAX_SAFE_INTEGER - 1 : index
  }
  const groups = new Map<string, TaskCategoryGroup<T>>()
  for (const item of list) {
    const key = item.taskCategory?.id ?? NO_SELECTION
    if (!groups.has(key)) {
      groups.set(key, { category: item.taskCategory, items: [] })
    }
    groups.get(key)!.items.push(item)
  }
  return [...groups.values()].sort((a, b) => order(a.category) - order(b.category) || (a.category?.name ?? '').localeCompare(b.category?.name ?? ''))
}

/** The two lists of categories: of the maintenance (e.g. Rumpf, Tragflächen) and of the activities (e.g. Verpflegung). */
export type TaskCategoryScope = 'maintenance' | 'events'

/** The categories of tasks of the club, shared by the board, the forms and the templates page. */
export const useTaskCategories = (scope: TaskCategoryScope = 'maintenance') => {
  const { t } = useI18n()
  const categories = useState<TaskCategory[]>(`${scope}.taskCategories`, () => [])

  /** Loads the list anew; false when it could not be loaded. */
  const load = async () => {
    const { data, error } = await useAPI<TaskCategory[]>(`/${scope}/task-categories`, { method: 'GET' })
    if (data.value) {
      categories.value = data.value
    }
    return !error.value
  }

  /** Select items of a form: "no category" first. */
  const items = computed(() => [
    { label: t('maintenance.taskCategories.none'), value: NO_SELECTION },
    ...categories.value.map(category => ({ label: category.name, value: category.id }))
  ])

  return { categories, load, items }
}

/** Filter of a board by category, in the URL (?category=<id>|none), all without it. */
export const useTaskCategoryFilter = (categories: Ref<TaskCategory[]>) => {
  const ALL_CATEGORIES = 'ALL'
  const { t } = useI18n()
  const route = useRoute()
  const router = useRouter()
  const categoryFilter = computed({
    get: () => {
      const chosen = route.query.category
      return typeof chosen === 'string' && (chosen === NO_SELECTION || categories.value.some(category => category.id === chosen)) ? chosen : ALL_CATEGORIES
    },
    set: (value: string) => { router.replace({ query: { ...route.query, category: value === ALL_CATEGORIES ? undefined : value } }) }
  })
  const categoryFilterItems = computed(() => [
    { label: t('maintenance.taskCategories.all'), value: ALL_CATEGORIES },
    ...categories.value.map(category => ({ label: category.name, value: category.id })),
    { label: t('maintenance.taskCategories.without'), value: NO_SELECTION }
  ])
  const matchesCategory = (task: { taskCategory: TaskCategoryRef | null }) => categoryFilter.value === ALL_CATEGORIES
    || (categoryFilter.value === NO_SELECTION ? !task.taskCategory : task.taskCategory?.id === categoryFilter.value)

  return { categoryFilter, categoryFilterItems, matchesCategory }
}
