<script setup>
import { onMounted, ref } from 'vue'
import { api, ApiError } from '../api'
import { toast } from '../store'
import { money } from '../utils/format'

const orders = ref([])
const open = ref(null)

async function load() { orders.value = await api.get('/api/orders') }

async function cancel(o) {
  try {
    await api.post(`/api/orders/${o.id}/cancel`)
    toast(`Order ${o.orderNo} cancelled`, 'success')
    await load()
  } catch (e) {
    toast(e instanceof ApiError ? e.message : 'Cancel failed', 'error')
  }
}

onMounted(load)
</script>

<template>
  <div class="page" style="max-width:760px">
    <h1 style="font-size:22px">My Orders</h1>
    <p v-if="!orders.length" class="empty"><span class="big">🧾</span><br/>No orders yet — the menu is waiting</p>

    <div v-for="o in orders" :key="o.id" class="card order-card" @click="open = open === o.id ? null : o.id">
      <div class="order-head">
        <div>
          <b>{{ o.orderNo }}</b>
          <span class="hint" style="margin-left:8px">{{ o.serveDate }} · {{ o.meal }}</span>
        </div>
        <div style="display:flex;gap:10px;align-items:center">
          <span class="status-pill" :class="'status-' + o.status">{{ o.status }}</span>
          <b>{{ money(o.totalCents) }}</b>
        </div>
      </div>
      <div class="hint" style="margin-top:4px">
        {{ o.items.length }} item(s) · {{ o.deliveryAddress }}
      </div>

      <div v-if="open === o.id" style="margin-top:12px;border-top:1px solid var(--line);padding-top:10px" @click.stop>
        <div v-for="i in o.items" :key="i.id" class="summary-row">
          <span>
            {{ i.dishName }} × {{ i.quantity }}
            <span class="hint" v-if="(i.options || []).length">({{ i.options.map(x => x.label).join(' + ') }})</span>
          </span>
          <span>{{ money(i.lineTotalCents) }}</span>
        </div>
        <div class="summary-row total"><span>Total</span><span>{{ money(o.totalCents) }}</span></div>
        <div style="text-align:right;margin-top:10px" v-if="o.status === 'Pending'">
          <button class="btn danger small" @click.stop="cancel(o)">Cancel Order</button>
        </div>
        <p v-else class="hint" style="text-align:right;margin:0">Only Pending orders can be cancelled.</p>
      </div>
    </div>
  </div>
</template>
