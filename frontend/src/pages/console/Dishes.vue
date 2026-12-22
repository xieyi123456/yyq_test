<script setup>
import { onMounted, reactive, ref } from 'vue'
import { api, ApiError } from '../../api'
import { toast } from '../../store'
import { money } from '../../utils/format'

const CATEGORIES = ['Chinese', 'Western', 'Japanese', 'Light Meal', 'Korean', 'Southeast Asian']
const ALLERGENS = ['Peanuts', 'Dairy', 'Egg', 'Gluten', 'Soy', 'Fish', 'Shellfish']
const SPICE = ['None', 'Mild', 'Medium', 'Hot']

const state = reactive({ items: [], total: 0, page: 0, q: '', cat: '' })
const editing = ref(null) // dish form model
const saving = ref(false)
const imgBusy = ref(false)

function emptyForm() {
  return {
    id: null, name: '', description: '', price: null, category: 'Chinese', protein: '',
    allergens: [], spiceLevel: 'None', customization: '', imageUrl: '', active: true
  }
}

async function load() {
  const params = new URLSearchParams({ page: state.page, size: 20 })
  if (state.q.trim()) params.set('q', state.q.trim())
  if (state.cat) params.set('categories', state.cat)
  const res = await api.get('/api/console/dishes?' + params)
  state.items = res.items
  state.total = res.total
}

let timer = null
function onSearch() { clearTimeout(timer); timer = setTimeout(load, 350) }

function openEdit(d) {
  editing.value = {
    id: d.id, name: d.name, description: d.description, price: d.priceCents / 100,
    category: d.category, protein: d.protein, allergens: [...(d.allergens || [])],
    spiceLevel: d.spiceLevel,
    // pretty-printed groups: one per line "Name|required|opt,opt(+100),..."
    customization: (d.customization || []).map(g =>
      `${g.name}|${g.required ? 'required' : 'optional'}|` +
      g.options.map(o => o.label + (o.priceCents ? `(+${o.priceCents / 100})` : '')).join(',')
    ).join('\n'),
    imageUrl: d.imageUrl || '', active: d.active
  }
}

function parseCustomization(text) {
  const lines = (text || '').split('\n').map(l => l.trim()).filter(Boolean)
  return lines.map(line => {
    const [name, req, opts] = line.split('|').map(s => s?.trim())
    const options = (opts || '').split(',').map(s => s.trim()).filter(Boolean).map(o => {
      const m = o.match(/^(.+?)\(\+(\d+(?:\.\d+)?)\)$/)
      if (m) return { label: m[1].trim(), priceCents: Math.round(parseFloat(m[2]) * 100) }
      return { label: o, priceCents: 0 }
    })
    return { name: name || 'Options', required: (req || 'optional').toLowerCase() === 'required', options }
  }).filter(g => g.options.length)
}

async function save() {
  const f = editing.value
  if (!f.name.trim() || f.price == null || f.price < 0) { toast('Name and a valid price are required', 'error'); return }
  saving.value = true
  try {
    const body = {
      name: f.name.trim(), description: f.description.trim() || 'No description yet',
      priceCents: Math.round(f.price * 100), category: f.category,
      protein: f.protein.trim() || 'None', allergens: f.allergens,
      spiceLevel: f.spiceLevel, customization: parseCustomization(f.customization),
      imageUrl: f.imageUrl, active: f.active
    }
    if (f.id) await api.put('/api/console/dishes/' + f.id, body)
    else await api.post('/api/console/dishes', body)
    toast(f.id ? 'Dish updated' : 'Dish created', 'success')
    editing.value = null
    await load()
  } catch (e) {
    toast(e instanceof ApiError ? e.message : 'Save failed', 'error')
  } finally { saving.value = false }
}

async function toggleActive(d) {
  try {
    await api.patch(`/api/console/dishes/${d.id}/active`, { active: !d.active })
    toast(d.active ? `${d.name} taken off the shelf` : `${d.name} back on the shelf`, 'success')
    await load()
  } catch (e) { toast(e instanceof ApiError ? e.message : 'Update failed', 'error') }
}

async function upload(ev) {
  const file = ev.target.files?.[0]
  if (!file) return
  imgBusy.value = true
  try {
    const res = await api.upload(file)
    editing.value.imageUrl = res.url
    toast('Image uploaded', 'success')
  } catch (e) {
    toast(e instanceof ApiError ? e.message : 'Upload failed', 'error')
  } finally { imgBusy.value = false; ev.target.value = '' }
}

onMounted(load)
</script>

