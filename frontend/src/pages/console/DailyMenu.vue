<script setup>
import { onMounted, ref } from 'vue'
import { api, ApiError } from '../../api'
import { toast } from '../../store'
import { money } from '../../utils/format'

const date = ref(new Date(Date.now() + 86400000).toISOString().slice(0, 10)) // default: next day
const rows = ref([])
const saving = ref(false)
const dirty = ref(false)

async function load() {
  rows.value = await api.get('/api/console/menu/' + date.value)
  dirty.value = false
}

function onMenu(d) {
  // stock -1 means "not on the menu"; any number >= 0 means it is on the menu
  return d.stock >= 0
}

function include(d, ev) {
  if (ev.target.checked) { if (d.stock < 0) d.stock = 20 }
  else d.stock = -1
  dirty.value = true
}

function setStock(d, ev) {
  const v = parseInt(ev.target.value, 10)
  d.stock = isNaN(v) ? 0 : Math.max(0, v)
  dirty.value = true
}

async function save() {
  saving.value = true
  try {
    const reqs = rows.value.filter(r => r.stock >= 0).map(r => ({ dishId: r.dishId, stock: r.stock }))
    rows.value = await api.put('/api/console/menu/' + date.value, reqs)
    dirty.value = false
    toast(`Day menu saved for ${date.value} (${reqs.length} dishes)`, 'success')
  } catch (e) {
    toast(e instanceof ApiError ? e.message : 'Save failed', 'error')
  } finally { saving.value = false }
}

onMounted(load)
</script>

<template>
  <div>
    <div class="menu-head">
      <h1 style="font-size:22px;margin:0">📅 Daily Menu & Stock</h1>
      <input class="input" type="date" v-model="date" @change="load" style="width:170px" />
      <span class="hint">Default is tomorrow; you can also adjust TODAY's menu for live demos.</span>
      <span style="flex:1"></span>
      <button class="btn" @click="save" :disabled="saving || !dirty">{{ saving ? 'Saving…' : 'Save Day Menu' }}</button>
    </div>
    <p class="hint" style="margin-bottom:10px">Unticked dishes don't appear on that day's employee menu. Stock counts down in real time as orders come in, and restores when orders are cancelled.</p>

    <div class="card table-wrap">
      <table class="grid">
        <thead>
          <tr><th style="width:60px">On menu</th><th>Dish</th><th>Category</th><th>Price</th><th style="width:140px">Stock for {{ date }}</th></tr>
        </thead>
        <tbody>
          <tr v-for="d in rows" :key="d.dishId" :style="d.stock === 0 ? 'opacity:.6' : ''">
            <td><input type="checkbox" :checked="onMenu(d)" @change="include(d, $event)" /></td>
            <td><b>{{ d.name }}</b></td>
            <td><span class="tag">{{ d.category }}</span></td>
            <td>{{ money(d.priceCents) }}</td>
            <td>
              <input v-if="d.stock >= 0" class="input" type="number" min="0" style="width:100px"
                     :value="d.stock" @input="setStock(d, $event)" />
              <span v-else class="hint">not on menu</span>
            </td>
          </tr>
        </tbody>
      </table>
    </div>
  </div>
</template>
