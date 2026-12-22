<script setup>
import { onMounted, ref } from 'vue'
import { api, ApiError } from '../api'
import { toast } from '../store'

const ALLERGENS = ['Peanuts', 'Dairy', 'Egg', 'Gluten', 'Soy', 'Fish', 'Shellfish']
const CATEGORIES = ['Chinese', 'Western', 'Japanese', 'Light Meal', 'Korean', 'Southeast Asian']
const SPICE = ['None', 'Mild', 'Medium', 'Hot']
const TASTE = ['Light', 'Medium', 'Heavy']

const pref = ref({
  allergens: [], preferredCategories: [], spicePreference: 'None',
  tastePreference: 'Medium', budgetMin: null, budgetMax: null, recommendEnabled: false
})
const budgetMin = ref(null)
const budgetMax = ref(null)
const saving = ref(false)

function toggle(list, v) {
  const i = pref.value[list].indexOf(v)
  i >= 0 ? pref.value[list].splice(i, 1) : pref.value[list].push(v)
}

async function save() {
  if (budgetMin.value != null && budgetMax.value != null && budgetMin.value > budgetMax.value) {
    toast('Budget minimum cannot exceed maximum', 'error'); return
  }
  saving.value = true
  try {
    const body = {
      allergens: pref.value.allergens,
      preferredCategories: pref.value.preferredCategories,
      spicePreference: pref.value.spicePreference,
      tastePreference: pref.value.tastePreference,
      recommendEnabled: pref.value.recommendEnabled,
      budgetMinCents: budgetMin.value == null ? null : Math.round(budgetMin.value * 100),
      budgetMaxCents: budgetMax.value == null ? null : Math.round(budgetMax.value * 100)
    }
    pref.value = { ...pref.value, ...(await api.put('/api/preferences', body)) }
    budgetMin.value = pref.value.budgetMinCents != null ? pref.value.budgetMinCents / 100 : null
    budgetMax.value = pref.value.budgetMaxCents != null ? pref.value.budgetMaxCents / 100 : null
    toast('Preferences saved', 'success')
  } catch (e) {
    toast(e instanceof ApiError ? e.message : 'Save failed', 'error')
  } finally { saving.value = false }
}

onMounted(async () => {
  const p = await api.get('/api/preferences')
  pref.value = { ...pref.value, ...p }
  budgetMin.value = p.budgetMinCents != null ? p.budgetMinCents / 100 : null
  budgetMax.value = p.budgetMaxCents != null ? p.budgetMaxCents / 100 : null
})
</script>

<template>
  <div class="page" style="max-width:860px">
    <h1 style="font-size:22px">Settings</h1>
    <p class="hint">Your preferences power the "Recommended for me" sorting and the AI assistant. Flagged allergens trigger a reminder when you add a dish containing them.</p>

    <div class="settings-grid" style="margin-top:14px">
      <div class="card panel">
        <h3>⚠️ Allergens</h3>
        <div class="chips" style="margin:0">
          <button v-for="a in ALLERGENS" :key="a" class="chip"
                  :class="{ on: pref.allergens.includes(a) }" @click="toggle('allergens', a)">{{ a }}</button>
        </div>
        <p class="hint" style="margin-top:10px">Adding a dish with a flagged allergen will pop up a reminder.</p>

        <h3 style="margin-top:20px">💰 Meal budget (¥)</h3>
        <div style="display:flex;gap:10px;align-items:center">
          <input class="input" type="number" min="0" max="9999" step="0.5" v-model.number="budgetMin" placeholder="min e.g. 15" />
          <span class="muted">–</span>
          <input class="input" type="number" min="0" max="9999" step="0.5" v-model.number="budgetMax" placeholder="max e.g. 30" />
        </div>
        <p class="hint" style="margin-top:8px">Checkout will warn (but not block) when your cart total exceeds the max.</p>
      </div>

      <div class="card panel">
        <h3>🍜 Cuisine preferences</h3>
        <div class="chips" style="margin:0">
          <button v-for="c in CATEGORIES" :key="c" class="chip"
                  :class="{ on: pref.preferredCategories.includes(c) }" @click="toggle('preferredCategories', c)">{{ c }}</button>
        </div>
        <p class="hint" style="margin-top:8px">Used for sorting and highlighting when "Recommended for me" is on.</p>

        <h3 style="margin-top:20px">🌶 Spice level</h3>
        <div class="chips" style="margin:0">
          <button v-for="s in SPICE" :key="s" class="chip" :class="{ on: pref.spicePreference === s }"
                  @click="pref.spicePreference = s">{{ s }}</button>
        </div>

        <h3 style="margin-top:20px">🧂 Taste intensity</h3>
        <div class="chips" style="margin:0">
          <button v-for="t in TASTE" :key="t" class="chip" :class="{ on: pref.tastePreference === t }"
                  @click="pref.tastePreference = t">{{ t }}</button>
        </div>

        <div style="display:flex;align-items:center;gap:10px;margin-top:20px">
          <span class="switch">
            <input type="checkbox" v-model="pref.recommendEnabled" />
            <span class="knob"></span>
          </span>
          <span style="font-weight:700;font-size:14px">Sort menu by my preferences</span>
        </div>
      </div>
    </div>

    <div style="text-align:right;margin-top:16px">
      <button class="btn" @click="save" :disabled="saving">{{ saving ? 'Saving…' : 'Save Preferences' }}</button>
    </div>
  </div>
</template>
