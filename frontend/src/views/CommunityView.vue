<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { errorMessage, getMappers } from '@/api'
import type { MapperRow, MapperSort, Order } from '@/api'
import { fmtDecimal, fmtNumber } from '@/utils/format'

interface Column {
  key: keyof MapperRow
  label: string
  sort: MapperSort
}
const ALL_COLUMNS: Column[] = [
  { key: 'ranked_sets', label: 'Ranked Mapsets', sort: 'ranked' },
  { key: 'guest_diffs', label: 'Guest Difficulties', sort: 'guest' },
  { key: 'total_sets', label: 'Total Mapsets', sort: 'sets' },
  { key: 'total_plays', label: 'Total Playcount', sort: 'plays' },
  { key: 'total_favourites', label: 'Total Favourites', sort: 'favourites' },
  { key: 'follower_count', label: 'Followers', sort: 'followers' },
  { key: 'diffs', label: 'Difficulties', sort: 'diffs' },
  { key: 'avg_stars', label: 'Avg ★', sort: 'avg_stars' },
]
const STORAGE_KEY = 'ua.columns'
const DEFAULT_VISIBLE = ['ranked_sets', 'guest_diffs', 'total_sets', 'total_plays', 'total_favourites']

function loadVisible(): string[] {
  try {
    const saved = JSON.parse(localStorage.getItem(STORAGE_KEY) ?? 'null')
    if (Array.isArray(saved) && saved.length) return saved
  } catch {
  }
  return DEFAULT_VISIBLE
}

const PAGE_SIZE = 25
const query = ref('')
const sort = ref<MapperSort>('ranked')
const order = ref<Order>('desc')
const page = ref(0)
const items = ref<MapperRow[]>([])
const total = ref(0)
const loading = ref(false)
const error = ref<string | null>(null)
const visible = ref<string[]>(loadVisible())
const pickerOpen = ref(false)

const columns = computed(() => ALL_COLUMNS.filter((c) => visible.value.includes(c.key)))
const gridStyle = computed(() => ({
  gridTemplateColumns: `3rem minmax(11rem, 2fr) repeat(${columns.value.length}, minmax(6rem, 1fr))`,
}))
const pages = computed(() => Math.max(1, Math.ceil(total.value / PAGE_SIZE)))

let requestId = 0
async function load() {
  const my = ++requestId
  loading.value = true
  error.value = null
  try {
    const res = await getMappers({
      q: query.value.trim() || undefined,
      sort: sort.value,
      order: order.value,
      limit: PAGE_SIZE,
      offset: page.value * PAGE_SIZE,
    })
    if (my !== requestId) return
    items.value = res.items
    total.value = res.total
  } catch (e) {
    if (my === requestId) error.value = errorMessage(e)
  } finally {
    if (my === requestId) loading.value = false
  }
}

function setSort(col: MapperSort) {
  if (sort.value === col) order.value = order.value === 'desc' ? 'asc' : 'desc'
  else {
    sort.value = col
    order.value = col === 'username' ? 'asc' : 'desc'
  }
  page.value = 0
}

function toggleColumn(key: string) {
  const next = visible.value.includes(key) ? visible.value.filter((k) => k !== key) : [...visible.value, key]
  if (!next.length) return
  visible.value = next
  localStorage.setItem(STORAGE_KEY, JSON.stringify(next))
}

function cell(row: MapperRow, c: Column): string {
  const v = row[c.key]
  return c.key === 'avg_stars' ? fmtDecimal(v as number | null) : fmtNumber(v as number | null)
}

function rankClass(n: number): string {
  return n === 1 ? 'text-gold' : n === 2 ? 'text-silver' : n === 3 ? 'text-bronze' : 'text-muted'
}

let timer: ReturnType<typeof setTimeout> | undefined
watch(query, () => {
  clearTimeout(timer)
  timer = setTimeout(() => {
    page.value = 0
    load()
  }, 300)
})
watch([sort, order, page], load, { immediate: true })
onBeforeUnmount(() => clearTimeout(timer))
</script>

<template>
  <div class="pt-8">
    <div class="mb-4 flex items-center justify-between">
      <h1 class="text-lg">Українські мапери osu!</h1>
      <div class="relative">
        <button type="button" class="rounded border border-line bg-panel px-4 py-2 text-sm" @click="pickerOpen = !pickerOpen">
          Edit Columns
        </button>
        <div v-if="pickerOpen" class="absolute right-0 z-10 mt-1 w-52 rounded border border-line bg-panel p-3 text-sm shadow-lg">
          <label v-for="c in ALL_COLUMNS" :key="c.key" class="flex cursor-pointer items-center gap-2 py-1">
            <input type="checkbox" :checked="visible.includes(c.key)" @change="toggleColumn(c.key)" />
            {{ c.label }}
          </label>
        </div>
      </div>
    </div>

    <div class="grid items-center gap-2 px-4 py-2 text-sm text-muted" :style="gridStyle">
      <span>#</span>
      <label class="flex items-center gap-2">
        <span>🔍</span>
        <input v-model="query" type="search" placeholder="Username" class="w-full bg-transparent outline-none placeholder:text-muted" />
      </label>
      <button
        v-for="c in columns"
        :key="c.key"
        type="button"
        class="text-left transition hover:text-white"
        :class="{ 'text-white': sort === c.sort }"
        @click="setSort(c.sort)"
      >
        {{ c.label }} <span v-if="sort === c.sort">{{ order === 'desc' ? '↓' : '↑' }}</span>
      </button>
    </div>

    <p v-if="error" class="rounded border border-red-500/40 bg-red-500/10 p-3 text-sm text-red-300">{{ error }}</p>
    <p v-else-if="!loading && !items.length" class="py-10 text-center text-muted">Нікого не знайдено</p>

    <div class="space-y-2" :class="{ 'opacity-60': loading }">
      <RouterLink
        v-for="(m, i) in items"
        :key="m.osu_user_id"
        :to="`/mapper/${m.osu_user_id}`"
        class="grid items-center gap-2 rounded border border-line bg-panel px-4 py-3 text-sm transition hover:border-accent"
        :style="gridStyle"
      >
        <span class="tabular-nums" :class="rankClass(page * PAGE_SIZE + i + 1)">{{ page * PAGE_SIZE + i + 1 }}</span>
        <span class="flex items-center gap-3 truncate">
          <img v-if="m.avatar_url" :src="m.avatar_url" alt="" loading="lazy" class="h-8 w-8 rounded object-cover" />
          <span v-else class="h-8 w-8 rounded bg-white/10" />
          <span class="truncate">{{ m.username }}</span>
        </span>
        <span v-for="c in columns" :key="c.key" class="tabular-nums text-white/80">{{ cell(m, c) }}</span>
      </RouterLink>
    </div>

    <div class="mt-6 flex items-center justify-center gap-4 text-sm text-muted">
      <button type="button" class="rounded border border-line px-3 py-1 disabled:opacity-30" :disabled="page === 0" @click="page--">←</button>
      <span>Сторінка {{ page + 1 }} з {{ pages }} · всього {{ fmtNumber(total) }}</span>
      <button type="button" class="rounded border border-line px-3 py-1 disabled:opacity-30" :disabled="page + 1 >= pages" @click="page++">→</button>
    </div>
  </div>
</template>
