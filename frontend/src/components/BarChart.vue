<script setup lang="ts">
import { computed } from 'vue'
import { fmtNumber } from '@/utils/format'

const props = withDefaults(defineProps<{ items: { label: string; value: number }[]; height?: number; color?: string }>(), {
  height: 200,
  color: '#5b6cff',
})

const max = computed(() => Math.max(1, ...props.items.map((i) => i.value)))
</script>

<template>
  <div>
    <div class="flex items-end gap-1" :style="{ height: props.height + 'px' }">
      <div v-for="i in items" :key="i.label" class="flex h-full flex-1 flex-col items-center justify-end">
        <span class="mb-1 text-[10px] text-muted">{{ i.value ? fmtNumber(i.value) : '' }}</span>
        <div
          class="w-full rounded-t"
          :style="{ height: (i.value / max) * 100 + '%', minHeight: i.value ? '2px' : '0', background: color }"
          :title="`${i.label}: ${fmtNumber(i.value)}`"
        />
      </div>
    </div>
    <div class="mt-1 flex gap-1">
      <span v-for="i in items" :key="i.label" class="flex-1 truncate text-center text-[10px] text-muted">{{ i.label }}</span>
    </div>
  </div>
</template>
