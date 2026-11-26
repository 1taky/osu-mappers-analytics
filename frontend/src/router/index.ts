import { createRouter, createWebHistory } from 'vue-router'

export default createRouter({
  history: createWebHistory(),
  scrollBehavior: () => ({ top: 0 }),
  routes: [
    { path: '/', name: 'community', component: () => import('@/views/CommunityView.vue') },
    { path: '/mapper/:id(\\d+)', name: 'mapper', component: () => import('@/views/MapperView.vue') },
    { path: '/ratings', name: 'ratings', component: () => import('@/views/RatingsView.vue') },
    { path: '/analytics', name: 'analytics', component: () => import('@/views/AnalyticsView.vue') },
    { path: '/about', name: 'about', component: () => import('@/views/AboutView.vue') },
    { path: '/:pathMatch(.*)*', name: 'not-found', component: () => import('@/views/NotFoundView.vue') },
  ],
})
