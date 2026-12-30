<template>
  <figure class="space-y-1" data-wind-triangle>
    <svg
      :viewBox="`${box.left} ${box.top} ${box.width} ${box.height}`" :style="exact ? { width: `${box.width}cm`, height: `${box.height}cm` } : { maxHeight: '22rem' }" class="block w-full max-w-none" role="img"
      :aria-label="$t('flightPrep.drawing.label', { heading: formatCourse(result.heading!), course: formatCourse(result.course!) })"
    >
      <!-- the compass rose, true north on top -->
      <g class="fill-none stroke-neutral-400" stroke-width="0.02">
        <circle :r="ROSE" />
        <line v-for="angle in 36" :key="angle" v-bind="tick((angle - 1) * 10)" />
      </g>
      <g class="fill-neutral-600" font-size="0.32" text-anchor="middle" dominant-baseline="central">
        <text v-for="angle in [0, 90, 180, 270]" :key="angle" :x="at(angle, ROSE + 0.3)[0]" :y="at(angle, ROSE + 0.3)[1]">{{ angle === 0 ? 'N' : String(angle).padStart(3, '0') }}</text>
      </g>
      <g v-for="vector in vectors" :key="vector.key" :class="vector.color" fill="none" stroke-width="0.06" stroke-linecap="round" :data-vector="vector.key">
        <line :x1="vector.from[0]" :y1="vector.from[1]" :x2="vector.to[0]" :y2="vector.to[1]" />
        <polyline v-for="(head, index) in vector.heads" :key="index" :points="head" />
      </g>
      <circle r="0.08" class="fill-neutral-800" />
    </svg>
    <figcaption class="flex flex-wrap gap-x-4 gap-y-1 text-xs text-muted">
      <span v-for="vector in vectors" :key="vector.key" class="flex items-center gap-1"><span aria-hidden="true" :class="vector.text">{{ '›'.repeat(vector.heads.length) }}</span>{{ $t(`flightPrep.drawing.${vector.key}`) }}</span>
      <span data-scale>{{ $t('flightPrep.drawing.scale', { speed: scale }) }}</span>
    </figcaption>
  </figure>
</template>

<script lang="ts" setup>
import type { LegResult } from '~/composables/useNavigation'

/**
 * The wind triangle as it is drawn by hand: true heading with one arrow, course over ground with two, wind with three.
 * One unit is a centimetre; `exact` draws it in that size, so it can be measured on paper.
 */
const props = defineProps<{ result: LegResult, tas: number, windFrom: number, windSpeed: number, exact?: boolean }>()

const ROSE = 2.5
/** what fits on a sheet of A4 */
const WIDEST = 17
const MARGIN = 0.6

type Point = [x: number, y: number]
const at = (course: number, length: number, [x, y]: Point = [0, 0]): Point => {
  const angle = course * Math.PI / 180
  return [x + Math.sin(angle) * length, y - Math.cos(angle) * length]
}
const tick = (angle: number) => {
  const [from, to] = [at(angle, ROSE), at(angle, ROSE - (angle % 90 === 0 ? 0.35 : angle % 30 === 0 ? 0.22 : 0.1))]
  return { x1: from[0], y1: from[1], x2: to[0], y2: to[1] }
}

const cornersAt = (speed: number): [Point, Point] => [at(props.result.heading!, props.tas / speed), at(props.result.course!, props.result.groundSpeed! / speed)]
const boxAt = (speed: number) => {
  const all: Point[] = [[-ROSE - 0.3, -ROSE - 0.3], [ROSE + 0.3, ROSE + 0.3], ...cornersAt(speed)]
  const [xs, ys] = [all.map(([x]) => x), all.map(([, y]) => y)]
  const [left, top] = [Math.min(...xs) - MARGIN, Math.min(...ys) - MARGIN]
  return { left, top, width: Math.max(...xs) + MARGIN - left, height: Math.max(...ys) + MARGIN - top }
}
/** km/h per centimetre: 10 as on the form, more only when it would not fit. */
const scale = computed(() => [10, 20, 50].find(speed => Math.max(boxAt(speed).width, boxAt(speed).height) <= WIDEST) ?? 100)
const box = computed(() => boxAt(scale.value))

/** `count` arrows around the middle of a line. */
const arrows = (from: Point, to: Point, count: number) => {
  const length = Math.hypot(to[0] - from[0], to[1] - from[1])
  if (length < 0.05) return []
  const course = Math.atan2(to[0] - from[0], from[1] - to[1]) * 180 / Math.PI
  // short lines get small arrows
  const size = Math.min(0.28, length / (count + 1))
  return Array.from({ length: count }, (_, index) => {
    const tip = at(course, length / 2 + (index - (count - 1) / 2) * size * 0.8 + size / 2, from)
    return [at(course + 150, size, tip), tip, at(course - 150, size, tip)].map(point => point.map(value => value.toFixed(3)).join(',')).join(' ')
  })
}

const vectors = computed(() => {
  const [air, ground] = cornersAt(scale.value)
  const line = (key: 'heading' | 'course' | 'wind', from: Point, to: Point, count: number, color: string, text: string) => ({ key, from, to, color, text, heads: arrows(from, to, count) })
  return [
    line('heading', [0, 0], air, 1, 'stroke-blue-700', 'text-blue-700'),
    line('course', [0, 0], ground, 2, 'stroke-green-700', 'text-green-700'),
    line('wind', air, ground, 3, 'stroke-red-600', 'text-red-600')
  ]
})
</script>
