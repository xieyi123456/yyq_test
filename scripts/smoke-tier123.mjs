// End-to-end API smoke test for WeBox backend (run with node)
const BASE = process.env.BASE_URL || 'http://localhost:8080'
let pass = 0, fail = 0
const ok = (name, cond, extra = '') => {
  if (cond) { pass++; console.log(`  ✓ ${name}`) }
  else { fail++; console.log(`  ✗ ${name} ${extra}`) }
}
const req = async (method, path, body, token) => {
  const res = await fetch(BASE + path, {
    method,
    headers: { 'Content-Type': 'application/json', ...(token ? { Authorization: 'Bearer ' + token } : {}) },
    body: body ? JSON.stringify(body) : undefined
  })
  let data = null
  try { data = await res.json() } catch {}
  return { status: res.status, data }
}

;(async () => {
  console.log('— Auth —')
  const email = `smoke${Date.now()}@webox.com`
  let r = await req('POST', '/api/auth/register', { email, password: 'Smoke1234', displayName: 'Smoke Tester' })
  ok('register 201/200', r.status === 200 && r.data.token)
  const empTok = r.data.token
  const empId = r.data.user.id
  r = await req('POST', '/api/auth/register', { email, password: 'Smoke1234' })
  ok('duplicate email -> 409', r.status === 409)
  r = await req('POST', '/api/auth/register', { email: 'bad-email', password: 'Smoke1234' })
  ok('bad email -> 400', r.status === 400)
  r = await req('POST', '/api/auth/register', { email: `x${Date.now()}@t.com`, password: 'short1' })
  ok('weak password -> 400', r.status === 400)
  r = await req('POST', '/api/auth/login', { email, password: 'WrongPass1' })
  ok('wrong password -> 401', r.status === 401)
  r = await req('GET', '/api/auth/me', null, empTok)
  ok('me returns user', r.status === 200 && r.data.email === email)

  console.log('— Menu —')
  r = await req('GET', '/api/menu?date=' + new Date().toISOString().slice(0, 10) + '&page=0&size=12', null, empTok)
  ok('menu page loads', r.status === 200 && r.data.items.length === 12 && r.data.total >= 40, `total=${r.data?.total}`)
  const total = r.data.total
  r = await req('GET', `/api/menu?page=1&size=12`, null, empTok)
  ok('pagination page 2', r.data.items.length > 0 && r.data.total === total)
  r = await req('GET', '/api/menu?q=kung&page=0&size=12', null, empTok)
  ok('search finds Kung Pao', r.data.items.some(d => /Kung Pao/i.test(d.name)))
  r = await req('GET', '/api/menu?categories=Chinese,Japanese&page=0&size=50', null, empTok)
  ok('multi-category filter', r.data.items.every(d => ['Chinese', 'Japanese'].includes(d.category)) && r.data.items.length > 0)
  const menu = await req('GET', '/api/menu?page=0&size=50', null, empTok)
  const caesar = menu.data.items.find(d => d.name === 'Caesar Salad')
  const burger = menu.data.items.find(d => d.name === 'Classic Beef Burger')
  const soldOut = menu.data.items.find(d => d.soldOut)
  const low = menu.data.items.find(d => d.lowStock)
  ok('stock flags present (sold-out & low-stock seeded)', !!soldOut && !!low)
  ok('dish has allergens/customization', caesar.allergens.includes('Egg') && burger.customization.length >= 2)

  console.log('— Preferences & allergen reminder —')
  r = await req('PUT', '/api/preferences', { allergens: ['Egg', 'Dairy'] }, empTok)
  ok('save preferences', r.status === 200 && r.data.allergens.includes('Egg'))
  r = await req('POST', '/api/cart/items', { dishId: caesar.id, options: [{ group: 'Add-ons', label: 'Bacon' }] }, empTok)
  ok('allergen confirmation required', r.status === 200 && r.data.requireConfirm && r.data.allergens.includes('Egg'))
  r = await req('POST', '/api/cart/items', { dishId: caesar.id, options: [{ group: 'Add-ons', label: 'Bacon' }], confirm: true }, empTok)
  ok('add anyway works (2850+500=3350)', r.status === 201 && r.data.items[0].unitPriceCents === 3350, JSON.stringify(r.data))

  console.log('— Cart rules —')
  r = await req('POST', '/api/cart/items', { dishId: burger.id, options: [{ group: 'Bun', label: 'Whole Wheat' }, { group: 'Sauce', label: 'Mayo' }], confirm: true }, empTok)
  ok('burger requires Bun+Sauce -> added', r.status === 201, `got ${r.status} ${JSON.stringify(r.data).slice(0,80)}`)
  r = await req('POST', '/api/cart/items', { dishId: burger.id, options: [{ group: 'Sauce', label: 'BBQ' }] }, empTok)
  ok('missing required Bun -> 400', r.status === 400)
  r = await req('POST', '/api/cart/items', { dishId: caesar.id, options: [{ group: 'Add-ons', label: 'Bacon' }], confirm: true }, empTok)
  for (let i = 0; i < 3; i++)
    r = await req('POST', '/api/cart/items', { dishId: caesar.id, options: [], confirm: true }, empTok)
  r = await req('POST', '/api/cart/items', { dishId: caesar.id, options: [], confirm: true }, empTok)
  ok('5-item cap enforced -> 409', r.status === 409, `got ${r.status}`)

  console.log('— Orders —')
  const slot = (await req('GET', '/api/orders/slot', null, empTok)).data
  const cart = (await req('GET', '/api/cart', null, empTok)).data
  ok('cart has 5 items', cart.totalQuantity === 5)
  const key = 'smoke-' + Date.now()
  r = await req('POST', '/api/orders', { serveDate: slot.date, meal: slot.meal, deliveryAddress: '3F Desk A-12', idempotencyKey: key }, empTok)
  ok('place order ok', r.status === 200 && r.data.orderNo && r.data.status === 'Pending', JSON.stringify(r.data))
  const order1 = r.data
  r = await req('POST', '/api/orders', { serveDate: slot.date, meal: slot.meal, deliveryAddress: '3F Desk A-12', idempotencyKey: key }, empTok)
  ok('idempotent replay returns SAME order', r.status === 200 && r.data.id === order1.id && r.data.orderNo === order1.orderNo)
  r = await req('POST', '/api/orders', { serveDate: slot.date, meal: slot.meal, deliveryAddress: '3F Desk A-12', idempotencyKey: key + '-2' }, empTok)
  ok('second active order same slot -> 409', r.status === 409 && /already have an active order/.test(r.data.error), JSON.stringify(r.data).slice(0, 100))
  r = await req('GET', `/api/orders/active?date=${slot.date}&meal=${slot.meal}`, null, empTok)
  ok('active order endpoint sees it', r.data.orderId === order1.id)
  // stock decremented
  const menuAfter = await req('GET', '/api/menu?page=0&size=50', null, empTok)
  const caesarAfter = menuAfter.data.items.find(d => d.id === caesar.id)
  ok('stock decremented after order', caesarAfter.stock < caesar.stock || cart.items.length === 0, `${caesar.stock} -> ${caesarAfter?.stock}`)
  r = await req('POST', `/api/orders/${order1.id}/cancel`, null, empTok)
  ok('cancel Pending order', r.status === 200 && r.data.status === 'Cancelled')
  const menuAfterCancel = await req('GET', '/api/menu?page=0&size=50', null, empTok)
  const caesarBack = menuAfterCancel.data.items.find(d => d.id === caesar.id)
  ok('stock restored after cancel', caesarBack.stock === caesar.stock, `${caesar.stock} vs ${caesarBack.stock}`)
  r = await req('GET', '/api/orders', null, empTok)
  ok('order list shows 1 cancelled order', r.data.length === 1 && r.data[0].status === 'Cancelled')
  r = await req('GET', '/api/orders/addresses', null, empTok)
  ok('address history', r.data.includes('3F Desk A-12'))

  console.log('— Permissions —')
  r = await req('GET', '/api/console/dishes', null, empTok)
  ok('employee blocked from console -> 403', r.status === 403)
  r = await req('GET', '/api/console/dashboard', null, null)
  ok('anonymous blocked -> 401', r.status === 401)
  r = await req('POST', '/api/auth/login', { email: 'admin@webox.com', password: 'Admin123' })
  const admTok = r.data.token
  ok('admin login', r.status === 200 && r.data.user.role === 'ADMIN')
  r = await req('GET', '/api/console/dishes?q=kung&page=0&size=20', null, admTok)
  ok('admin sees dishes', r.status === 200 && r.data.items.length === 1)

  console.log('— Console dish CRUD + shelf + daily menu —')
  r = await req('POST', '/api/console/dishes', {
    name: 'Smoke Test Dish', description: 'Created by smoke test', priceCents: 1234, category: 'Western',
    protein: 'None', allergens: ['Gluten'], spiceLevel: 'None', customization: [], active: true
  }, admTok)
  ok('create dish', r.status === 200 && r.data.id)
  const newId = r.data.id
  r = await req('PATCH', `/api/console/dishes/${newId}/active`, { active: false }, admTok)
  ok('take off shelf', r.status === 200 && r.data.active === false)
  r = await req('GET', '/api/menu?page=0&size=100', null, empTok)
  ok('off-shelf hidden from employees', !r.data.items.some(d => d.id === newId))
  r = await req('PATCH', `/api/console/dishes/${newId}/active`, { active: true }, admTok)
  r = await req('PUT', `/api/console/menu/${slot.date}`, [{ dishId: newId, stock: 5 }], admTok)
  ok('set day menu with stock', r.status === 200)
  r = await req('GET', `/api/menu?date=${slot.date}&page=0&size=100`, null, empTok)
  ok('new dish now on menu with stock 5', r.data.items.some(d => d.id === newId && d.stock === 5))
  r = await req('PUT', `/api/console/dishes/${newId}`, {
    name: 'Smoke Test Dish v2', description: 'updated', priceCents: 2000, category: 'Western',
    protein: 'None', allergens: [], spiceLevel: 'Mild', customization: [], active: true
  }, admTok)
  ok('update dish', r.status === 200 && r.data.name === 'Smoke Test Dish v2')

  console.log('— Dashboard —')
  r = await req('GET', '/api/console/dashboard', null, admTok)
  ok('dashboard aggregates', r.status === 200 && typeof r.data.todayOrders === 'number' && Array.isArray(r.data.topDishes) && Array.isArray(r.data.trend) && Array.isArray(r.data.lowStock))
  ok('seeded history gives 7-day trend', r.data.trend.length >= 4, `trend=${r.data.trend?.length}`)

  console.log('— AI (no key configured: graceful error) —')
  r = await fetch(BASE + '/api/ai/recommend', {
    method: 'POST', headers: { 'Content-Type': 'application/json', Authorization: 'Bearer ' + empTok },
    body: JSON.stringify({ query: 'something light' })
  })
  const text = await r.text()
  ok('AI endpoint streams SSE', r.status === 200 && text.includes('event:'), text.slice(0, 80))
  // With a key configured the stream ends with structured picks; without one it degrades gracefully
  ok('AI responds usefully (picks when key set, clear hint when not)',
     text.includes('event:done') || /not configured/i.test(text), text.slice(0, 120))

  console.log(`\nRESULT: ${pass} passed, ${fail} failed`)
  process.exit(fail ? 1 : 0)
})().catch(e => { console.error('FATAL', e); process.exit(2) })
