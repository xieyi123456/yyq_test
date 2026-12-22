import { reactive } from 'vue'
import { api, setToken, getToken } from './api'

/** Tiny global store: session, cart badge, menu SSE updates, toasts. */
export const store = reactive({
  user: JSON.parse(localStorage.getItem('webox_user') || 'null'),
  cartCount: 0,
  cartTotal: 0,
  dishes: [],
  toasts: [],
  sse: null
})

export function setUser(u) {
  store.user = u
  if (u) localStorage.setItem('webox_user', JSON.stringify(u))
  else localStorage.removeItem('webox_user')
}

export async function restoreSession() {
  if (!getToken()) return
  try { setUser(await api.get('/api/auth/me')) }
  catch { /* 401 handler already cleared */ }
}

export async function refreshCart() {
  try {
    const cart = await api.get('/api/cart')
    store.cartCount = cart.totalQuantity
    store.cartTotal = cart.totalCents
  } catch { /* not signed in */ }
}

let toastId = 0
export function toast(message, type = 'info') {
  const id = ++toastId
  store.toasts.push({ id, message, type })
  setTimeout(() => { store.toasts = store.toasts.filter(t => t.id !== id) }, 3500)
}

/** Live stock updates (PRD 5.1): one SSE stream, dishes patched in place. */
export function connectEvents() {
  if (!getToken() || store.sse) return
  const es = new EventSource('/api/events?token=' + encodeURIComponent(getToken()))
  es.addEventListener('stock', (e) => {
    const payload = JSON.parse(e.data)
    const dish = store.dishes.find(d => d.id === payload.dishId)
    if (dish) {
      dish.stock = payload.stock
      dish.soldOut = payload.stock <= 0
      dish.lowStock = payload.stock > 0 && payload.stock <= 3
    }
  })
  es.onerror = () => { es.close(); store.sse = null; setTimeout(connectEvents, 5000) }
  store.sse = es
}
