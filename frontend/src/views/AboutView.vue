<script setup lang="ts">

const team = [
  { role: 'Розробник 1 — база даних', work: 'Проєктування PostgreSQL: таблиці, зв’язки, індекси, SQL-запити, оптимізація (EXPLAIN).' },
  { role: 'Розробник 2 — osu! API', work: 'Завантажувач даних з osu! API v2 у PostgreSQL, обмеження частоти запитів, оновлення та історія.' },
  { role: 'Розробник 3 — сайт', work: 'Vue-інтерфейс: пошук, рейтинги, сторінка мапера, аналітика.' },
]
</script>

<template>
  <div class="max-w-2xl pt-8">
    <h1 class="mb-4 text-lg">Про проєкт</h1>
    <p class="mb-4 text-sm leading-relaxed text-white/80">
      <b>ua.mappers</b> — база українських маперів гри osu!: профілі, їхні карти, статистика та історія змін. Дані беруться з
      osu! API v2, зберігаються в PostgreSQL і щодня доповнюються новими знімками, тому можна бачити динаміку підписників,
      рангів і популярності карт.
    </p>
    <h2 class="mb-2 mt-8 text-sm text-muted">Команда</h2>
    <ul class="space-y-3">
      <li v-for="t in team" :key="t.role" class="rounded border border-line bg-panel p-4 text-sm">
        <div class="font-medium">{{ t.role }}</div>
        <div class="mt-1 text-white/70">{{ t.work }}</div>
      </li>
    </ul>
    <h2 class="mb-2 mt-8 text-sm text-muted">Технології</h2>
    <p class="text-sm text-white/80">PostgreSQL · Java 21 · Vue 3 + TypeScript · Tailwind CSS · axios · Bun</p>
  </div>
</template>