<template>
  <div>
    <div class="menu-head">
      <h1 style="font-size:22px;margin:0">🍽 Dishes <span class="hint">({{ state.total }})</span></h1>
      <div class="search-wrap">
        <input class="input" v-model="state.q" maxlength="50" placeholder="Search dishes" @input="onSearch" />
      </div>
      <select class="input" style="width:180px" v-model="state.cat" @change="load">
        <option value="">All categories</option>
        <option v-for="c in CATEGORIES" :key="c" :value="c">{{ c }}</option>
      </select>
      <button class="btn" @click="editing = emptyForm()">＋ New Dish</button>
    </div>

    <div class="card table-wrap">
      <table class="grid">
        <thead>
          <tr>
            <th>Image</th><th>Name</th><th>Category</th><th>Price</th><th>Spice</th>
            <th>Allergens</th><th>Status</th><th style="width:150px">Actions</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="d in state.items" :key="d.id">
            <td><img class="thumb" :src="d.imageUrl" /></td>
            <td><b>{{ d.name }}</b><div class="hint">{{ d.description.slice(0, 40) }}…</div></td>
            <td><span class="tag">{{ d.category }}</span></td>
            <td><b>{{ money(d.priceCents) }}</b></td>
            <td>{{ d.spiceLevel }}</td>
            <td><span class="hint">{{ (d.allergens || []).join(', ') || '—' }}</span></td>
            <td>
              <span class="status-pill" :class="d.active ? 'status-Confirmed' : 'status-Cancelled'">
                {{ d.active ? 'On shelf' : 'Off shelf' }}
              </span>
            </td>
            <td>
              <button class="btn secondary small" @click="openEdit(d)">Edit</button>
              <button class="btn small" :class="d.active ? 'danger' : ''" style="margin-left:6px" @click="toggleActive(d)">
                {{ d.active ? 'Take off' : 'Put on' }}
              </button>
            </td>
          </tr>
        </tbody>
      </table>
    </div>
    <p class="hint" style="margin-top:8px">Off-shelf dishes are hidden from the employee menu.</p>

    <!-- create / edit modal -->
    <div v-if="editing" class="modal-mask" @click.self="editing = null">
      <div class="modal" style="padding:22px 24px">
        <h2 style="margin:0 0 12px">{{ editing.id ? 'Edit Dish' : 'New Dish' }}</h2>
        <label class="label">Name *</label>
        <input class="input" v-model="editing.name" maxlength="120" />
        <label class="label">Description</label>
        <textarea class="input" v-model="editing.description" maxlength="500" rows="2"></textarea>
        <div style="display:grid;grid-template-columns:1fr 1fr;gap:12px">
          <div>
            <label class="label">Price (¥) *</label>
            <input class="input" type="number" step="0.1" min="0" v-model.number="editing.price" />
          </div>
          <div>
            <label class="label">Category</label>
            <select class="input" v-model="editing.category">
              <option v-for="c in CATEGORIES" :key="c">{{ c }}</option>
            </select>
          </div>
          <div>
            <label class="label">Protein</label>
            <input class="input" v-model="editing.protein" maxlength="100" placeholder="Chicken / None / Tofu, Pork" />
          </div>
          <div>
            <label class="label">Spice level</label>
            <select class="input" v-model="editing.spiceLevel">
              <option v-for="s in SPICE" :key="s">{{ s }}</option>
            </select>
          </div>
        </div>
        <label class="label">Allergens</label>
        <div class="chips" style="margin:0">
          <button v-for="a in ALLERGENS" :key="a" class="chip" :class="{ on: editing.allergens.includes(a) }"
                  @click="editing.allergens.includes(a) ? editing.allergens.splice(editing.allergens.indexOf(a), 1) : editing.allergens.push(a)">
            {{ a }}
          </button>
        </div>
        <label class="label">Customization options (one group per line: <code>Name|required|Opt1,Opt2(+2.5)</code>)</label>
        <textarea class="input" v-model="editing.customization" rows="3"
                  placeholder="Bun|required|Plain,Whole Wheat&#10;Add-ons|optional|Cheese(+3),Bacon(+5)"></textarea>
        <label class="label">Image</label>
        <div style="display:flex;gap:10px;align-items:center">
          <img v-if="editing.imageUrl" :src="editing.imageUrl" style="width:64px;height:48px;border-radius:8px;object-fit:cover" />
          <input type="file" accept=".jpg,.jpeg,.png,.webp" @change="upload" :disabled="imgBusy" />
        </div>
        <div style="display:flex;align-items:center;gap:10px;margin-top:12px">
          <span class="switch"><input type="checkbox" v-model="editing.active" /><span class="knob"></span></span>
          <span style="font-size:14px;font-weight:600">On shelf (visible to employees)</span>
        </div>
        <div style="display:flex;justify-content:flex-end;gap:10px;margin-top:18px">
          <button class="btn secondary" @click="editing = null">Cancel</button>
          <button class="btn" @click="save" :disabled="saving">{{ saving ? 'Saving…' : 'Save' }}</button>
        </div>
      </div>
    </div>
  </div>
</template>
