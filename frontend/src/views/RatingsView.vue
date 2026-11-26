<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { errorMessage, getLeaderboard } from '@/api'
import type { LeaderboardName, LeaderboardQuery, LeaderboardRow } from '@/api'
import TabBar from '@/components/TabBar.vue'
import { fmtDecimal, fmtNumber } from '@/utils/format'

interface Board {
  label: string
  columns: { label: string; value: (r: LeaderboardRow) => string }[]

  userId?: (r: LeaderboardRow) => number | null
  title: (r: LeaderboardRow) => string
  href?: (r: LeaderboardRow) => string
}

const num = (key: string) => (r: LeaderboardRow) => fmtNumber(r[key] as number | null)

const BOARDS = {
  ranked: {
    label: 'Ranked-карти',
    title: (r) => String(r.username),
    userId: (r) => Number(r.osu_user_id),
    columns: [{ label: 'Ranked mapsets', value: num('ranked_beatmapset_count') }],
  },
  popular: {
    label: 'Популярність',
    title: (r) => String(r.username),
    userId: (r) => Number(r.osu_user_id),
    columns: [
      { label: 'Ranked', value: num('ranked_sets') },
      { label: 'Favourites', value: num('favourites') },
      { label: 'Plays', value: num('plays') },
    ],
  },
  followers: {
    label: 'Підписники',
    title: (r) => String(r.username),
    userId: (r) => Number(r.osu_user_id),
    columns: [
      { label: 'Followers', value: num('follower_count') },
      { label: 'Ranked', value: num('ranked_sets') },
    ],
  },
  kudosu: {
    label: 'Kudosu',
    title: (r) => String(r.username),
    userId: (r) => Number(r.osu_user_id),
    columns: [
      { label: 'Kudosu', value: num('kudosu_total') },
      { label: 'Ranked', value: num('ranked_sets') },
    ],
  },
  guest: {
    label: 'Guest difficulties',
    title: (r) => String(r.username),
    userId: (r) => Number(r.osu_user_id),
    columns: [
      { label: 'Guest diffs', value: num('guest_diffs') },
      { label: 'Ranked', value: num('ranked_sets') },
    ],
  },
  'hardest-maps': {
    label: 'Найскладніші карти',
    title: (r) => `${r.artist} - ${r.title} [${r.version}]`,
    href: (r) => `https://osu.ppy.sh/beatmaps/${r.osu_beatmap_id}`,
    columns: [
      { label: 'Мапер', value: (r) => String(r.username ?? '—') },
      { label: 'Статус', value: (r) => String(r.status ?? '—') },
      { label: 'Режим', value: (r) => String(r.mode ?? '—') },
      { label: 'Stars', value: (r) => fmtDecimal(r.difficulty_rating as number | null) + '★' },
    ],
  },
  'popular-sets': {
    label: 'Популярні карти',
    title: (r) => `${r.artist} - ${r.title}`,
    href: (r) => `https://osu.ppy.sh/beatmapsets/${r.osu_beatmapset_id}`,
    columns: [
      { label: 'Мапер', value: (r) => String(r.creator ?? '—') },
      { label: 'Статус', value: (r) => String(r.status ?? '—') },
      { label: 'Favourites', value: num('favourite_count') },
      { label: 'Plays', value: num('play_count') },
    ],
  },
} satisfies Partial<Record<LeaderboardName, Board>>

type BoardName = keyof typeof BOARDS

const tab = ref<BoardName>('ranked')
const rows = ref<LeaderboardRow[]>([])

const setsSort = ref<'favourites' | 'plays'>('favourites')
const mapsStatus = ref<'ranked_loved' | 'ranked' | 'loved' | 'all'>('ranked_loved')
const loading = ref(false)
const error = ref<string | null>(null)

const board = computed<Board>(() => BOARDS[tab.value])
const tabs = (Object.keys(BOARDS) as BoardName[]).map((key) => ({ key, label: BOARDS[key].label }))
const gridStyle = computed(() => ({ gridTemplateColumns: `3rem minmax(12rem, 3fr) repeat(${board.value.columns.length}, minmax(5rem, 1fr))` }))

async function load() {
  loading.value = true
  error.value = null
  rows.value = []
  const requested = tab.value
  try {
    const params: LeaderboardQuery = { limit: 50 }
    if (requested === 'popular-sets') params.sort = setsSort.value
    if (requested === 'hardest-maps') params.status = mapsStatus.value
    const data = await getLeaderboard(requested, params)
    if (requested === tab.value) rows.value = data
  } catch (e) {
    error.value = errorMessage(e)
  } finally {
    loading.value = false
  }
}
const SET_SORTS: { key: 'favourites' | 'plays'; label: string }[] = [
  { key: 'favourites', label: 'Favourites' },
  { key: 'plays', label: 'Playcount' },
]
const MAP_STATUSES: { key: 'ranked_loved' | 'ranked' | 'loved' | 'all'; label: string }[] = [
  { key: 'ranked_loved', label: 'Ranked + Loved' },
  { key: 'ranked', label: 'Ranked' },
  { key: 'loved', label: 'Loved' },
  { key: 'all', label: 'Усі' },
]

watch([tab, setsSort, mapsStatus], load, { immediate: true })
</script>

<template>
  <div class="pt-8">
    <h1 class="mb-4 text-lg">Рейтинги</h1>
    <TabBar v-model="tab" :tabs="tabs" class="mb-4" />

    <div v-if="tab === 'popular-sets'" class="mb-4 flex items-center gap-2 text-sm text-muted">
      Сортувати за:
      <TabBar v-model="setsSort" :tabs="SET_SORTS" />
    </div>
    <div v-else-if="tab === 'hardest-maps'" class="mb-4 flex items-center gap-2 text-sm text-muted">
      Статус:
      <TabBar v-model="mapsStatus" :tabs="MAP_STATUSES" />
    </div>

    <p v-if="error" class="rounded border border-red-500/40 bg-red-500/10 p-3 text-sm text-red-300">{{ error }}</p>
    <p v-else-if="loading" class="py-10 text-center text-muted">Завантаження…</p>
    <p v-else-if="!rows.length" class="py-10 text-center text-muted">Немає даних</p>

    <template v-else>
      <div class="grid gap-2 px-4 py-2 text-sm text-muted" :style="gridStyle">
        <span>#</span><span>{{ board.userId ? 'Мапер' : 'Карта' }}</span>
        <span v-for="c in board.columns" :key="c.label">{{ c.label }}</span>
      </div>
      <div class="space-y-2">
        <div
          v-for="(r, i) in rows"
          :key="i"
          class="grid items-center gap-2 rounded border border-line bg-panel px-4 py-3 text-sm"
          :style="gridStyle"
        >
          <span class="tabular-nums" :class="i === 0 ? 'text-gold' : i === 1 ? 'text-silver' : i === 2 ? 'text-bronze' : 'text-muted'">{{ i + 1 }}</span>
          <RouterLink v-if="board.userId" :to="`/mapper/${board.userId(r)}`" class="truncate hover:underline">{{ board.title(r) }}</RouterLink>
          <a v-else :href="board.href?.(r)" target="_blank" rel="noopener" class="truncate hover:underline">{{ board.title(r) }}</a>
          <span v-for="c in board.columns" :key="c.label" class="truncate tabular-nums text-white/80">{{ c.value(r) }}</span>
        </div>
      </div>
    </template>
  </div>
</template>
