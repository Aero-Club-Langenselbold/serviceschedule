<template>
  <svg
    ref="svg" :viewBox="drawing.viewBox" class="block h-auto w-full select-none" :class="{ selectable }"
    role="img" :aria-label="label" :data-schema-view="view"
  >
    <path
      v-for="shape in drawing.shapes" :key="shape.zone" :d="shape.d"
      class="zone" :class="[shape.kind, { active: activeZone === shape.zone }]" :data-zone="shape.zone"
      :role="selectable ? 'button' : undefined" :tabindex="selectable ? 0 : undefined"
      :aria-label="selectable ? zoneLabel(shape.zone) : undefined"
      @click="pick(shape.zone, $event)" @keydown.enter.prevent="pickCenter(shape.zone)" @keydown.space.prevent="pickCenter(shape.zone)"
    >
      <title>{{ zoneLabel(shape.zone) }}</title>
    </path>
    <g
      v-for="pin in placedPins" :key="pin.id" class="pin" :class="[pin.color, { interactive: pinsInteractive, approximate: pin.approximate }]"
      :transform="`translate(${pin.x} ${pin.y})`" :data-pin="pin.id"
      :role="pinsInteractive ? 'button' : undefined" :tabindex="pinsInteractive ? 0 : undefined" :aria-label="pin.label"
      @click.stop="pinsInteractive && emit('pin', pin.id)" @keydown.enter.prevent="pinsInteractive && emit('pin', pin.id)"
    >
      <title>{{ pin.label }}</title>
      <circle :r="pinRadius * 1.9" class="halo" />
      <circle :r="pinRadius" class="dot" />
    </g>
  </svg>
</template>

<script lang="ts" setup>
import type { AircraftSchema, DefectLocation, DefectZone, SchemaPin, SchemaView } from '~/types/maintenance'
import { locationAt, placeLocation, schemaDrawing, zoneCenter } from '~/composables/useAircraftSchema'

/**
 * One view of the schematic drawing of an aircraft with pins. selectable: a click (or Enter on a part) picks a location;
 * pinsInteractive: a click on a pin reports it (e.g. to open its defect).
 */
const props = withDefaults(defineProps<{
  schema: AircraftSchema
  view: SchemaView
  pins?: SchemaPin[]
  selectable?: boolean
  pinsInteractive?: boolean
  activeZone?: DefectZone | null
  name?: string
  /** Larger pins for a small drawing. */
  pinScale?: number
}>(), { pins: () => [], selectable: false, pinsInteractive: false, activeZone: null, name: '', pinScale: 1 })
const emit = defineEmits<{ pick: [location: DefectLocation], pin: [id: string] }>()

const { t } = useI18n()
const { zoneLabel, viewLabel } = useAircraftSchema()
const svg = useTemplateRef<SVGSVGElement>('svg')

const drawings = computed(() => schemaDrawing(props.schema))
const drawing = computed(() => drawings.value[props.view])
const label = computed(() => t('maintenance.schema.drawing', { name: props.name, view: viewLabel(props.view) }))

// the same size on every view: a share of the width of the picture
const pinRadius = computed(() => Number(drawing.value.viewBox.split(' ')[2]) * 0.009 * props.pinScale)
const placedPins = computed(() => props.pins
  .filter(pin => pin.location.view === props.view)
  .map((pin) => {
    const placed = placeLocation(drawings.value, pin.location)
    return placed ? { ...pin, x: placed.x, y: placed.y, approximate: placed.approximate } : null
  })
  .filter(pin => pin !== null))

const pick = (zone: DefectZone, event: MouseEvent) => {
  if (!props.selectable) {
    return
  }
  const matrix = svg.value?.getScreenCTM?.()
  if (!matrix || !svg.value) {
    pickCenter(zone)
    return
  }
  const point = new DOMPoint(event.clientX, event.clientY).matrixTransform(matrix.inverse())
  const location = locationAt(drawings.value, props.view, zone, [point.x, point.y])
  if (location) {
    emit('pick', location)
  }
}

const pickCenter = (zone: DefectZone) => {
  if (props.selectable) {
    emit('pick', zoneCenter(props.view, zone))
  }
}
</script>

<style scoped>
.zone {
  fill: var(--ui-bg);
  stroke: var(--ui-text-muted);
  stroke-width: 1px;
  stroke-linejoin: round;
  vector-effect: non-scaling-stroke;
  transition: fill 0.1s;
}
.zone.control {
  fill: var(--ui-bg-accented);
}
.zone.canopy {
  fill: color-mix(in oklab, var(--ui-info) 18%, var(--ui-bg));
}
.zone.engine {
  fill: color-mix(in oklab, var(--ui-text-muted) 25%, var(--ui-bg));
}
.zone.gear {
  fill: color-mix(in oklab, var(--ui-text-muted) 55%, var(--ui-bg));
}
.selectable .zone {
  cursor: crosshair;
}
.selectable .zone:hover,
.selectable .zone:focus-visible {
  fill: color-mix(in oklab, var(--ui-primary) 22%, var(--ui-bg));
  outline: none;
}
.zone.active {
  fill: color-mix(in oklab, var(--ui-primary) 30%, var(--ui-bg));
}
.pin .dot {
  stroke: var(--ui-bg);
  stroke-width: 2px;
  vector-effect: non-scaling-stroke;
}
.pin .halo {
  fill-opacity: 0.2;
}
.pin.interactive {
  cursor: pointer;
}
.pin.interactive:focus-visible {
  outline: none;
}
.pin.interactive:hover .halo,
.pin.interactive:focus-visible .halo {
  fill-opacity: 0.45;
}
.pin.approximate .dot {
  stroke-dasharray: 2 2;
}
.pin.primary .dot, .pin.primary .halo { fill: var(--ui-primary); }
.pin.error .dot, .pin.error .halo { fill: var(--ui-error); }
.pin.warning .dot, .pin.warning .halo { fill: var(--ui-warning); }
.pin.info .dot, .pin.info .halo { fill: var(--ui-info); }
.pin.neutral .dot, .pin.neutral .halo { fill: var(--ui-text-dimmed); }
</style>
