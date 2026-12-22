# WeBox API Reference

Base URL: `http://localhost:8080`. All endpoints are JSON unless noted.
Authentication: `Authorization: Bearer <JWT>` (from login/register) — required
on everything except `/api/auth/register`, `/api/auth/login`, `/api/events` and
static assets. `/api/console/**` additionally requires the ADMIN role.

Error shape: `{ "error": "message", "items": [ ...optional details ] }` with a
meaningful HTTP status (400 validation, 401 unauthenticated, 403 forbidden,
404 missing, 409 rule conflict).

Money is always integer **cents** (`2250` = ¥22.50).

## Auth

| Method | Path | Body | Response |
|---|---|---|---|
| POST | `/api/auth/register` | `{email, password, displayName?}` | `{token, user{id,email,role,displayName}}` |
| POST | `/api/auth/login` | `{email, password}` | `{token, user}` |
| GET | `/api/auth/me` | – | `user` |

Rules: valid email (≤200 chars), password ≥8 chars with letters+digits, duplicate email → 409.

## Preferences (employee)

| Method | Path | Body / Response |
|---|---|---|
| GET | `/api/preferences` | `{allergens[], preferredCategories[], spicePreference, tastePreference, budgetMinCents, budgetMaxCents, recommendEnabled}` |
| PUT | `/api/preferences` | same fields, any subset |

Enums: allergens `Peanuts/Dairy/Egg/Gluten/Soy/Fish/Shellfish`; categories
`Chinese/Western/Japanese/Light Meal/Korean/Southeast Asian`; spice `None/Mild/Medium/Hot`;
taste `Light/Medium/Heavy`.

## Menu (employee)

| Method | Path | Query | Response |
|---|---|---|---|
| GET | `/api/menu` | `date` (default today), `q` (≤50), `categories` (comma list, multi-select), `recommended=true` (sort/highlight by preference), `page`, `size` | `{items: MenuDish[], total, page, size, date}` |
| GET | `/api/menu/dishes/{id}` | `date?` | `MenuDish` |

`MenuDish`: `{id, name, description, priceCents, category, protein, allergens[], spiceLevel,
customization:[{name, required, options:[{label, priceCents}]}], imageUrl, active, stock,
soldOut, lowStock (≤3), recommendScore}` — stock is the remaining count for that date.
Served from the day-menu cache (invalidated on writes; 60s TTL backstop).

## Cart (employee, server-side per user)

| Method | Path | Body | Response |
|---|---|---|---|
| GET | `/api/cart` | – | `{items: CartItemView[], totalCents, totalQuantity}` |
| POST | `/api/cart/items` | `{dishId, options:[{group,label}], confirm}` | **either** `201 CartView` **or** `200 {requireConfirm:true, allergens:[...]}` |
| PATCH | `/api/cart/items/{id}` | `{quantity}` (0 removes) | `CartView` |
| DELETE | `/api/cart/items/{id}` | – | `CartView` |
| DELETE | `/api/cart` | – | `CartView` |

Add rules: validates required option groups & option fees (cent-exact unit price),
rejects sold-out dishes, enforces the 5-items-per-order cap (409), and returns an
allergen confirmation payload when the dish hits a flagged allergen unless `confirm:true`.

## Orders (employee)

| Method | Path | Body / Query | Response |
|---|---|---|---|
| GET | `/api/orders/slot` | – | `{date, meal, lunchCutoff:"10:00", dinnerCutoff:"15:00"}` — nearest still-open slot |
| GET | `/api/orders/active` | `date`, `meal` | `{orderId, status, orderNo}` or nulls |
| GET | `/api/orders/addresses` | – | `["addr", ...]` distinct history |
| POST | `/api/orders` | `{serveDate, meal, deliveryAddress(≤200), idempotencyKey(≤64)}` | `OrderView` |
| GET | `/api/orders` | – | `[OrderView]` newest first |
| GET | `/api/orders/{id}` | – | `OrderView` |
| POST | `/api/orders/{id}/cancel` | – | `OrderView` (status `Cancelled`, stock restored) |

`OrderView`: `{id, orderNo, status: Pending/Confirmed/Completed/Cancelled, serveDate,
meal: Lunch/Dinner, deliveryAddress, totalCents, createdAt, items:[{id, dishId, dishName,
options, unitPriceCents, quantity, lineTotalCents}]}`.

Placement guarantees: same idempotency key → same single order (replay-safe);
server-side cutoff validation with auto-switch suggestion (today Lunch <10:00,
today Dinner <15:00, else tomorrow Lunch); one active order per (user, date, meal)
→ 409 with `existingOrderId`; atomic stock decrement → 409 with the insufficient
dish list when stock moved; total quantity ≤ 5.

## Console (admin only)

| Method | Path | Body / Query | Response |
|---|---|---|---|
| GET | `/api/console/dishes` | `q`, `categories`, `page`, `size` | `{items: DishAdminView[], total, page, size}` (includes off-shelf) |
| POST | `/api/console/dishes` | DishReq | `DishAdminView` |
| PUT | `/api/console/dishes/{id}` | DishReq | `DishAdminView` |
| PATCH | `/api/console/dishes/{id}/active` | `{active}` | `DishAdminView` (off-shelf hides from employees) |
| POST | `/api/console/upload` | multipart `file` (jpg/png/webp ≤5MB) | `{url:"/uploads/..."}` |
| GET | `/api/console/menu/{date}` | – | `[{dishId, name, category, priceCents, imageUrl, stock}]` (stock `-1` = not on menu) |
| PUT | `/api/console/menu/{date}` | `[{dishId, stock}]` | updated rows (also seeds TODAY for demos; broadcasts stock events) |
| GET | `/api/console/dashboard` | `date=today` | `{todayOrders, todayRevenueCents, pending, confirmed, completed, cancelled, lunchOrders, dinnerOrders, topDishes:[{name,quantity}], trend:[{date, orders, revenueCents}], lowStock:[{dishId,name,stock}]}` |

`DishReq`: `{name(≤120), description(≤500), priceCents≥0, category, protein(≤100),
allergens[], spiceLevel, customization:[{name, required, options:[{label, priceCents}]}],
imageUrl(≤300), active}`.

## Real-time events (SSE)

`GET /api/events` — `text/event-stream`; JWT passed as `?token=` query param
(EventSource cannot set headers). Events:

- `stock` — `{date, dishId, stock}` on every stock change (order placed/cancelled, day-menu updated)
- `ping` — heartbeat every 25s

## AI assistant (Tier 3)

`POST /api/ai/recommend` — body `{query(≤200)}` → `text/event-stream`:

- `delta` — `{text}` streamed LLM tokens (progressive rendering)
- `done` — `{dishes:[{dish: MenuDish, reason}]}` structured picks (cards + add-to-cart)
- `error` — `{message}` (e.g. key not configured, upstream failure)

Candidate context built server-side: today's available dishes only, flagged-allergen
dishes excluded, dishes ordered in the last 7 days excluded, plus the user's
preference profile.
