<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import {
  errorMessage, getMapper, getMapperActivity, getMapperAnalytics, getMapperHistory, getMapperSets, getMapperStats,
} from '@/api'
import type {
  HistoryPoint, Mapper, MapperAnalytics, MapperStats, MonthActivity, SetCard, SetSort,
} from '@/api'
import BarChart from '@/components/BarChart.vue'
import BarList from '@/components/BarList.vue'
import LineChart from '@/components/LineChart.vue'
import SectionTitle from '@/components/SectionTitle.vue'
import SetCardItem from '@/components/SetCardItem.vue'
import StatBlock from '@/components/StatBlock.vue'
import TabBar from '@/components/TabBar.vue'
import { fmtDate, fmtDecimal, fmtDuration, fmtNumber } from '@/utils/format'

const route = useRoute()
const id = computed(() => Number(route.params.id))

const mapper = ref<Mapper | null>(null)
const stats = ref<MapperStats | null>(null)
const analytics = ref<MapperAnalytics | null>(null)
const activity = ref<MonthActivity[] | null>(null)
const history = ref<HistoryPoint[] | null>(null)
const error = ref<string | null>(null)

async function loadAll() {
  mapper.value = stats.value = analytics.value = activity.value = history.value = null
  error.value = null
  setsTab.value = 'all'
  analyticsTab.value = 'activity'
  try {
    mapper.value = await getMapper(id.value)
  } catch (e) {
    error.value = errorMessage(e)
    return
  }
  document.title = `${mapper.value.username} — ua.mappers`

  getMapperStats(id.value).then((r) => (stats.value = r)).catch(() => undefined)
  loadSets(true)
  loadAnalyticsTab()
}

const PARAM_LABELS: Record<string, string> = {
  stars: 'Stars', bpm: 'BPM', length: 'Length', drain_length: 'Drain length', ar: 'AR', cs: 'CS', od: 'OD', hp: 'HP',
  max_combo: 'Max combo', objects: 'Objects', circles: 'Circles', sliders: 'Sliders', spinners: 'Spinners',
  passcount: 'Passcount', playcount: 'Playcount per difficulty',
}

function range(key: string, min: number | null, avg: number | null, max: number | null): string {
  if (min == null || avg == null || max == null) return '—'
  const f = key === 'length' || key === 'drain_length' ? fmtDuration : (n: number) => fmtDecimal(n, key === 'stars' ? 2 : 1)
  return `${f(min)} [${f(avg)}] ${f(max)}`
}

const compositionRows = computed(() => {
  const c = stats.value?.composition
  if (!c) return []
  return [
    { label: 'Усі карти', value: fmtNumber(c.all_sets) },
    { label: 'Ranked', value: fmtNumber(c.ranked) },
    { label: 'Loved', value: fmtNumber(c.loved) },
    { label: 'Guest', value: fmtNumber(c.guest) },
    { label: 'Nominated', value: fmtNumber(c.nominated) },
    { label: 'Graveyard', value: fmtNumber(c.graveyard) },
    { label: 'Усього difficulty mapset', value: fmtNumber(c.diffs) },
    { label: 'Улюблений жанр', value: c.favourite_genre ?? '—' },
    { label: 'Основна мова', value: c.main_language ?? '—' },
    { label: 'First submitted', value: fmtDate(c.first_submitted) },
    { label: 'First ranked', value: fmtDate(c.first_ranked) },
    { label: 'First loved', value: fmtDate(c.first_loved) },
  ]
})

const paramRows = computed(() =>
  (stats.value?.params ?? []).map((p) => ({ label: PARAM_LABELS[p.key] ?? p.key, value: range(p.key, p.min, p.avg, p.max) })),
)

const activityRows = computed(() => {
  const a = stats.value?.activity
  if (!a) return []
  return [
    { label: 'Сумарні plays', value: fmtNumber(a.total_plays) },
    { label: 'Сумарні favourites', value: fmtNumber(a.total_favourites) },
    { label: 'Середній rating', value: fmtDecimal(a.avg_rating) },
    { label: 'Kudosu', value: fmtNumber(a.kudosu) },
    { label: 'Середній plays per mapset', value: fmtNumber(a.avg_plays_per_set) },
    { label: 'Середні favourites per mapset', value: fmtDecimal(a.avg_favourites_per_set, 1) },
    { label: 'Favourites / 100 plays', value: fmtDecimal(a.favourites_per_100_plays, 3) },
    { label: 'Частка ranked/loved у портфоліо', value: a.ranked_loved_percent == null ? '—' : a.ranked_loved_percent + '%' },
  ]
})

