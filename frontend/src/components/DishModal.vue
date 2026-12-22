<script setup>
import { computed, reactive, watch } from 'vue'
import { money } from '../utils/format'

const props = defineProps({ dish: { type: Object, default: null } })
const emit = defineEmits(['close', 'add'])

const state = reactive({ selections: {}, error: '' })

watch(() => props.dish, (d) => {
  state.selections = {}
  state.error = ''
  if (d) for (const g of d.customization || []) state.selections[g.name] = g.required ? '' : null
})

const unitPrice = computed(() => {
  if (!props.dish) return 0
  let total = props.dish.priceCents
  for (const g of props.dish.customization || []) {
    const sel = state.selections[g.name]
    if (!sel) continue
    const opt = g.options.find(o => o.label === sel)
    if (opt) total += opt.priceCents
  }
  return total
})

function choose(group, label) {
  state.selections[group] = label
  state.error = ''
}

function add() {
  state.error = ''
  const options = []
  for (const g of props.dish.customization || []) {
    const sel = state.selections[g.name]
    if (g.required && !sel) { state.error = `Please choose a "${g.name}" option`; return }
    if (sel) options.push({ group: g.name, label: sel })
  }
  emit('add', props.dish, options)
}
</script>

<template>
  <div v-if="dish" class="modal-mask" @click.self="emit('close')">
    <div class="modal">
      <img class="modal-img" :src="dish.imageUrl" :alt="dish.name" />
      <div class="modal-body">
        <h2>{{ dish.name }}</h2>
        <div style="display:flex;gap:6px;margin:6px 0;flex-wrap:wrap">
          <span class="tag">{{ dish.category }}</span>
          <span v-if="dish.spiceLevel" class="tag" :class="'spice-' + dish.spiceLevel">🌶 {{ dish.spiceLevel }}</span>
          <span class="tag">Protein: {{ dish.protein || 'None' }}</span>
          <span v-if="dish.stock != null && !dish.soldOut" class="stock-badge" :class="{ low: dish.lowStock }">{{ dish.stock }} left today</span>
          <span v-if="dish.soldOut" class="stock-badge out">Sold out</span>
        </div>
        <p style="color:var(--muted);font-size:14px">{{ dish.description }}</p>
        <div v-if="dish.allergens && dish.allergens.length" class="warn-banner" style="margin-top:0">
          ⚠️ Allergens: {{ dish.allergens.join(', ') }}
        </div>

        <div v-for="g in dish.customization || []" :key="g.name" class="opt-group">
          <span class="g-name">{{ g.name }} <span v-if="g.required" class="req">REQUIRED</span></span>
          <div class="opts">
            <button v-for="o in g.options" :key="o.label" class="opt"
                    :class="{ on: state.selections[g.name] === o.label }" @click="choose(g.name, o.label)">
              {{ o.label }}<span v-if="o.priceCents > 0"> +{{ money(o.priceCents) }}</span>
            </button>
          </div>
        </div>
        <p class="error-text" v-if="state.error">{{ state.error }}</p>
      </div>
      <div class="modal-footer">
        <div>
          <span class="hint">Unit price</span>
          <div class="price" style="font-size:20px">{{ money(unitPrice) }}</div>
        </div>
        <button class="btn" :disabled="dish.soldOut" @click="add">
          {{ dish.soldOut ? 'Sold out' : 'Add to Cart' }}
        </button>
      </div>
    </div>
  </div>
</template>
