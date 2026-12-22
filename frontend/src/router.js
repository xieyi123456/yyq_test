import { createRouter, createWebHistory } from 'vue-router'
import { getToken } from './api'
import { store, restoreSession } from './store'

const routes = [
  { path: '/login', component: () => import('./pages/Login.vue'), meta: { guest: true } },
  { path: '/register', component: () => import('./pages/Register.vue'), meta: { guest: true } },
  { path: '/', component: () => import('./pages/Menu.vue') },
  { path: '/cart', component: () => import('./pages/Cart.vue') },
  { path: '/checkout', component: () => import('./pages/Checkout.vue') },
  { path: '/orders', component: () => import('./pages/Orders.vue') },
  { path: '/settings', component: () => import('./pages/Settings.vue') },
  {
    path: '/console',
    component: () => import('./pages/console/ConsoleLayout.vue'),
    meta: { admin: true },
    children: [
      { path: '', redirect: '/console/dashboard' },
      { path: 'dashboard', component: () => import('./pages/console/Dashboard.vue') },
      { path: 'dishes', component: () => import('./pages/console/Dishes.vue') },
      { path: 'dailymenu', component: () => import('./pages/console/DailyMenu.vue') }
    ]
  },
  { path: '/:pathMatch(.*)*', redirect: '/' }
]

const router = createRouter({ history: createWebHistory(), routes })

router.beforeEach(async (to) => {
  if (getToken() && !store.user) await restoreSession()
  const authed = !!getToken()
  if (to.meta.guest && authed) return '/'
  if (!to.meta.guest && !authed) return '/login'
  if (to.meta.admin && store.user?.role !== 'ADMIN') return '/'
  return true
})

export default router
