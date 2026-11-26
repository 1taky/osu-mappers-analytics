<script setup lang="ts">
import AppHeader from '@/components/AppHeader.vue'
</script>

<template>
  <AppHeader />
  <main class="mx-auto max-w-6xl px-4 pb-16">
    <RouterView />
  </main>
</template>
