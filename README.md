# WeBox — Corporate Meal Ordering Platform

WeBox is an internal corporate meal-ordering platform for a ~200-person company.
Employees browse the daily menu, configure dishes, and place lunch/dinner orders;
canteen admins manage the catalog, day menus & stock, and monitor the business
from a Console dashboard. All user-facing content is in English (per PRD §1).

**Scope delivered:** Tier 1 (core) + Tier 2 (preferences, ordering rules, Console dish
management) + Tier 3 bonus features (real-time stock with SSE, AI assistant, business
dashboard).

---

## Tech Stack

| Layer | Choice | Why |
|---|---|---|
| Backend | **Java 17 + Spring Boot 3.3** (Maven, single module) | Mandated by the PRD (§7.1) |
| Database | **Standalone MySQL 8** (separate process, JPA/Hibernate) | Mandated by the PRD; no embedded DB |
| Auth | Spring Security + JWT (stateless) + BCrypt | Refresh-safe login, role-based access (USER/ADMIN) |
| Caching | In-process TTL cache (60s) with eager invalidation | Serves the 9:30–10:00 ordering peak without hammering MySQL; Redis is optional per PRD and not required for this scale |
| Real-time | SSE (`/api/events`) broadcast hub | Live stock updates without refresh (PRD 5.1) |
| AI | Any **OpenAI-compatible** chat-completions endpoint (OpenAI / DeepSeek / Zhipu / Ollama), streamed via SSE | PRD 5.2 requires a real, working LLM integration |
| Frontend | **Vue 3 + Vite + vue-router** (no heavy UI lib, hand-rolled SVG charts) | Small dependency surface, fast dev loop, responsive by hand |
| Money | Integer **cents** end-to-end, formatted only at display | No float precision issues (PRD 3.2/6) |
| Tests | JUnit 5 + Mockito (`mvn test`) | Covers cutoff rules, idempotency, anti-oversell, caps, pricing |

---

## Quick Start (from zero)

### Prerequisites

- **JDK 17** (`java -version`)
- **Maven 3.8+** (`mvn -version`)
- **Node.js 18+** (`node -v`) — only needed for frontend dev/build
- **MySQL 8 standalone** — running as its own process/service

### 1. Start MySQL and create the database

```bash
# macOS (Homebrew) example:
brew install mysql
brew services start mysql          # standalone server, separate process

mysql -u root -e "CREATE DATABASE IF NOT EXISTS webox CHARACTER SET utf8mb4;"
```

> Debian/Ubuntu: `sudo apt install mysql-server && sudo service mysql start`.
> Any standalone MySQL 8 works. If your root user has a password, export it (step 2).

### 2. Configure & run the backend (port 8080)

```bash
cd backend
# optional env overrides (defaults shown):
export DB_HOST=localhost DB_PORT=3306 DB_NAME=webox
export DB_USER=root DB_PASSWORD=""        # set your MySQL password here
export JWT_SECRET="change-me-in-production"

mvn spring-boot:run
```

First boot seeds demo data automatically (see *Demo data* below).

### 3. Run the frontend

Option A — dev server (two terminals total):

```bash
cd frontend
npm install
npm run dev            # http://localhost:5173, proxies /api -> :8080
```

Option B — single-server build (frontend bundled into the jar):

```bash
cd frontend && npm install && npm run build   # outputs to backend/src/main/resources/static
# then start the backend as above and open http://localhost:8080
```

### 4. Sign in

| Role | Email | Password |
|---|---|---|
| Admin (Console) | `admin@webox.com` | `Admin123` |
| Employee (demo, has 7-day history) | `leo@webox.com` | `Password1` |
| Employee (clean cart/state) | `emma@webox.com` | `Password1` |

Or register a fresh account (email format check, password ≥8 chars with letters + numbers).

### Demo data seeded on first boot

- **50 dishes** (the 9 PRD dishes plus 41 more) with the 20 provided product images.
- **TODAY's orderable menu with stock** — including one **sold-out** dish and one
  **low-stock (3 left)** dish to showcase the PRD 5.1 UI states; tomorrow is also configured.
- One week of **historical orders** for Leo so the Console dashboard trend/charts and the
  AI "avoid dishes I ate recently" behavior work immediately.
- The Console → Daily Menu page can adjust **today's** menu/stock live for demos.

Want a clean slate (fresh demo state)? Stop the backend, then:

```bash
mysql -u root -e "DROP DATABASE webox; CREATE DATABASE webox CHARACTER SET utf8mb4;"
mvn spring-boot:run   # reseeds automatically
```

### Verifying the implementation

```bash
cd backend && mvn test                      # 27 JUnit tests (core business rules)
node scripts/smoke-tier123.mjs              # 42 API assertions (needs backend running)
node scripts/prd-gap-verify.mjs             # 13 edge-rule assertions incl. concurrent anti-oversell
```

Each PRD requirement is mapped to code + test + a manual verification step in
**[PRD-COVERAGE.md](PRD-COVERAGE.md)** — start there when reviewing the project.

### AI assistant (optional, Tier 3)

Point the backend at any OpenAI-compatible service before starting it. DeepSeek example:

```bash
export LLM_API_KEY="sk-your-key"                 # from platform.deepseek.com -> API Keys
export LLM_BASE_URL="https://api.deepseek.com"   # OpenAI: https://api.openai.com/v1
export LLM_MODEL="deepseek-chat"
mvn spring-boot:run
```

Keep the key in an environment variable only — never commit it to the repository.
Without a key the assistant endpoint responds with a clear configuration hint instead of failing.

---

## Tests

```bash
cd backend
mvn test
```

27 tests cover the core business rules: cutoff auto-switching (PRD 4.2), submit
idempotency (PRD 3.4), anti-oversell via atomic conditional decrement (PRD 5.1),
one-active-order-per-slot, 5-item order cap (PRD 4.2), cancel-restore-stock, and
cent-exact option pricing with required-group validation (PRD 3.2).

## Project Layout

```
backend/    Spring Boot app (com.webox: auth, menu, cart, order, console, ai, realtime)
frontend/   Vue 3 SPA (pages/, components/, api.js, store.js)
ai-conversations/  raw AI coding session transcripts (PRD 7.2 deliverable)
API.md      endpoint reference
ARCHITECTURE.md  modules, data flow, key design decisions
```

See [ARCHITECTURE.md](ARCHITECTURE.md) for the design overview and
[API.md](API.md) for the API reference.
