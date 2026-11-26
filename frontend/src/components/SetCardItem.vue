<script setup lang="ts">
import type { SetCard } from '@/api'
import { fmtDate, fmtNumber, starColor } from '@/utils/format'

defineProps<{ set: SetCard }>()
</script>

<template>
  <a
    :href="`https://osu.ppy.sh/beatmapsets/${set.osu_beatmapset_id}`"
    target="_blank"
    rel="noopener"
    class="relative block overflow-hidden rounded border border-line bg-panel"
  >
    <img
      v-if="set.cover_url"
      :src="set.cover_url"
      alt=""
      loading="lazy"
      class="absolute inset-0 h-full w-full object-cover opacity-40"
    />
    <div class="absolute inset-0 bg-gradient-to-r from-black/80 to-black/30" />
    <div class="relative px-3 py-2.5">
      <div class="truncate text-sm font-medium">{{ set.artist }} - {{ set.title }}</div>
      <div class="truncate text-xs text-white/60">by {{ set.creator }}</div>
      <div class="mt-1 flex items-center gap-3 text-[11px] text-white/70">
        <span>▶ {{ fmtNumber(set.play_count) }}</span>
        <span>♥ {{ fmtNumber(set.favourite_count) }}</span>
        <span>{{ fmtDate(set.ranked_date ?? set.submitted_date) }}</span>
        <span class="rounded bg-white/10 px-1.5 uppercase">{{ set.status }}</span>
      </div>
      <div class="mt-1.5 flex flex-wrap gap-1">
        <span
          v-for="(s, i) in set.stars ?? []"
          :key="i"
          class="inline-block h-2.5 w-2.5 rounded-full"
          :style="{ background: starColor(s) }"
          :title="s.toFixed(2) + '★'"
        />
      </div>
    </div>
  </a>
</template>
