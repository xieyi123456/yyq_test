# WeBox Architecture

## Overview

```
┌────────────────────┐        ┌──────────────────────────────┐        ┌──────────────┐
│  Vue 3 SPA         │  HTTP  │  Spring Boot 3 (Java 17)     │  JDBC  │  MySQL 8     │
│  (Vite dev :5173   │──────▶ │  :8080                       │──────▶ │  standalone  │
│   or static in jar)│  JSON  │  auth/menu/cart/order/       │  JPA   │  process     │
│                    │ + SSE  │  console/ai/realtime         │        │  (webox)     │
└────────────────────┘        └──────────────────────────────┘        └──────────────┘
                                        ▲
                                        │ OpenAI-compatible HTTPS (streaming)
                                        └──────── LLM service (optional key)
```

## Modules (backend, `com.webox.*`)

| Module | Responsibility |
|---|---|
| `auth` | Register/login/me, JWT issuing, BCrypt hashing, role assignment |
| `user` | `User`, `Preference` entities & repos |
| `menu` | `Dish` catalog, `DailyMenuRow` (per-day menu & stock), cached read path (`MenuService`), preference-based sorting, cent-exact option pricing |
| `cart` | Server-side cart lines (dish + selected options), allergen confirmation, 5-item cap |
| `order` | Placement transaction (idempotency, slot rules, atomic stock decrement), cancel & restore, order history, `OrderRules` cutoff logic |
| `console` | Admin-only: dish CRUD + shelf toggle, day-menu/stock setup, image upload, dashboard aggregations |
| `ai` | Streaming AI assistant: builds personalized context, calls OpenAI-compatible API, emits SSE events |
| `realtime` | `SseHub` broadcast hub for stock-change events + heartbeat |
| `common` / `config` | JWT filter, security chain (role rules), JSON helpers, error handler, seeder |

## Data Flow — placing an order (the critical path)

1. Client submits cart + date/meal + address + **client-generated idempotency key**.
2. `OrderService.place` (single DB transaction):
   - replayed key → returns the **original** order untouched (PRD 3.4);
   - server re-validates the slot against **10:00 / 15:00 cutoffs** (client auto-switch is only a convenience — PRD 4.2);
   - **one active order per (user, date, meal)**: checked, then enforced by a unique `active_order_slots` row — race-proof under concurrent submits;
   - cart snapshot & **5-item total cap**;
   - per line: `UPDATE daily_menu_rows SET stock = stock - :qty WHERE dish_id=? AND menu_date=? AND stock >= :qty` — an **atomic conditional decrement**; 0 rows affected ⇒ insufficient stock ⇒ whole transaction rolls back and the employee gets the exact insufficient list;
   - order + line items saved with **price/name snapshots** (later dish edits never rewrite history);
   - cart cleared, day-menu cache invalidated, **SSE stock broadcast** to every connected client (PRD 5.1).
3. Cancel (Pending only) reverses stock atomically, deletes the slot row (freeing the day/meal), and broadcasts.

## Key Design Decisions

- **Caching (P6+ anchor):** the day menu is a hot read during the 9:30–10:00 peak.
  `MenuService` serves reads from a per-date in-process cache (60s TTL) and invalidates
  eagerly on any console dish/day-menu change and on order placement/cancel — so the read
  path skips MySQL at peak while stock never goes stale beyond the next write. Redis is
  optional per the PRD; at ~200 employees an in-process cache is the simpler, dependency-free
  choice, and the invalidation strategy would map 1:1 onto Redis if scale demanded it.
- **Anti-oversell (P6+ anchor):** no read-then-write stock logic anywhere; only the single
  conditional `UPDATE` decides success inside the order transaction. Concurrent orders for
  the last serving serialize at the row lock; losers get a precise "only N left" message.
- **Idempotency (P6+ anchor):** unique `orders.idempotency_key`; the checkout page keeps one
  key per checkout session and reuses it for retries, so double-clicks and network retries
  can never create two orders. A unique slot row is the second, rule-level guard.
- **SQL injection (P6+ anchor):** all queries are JPQL with bound parameters
  (`DishRepository.searchActive`, order/dashboard queries); no string-concatenated SQL.
- **Permission checks (P6+ anchor):** one security chain — `/api/console/**` requires
  `ROLE_ADMIN`, everything under `/api/**` requires a valid token (401 JSON entry point),
  resources are ownership-checked (`OrderService` verifies user id) and DB-level (cart line
  ownership). Employees cannot reach Console endpoints even with a valid token.
- **Money:** integer cents everywhere (DB `INT`, JSON ints); formatted only at render
  (`money()` in the frontend). No floats in arithmetic.
- **Passwords:** BCrypt hashes only; generic login error avoids account enumeration;
  refresh-safe via stored JWT (72h expiry), stateless server.
- **Real-time:** one SSE hub broadcasts `stock` events keyed by date/dish; clients patch
  their in-memory dish list in place. `EventSource` auto-reconnects; heartbeat every 25s
  keeps proxies from dropping idle streams.
- **AI assistant:** filters the candidate set server-side (sold-out excluded, dishes
  containing the user's flagged allergens excluded, dishes ordered in the last 7 days
  excluded), then asks the LLM to pick 3–5 dishes with reasons as strict JSON. Tokens are
  streamed to the browser as `delta` events; the final `done` event carries structured
  picks the UI renders as add-to-cart cards. Provider-agnostic (OpenAI/DeepSeek/Zhipu/Ollama).
- **Frontend engineering anchors:** responsive CSS grid menu (390px → 2 columns, desktop → 4–5),
  per-dish add-button throttle (500 ms) for the ordering peak, debounced search (350 ms,
  maxlength 50), server-side pagination with "Load more", integer-cents pricing, maxlength +
  format validation on every form, and English-only UI.

## Trade-offs & Notes

- `ddl-auto: update` is used for the 1.5-hour challenge; a long-lived deployment would move
  to versioned migrations (Flyway) — noted here as the deliberate next step.
- Cart is server-side so an employee's phone and desktop share it; stock checks still happen
  authoritatively at order time.
- Menu cache invalidation happens before commit (best effort); the 60s TTL bounds any
  residual staleness window.
- Dashboard metrics are keyed on `serve_date` so seeded history and demo orders produce
  meaningful charts immediately.
