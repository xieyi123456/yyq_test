<script setup>
import { ref } from 'vue'
import { api } from '../api'
import { store, toast, refreshCart } from '../store'
import { money } from '../utils/format'

const open = ref(false)
const query = ref('')
const busy = ref(false)
const streamText = ref('')
const picks = ref([]) // [{dish, reason}]
const err = ref('')

const EXAMPLES = [
  'I want something light today',
  'A high-protein low-fat lunch',
  'Something spicy under ¥25'
]

async function ask(q) {
  if (!q.trim() || busy.value) return
  query.value = q
  busy.value = true
  streamText.value = ''
  picks.value = []
  err.value = ''
  let buffer = ''
  try {
    const res = await fetch('/api/ai/recommend', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Authorization: 'Bearer ' + (localStorage.getItem('webox_token') || '') },
      body: JSON.stringify({ query: q.trim() })
    })
    if (!res.ok) { const d = await res.json().catch(() => ({})); throw new Error(d.error || 'AI request failed') }
    const reader = res.body.getReader()
    const decoder = new TextDecoder()
    let chunkBuf = ''
    for (;;) {
      const { done, value } = await reader.read()
      if (done) break
      chunkBuf += decoder.decode(value, { stream: true })
      const events = chunkBuf.split('\n\n')
      chunkBuf = events.pop() || ''
      for (const evt of events) {
        const lines = evt.split('\n')
        const name = (lines.find(l => l.startsWith('event:')) || '').slice(6).trim()
        const data = (lines.find(l => l.startsWith('data:')) || '').slice(5).trim()
        if (!data) continue
        if (name === 'delta') { buffer += JSON.parse(data).text; streamText.value = buffer }
        else if (name === 'done') {
          const payload = JSON.parse(data)
          picks.value = payload.dishes || []
          if (!picks.value.length && payload.text) err.value = payload.text
        } else if (name === 'error') err.value = JSON.parse(data).message
      }
    }
  } catch (e) {
    err.value = e.message || 'AI assistant is unavailable right now'
  } finally { busy.value = false }
}

async function quickAdd(pick) {
  try {
    const res = await api.post('/api/cart/items', { dishId: pick.dish.id, options: [], confirm: true })
    if (res && res.requireConfirm) { toast('This dish contains one of your flagged allergens', 'warn'); return }
    store.cartCount = res.totalQuantity
    store.cartTotal = res.totalCents
    toast(`${pick.dish.name} added to cart`, 'success')
  } catch { toast('Could not add to cart', 'error') }
}
</script>

<template>
  <div>
    <button class="ai-fab" @click="open = !open">✨ AI Assistant</button>
    <div v-if="open" class="card ai-panel">
      <div class="ai-stream">
        <p class="hint" style="margin-top:0">Tell me what you feel like eating — I'll pick from today's menu, matching your preferences and avoiding your allergens and anything you ate recently.</p>
        <template v-if="streamText && !picks.length">
          <span style="color:var(--muted)">{{ streamText }}<span v-if="busy" class="blink">▌</span></span>
        </template>
        <template v-if="picks.length">
          <div v-for="p in picks" :key="p.dish.id" class="ai-pick">
            <div style="display:flex;gap:10px;align-items:center">
              <img :src="p.dish.imageUrl" style="width:56px;height:42px;border-radius:8px;object-fit:cover" />
              <div style="flex:1">
                <b>{{ p.dish.name }}</b>
                <div class="hint">{{ money(p.dish.priceCents) }} · {{ p.dish.category }}</div>
              </div>
              <button class="btn small" @click="quickAdd(p)">Add</button>
            </div>
            <div class="ai-reason">💬 {{ p.reason }}</div>
          </div>
        </template>
        <p v-if="err" class="error-text">{{ err }}</p>
      </div>
      <div class="ai-examples">
        <button v-for="e in EXAMPLES" :key="e" @click="ask(e)">{{ e }}</button>
      </div>
      <div class="ai-input">
        <input class="input" v-model="query" maxlength="200" placeholder="e.g. Something spicy under ¥25" @keydown.enter="ask(query)" />
        <button class="btn" @click="ask(query)" :disabled="busy">{{ busy ? '…' : 'Ask' }}</button>
      </div>
    </div>
  </div>
</template>

<style scoped>
.blink { animation: blink 1s infinite; }
@keyframes blink { 50% { opacity: 0; } }
</style>
