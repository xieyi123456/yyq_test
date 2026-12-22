<script setup>
import { onMounted, onUnmounted, ref } from 'vue'
import { api } from '../../api'
import { money } from '../../utils/format'

const data = ref(null)
let timer = null

async function load() { data.value = await api.get('/api/console/dashboard') }

onMounted(() => {
  load()
  // Manual refresh button + light auto-refresh so the board stays current
  timer = setInterval(load, 30000)
})
onUnmounted(() => clearInterval(timer))

// --- tiny dependency-free SVG charts ---
function barChart(items, width = 460, height = 240, color = '#e8590c') {
  if (!items?.length) return ''
  const max = Math.max(...items.map(i => i.v), 1)
  const bw = width / items.length
  return items.map((i, idx) => {
    const h = Math.max(3, (i.v / max) * (height - 46))
    const x = idx * bw + bw * 0.15
    const y = height - 22 - h
    const label = i.label.length > 7 ? i.label.slice(0, 6) + '…' : i.label
    return `<g>
      <rect x="${x}" y="${y}" width="${bw * 0.7}" height="${h}" rx="4" fill="${color}"/>
      <text x="${x + bw * 0.35}" y="${height - 8}" text-anchor="middle" font-size="9.5" fill="#8b8178">${label}</text>
      <text x="${x + bw * 0.35}" y="${y - 5}" text-anchor="middle" font-size="10" font-weight="700" fill="#1d1a17">${i.v}</text>
    </g>`
  }).join('')
}

function lineChart(points, width = 460, height = 240) {
  if (!points?.length) return ''
  const maxO = Math.max(...points.map(p => p.orders), 1)
  const maxR = Math.max(...points.map(p => p.revenue), 1)
  const step = (width - 40) / Math.max(points.length - 1, 1)
  const oy = (o) => height - 30 - (o / maxO) * (height - 60)
  const ry = (r) => height - 30 - (r / maxR) * (height - 60)
  const polyline = (pick, color, dash) => {
    const d = points.map((p, i) => (i ? 'L' : 'M') + (20 + i * step) + ' ' + pick(p) + ' ').join('')
    return `<path d="${d}" fill="none" stroke="${color}" stroke-width="2.5" ${dash ? 'stroke-dasharray="5 4"' : ''}/>`
  }
  const labels = points.map((p, i) =>
    `<text x="${20 + i * step}" y="${height - 8}" text-anchor="middle" font-size="9.5" fill="#8b8178">${p.label}</text>`).join('')
  const dOts = points.map((p, i) => `<circle cx="${20 + i * step}" cy="${oy(p.orders)}" r="3.5" fill="#4c6ef5"/>`).join('')
  const rOts = points.map((p, i) => `<circle cx="${20 + i * step}" cy="${ry(p.revenue)}" r="3.5" fill="#e8590c"/>`).join('')
  return polyline(p => oy(p.orders), '#4c6ef5') +
         polyline(p => ry(p.revenue), '#e8590c', true) +
         dOts + rOts + labels +
    `<text x="20" y="16" font-size="10.5" fill="#4c6ef5" font-weight="700">— Orders</text>` +
    `<text x="90" y="16" font-size="10.5" fill="#e8590c" font-weight="700">--- Revenue ¥</text>`
}

function shortDate(d) { return d.slice(5) }
</script>

<template>
  <div>
    <div class="menu-head">
      <h1 style="font-size:22px;margin:0">📊 Dashboard</h1>
      <button class="btn secondary small" @click="load">↻ Refresh</button>
      <span class="hint">Auto-refreshes every 30s · data comes from real orders</span>
    </div>

    <div v-if="data">
      <div class="stat-grid">
        <div class="card stat"><div class="v">{{ data.todayOrders }}</div><div class="k">Today's Orders</div></div>
        <div class="card stat"><div class="v">{{ money(data.todayRevenueCents) }}</div><div class="k">Today's Revenue</div></div>
        <div class="card stat"><div class="v" style="color:var(--orange)">{{ data.pending }}</div><div class="k">Pending</div></div>
        <div class="card stat"><div class="v" style="color:var(--green)">{{ data.confirmed }}</div><div class="k">Confirmed</div></div>
        <div class="card stat"><div class="v">{{ data.completed }}</div><div class="k">Completed</div></div>
        <div class="card stat"><div class="v" style="color:var(--muted)">{{ data.cancelled }}</div><div class="k">Cancelled</div></div>
      </div>

      <div class="dash-cols">
        <div class="card chart-panel">
          <h3>🏆 Top 10 dishes by sales (last 7 days)</h3>
          <svg v-if="data.topDishes.length" viewBox="0 0 460 240" style="width:100%">
            <g v-html="barChart(data.topDishes.map(d => ({ label: d.name, v: Number(d.quantity) })))"></g>
          </svg>
          <p v-else class="empty">No sales data yet</p>
        </div>

        <div class="card chart-panel">
          <h3>📈 Trend · orders & revenue (last 7 days)</h3>
          <svg v-if="data.trend.length" viewBox="0 0 460 240" style="width:100%">
            <g v-html="lineChart(data.trend.map(t => ({ orders: Number(t.orders), revenue: Math.round(t.revenueCents / 100), label: shortDate(t.date) })))"></g>
          </svg>
          <p v-else class="empty">No trend data yet</p>
        </div>

        <div class="card chart-panel">
          <h3>🍱 Lunch vs Dinner (today)</h3>
          <div style="display:flex;align-items:center;justify-content:space-around;padding:20px 0">
            <div style="text-align:center">
              <div class="v" style="font-size:34px;font-weight:800;color:#4c6ef5">{{ data.lunchOrders }}</div>
              <div class="hint">Lunch</div>
            </div>
            <div style="font-size:26px">vs</div>
            <div style="text-align:center">
              <div class="v" style="font-size:34px;font-weight:800;color:#e8590c">{{ data.dinnerOrders }}</div>
              <div class="hint">Dinner</div>
            </div>
          </div>
        </div>

        <div class="card chart-panel">
          <h3>⚠️ Low stock alerts (today, ≤ 3 left)</h3>
          <p v-if="!data.lowStock.length" class="empty">Everything is well stocked 👍</p>
          <div v-for="l in data.lowStock" :key="l.dishId" class="summary-row">
            <span>{{ l.name }}</span>
            <span class="status-pill" :style="l.stock === 0 ? 'background:#ffe3e3;color:#c92a2a' : 'background:#fff4e6;color:#e8590c'">
              {{ l.stock === 0 ? 'Sold out' : l.stock + ' left' }}
            </span>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>
