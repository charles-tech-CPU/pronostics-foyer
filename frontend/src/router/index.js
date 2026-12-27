import { createRouter, createWebHistory } from 'vue-router'
import OpenView from '../views/OpenView.vue'

const routes = [
  { path: '/', name: 'open', component: OpenView },
  { path: '/mes-pronostics', name: 'history', component: () => import('../views/HistoryView.vue') },
  { path: '/tableau-de-bord', name: 'dashboard', component: () => import('../views/DashboardView.vue') },
  { path: '/reglages', name: 'settings', component: () => import('../views/SettingsView.vue') },
  { path: '/:pathMatch(.*)*', redirect: '/' }
]

export default createRouter({ history: createWebHistory(), routes })
