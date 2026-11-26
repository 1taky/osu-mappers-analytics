<script setup lang="ts" generic="T extends string">

defineProps<{ tabs: { key: T; label: string; badge?: number }[] }>()
const model = defineModel<T>({ required: true })
</script>

<template>
  <div class="flex flex-wrap gap-2">
    <button
      v-for="t in tabs"
      :key="t.key"
      type="button"
      class="rounded border px-4 py-2 text-xs transition"
      :class="model === t.key ? 'border-accent bg-accent text-white' : 'border-line bg-panel text-muted hover:text-white'"
      @click="model = t.key"
    >
      {{ t.label }}
      <span v-if="t.badge != null" class="ml-1 opacity-70">{{ t.badge }}</span>
    </button>
  </div>
</template>
