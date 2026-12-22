<script setup>
import { money } from '../utils/format'

const props = defineProps({ dish: { type: Object, required: true } })
const emit = defineEmits(['open', 'add'])
</script>

<template>
  <div class="card dish-card" @click="emit('open', dish)">
    <img class="dish-img" :src="dish.imageUrl" :alt="dish.name" loading="lazy" />
    <div class="dish-body">
      <div class="dish-name">
        {{ dish.name }}
        <span v-if="dish.recommendScore >= 2" class="tag for-you">For you</span>
      </div>
      <div style="display:flex;gap:6px;align-items:center">
        <span class="tag">{{ dish.category }}</span>
        <span v-if="dish.spiceLevel && dish.spiceLevel !== 'None'" class="tag" :class="'spice-' + dish.spiceLevel">🌶 {{ dish.spiceLevel }}</span>
      </div>
      <div class="dish-row">
        <span class="price">{{ money(dish.priceCents) }}</span>
        <span v-if="dish.soldOut" class="stock-badge out">Sold out</span>
        <span v-else-if="dish.lowStock" class="stock-badge low">Only {{ dish.stock }} left</span>
        <button class="add-btn" :disabled="dish.soldOut" @click.stop="emit('add', dish)"
                :title="dish.soldOut ? 'Sold out for today' : 'Add to cart'">＋</button>
      </div>
    </div>
  </div>
</template>
