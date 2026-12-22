# PRD Coverage Map — Requirement → Code → Test

This project was built against *"AI Vibe Coding V3.0 — WeBox 全栈合并版 PRD"*.
This document maps every PRD requirement to its implementation, automated test,
and a concrete way to verify it — so the project can be reviewed (by humans or
AI-assisted tooling) without reverse-engineering the codebase.

Related docs: [README](README.md) (setup) · [ARCHITECTURE](ARCHITECTURE.md)
(design decisions) · [API](API.md) (endpoint reference) ·
[ai-conversations/](ai-conversations/) (raw AI pair-programming transcript, PRD 7.2).

## Automated verification (all runnable)

| Suite | Command | Scope |
|---|---|---|
| Unit tests (JUnit 5 + Mockito) | `cd backend && mvn test` | 27 tests: cutoff rules, idempotency, anti-oversell, slot uniqueness, 5-item cap, cancel-restore, cent-exact pricing |
| API smoke — Tier 1–3 flows | `node scripts/smoke-tier123.mjs` | 42 assertions across auth, menu, preferences, cart, orders, permissions, console CRUD, dashboard, AI |
| API verify — edge rules | `node scripts/prd-gap-verify.mjs` | 13 assertions: cart merge/qty/remove, description search, preference sorting, **true concurrent anti-oversell**, AI structured output + budget/allergen respect |

Scripts hit `http://localhost:8080` by default; override with `BASE_URL`.
They are self-contained (register fresh users; the edge suite also provisions
its own stock scenario via the Console API). AI assertions pass with or without
`LLM_API_KEY` configured (with key → structured picks; without → clear hint).

## Tier 1 — Core

| PRD § | Requirement | Implementation | Test |
|---|---|---|---|
| 3.1 | Email-format registration, no duplicate emails | `auth/AuthController.java` (regex, 409 on duplicate) | smoke: "duplicate email -> 409", "bad email -> 400" |
| 3.1 | Password ≥8 chars with letters+digits, BCrypt (never plain text) | `AuthController` (`LETTERS_AND_DIGITS`), `user/User.passwordHash` | smoke: "weak password -> 400"; hash visible in DB |
| 3.1 | Login state survives refresh; clear error feedback | JWT in localStorage (frontend `api.js`/`router.js`), generic 401 message | smoke: "wrong password -> 401"; refresh any page while logged in |
| 3.1 | Input length limits (email/address ≤200, search ≤50) | `@Size` on DTOs; `maxlength` on inputs (`Login/Register/Checkout/Menu.vue`) | DTO validation; browser maxlength |
| 3.1 | Role separation (employee vs admin) | `config/SecurityConfig` (`/api/console/**` → ROLE_ADMIN) | smoke: "employee blocked from console -> 403"; unit: ownership checks |
| 3.2 | Menu cards: image, name, price to the cent, category tag | `MenuDtos.MenuDish`, `DishCard.vue`, `utils/format.js` (integer cents → `¥22.50`) | smoke: menu page loads; screenshot shows ¥22.00 |
| 3.2 | Detail: description, protein, allergens, spice level | `DishModal.vue` + `Dish.customizationJson/allergensJson` | smoke: "dish has allergens/customization" |
| 3.2 | Customization options: required groups, paid extras, live price | `MenuService.unitPriceCents` (validation + cent math), `DishModal.vue` live total | unit: `MenuServiceTest` (5 tests); browser: ¥38.00→¥41.00 |
| 3.2 | Multi-select category filter (e.g. Chinese+Japanese) | `MenuController` categories param | smoke: "multi-category filter" |
| 3.2 | Search by name OR description | `DishRepository.searchActive` (JPQL, bound params) | smoke: name search "kung"; verify2: description search "sichuan" |
| 3.2 | Stays smooth with many dishes / peak traffic | `MenuService` per-date cache (60s TTL + eager invalidation) + pagination | ARCHITECTURE caching notes; smoke pagination tests |
| 3.3 | Add to cart qty+1, adjust/remove, live total | `cart/CartService`, `Cart.vue` steppers | verify2: merge/qty/remove; browser: total ¥63.00 |
| 3.3 | Same dish different config = separate lines | merge key = `userId+dishId+optionsJson` | verify2: "same config merges, different config = separate line" |
| 3.4 | Checkout: items/options/qty/subtotals/total, date (default today), meal, address (history or new) | `Checkout.vue`, `OrderController /addresses` | browser: slot default Dinner, address chips |
| 3.4 | One order per submit despite repeated clicks (idempotency) | unique `orders.idempotency_key`; checkout keeps one key | unit: `idempotentReplay...`; smoke: replay returns SAME order |
| 3.4 | Success page with order no + delivery info | `Checkout.vue` success view | browser: WB202612221124511532 |
| 3.4 | My Orders + detail incl. options/qty/subtotals | `Orders.vue` expandable cards | browser screenshot; smoke list/detail |
| 3.4 | Cancel only when Pending | `OrderService.cancel` | unit: `cancel_confirmedOrder_rejected`; smoke cancel flow |

## Tier 2 — Advanced

