<script setup lang="ts">
const links = [
  { to: '/', label: 'Спільнота' },
  { to: '/ratings', label: 'Рейтинги' },
  { to: '/analytics', label: 'Аналітика' },
  { to: '/about', label: 'Про проєкт' },
]
</script>

<template>
  <header class="border-b border-line">
    <nav class="mx-auto flex max-w-6xl items-center gap-6 px-4 py-3 text-sm">
      <RouterLink to="/" class="font-semibold">
        <span class="text-gold">u</span><span class="text-accent">a</span>.mappers
      </RouterLink>
      <span class="h-4 w-px bg-line" />
      <RouterLink
        v-for="l in links"
        :key="l.to"
        :to="l.to"
        class="text-muted transition hover:text-white"
        active-class="!text-white"
        exact-active-class="!text-white"
      >
        {{ l.label }}
      </RouterLink>
    </nav>
  </header>
</template>
