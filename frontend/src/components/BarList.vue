<script setup lang="ts">
import { computed } from 'vue'
import { fmtNumber } from '@/utils/format'

const props = withDefaults(defineProps<{ items: { label: string; value: number }[]; color?: string }>(), {
  color: '#5b6cff',
})

const total = computed(() => props.items.reduce((s, i) => s + i.value, 0) || 1)
const max = computed(() => Math.max(1, ...props.items.map((i) => i.value)))
</script>

<template>
  <div class="space-y-2">
    <p v-if="!items.length" class="text-sm text-muted">Немає даних</p>
    <div v-for="i in items" :key="i.label" class="grid grid-cols-[8rem_1fr_7rem] items-center gap-3 text-sm">
      <span class="truncate">{{ i.label }}</span>
      <div class="h-2 rounded bg-white/5">
        <div class="h-2 rounded" :style="{ width: (i.value / max) * 100 + '%', background: color }" />
      </div>
      <span class="text-right tabular-nums text-muted">
        {{ fmtNumber(i.value) }} · {{ ((i.value / total) * 100).toFixed(0) }}%
      </span>
    </div>
  </div>
</template>