| PRD § | Requirement | Implementation | Test |
|---|---|---|---|
| 4.1 | Allergen flags → warn on add ("Add anyway?"), never filter | `CartService.add` returns `{requireConfirm, allergens}`; `Menu.vue` modal | smoke: requireConfirm + add-anyway; browser: modal with PRD copy |
| 4.1 | Cuisine preference + "Recommended for me" sort/highlight | `MenuService.sortedByPreference` (score), toggle in `Menu.vue` | verify2: recommended sorts score≥2 first; default order untouched |
| 4.1 | Spice/taste preferences (sort + AI personalization) | score in `sortedByPreference`; profile in `AiService.profileLine` | verify2: AI respects preferences |
| 4.1 | Meal budget → checkout warning, not blocking | `Checkout.vue` overBudget banner | browser: "¥28.50 exceeds ... ¥10.00" banner |
| 4.2 | 5 items per order total (menu + cart buttons disabled with reason) | `CartService` cap (409), `Cart.vue` disabled `＋`, chips note | unit: `sixItems_rejected...`; smoke: cap 409; browser: 2/5 counter |
| 4.2 | Cutoffs 10:00/15:00 with auto-switch to nearest open slot | `order/OrderRules` (nextAvailableSlot: today-lunch → today-dinner → tomorrow-lunch) | unit: `OrderRulesTest` (10 tests); browser: "Now ordering: Dinner" at 11:52 |
| 4.2 | Server-side slot re-validation | `OrderService.place` → `validateChoice` | unit: `closedSlot_choice_rejectedServerSide` |
| 4.2 | One active order per user per day per meal → "View Existing Order" | `ActiveOrderSlot` unique row (race-proof) + checkout swap | unit: `duplicateActiveOrderForSameSlot...`; smoke 409+existingOrderId; browser: button swap |
| 4.3 | Console dish table: search + filter | `ConsoleController /dishes`, `console/Dishes.vue` | smoke: admin sees dishes; browser screenshot |
| 4.3 | Create/edit dish incl. image upload | `POST/PUT /api/console/dishes`, `/console/upload` | smoke: create/update; browser New Dish modal |
| 4.3 | On/off shelf; off-shelf hidden from employees | `Dish.active` + `PATCH .../active` | smoke: "off-shelf hidden from employees" |
| 4.3 | Daily menu per date (default tomorrow) + per-dish stock | `ConsoleService.setDayMenu`, `DailyMenu.vue` | smoke: set day menu + stock visible on menu; browser page |
| 4.3 | TODAY orderable seed menu (incl. stock, low-stock, sold-out demo states) | `config/DataSeeder` | smoke: sold-out & low-stock flags present |

## Tier 3 — Bonus

| PRD § | Requirement | Implementation | Test |
|---|---|---|---|
| 5.1 | Show remaining stock; ≤3 visual warn; sold-out un-orderable | `MenuDish.stock/lowStock/soldOut`, `DishCard` badges, add disabled | smoke flags; browser badges |
| 5.1 | **No oversell under concurrency** | atomic `UPDATE ... WHERE stock >= :qty` (`DailyMenuRowRepository.decrementStock`) inside order tx | verify2: two parallel orders for stock=1 → exactly one wins; unit oversell test |
| 5.1 | Other clients see stock change live (no refresh) | `realtime/SseHub` broadcast + `store.js` EventSource patching | browser: stock badge changed with no reload |
| 5.1 | Re-check at submit; report exact insufficient dishes | insufficient list in 409 body; tx rollback | smoke: message lists dish + remaining |
| 5.1 | Cancel restores stock | `incrementStock` + broadcast | unit: `cancel_restoresStock...`; smoke: stock restored |
| 5.2 | NL assistant with streaming responses | `AiService` (OpenAI-compatible SSE) → `AiController` → `AiAssistant.vue` | smoke+verify2: delta events, done picks; browser streaming |
| 5.2 | Uses preferences / available dishes / excludes allergens / excludes last-7-days orders | `AiService.candidates()` + `profileLine()` | verify2: no flagged-allergen picks, budget respected |
| 5.2 | Card results with reasons + add-to-cart | `done` event `{dish, reason}` → `AiAssistant.vue` | verify2 structured assertions; browser add from panel |
| 5.3 | Today overview (orders/revenue/status counts) | `OrderRepository` JPQL + `console/Dashboard.vue` | smoke dashboard; browser screenshot |
| 5.3 | Top-10 bar chart, lunch-vs-dinner, 7-day trend line | SVG charts in `Dashboard.vue` (no chart lib) | browser screenshot; smoke trend data |
| 5.3 | Low-stock alerts (sold-out=0, low=1–3) | `findLowStock` + dashboard panel | browser matches seeded states |
| 5.3 | Refresh (manual button + 30s auto); real order data | `Dashboard.vue` timer | button in header screenshot |

## §6 Data & §7 Deliverables

- 50 dishes incl. the 9 PRD dishes verbatim, 20 provided images, English catalog — `DataSeeder`.
- Prices stored as integer cents end-to-end (`Dish.priceCents`, JSON ints), formatted only in `format.js` — no float math.
- Deliverables: runnable code, README, API.md, ARCHITECTURE.md, `backend/src/test/...`, raw transcript in `ai-conversations/`.

## Reviewer notes

- **No embedded DB**: `spring.datasource` points to a standalone MySQL process; no H2/SQLite dependency anywhere in `backend/pom.xml`.
- **No SQL injection surface**: all queries are JPQL with bound parameters; no string-concatenated SQL.
- **Passwords**: BCrypt only; login failure message is intentionally generic.
- **LLM key**: read from env (`LLM_API_KEY`); never committed (grep the repo). All user-facing copy is English.
- Intentional scope choices are documented in ARCHITECTURE.md → "Trade-offs" (e.g. `ddl-auto: update` instead of migrations for the 1.5h constraint).
