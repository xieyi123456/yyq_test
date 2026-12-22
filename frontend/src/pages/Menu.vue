<script setup>
import { onMounted, reactive, ref, watch, computed } from 'vue'
import { api, ApiError } from '../api'
import { store, toast, refreshCart, connectEvents } from '../store'
import DishCard from '../components/DishCard.vue'
import DishModal from '../components/DishModal.vue'
import AiAssistant from '../components/AiAssistant.vue'

const CATEGORIES = ['Chinese', 'Western', 'Japanese', 'Light Meal', 'Korean', 'Southeast Asian']

const state = reactive({
  dishes: [], total: 0, page: 0, size: 12, loading: false,
  q: '', categories: new Set(), recommended: false, slot: null
})
const activeDish = ref(null)
const confirming = ref(null) // { dish, options, allergens }
const searchInput = ref('')

const today = new Date().toISOString().slice(0, 10)

async function load(reset = true) {
  state.loading = true
  try {
    const params = new URLSearchParams({ date: today, page: state.page, size: state.size })
    if (searchInput.value.trim()) params.set('q', searchInput.value.trim()) // server-side search, max 50 chars
    if (state.categories.size) params.set('categories', [...state.categories].join(','))
    if (state.recommended) params.set('recommended', 'true')
    const res = await api.get('/api/menu?' + params)
    state.total = res.total
    state.dishes = reset ? res.items : [...state.dishes, ...res.items]
    store.dishes = state.dishes // SSE stock updates patch this list live
  } finally { state.loading = false }
}

async function loadMore() {
  state.page += 1
  await load(false)
}

// Debounced search (input capped at 50 chars via maxlength)
let searchTimer = null
watch(searchInput, () => {
  clearTimeout(searchTimer)
  searchTimer = setTimeout(() => { state.page = 0; load() }, 350)
})

function toggleCat(c) {
  state.categories.has(c) ? state.categories.delete(c) : state.categories.add(c)
  state.page = 0
  load()
}

async function toggleRecommended() {
  state.recommended = !state.recommended
  state.page = 0
  load()
}

/**
 * Add to cart. Throttled per dish for the 9:30 peak (button re-enables after
 * 500ms). If the dish hits a flagged allergen the server responds with
 * {requireConfirm:true, allergens:[...]} and we show the confirm dialog.
 */
const throttle = new Set()
async function addToCart(dish, options = [], confirmed = false) {
  if (dish.soldOut || throttle.has(dish.id)) return
  throttle.add(dish.id)
  setTimeout(() => throttle.delete(dish.id), 500)
  try {
    const res = await api.post('/api/cart/items', { dishId: dish.id, options, confirm: confirmed })
    if (res && res.requireConfirm) {
      confirming.value = { dish, options, allergens: res.allergens }
      return
    }
    store.cartCount = res.totalQuantity
    store.cartTotal = res.totalCents
    toast(`${dish.name} added to cart`, 'success')
  } catch (e) {
    toast(e instanceof ApiError ? e.message : 'Could not add to cart', 'error')
  }
}

function confirmAddAnyway() {
  const c = confirming.value
  confirming.value = null
  addToCart(c.dish, c.options, true)
}

function openDish(d) { activeDish.value = d }

const cutoffNote = computed(() => {
  if (!state.slot) return ''
  return `Now ordering: ${state.slot.meal} of ${state.slot.date} · Lunch closes 10:00, Dinner closes 15:00`
})

onMounted(async () => {
  connectEvents()
  refreshCart()
  try { state.slot = await api.get('/api/orders/slot') } catch { }
  load()
})
</script>

<template>
  <div class="page">
    <div class="menu-head">
      <h1>Today's Menu</h1>
      <span class="hint">{{ cutoffNote }}</span>
      <div class="search-wrap">
        <span class="icon">🔍</span>
        <input class="input" v-model="searchInput" maxlength="50" placeholder="Search dishes (name or description)" />
      </div>
    </div>

    <div class="chips">
      <button v-for="c in CATEGORIES" :key="c" class="chip" :class="{ on: state.categories.has(c) }" @click="toggleCat(c)">{{ c }}</button>
      <div class="rec-toggle">
        <span>Recommended for me</span>
        <span class="switch">
          <input type="checkbox" :checked="state.recommended" @change="toggleRecommended" />
          <span class="knob"></span>
        </span>
      </div>
    </div>

    <div class="dish-grid">
      <DishCard v-for="d in state.dishes" :key="d.id" :dish="d" @open="openDish" @add="(dish) => addToCart(dish)" />
    </div>
    <p v-if="!state.loading && !state.dishes.length" class="empty"><span class="big">🍽️</span><br/>No dishes match your search</p>
    <div class="load-more" v-if="state.dishes.length < state.total">
      <button class="btn secondary" @click="loadMore" :disabled="state.loading">
        {{ state.loading ? 'Loading…' : `Load more (${state.dishes.length}/${state.total})` }}
      </button>
    </div>

    <DishModal :dish="activeDish" @close="activeDish = null" @add="(dish, options) => { activeDish = null; addToCart(dish, options) }" />

    <!-- Allergen reminder (PRD 4.1): warn and let the employee decide -->
    <div v-if="confirming" class="modal-mask" @click.self="confirming = null">
      <div class="modal" style="padding:24px">
        <h2 style="margin-bottom:8px">⚠️ Allergen Reminder</h2>
        <p style="font-size:14px">
          This dish contains an allergen you flagged:
          <b>{{ confirming.allergens.join(', ') }}</b>. Add anyway?
        </p>
        <div style="display:flex;gap:10px;justify-content:flex-end;margin-top:18px">
          <button class="btn secondary" @click="confirming = null">Don't add</button>
          <button class="btn danger" @click="confirmAddAnyway">Add anyway</button>
        </div>
      </div>
    </div>

    <AiAssistant />
  </div>
</template>
