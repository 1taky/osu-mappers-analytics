<script setup lang="ts">
import { computed, onMounted } from 'vue'
import { getGlobalAnalytics } from '@/api'
import BarChart from '@/components/BarChart.vue'
import BarList from '@/components/BarList.vue'
import { useAsync } from '@/composables/useAsync'
import { fmtDate, fmtNumber } from '@/utils/format'

const { data, loading, error, run } = useAsync(getGlobalAnalytics)
onMounted(run)

const cards = computed(() => {
  const o = data.value?.overview
  if (!o) return []
  return [
    { label: 'Мапери у базі', value: fmtNumber(o.mappers_loaded) },
    { label: 'Карти (мапсети)', value: fmtNumber(o.beatmapsets) },
    { label: 'Складності', value: fmtNumber(o.beatmaps) },
    { label: 'Оновлено', value: fmtDate(o.last_profile_sync) },
  ]
})
const years = computed(() => (data.value?.sets_by_year ?? []).map((y) => ({ label: String(y.year), value: y.sets })))
</script>

<template>
  <div class="pt-8">
    <h1 class="mb-6 text-lg">Аналітика спільноти</h1>
    <p v-if="error" class="rounded border border-red-500/40 bg-red-500/10 p-3 text-sm text-red-300">{{ error }}</p>
    <p v-else-if="loading || !data" class="py-10 text-center text-muted">Завантаження…</p>

    <div v-else class="space-y-6">
      <div class="grid grid-cols-2 gap-3 md:grid-cols-4">
        <div v-for="c in cards" :key="c.label" class="rounded border border-line bg-panel p-4">
          <div class="text-xs text-muted">{{ c.label }}</div>
          <div class="mt-1 text-xl tabular-nums">{{ c.value }}</div>
        </div>
      </div>

      <section class="rounded border border-line bg-panel p-5">
        <h2 class="mb-3 text-xs text-muted">Нові карти за роками</h2>
        <BarChart :items="years" />
      </section>
      <section class="rounded border border-line bg-panel p-5">
        <h2 class="mb-3 text-xs text-muted">Розподіл складностей за зірками</h2>
        <BarChart :items="data.stars_histogram.map((b) => ({ label: b.stars + '★', value: b.diffs }))" color="#4fc0ff" />
      </section>
      <div class="grid gap-6 md:grid-cols-2">
        <section class="rounded border border-line bg-panel p-5">
          <h2 class="mb-3 text-xs text-muted">Статуси карт</h2>
          <BarList :items="data.sets_by_status.map((s) => ({ label: s.status, value: s.sets }))" />
        </section>
        <section class="rounded border border-line bg-panel p-5">
          <h2 class="mb-3 text-xs text-muted">Режими гри (складності)</h2>
          <BarList :items="data.modes.map((m) => ({ label: m.mode, value: m.diffs }))" color="#e6b422" />
        </section>
        <section class="rounded border border-line bg-panel p-5">
          <h2 class="mb-3 text-xs text-muted">Жанри</h2>
          <BarList :items="data.genres.map((g) => ({ label: g.name, value: g.sets }))" />
        </section>
        <section class="rounded border border-line bg-panel p-5">
          <h2 class="mb-3 text-xs text-muted">Мови</h2>
          <BarList :items="data.languages.map((g) => ({ label: g.name, value: g.sets }))" color="#e6b422" />
        </section>
      </div>
    </div>
  </div>
</template>
