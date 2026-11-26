<script setup lang="ts">

defineProps<{
  title: string
  caption?: string
  rows: { label: string; value: string }[]
}>()
</script>

<template>
  <section class="rounded border border-line bg-panel p-5">
    <div class="mb-3 flex items-baseline justify-between text-xs text-muted">
      <span>{{ title }}</span>
      <span>{{ caption }}</span>
    </div>
    <div v-for="r in rows" :key="r.label" class="flex items-baseline gap-2 py-0.5 text-sm">
      <span class="whitespace-nowrap">{{ r.label }}</span>
      <span class="min-w-4 flex-1 border-b border-dotted border-white/20" />
      <span class="whitespace-nowrap tabular-nums">{{ r.value }}</span>
    </div>
  </section>
</template>
