<script setup>
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { api, ApiError } from '../api'
import { store, toast } from '../store'
import { money } from '../utils/format'

const router = useRouter()
const items = ref([])
const total = ref(0)
const busy = ref(false)
const MAX = 5

async function load() {
  const cart = await api.get('/api/cart')
  items.value = cart.items
  total.value = cart.totalCents
  store.cartCount = cart.totalQuantity
}

async function setQty(item, qty) {
  if (busy.value || item.quantity === qty) return
  busy.value = true
  try {
    if (qty <= 0) await api.delete('/api/cart/items/' + item.id)
    else await api.patch('/api/cart/items/' + item.id, { quantity: qty })
    await load()
  } catch (e) {
    toast(e instanceof ApiError ? e.message : 'Update failed', 'error')
  } finally { busy.value = false }
}

function optText(item) {
  return (item.options || []).map(o => o.label).join(' + ')
}

onMounted(load)
</script>

<template>
  <div class="page" style="max-width:760px">
    <h1 style="font-size:22px">🛒 Cart</h1>
    <p class="hint">Each order is limited to {{ MAX }} items in total (all dishes combined).</p>

    <div v-if="!items.length" class="empty">
      <span class="big">🛒</span><br/>Your cart is empty
      <div style="margin-top:14px"><router-link to="/" class="btn">Browse the menu</router-link></div>
    </div>

    <div v-else class="card list-card" style="margin-top:12px">
      <div v-for="i in items" :key="i.id" class="line-item">
        <img :src="i.imageUrl" :alt="i.name" />
        <div class="li-main">
          <div class="li-name">{{ i.name }}</div>
          <div class="li-opts" v-if="optText(i)">{{ optText(i) }}</div>
          <div class="li-opts" style="margin-top:2px">{{ money(i.unitPriceCents) }} each</div>
        </div>
        <div class="stepper">
          <button @click="setQty(i, i.quantity - 1)" :disabled="busy" title="Decrease">−</button>
          <span class="qty">{{ i.quantity }}</span>
          <button @click="setQty(i, i.quantity + 1)" :disabled="busy || store.cartCount >= MAX"
                  :title="store.cartCount >= MAX ? 'Order limit of 5 items reached' : 'Increase'">＋</button>
        </div>
        <div style="width:80px;text-align:right;font-weight:700">{{ money(i.lineTotalCents) }}</div>
      </div>
      <div class="summary-row total">
        <span>Total ({{ store.cartCount }}/{{ MAX }} items)</span>
        <span>{{ money(total) }}</span>
      </div>
    </div>

    <div v-if="items.length" style="display:flex;justify-content:flex-end;margin-top:16px">
      <router-link to="/checkout" class="btn" :disabled="busy">Go to Checkout →</router-link>
    </div>
  </div>
</template>