const rankRows = computed(() => {
  const r = stats.value?.ranks
  if (!r) return []
  const f = (e: { rank: number | null }) => (e.rank == null ? '—' : '#' + fmtNumber(e.rank))
  return [
    { label: 'За підписками', value: f(r.followers) },
    { label: 'За ranked', value: f(r.ranked) },
    { label: 'За guest diff', value: f(r.guest) },
    { label: 'За plays', value: f(r.plays) },
    { label: 'За favourites', value: f(r.favourites) },
    { label: 'За kudosu', value: f(r.kudosu) },
    { label: 'За номінації', value: f(r.nominated) },
  ]
})

type SetsTab = 'all' | 'ranked' | 'loved' | 'guest' | 'graveyard'
const SETS_PAGE = 10
const setsTab = ref<SetsTab>('all')
const setsSort = ref<SetSort>('updated')
const sets = ref<SetCard[]>([])
const setsTotal = ref(0)
const setsLoading = ref(false)

const setsTabs = computed(() => {
  const c = mapper.value?.set_counts
  return [
    { key: 'all' as const, label: 'Усі карти', badge: c?.all },
    { key: 'ranked' as const, label: 'Рейтингові', badge: c?.ranked },
    { key: 'loved' as const, label: 'Улюблені', badge: c?.loved },
    { key: 'guest' as const, label: 'Гостьові', badge: c?.guest },
    { key: 'graveyard' as const, label: 'Закинуті', badge: c?.graveyard },
  ]
})

let setsRequest = 0
async function loadSets(reset: boolean) {
  const my = ++setsRequest
  setsLoading.value = true
  try {
    const res = await getMapperSets(id.value, {
      kind: setsTab.value,
      sort: setsSort.value,
      limit: SETS_PAGE,
      offset: reset ? 0 : sets.value.length,
    })
    if (my !== setsRequest) return
    sets.value = reset ? res.items : [...sets.value, ...res.items]
    setsTotal.value = res.total
  } catch {
    if (my === setsRequest && reset) sets.value = []
  } finally {
    if (my === setsRequest) setsLoading.value = false
  }
}
watch([setsTab, setsSort], () => {
  if (mapper.value) loadSets(true)
})

type AnalyticsTab = 'activity' | 'statuses' | 'difficulty' | 'modes' | 'collabs' | 'genres' | 'history'
const analyticsTab = ref<AnalyticsTab>('activity')
const analyticsTabs = [
  { key: 'activity' as const, label: 'Активність' },
  { key: 'statuses' as const, label: 'Статуси' },
  { key: 'difficulty' as const, label: 'Складність' },
  { key: 'modes' as const, label: 'Режими' },
  { key: 'collabs' as const, label: 'Колаби' },
  { key: 'genres' as const, label: 'Жанри' },
  { key: 'history' as const, label: 'Історія' },
]

async function loadAnalyticsTab() {
  const tab = analyticsTab.value
  try {
    if (tab === 'activity' && !activity.value) activity.value = await getMapperActivity(id.value)
    else if (tab === 'history' && !history.value) history.value = await getMapperHistory(id.value, 365)
    else if (tab !== 'activity' && tab !== 'history' && !analytics.value) analytics.value = await getMapperAnalytics(id.value)
  } catch {
  }
}
watch(analyticsTab, loadAnalyticsTab)

const activityPoints = computed(() => (activity.value ?? []).map((m) => ({ x: m.month.slice(0, 7), y: m.sets })))
const historyFollowers = computed(() => (history.value ?? []).map((h) => ({ x: h.snapshot_date, y: h.follower_count })))
const historyPp = computed(() => (history.value ?? []).map((h) => ({ x: h.snapshot_date, y: h.pp })))
const yearBars = computed(() => (analytics.value?.sets_by_year ?? []).map((y) => ({ label: String(y.year), value: y.sets })))

const groupColor = (c: string | null) => c ?? '#8b8b95'

