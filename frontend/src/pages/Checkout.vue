<script setup>
import { onMounted, ref, computed } from 'vue'
import { useRouter } from 'vue-router'
import { api, ApiError } from '../api'
import { store, toast } from '../store'
import { money } from '../utils/format'

const router = useRouter()
const items = ref([])
const total = ref(0)
const addresses = ref([])
const slot = ref(null) // nearest available {date, meal}
const date = ref('')
const meal = ref('')
const address = ref('')
const budget = ref(null)
const existing = ref(null) // active order for the chosen slot
const success = ref(null)  // placed order
const submitting = ref(false)
const error = ref('')

// One key per checkout session: retries & double-clicks carry the same key,
// the server guarantees a single order is created (PRD 3.4)
const idempotencyKey = crypto.randomUUID()

const MAX = 5

function addDays(n) {
  const d = new Date()
  d.setDate(d.getDate() + n)
  return d.toISOString().slice(0, 10)
}

const overBudget = computed(() =>
  budget.value?.budgetMaxCents != null && total.value > budget.value.budgetMaxCents)

async function checkExisting() {
  existing.value = null
  if (!date.value || !meal.value) return
  try { existing.value = await api.get(`/api/orders/active?date=${date.value}&meal=${meal.value}`) } catch { }
}

function chooseSlot(s) {
  date.value = s.date
  meal.value = s.meal
  checkExisting()
}

async function submit() {
  error.value = ''
  if (!address.value.trim()) { error.value = 'Please enter a delivery address'; return }
  if (existing.value?.orderId) { error.value = 'You already have an active order for this date and meal'; return }
  submitting.value = true
  try {
    const order = await api.post('/api/orders', {
      serveDate: date.value, meal: meal.value,
      deliveryAddress: address.value.trim(), idempotencyKey
    })
    success.value = order
    store.cartCount = 0
    store.cartTotal = 0
  } catch (e) {
    if (e instanceof ApiError && e.status === 409) {
      // Could be duplicate order or insufficient stock - refresh state either way
      await checkExisting()
      if (e.items?.length) {
        error.value = e.message
        toast('Stock changed while submitting. Please adjust and retry.', 'warn')
      } else error.value = e.message
    } else {
      error.value = e instanceof ApiError ? e.message : 'Submit failed. Please try again.'
    }
  } finally { submitting.value = false }
}

onMounted(async () => {
  const cart = await api.get('/api/cart')
  items.value = cart.items
  total.value = cart.totalCents
  if (!cart.items.length && !success.value) return
  budget.value = await api.get('/api/preferences')
  addresses.value = await api.get('/api/orders/addresses')
  slot.value = await api.get('/api/orders/slot')
  chooseSlot(slot.value)
})
</script>

<template>
  <div class="page" style="max-width:760px">
    <!-- success view -->
    <div v-if="success" class="card" style="padding:28px;text-align:center">
      <div style="font-size:52px">✅</div>
      <h1 style="font-size:22px;margin:8px 0">Order placed successfully!</h1>
      <p class="hint">Order number: <b style="color:var(--text)">{{ success.orderNo }}</b></p>
      <div class="card" style="margin:18px auto;max-width:420px;padding:16px;text-align:left">
        <div class="summary-row"><span class="hint">Delivery date</span><b>{{ success.serveDate }}</b></div>
        <div class="summary-row"><span class="hint">Meal</span><b>{{ success.meal }}</b></div>
        <div class="summary-row"><span class="hint">Address</span><b>{{ success.deliveryAddress }}</b></div>
        <div class="summary-row total"><span>Total</span><span>{{ money(success.totalCents) }}</span></div>
      </div>
      <button class="btn" @click="router.push('/orders')">View My Orders</button>
    </div>

    <template v-else>
      <h1 style="font-size:22px">Checkout</h1>

      <div v-if="!items.length" class="empty">
        <span class="big">🛒</span><br/>Your cart is empty
        <div style="margin-top:14px"><router-link to="/" class="btn">Browse the menu</router-link></div>
      </div>

      <template v-else>
        <div class="card list-card" style="margin-top:12px">
          <div v-for="i in items" :key="i.id" class="line-item">
            <img :src="i.imageUrl" />
            <div class="li-main">
              <div class="li-name">{{ i.name }} × {{ i.quantity }}</div>
              <div class="li-opts" v-if="(i.options || []).length">{{ i.options.map(o => o.label).join(' + ') }}</div>
            </div>
            <div style="font-weight:700">{{ money(i.lineTotalCents) }}</div>
          </div>
          <div class="summary-row total"><span>Total</span><span>{{ money(total) }}</span></div>
        </div>

        <div class="card" style="padding:16px 18px;margin-top:14px">
          <div style="display:grid;grid-template-columns:1fr 1fr;gap:14px">
            <div>
              <label class="label">Delivery date</label>
              <select class="input" v-model="date" @change="checkExisting">
                <option v-for="d in 7" :key="d" :value="slot && d === 1 ? slot.date : addDays(d - 1)">{{ addDays(d - 1) }}</option>
              </select>
            </div>
            <div>
              <label class="label">Meal</label>
              <select class="input" v-model="meal" @change="checkExisting">
                <option value="Lunch">Lunch (order before 10:00)</option>
                <option value="Dinner">Dinner (order before 15:00)</option>
              </select>
            </div>
          </div>
          <p class="hint" style="margin-top:8px">
            Suggested nearest available slot: <b>{{ slot?.date }} {{ slot?.meal }}</b>. Lunch must be ordered before 10:00 and dinner before 15:00 on the same day.
          </p>

          <label class="label">Delivery address</label>
          <input class="input" v-model="address" maxlength="200" placeholder="e.g. 3F Desk Area A-12" />
          <div v-if="addresses.length" class="hint" style="margin-top:6px">
            Recent:
            <button v-for="a in addresses.slice(0, 3)" :key="a" class="chip" style="padding:2px 10px;margin-left:6px" @click="address = a">{{ a }}</button>
          </div>

          <div v-if="overBudget" class="warn-banner">
            💡 Your total {{ money(total) }} exceeds your meal budget of {{ money(budget.budgetMaxCents) }}. You can still place the order.
          </div>

          <p class="error-text" v-if="error">{{ error }}</p>

          <div v-if="existing?.orderId" style="margin-top:14px;display:flex;gap:10px;align-items:center">
            <span class="hint">You already have an active order ({{ existing.orderNo }}) for {{ date }} {{ meal }}.</span>
            <button class="btn" @click="router.push('/orders')">View Existing Order</button>
          </div>

          <button v-else class="btn" style="width:100%;margin-top:16px" :disabled="submitting" @click="submit">
            {{ submitting ? 'Placing order…' : `Place Order · ${money(total)}` }}
          </button>
        </div>
      </template>
    </template>
  </div>
</template>
