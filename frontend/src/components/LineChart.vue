<script setup lang="ts">
import { computed } from 'vue'
import { fmtNumber } from '@/utils/format'

const props = withDefaults(defineProps<{ points: { x: string; y: number | null }[]; color?: string }>(), {
  color: '#5b6cff',
})

const W = 800
const H = 220
const PAD = 12

const pts = computed(() => props.points.filter((p): p is { x: string; y: number } => p.y != null))
const min = computed(() => Math.min(...pts.value.map((p) => p.y)))
const max = computed(() => Math.max(...pts.value.map((p) => p.y)))

const path = computed(() => {
  if (pts.value.length < 2) return ''
  const span = max.value - min.value || 1
  return pts.value
    .map((p, i) => {
      const x = PAD + (i / (pts.value.length - 1)) * (W - 2 * PAD)
      const y = H - PAD - ((p.y - min.value) / span) * (H - 2 * PAD)
      return `${x.toFixed(1)},${y.toFixed(1)}`
    })
    .join(' ')
})
</script>

<template>
  <div>
    <p v-if="pts.length < 2" class="py-12 text-center text-sm text-muted">
      Недостатньо даних для графіка (потрібно щонайменше 2 точки). Історія накопичується з кожним запуском <code>refresh</code>.
    </p>
    <template v-else>
      <svg :viewBox="`0 0 ${W} ${H}`" class="h-56 w-full" preserveAspectRatio="none">
        <polyline :points="path" fill="none" :stroke="color" stroke-width="2" vector-effect="non-scaling-stroke" />
      </svg>
      <div class="mt-1 flex justify-between text-xs text-muted">
        <span>{{ pts[0].x }}</span>
        <span>мін {{ fmtNumber(min) }} · макс {{ fmtNumber(max) }}</span>
        <span>{{ pts[pts.length - 1].x }}</span>
      </div>
    </template>
  </div>
</template>