watch(id, () => loadAll().catch((e) => (error.value = errorMessage(e))), { immediate: true })
</script>

<template>
  <p v-if="error" class="mt-8 rounded border border-red-500/40 bg-red-500/10 p-4 text-red-300">
    {{ error }} <RouterLink to="/" class="underline">До списку</RouterLink>
  </p>
  <p v-else-if="!mapper" class="py-20 text-center text-muted">Завантаження…</p>

  <div v-else>

    <div class="relative -mx-4 h-44 overflow-hidden bg-panel sm:mx-0">
      <img v-if="mapper.cover_url" :src="mapper.cover_url" alt="" class="h-full w-full object-cover opacity-60" />
      <div class="absolute inset-0 bg-gradient-to-t from-bg via-transparent to-transparent" />
    </div>
    <div class="relative -mt-12 flex items-end gap-5 px-2">
      <img v-if="mapper.avatar_url" :src="mapper.avatar_url" alt="" class="h-28 w-28 rounded bg-panel object-cover" />
      <div v-else class="h-28 w-28 rounded bg-white/10" />
      <div class="pb-1">
        <h1 class="text-2xl font-semibold">
          <a :href="`https://osu.ppy.sh/users/${mapper.osu_user_id}`" target="_blank" rel="noopener" class="underline decoration-white/30">
            {{ mapper.username }}
          </a>
        </h1>
        <p v-if="mapper.title" class="text-sm" :style="{ color: groupColor(mapper.profile_colour) }">{{ mapper.title }}</p>
        <p class="mt-1 flex flex-wrap gap-x-4 text-sm text-muted">
          <span title="Followers">👥 {{ fmtNumber(mapper.follower_count) }}</span>
          <span title="Mapping followers">🔔 {{ fmtNumber(mapper.mapping_follower_count) }}</span>
          <span title="Ranked">◎ {{ fmtNumber(mapper.set_counts.ranked) }}</span>
          <span title="Nominated">✔ {{ fmtNumber(mapper.nominated_beatmapset_count) }}</span>
          <span v-if="mapper.join_date">з {{ fmtDate(mapper.join_date) }}</span>
        </p>
      </div>
    </div>

    <div v-if="mapper.groups.length || mapper.badges.length" class="mt-4 flex flex-wrap items-center gap-2 px-2">
      <span
        v-for="g in mapper.groups"
        :key="g.id"
        class="rounded px-2 py-1 text-xs font-medium text-white"
        :style="{ background: groupColor(g.colour) }"
        :title="g.name"
      >
        {{ g.short_name }}
      </span>
      <img v-for="b in mapper.badges" :key="b.image_url" :src="b.image_url" :title="b.description" alt="" class="h-8 rounded" />
    </div>

    <SectionTitle>Загальна статистика</SectionTitle>
    <p v-if="!stats" class="text-sm text-muted">Завантаження статистики…</p>
    <div v-else class="grid items-start gap-4 md:grid-cols-2">
      <div class="space-y-4">
        <StatBlock title="Профіль" caption="Склад" :rows="compositionRows" />
        <StatBlock title="Активність" caption="Статистика" :rows="activityRows" />
      </div>
      <div class="space-y-4">
        <StatBlock title="Параметри" caption="Діапазон: min [avg] max" :rows="paramRows" />
        <StatBlock title="Позиції" :caption="`Серед ${fmtNumber(stats.ranks.mappers)} маперів`" :rows="rankRows" />
      </div>
    </div>

    <SectionTitle>Статистика карт</SectionTitle>
    <div class="mb-4 flex flex-wrap items-center justify-between gap-3">
      <TabBar v-model="setsTab" :tabs="setsTabs" />
      <select v-model="setsSort" class="rounded border border-line bg-panel px-3 py-2 text-xs">
        <option value="updated">Оновлені</option>
        <option value="date">За датою</option>
        <option value="plays">За plays</option>
        <option value="favourites">За favourites</option>
        <option value="title">За назвою</option>
      </select>
    </div>
    <p v-if="!sets.length && !setsLoading" class="py-6 text-center text-sm text-muted">У цій вкладці карт немає</p>
    <div class="grid gap-3 md:grid-cols-2">
      <SetCardItem v-for="s in sets" :key="s.kind + s.osu_beatmapset_id" :set="s" />
    </div>
    <div v-if="sets.length < setsTotal" class="mt-4 text-center">
      <button type="button" class="rounded border border-line bg-panel px-5 py-2 text-sm disabled:opacity-50" :disabled="setsLoading" @click="loadSets(false)">
        Показати ще ({{ setsTotal - sets.length }})
      </button>
    </div>

    <SectionTitle>Аналітика</SectionTitle>
    <TabBar v-model="analyticsTab" :tabs="analyticsTabs" class="mb-4" />
    <section class="rounded border border-line bg-panel p-5">
      <template v-if="analyticsTab === 'activity'">
        <div class="mb-3 flex justify-between text-xs text-muted"><span>Активність</span><span>Завантажено карт за місяць</span></div>
        <LineChart v-if="activity" :points="activityPoints" />
        <p v-else class="text-sm text-muted">Завантаження…</p>
      </template>

      <template v-else-if="analyticsTab === 'history'">
        <div class="mb-3 text-xs text-muted">Історія знімків профілю (по одному на добу)</div>
        <template v-if="history">
          <p class="mb-1 text-sm">Фоловери</p>
          <LineChart :points="historyFollowers" />
          <p class="mb-1 mt-6 text-sm">PP</p>
          <LineChart :points="historyPp" color="#e6b422" />
        </template>
        <p v-else class="text-sm text-muted">Завантаження…</p>
      </template>

      <p v-else-if="!analytics" class="text-sm text-muted">Завантаження…</p>

      <template v-else-if="analyticsTab === 'statuses'">
        <div class="mb-3 text-xs text-muted">Власні карти за статусом</div>
        <BarList :items="analytics.sets_by_status.map((s) => ({ label: s.status, value: s.sets }))" />
        <div class="mb-3 mt-8 text-xs text-muted">Гостьові карти за статусом</div>
        <BarList :items="analytics.guest_sets_by_status.map((s) => ({ label: s.status, value: s.sets }))" color="#e6b422" />
        <div class="mb-3 mt-8 text-xs text-muted">Власні карти за роками</div>
        <BarChart :items="yearBars" />
      </template>

      <template v-else-if="analyticsTab === 'difficulty'">
        <div class="mb-3 text-xs text-muted">Розподіл складностей за зірками</div>
        <BarChart :items="analytics.stars_histogram.map((b) => ({ label: b.stars + '★', value: b.diffs }))" color="#4fc0ff" />
      </template>

      <template v-else-if="analyticsTab === 'modes'">
        <div class="mb-3 text-xs text-muted">Складності за режимом гри</div>
        <BarList :items="analytics.modes.map((m) => ({ label: m.mode, value: m.diffs }))" />
      </template>

      <template v-else-if="analyticsTab === 'collabs'">
        <div class="mb-3 text-xs text-muted">З ким найчастіше співпрацює (кількість складностей)</div>
        <p v-if="!analytics.collabs.length" class="text-sm text-muted">Немає даних</p>
        <ul class="space-y-2">
          <li v-for="c in analytics.collabs" :key="c.osu_user_id" class="flex items-center gap-3 text-sm">
            <img :src="c.avatar_url" alt="" loading="lazy" class="h-7 w-7 rounded object-cover" />
            <RouterLink v-if="c.in_database" :to="`/mapper/${c.osu_user_id}`" class="flex-1 hover:underline">{{ c.username }}</RouterLink>
            <a v-else :href="`https://osu.ppy.sh/users/${c.osu_user_id}`" target="_blank" rel="noopener" class="flex-1 text-muted hover:underline">
              {{ c.username ?? '#' + c.osu_user_id }}
            </a>
            <span class="tabular-nums text-muted">{{ c.diffs }}</span>
          </li>
        </ul>
      </template>

      <template v-else-if="analyticsTab === 'genres'">
        <div class="mb-3 text-xs text-muted">Жанри</div>
        <BarList :items="analytics.genres.map((g) => ({ label: g.name, value: g.sets }))" />
        <div class="mb-3 mt-8 text-xs text-muted">Мови</div>
        <BarList :items="analytics.languages.map((g) => ({ label: g.name, value: g.sets }))" color="#e6b422" />
      </template>
    </section>
  </div>
</template>
