// PRD gap-closure verification round 2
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
const login = async (email, password) => (await req('POST', '/api/auth/login', { email, password })).data.token
const register = async () => {
  const email = `v2${Date.now()}-${Math.random().toString(36).slice(2, 6)}@webox.com`
  return (await req('POST', '/api/auth/register', { email, password: 'Verify123', displayName: 'V2 Tester' })).data.token
}
const tomorrow = () => { const d = new Date(Date.now() + 86400000); return d.toISOString().slice(0, 10) }

;(async () => {
  const admin = await login('admin@webox.com', 'Admin123')
  const t = tomorrow()

  console.log('— Cart update / remove / merge —')
  const tok1 = await register()
  const menu = (await req('GET', '/api/menu?page=0&size=100', null, tok1)).data.items
  const caesar = menu.find(d => d.name === 'Caesar Salad')
  const burger = menu.find(d => d.name === 'Classic Beef Burger')
  const caesarOpts = [{ group: 'Add-ons', label: 'Bacon' }]
  await req('POST', '/api/cart/items', { dishId: caesar.id, options: caesarOpts, confirm: true }, tok1)
  let cart = (await req('GET', '/api/cart', null, tok1)).data
  ok('add caesar+bacon (1 line)', cart.items.length === 1 && cart.totalQuantity === 1)
  await req('POST', '/api/cart/items', { dishId: caesar.id, options: caesarOpts, confirm: true }, tok1)
  await req('POST', '/api/cart/items', { dishId: caesar.id, options: [], confirm: true }, tok1)
  cart = (await req('GET', '/api/cart', null, tok1)).data
  ok('same config merges (qty 2), different config = separate line', cart.items.length === 2 && cart.totalQuantity === 3,
     JSON.stringify(cart.items.map(i => [i.name, i.options?.map(o => o.label).join('+'), i.quantity])))
  const plainCaesar = cart.items.find(i => !(i.options || []).length)
  const r1 = await req('PATCH', `/api/cart/items/${plainCaesar.id}`, { quantity: 3 }, tok1)
  cart = (await req('GET', '/api/cart', null, tok1)).data
  ok('update quantity to 3', r1.status === 200 && cart.items.find(i => i.id === plainCaesar.id).quantity === 3)
  const r2 = await req('DELETE', `/api/cart/items/${plainCaesar.id}`, null, tok1)
  cart = (await req('GET', '/api/cart', null, tok1)).data
  ok('remove line', r2.status === 200 && !cart.items.some(i => i.id === plainCaesar.id))

  console.log('— Search by description —')
  const desc = (await req('GET', '/api/menu?q=sichuan&page=0&size=50', null, tok1)).data
  ok('description search "sichuan" hits Kung Pao', desc.items.some(d => d.name === 'Kung Pao Chicken'))

  console.log('— Recommended sorting by preferences —')
  const tok2 = await register()
  await req('PUT', '/api/preferences', { allergens: ['Peanuts'], preferredCategories: ['Japanese', 'Light Meal'], spicePreference: 'None', recommendEnabled: true, budgetMinCents: 1000, budgetMaxCents: 5000 }, tok2)
  const rec = (await req('GET', '/api/menu?recommended=true&page=0&size=20', null, tok2)).data
  const nonPref = rec.items.filter(d => d.recommendScore >= 2)
  ok('recommended=true sorts preferred categories first (score>=2 exist)', rec.items.length > 0 && nonPref.length > 0 &&
     rec.items.findIndex(d => d.recommendScore >= 2) === 0, JSON.stringify(rec.items.slice(0, 5).map(i => [i.category, i.recommendScore])))
  const plain = (await req('GET', '/api/menu?page=0&size=5', null, tok2)).data
  ok('recommended=false keeps default order (score 0)', plain.items.every(d => d.recommendScore === 0))

  console.log('— Concurrent anti-oversell (two users race for the last serving) —')
  const raceDish = menu.find(d => d.name === 'Steamed Fish with Ginger')
  await req('PUT', `/api/console/menu/${t}`, [{ dishId: raceDish.id, stock: 1 }], admin)
  const tokA = await register(), tokB = await register()
  for (const tk of [tokA, tokB]) {
    await req('POST', '/api/cart/items', { dishId: raceDish.id, options: [], confirm: true }, tk)
  }
  const key = () => 'race-' + Math.random().toString(36).slice(2)
  const [resA, resB] = await Promise.all([
    req('POST', '/api/orders', { serveDate: t, meal: 'Lunch', deliveryAddress: 'Race A', idempotencyKey: key() }, tokA),
    req('POST', '/api/orders', { serveDate: t, meal: 'Lunch', deliveryAddress: 'Race B', idempotencyKey: key() }, tokB)
  ])
  const statuses = [resA.status, resB.status].sort()
  ok('exactly ONE of two concurrent orders wins', statuses[0] === 200 && statuses[1] === 409,
     `statuses=${statuses}`)
  const stockAfter = (await req('GET', `/api/menu?date=${t}&page=0&size=100`, null, tokA)).data.items.find(d => d.id === raceDish.id)
  ok('winner stock decremented to 0, no oversell', stockAfter.stock === 0, `stock=${stockAfter.stock}`)

  console.log('— AI structured output (done event with dishes) —')
  const stream = await fetch(BASE + '/api/ai/recommend', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', Authorization: 'Bearer ' + tok2 },
    body: JSON.stringify({ query: 'light lunch within my budget' })
  })
  const text = await stream.text()
  const doneIdx = text.indexOf('event:done')
  ok('AI done event present', doneIdx > -1)
  const doneData = text.slice(text.indexOf('data:', doneIdx) + 5, text.indexOf('\n', text.indexOf('data:', doneIdx) + 5))
  const picks = JSON.parse(doneData).dishes
  ok('AI picks are structured dish cards with reasons', Array.isArray(picks) && picks.length > 0 && picks[0].dish?.name && picks[0].reason?.length > 5,
     text.slice(doneIdx, doneIdx + 200))
  ok('AI respected allergen exclusion (no Peanuts dishes)', picks.every(p => !(p.dish.allergens || []).includes('Peanuts')))
  ok('AI respected budget preference (<= ¥50)', picks.every(p => p.dish.priceCents <= 5000),
     JSON.stringify(picks.map(p => [p.dish.name, p.dish.priceCents])))

  console.log(`\nRESULT: ${pass} passed, ${fail} failed`)
  process.exit(fail ? 1 : 0)
})().catch(e => { console.error('FATAL', e); process.exit(2) })
