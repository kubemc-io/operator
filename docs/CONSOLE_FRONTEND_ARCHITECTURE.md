# KubeMC Console — Frontend Architecture

This document describes the architecture of the KubeMC Console frontend:
the technology stack, why each piece was chosen, the architectural style
(Feature-Sliced Design adapted for Nuxt 4), the layer structure, and how
the frontend integrates with the backend over GraphQL.

This document is a companion to `OPERATOR_ARCHITECTURE.md` and
`STORAGE_ARCHITECTURE.md`. The operator document covers the bounded
contexts inside the Quarkus operator. The storage document covers the
infrastructure storage stack. This document covers only the **Console
Frontend**.

---

## 1. What is KubeMC Console Frontend

KubeMC Console is the administrative web interface for a KubeMC-managed
cluster. It is the primary human-facing surface for managing Minecraft
servers, proxies, plugins, mods, install plans, backups, and networks.

Key properties:

- **Administrative tool** — accessed by DevOps engineers and cluster
  operators, always behind authentication (Keycloak / OIDC)
- **Not a public-facing product** — no SEO requirements, no anonymous
  traffic, no CDN-first delivery model
- **Kubernetes-native domain** — state is a live graph of CRDs that
  change in real time (phases, install progress, logs)
- **Operator-driven** — does not mutate Kubernetes directly; all
  domain actions go through Console Backend (Quarkus)
- **Thin BFF layer** — a small Nitro-based BFF exists exclusively for
  OIDC flow with Keycloak; the frontend talks to Console Backend
  directly for everything else

Everything in this document follows from those five properties.

---

## 2. Technology Stack — and Why

| Concern | Choice | Alternatives rejected |
|---|---|---|
| Framework | Nuxt 4 | Next.js, plain Vite + Vue, SvelteKit |
| UI library | Vue 3 + Nuxt UI 4 | React, Element Plus, Vuetify |
| Language | TypeScript (strict) | Plain JS |
| Rendering mode | SPA (`ssr: false`) | SSR, Hybrid |
| Runtime | Nitro (Node.js) for BFF auth endpoints | Static hosting (insufficient for OIDC) |
| API style | GraphQL | REST, tRPC |
| GraphQL client | urql + `graphql-ws` | Apollo, Villus |
| Code generation | GraphQL Code Generator (`client-preset`) | Hand-written types |
| Architecture | Feature-Sliced Design (FSD) | Atomic Design, flat feature folders |
| State (UI) | Pinia | Vuex, plain composables |
| State (server) | urql document cache | Pinia for server data |
| Real-time | GraphQL Subscriptions over `graphql-ws` | SSE, REST polling |
| Auth | Keycloak (OIDC) via BFF, JWT to Quarkus | Custom auth, frontend-only OAuth |
| Robots | `@nuxtjs/robots` module | Hand-written `robots.txt` |
| Testing | Vitest + Vue Test Utils + Playwright | Jest, Cypress |
| Linting | ESLint + Steiger (FSD) + TypeScript | Pure Prettier |

The rationale for each choice follows in sections 3–9. The "why NOT"
for each rejected alternative is in section 17 (Key Design Decisions).

---

## 3. Why SPA Mode

Console runs in SPA mode: `ssr: false` in `nuxt.config.ts`.

**What "SPA mode" means here.** The application **renders** on the
client — Nuxt does not server-render HTML for domain pages. There is,
however, a **runtime** server (Nitro) on the same pod, used exclusively
for the thin BFF layer (see §9). SPA refers to the rendering model,
not to the absence of any backend process.

**What SPA rendering gives us:**

- **Simple frontend** — all data fetching, state, and reactivity live
  in the browser. No isomorphism constraints. `shared/api` has one
  code path, not two.
- **No hydration concerns** — subscriptions and live data start in the
  browser and stay there. SSR would initialize queries on the server
  then re-subscribe on hydration — duplicate work for no gain on an
  authenticated admin page.
- **Predictable auth model** — auth state lives in the browser; the
  app sends `Authorization: Bearer …` headers to Console Backend
  directly. No cookie forwarding or SSR auth middleware for domain
  data.

**What we give up — and why it does not matter:**

- **SEO and social previews** — irrelevant. Console is never indexed
  (further enforced by `robots.txt`, see §7.3).
- **Faster Time-To-First-Paint on cold loads** — irrelevant. The
  audience is a small number of logged-in admins who keep the app
  open during a session.
- **Public unauthenticated pages** — none exist. Everything requires
  auth.

**Implications for FSD:** all state lives in the browser; `shared/api`
has a single implementation; `shared/config` reads from runtime config,
not from server-side env.

---

## 4. Why GraphQL (not REST)

The KubeMC domain is a graph, not a collection of resources.

**The data shape argument.** A single Console screen — "Server
detail" — needs the Server itself, its bound plugins (via
`PluginBinding`), bound mods, resource pack, attached world,
its `ServerConfig` and `ServerData`, the current `InstallPlan` (if
any), and the `ServerNetwork` entries referencing it as a backend.
In REST
that is either 8–10 round trips or one fat endpoint with a fixed
response shape. In GraphQL it is one query, and the client decides
which fields it needs for the current screen.

The operator's bounded contexts are full of references:
`proxyRef`, `backendRef`, `storeRef`, `artifactRef`. These are graph
edges. Modelling them as graph edges on the wire is the direct
representation.

**The contract argument.** The GraphQL schema becomes the explicit
contract between `OPERATOR_ARCHITECTURE.md`'s bounded contexts and
this document's entities. A `@Type MinecraftServer` on the Quarkus
backend maps one-to-one onto `entities/minecraft-server` on the
frontend. Enums (`ServerPhase`, `InstallActionType`, `StoreType`) are
shared vocabulary on both sides. This is DDD's "ubiquitous language"
made enforceable by the type system.

**The real-time argument.** KubeMC state changes continuously:
`ServerPhase` transitions, `InstallPlan` progresses, logs stream from
Loki. GraphQL Subscriptions over `graphql-ws` is the canonical way to
expose Kubernetes watch semantics to a client.

**The codegen argument.** With `@graphql-codegen/client-preset`, the
schema produces fully typed query, mutation, and subscription
functions. Enums, nullability, fragment masks — all typed end to end.
No hand-written DTOs, no drift between backend and frontend.

---

## 5. Why urql (not Apollo, not Villus)

urql is chosen as the GraphQL client.

**Why not Apollo.** Apollo is mature but opinionated and heavy. It
ships a normalized cache as default, forcing global IDs and a specific
shape on every entity. Pushing those conventions into FSD's
`entities/*/` creates friction — the cache becomes a second source of
truth competing with the layer structure. Bundle size is significant,
migration cost once locked in is high.

**Why not Villus.** Villus is small, Vue-native, and clean — but it
has a single maintainer and a thin ecosystem. For an infrastructure
tool with a multi-year lifespan, the bus factor is a real risk.

**Why urql.**

- **Framework-agnostic core with a first-class Vue binding**
  (`@urql/vue`). Maintained by The Guild / Formidable with active
  commercial usage.
- **Exchanges pipeline** — the client is assembled from explicit
  middleware modules (`fetchExchange`, `cacheExchange`, `authExchange`,
  `subscriptionExchange`, `retryExchange`). Each is a small, testable
  unit that maps cleanly onto FSD: each exchange lives as its own file
  under `shared/api/client/exchanges/`.
- **Pluggable cache.** The default `document` cache is simple and
  sufficient; `@urql/exchange-graphcache` can be opted into later for
  normalized caching on specific domains without a rewrite.
- **First-class codegen support.** `@graphql-codegen/client-preset`
  treats urql as a flagship integration.
- **Subscriptions via `graphql-ws`** work out of the box through
  `subscriptionExchange`.

---

## 6. Feature-Sliced Design — Core Idea

FSD is the top-level organizational principle for the Console codebase.

### 6.1 The layers

FSD organizes code into six layers with strict vertical import rules:

```
app        ← application composition root
pages      ← route-level compositions
widgets    ← self-contained UI blocks
features   ← user-initiated actions
entities   ← domain objects
shared     ← foundation (ui, api, lib, config)
```

Imports flow in **one direction only**: a layer may import from any
layer strictly below it, never from itself, never from above.

```
app → pages → widgets → features → entities → shared
```

No `entities/plugin-artifact` may import from `entities/minecraft-server`
directly — they are **slices** of the same layer, and slices of the
same layer never see each other. Composition happens one layer up.

### 6.2 Public API

Every slice exposes a **single entry point** — `index.ts` — and all
imports across slice boundaries go through it. Internal files of a
slice are private. Enforceable with linter rules.

### 6.3 Why FSD over the alternatives

- **Not Atomic Design (atoms/molecules/organisms).** Atomic Design
  classifies by visual granularity, not by domain. In a 9-bounded-context
  operator UI, that classification collapses immediately.
- **Not flat feature folders.** Flat folders lose the layered import
  discipline. Cyclic dependencies creep in between "features" that
  are actually domain entities; boundaries erode within months.
- **FSD gives linear, lintable dependency rules.** The structure is
  explicit, the import graph is enforceable, and the boundaries
  survive a growing team.

### 6.4 Why FSD fits KubeMC specifically

The operator already has nine bounded contexts (see
`OPERATOR_ARCHITECTURE.md` §3). FSD gives the frontend a structure
where these same boundaries are preserved: one operator bounded
context maps to one or more FSD entities, and the rest of the UI
(widgets, features, pages) composes them without erasing the
boundaries.

---

## 7. FSD Adaptation for Nuxt 4

Nuxt 4 changed its default layout: client code now lives under `app/`
(previously the project root or `src/`), and the project root holds
`server/`, `public/`, configs, and `nuxt.config.ts`. We follow this
default — going against the framework on a long-lived project costs
more than it saves.

This creates one terminological collision worth resolving up front.

### 7.1 The Nuxt `app/` and FSD `app` layer are the same thing

Nuxt's `app/` directory contains exactly what an FSD `app` layer
contains: the root component (`app.vue`), layouts, middleware, and
plugins. We treat them as **one and the same**. There is no nested
`app/app/`.

| FSD app layer concern | Where it lives |
|---|---|
| Root component | `app/app.vue` |
| Layouts | `app/layouts/` |
| Middleware | `app/middleware/` |
| Plugins (urql, pinia) | `app/plugins/` |
| Global error UI | `app/error.vue` (Nuxt convention) |

The remaining FSD layers (`pages`, `widgets`, `features`, `entities`,
`shared`) live as siblings inside `app/`:

```
app/
├── app.vue            ← FSD app: root component
├── error.vue          ← FSD app: global error
├── layouts/           ← FSD app: layouts
├── middleware/        ← FSD app: middleware
├── plugins/           ← FSD app: plugins
├── assets/            ← Nuxt convention
├── pages/             ← FSD pages layer (Nuxt routing)
├── widgets/           ← FSD widgets
├── features/          ← FSD features
├── entities/          ← FSD entities
└── shared/            ← FSD shared
```

In documentation and conversation, "the app layer" always refers to
the FSD concept. Files for it live directly in `app/`, alongside the
other FSD layer folders.

### 7.2 Auto-imports — scoped, not global

Nuxt's default global auto-import is incompatible with FSD's Public
API discipline: it would let any component import from any slice's
internals by name, bypassing `index.ts`.

Configuration:

- **Disable component auto-import from arbitrary folders.** Set
  `components: { dirs: [] }` in `nuxt.config.ts`. Import UI components
  explicitly from slice Public APIs.
- **Keep Vue / Nuxt built-ins auto-imported** (`ref`, `computed`,
  `useRoute`, `definePageMeta`) — framework primitives, not domain code.
- **Do not auto-import composables.** Composables live inside slices
  and are re-exported via each slice's `index.ts`.

```ts
// nuxt.config.ts
export default defineNuxtConfig({
  components: { dirs: [] },
  imports: {
    dirs: [],
    autoImport: true, // Vue/Nuxt primitives only
  },
})
```

### 7.3 Nuxt modules used

| Module | Purpose | Config location |
|---|---|---|
| `@nuxtjs/robots` | Declarative `robots.txt` (Disallow: /) | `config/robots.ts` |
| `@pinia/nuxt` | Pinia integration | `nuxt.config.ts` |
| `@nuxt/ui` | UI primitives (Nuxt UI 4) | `nuxt.config.ts` |

Modules are preferred over hand-written equivalents wherever the
module exists and is mature. They are typed, versioned, and
documented; hand-written equivalents are not.

`config/robots.ts` configures a strict `Disallow: /` for all user
agents — Console is not a public site and must never be indexed. This
is defence in depth; the application itself is also behind
authentication.

---

## 8. Layer Structure — with KubeMC Examples

Each layer below is described in terms of KubeMC's actual domain so
the rules are concrete, not abstract.

### 8.1 `app/app.vue`, `layouts/`, `middleware/`, `plugins/` — Composition Root

The FSD `app` layer is spread across these files at the root of `app/`:

```
app/
├── app.vue                     ← root component
├── error.vue                   ← global error UI
├── layouts/
│   ├── default.vue             ← sidebar + header shell
│   └── auth.vue                ← centered login layout
├── middleware/
│   ├── auth.global.ts          ← redirects to /login if no session
│   └── permissions.ts          ← per-route RBAC
└── plugins/
    ├── urql.ts                 ← creates urql client, provides it
    └── pinia.ts                ← installs Pinia (if not via @pinia/nuxt)
```

This is the only layer that may import from every layer below. No
other layer may import from these files.

### 8.2 `app/pages/` — Route Compositions

One file per route. Thin. No business logic. Imports widgets and
composes them around a page title.

```
app/pages/
├── index.vue                        ← /         (dashboard)
├── servers/
│   ├── index.vue                    ← /servers
│   └── [name].vue                   ← /servers/:name
├── proxies/
│   ├── index.vue
│   └── [name].vue
├── artifacts/
│   ├── plugins/index.vue            ← /artifacts/plugins
│   ├── plugins/[name].vue
│   ├── mods/index.vue
│   ├── cores/index.vue
│   └── resourcepacks/index.vue
├── install-plans/
│   ├── index.vue
│   └── [name].vue
├── networks/
│   └── [name].vue                   ← /networks/:name
├── backups/
│   └── index.vue
├── storage/
│   └── index.vue                    ← ArtifactStore list
└── settings/
    └── index.vue
```

Rule: a page file's `<script setup>` stays under 50 lines, with the
body almost entirely delegated to widgets.

### 8.3 `app/widgets/` — Self-Contained UI Blocks

A widget is a composition of features and entities that fulfils a
complete UI purpose. Widgets can be dropped into different pages.

```
app/widgets/
├── server-detail-panel/               ← header + phase + tabs for a Server
├── server-list-table/                 ← list of MinecraftServers with filters
├── proxy-topology-diagram/            ← visualization of ServerNetwork
├── install-plan-progress-tracker/     ← phase-by-phase progress of an InstallPlan
├── plugin-catalog-browser/            ← browse PluginCatalog + select artifacts
├── backup-schedule-calendar/          ← BackupSchedule + upcoming runs
├── cluster-health-overview/           ← dashboard overview card
└── log-viewer/                        ← streaming log panel (Loki subscription)
```

Each widget is a folder with the FSD slice shape:

```
app/widgets/server-detail-panel/
├── index.ts                 ← Public API: export { ServerDetailPanel }
├── ui/
│   ├── ServerDetailPanel.vue
│   ├── ServerPhaseBadge.vue
│   └── ServerTabsHeader.vue
├── model/                   ← widget-local state (if any)
└── lib/                     ← widget-local helpers
```

### 8.4 `app/features/` — User Actions

A feature is a **user-initiated action** that produces a side effect.
This corresponds closely to GraphQL mutations (or sequences of them).

```
app/features/
├── create-server/
├── delete-server/
├── bind-plugin-to-server/
├── unbind-plugin-from-server/
├── approve-install-plan/
├── trigger-world-backup/
├── restore-world-backup/
├── upload-plugin-artifact/
├── edit-server-config/
├── route-server-in-network/
├── switch-server-core/
└── set-forced-host/
```

Feature slice shape:

```
app/features/bind-plugin-to-server/
├── index.ts                      ← Public API
├── ui/
│   ├── BindPluginDialog.vue
│   └── PluginPicker.vue
├── model/
│   └── useBindPlugin.ts          ← composable wrapping urql mutation
└── api/
    └── bindPlugin.graphql        ← mutation document
```

### 8.5 `app/entities/` — Domain Objects

Entities map almost one-to-one onto operator bounded contexts. This is
the **primary bridge** between `OPERATOR_ARCHITECTURE.md` and the
frontend code.

```
app/entities/
├── server/
├── server-config/
├── server-data/
├── proxy/
├── proxy-config/
├── proxy-data/
├── proxy-plugin/
├── server-core-catalog/
├── server-core-artifact/
├── proxy-core-catalog/
├── proxy-core-artifact/
├── plugin-catalog/
├── plugin-artifact/
├── plugin-binding/
├── plugin-config/
├── plugin-data/
├── mod-catalog/
├── mod-artifact/
├── mod-binding/
├── mod-config/
├── mod-data/
├── resource-pack-catalog/
├── resource-pack-artifact/
├── resource-pack-binding/
├── resource-pack-config/
├── install-plan/
├── artifact-store/
├── server-network/
├── world/
├── kubemc-config/
├── kubemc-console/
├── backup-schedule/
├── server-backup/
├── world-backup/
└── session/                     ← current user + permissions (frontend-only)
```

Entity slice shape:

```
app/entities/minecraft-server/
├── index.ts                             ← Public API
├── ui/
│   ├── ServerCard.vue
│   ├── ServerPhaseBadge.vue
│   └── ServerAvatar.vue
├── model/
│   ├── types.ts                         ← re-exports from generated
│   └── isServerHealthy.ts               ← pure domain logic
└── api/
    ├── fragments.graphql
    ├── useServerQuery.ts
    ├── useServerListQuery.ts
    └── useServerStatusSubscription.ts   ← live updates
```

**What belongs in entities:**
- GraphQL fragments and queries for this domain object
- Pure domain logic (predicates, derivations)
- Presentational UI representing this object across screens (cards,
  badges, avatars)

**What does NOT belong in entities:**
- Mutations (those live in `features/`)
- Composed screens (those live in `widgets/`)
- Cross-entity logic (composition happens in widgets/features)

### 8.6 `app/shared/` — Foundation

Everything with no domain knowledge. Reusable across the entire app.

```
app/shared/
├── ui/                         ← UI primitives, Nuxt UI wrappers
├── api/
│   ├── client/                 ← urql client + exchanges
│   │   ├── createUrqlClient.ts
│   │   ├── exchanges/
│   │   │   ├── authExchange.ts
│   │   │   ├── errorExchange.ts
│   │   │   └── subscriptionExchange.ts
│   │   └── index.ts
│   └── gql/
│       ├── schema.graphql      ← downloaded from backend; read-only
│       ├── fragments/          ← truly cross-entity fragments (rare)
│       └── generated/          ← codegen output; read-only
├── lib/                        ← framework-agnostic utilities
│   ├── date/
│   ├── format/
│   ├── k8s/
│   └── validation/
├── config/                     ← runtime config readers
└── stores/                     ← genuinely global Pinia stores (theme, toasts)
    ├── useThemeStore.ts
    └── useToastStore.ts
```

**Rule of thumb:** if a module knows about `MinecraftServer` or
`InstallPlan` by name, it does not belong in `shared/`. Move it to
the relevant entity.

---

## 9. BFF Layer — `server/`

Although Console is a SPA, it ships with a thin Backend-For-Frontend
(BFF) layer implemented as a Nuxt 4 Nitro server (`server/` directory).
This layer exists for a small, well-defined set of concerns that
cannot be solved on the client.

The BFF is **deliberately minimal**. It is not a proxy for domain
GraphQL traffic, not a cache, not a place for business logic. Every
addition to `server/` must be justified against the responsibilities
listed below — if it does not fit, it goes into Console Backend instead.

### 9.1 Responsibilities

The BFF owns exactly these concerns:

| Concern | Why on BFF, not on client | Why on BFF, not in Quarkus |
|---|---|---|
| OIDC flow with Keycloak | PKCE confidential client; client secrets cannot live in the browser | Keycloak integration is a frontend transport concern, not domain logic |
| Refresh token storage | HttpOnly cookies cannot be set by JavaScript | Cookie domain and `SameSite` semantics are tied to the frontend host |
| Server-only operations | Some actions need credentials the browser must never see | Frontend-platform operations, not domain operations |

The third row is a **reserved slot**. No such operations exist in the
MVP, but the rule "if such a need arises, it lives in `server/`, not
in `app/`" is fixed now.

### 9.2 Non-Responsibilities

These are explicitly **not** the BFF's job. Code that crosses these
lines does not belong in `server/`:

- **No GraphQL proxying.** The frontend talks to Console Backend
  (Quarkus) directly for all queries, mutations, and subscriptions.
  Adding a BFF proxy would duplicate Quarkus's GraphQL gateway with no
  benefit and would force every domain change through two services.
- **No domain logic.** No knowledge of `MinecraftServer`, `InstallPlan`,
  or any other CRD. If reasoning about a domain object is needed,
  that reasoning lives in Quarkus.
- **No data caching.** The frontend's data cache is urql's document
  cache. The BFF holds no state about domain entities.
- **No direct Kubernetes API access.** Only Console Backend and the
  Operator talk to Kubernetes.
- **No SSR of domain pages.** Console is SPA. The BFF does not render
  pages.
- **No metrics, no health-check, no robots.** These have better homes:
  observability in a future dedicated solution (see §18); the platform
  default startup signal in Kubernetes; `robots.txt` via the
  `@nuxtjs/robots` module.

### 9.3 Authentication — OIDC with Keycloak

Auth uses **Authorization Code Flow with PKCE** against Keycloak. The
BFF is the OIDC client; the browser never sees client secrets or
refresh tokens.

**Token model:**

| Token | Where it lives | Lifetime | Why |
|---|---|---|---|
| Access token (JWT) | Pinia `entities/session` store, in-memory only | Short (5–15 min) | XSS cannot persist a stolen token; loss on F5 is acceptable because refresh is silent |
| Refresh token | HttpOnly + Secure + SameSite=Strict cookie, set by BFF | Long (hours/days) | JavaScript cannot read it; only the BFF endpoint touches it |
| ID token | Discarded after callback (claims extracted into session) | n/a | Not needed at runtime |

**Login flow:**

```
1. User clicks "Login" → frontend navigates to /api/auth/login
2. BFF generates state + PKCE code_verifier
   Stores them in a short-lived signed cookie
   302 redirect to Keycloak /authorize with code_challenge
3. User authenticates at Keycloak
4. Keycloak redirects to /api/auth/callback?code=…&state=…
5. BFF verifies state, exchanges code at Keycloak /token
   (sends code_verifier — proves possession of the original challenge)
6. BFF receives access_token + refresh_token from Keycloak
   Sets refresh_token in HttpOnly cookie
   302 redirect to /
7. Frontend on load calls GET /api/auth/session
   Receives access_token + user claims
   Stores access_token in entities/session Pinia store
   Begins making authenticated requests to Console Backend directly
```

**Refresh flow:**

```
1. Access token nears expiry (or 401 from Console Backend)
2. Frontend calls POST /api/auth/refresh (no body — relies on cookie)
3. BFF reads refresh_token from cookie, calls Keycloak /token
4. BFF returns new access_token to frontend
   Optionally rotates refresh_token in the cookie
5. Frontend updates Pinia session store, retries the failed request
```

**Logout flow:**

```
1. Frontend calls POST /api/auth/logout
2. BFF clears the HttpOnly cookie
   Calls Keycloak /logout endpoint to invalidate the session
   Returns 204
3. Frontend clears entities/session store, redirects to /login
```

### 9.4 Authentication for Console Backend Requests

After login, the frontend talks to Console Backend (Quarkus) directly,
not through the BFF.

**HTTP / GraphQL queries and mutations** — urql's `authExchange` reads
the access token from `entities/session` and adds
`Authorization: Bearer <token>` to every request. On 401, it triggers
a refresh through the BFF and retries; a second 401 forces logout.

**WebSocket / GraphQL subscriptions** — `graphql-ws` sends the access
token via `connectionParams` in the first message after the WebSocket
handshake. Native browser `WebSocket` cannot set custom headers, so
`Authorization: Bearer …` is impossible at the HTTP level. Quarkus
SmallRye GraphQL validates the JWT from `connectionParams` on
subscription start.

When the access token is refreshed, the WebSocket is reconnected with
the new token in `connectionParams`. urql re-establishes active
subscriptions automatically on reconnect.

### 9.5 Directory Structure

```
server/
├── api/
│   └── auth/
│       ├── login.get.ts          ← redirect to Keycloak with PKCE
│       ├── callback.get.ts       ← exchange code for tokens, set cookie
│       ├── refresh.post.ts       ← rotate access token
│       ├── logout.post.ts        ← clear cookie + Keycloak logout
│       └── session.get.ts        ← return current session info
├── plugins/
│   └── keycloak.ts               ← OIDC client init at startup
└── utils/
    ├── keycloak.ts               ← OIDC client wrapper
    ├── cookies.ts                ← HttpOnly cookie helpers
    └── pkce.ts                   ← PKCE verifier/challenge generation
```

This is **not** an FSD structure. Nitro has its own conventions
(file-based routing under `api/`), and they are followed as-is.

### 9.6 Isolation Between `server/` and `app/`

`server/` and `app/` are **two isolated worlds** that do not share
code. Nuxt enforces this at the build level — `server/` modules
cannot be imported from `app/` and vice versa.

This isolation matters because:

- The BFF holds secrets (Keycloak client secret, signing keys). None
  of these may end up in the client bundle.
- The BFF runs on Node.js with full filesystem and network access;
  the client runs in the browser sandbox. Code written for one
  context will not work in the other.
- Build optimization treats them as separate bundles. Cross-imports
  would defeat tree-shaking.

If a constant or type genuinely needs to be shared (e.g. an enum used
in both an API contract and a UI component), the options are, in
order of preference:

1. **Generate it from the GraphQL schema** — most enums and types
   already come through codegen.
2. **Duplicate it.** Two small files with the same constant are
   simpler than a shared package for one project.
3. **A shared workspace package** — only if duplication becomes
   genuinely painful. Adds build complexity; not worth it day one.

### 9.7 Deployment Implications

Adding a BFF changes the deployment model from "static files behind
nginx" to "Node.js process".

| Aspect | Without BFF (theoretical) | With BFF (actual) |
|---|---|---|
| Runtime | nginx serving static files | Node.js running Nitro |
| Build output | `dist/` directory | `.output/server/` + `.output/public/` |
| Container base | `nginx:alpine` | `node:22-alpine` |
| Memory baseline | ~10 MB | ~80–120 MB |
| Update model | rsync static files | container restart |

The cost (Node.js runtime, slightly larger container) is justified by
what BFF enables: secure OIDC flow with HttpOnly refresh tokens.
These cannot be done with pure static hosting.

The pod runs Nitro on a single port. Nitro itself serves both the
static client assets (`/`, `/_nuxt/*`) **and** the BFF endpoints
(`/api/auth/*`). One pod, one port, one container.

---

## 10. Bounded Contexts → Entities Mapping

This is the cross-reference between `OPERATOR_ARCHITECTURE.md` and
this document. It is the single most important mapping in the codebase.

| Operator bounded context | Operator CRDs | Frontend entities |
|---|---|---|
| `server/` | Server, ServerConfig, ServerData | `server`, `server-config`, `server-data` |
| `proxy/` | Proxy, ProxyConfig, ProxyData, ProxyPlugin | `proxy`, `proxy-config`, `proxy-data`, `proxy-plugin` |
| `artifact/servercore` | ServerCoreCatalog, ServerCoreArtifact | `server-core-catalog`, `server-core-artifact` |
| `artifact/proxycore` | ProxyCoreCatalog, ProxyCoreArtifact | `proxy-core-catalog`, `proxy-core-artifact` |
| `artifact/plugin` | PluginCatalog, PluginArtifact, PluginBinding, PluginConfig, PluginData | `plugin-catalog`, `plugin-artifact`, `plugin-binding`, `plugin-config`, `plugin-data` |
| `artifact/mod` | ModCatalog, ModArtifact, ModBinding, ModConfig, ModData | `mod-catalog`, `mod-artifact`, `mod-binding`, `mod-config`, `mod-data` |
| `artifact/resourcepack` | ResourcePackCatalog, ResourcePackArtifact, ResourcePackBinding, ResourcePackConfig | `resource-pack-catalog`, `resource-pack-artifact`, `resource-pack-binding`, `resource-pack-config` |
| `artifact/installplan` | InstallPlan | `install-plan` |
| `storage/` | ArtifactStore | `artifact-store` |
| `network/` | ServerNetwork | `server-network` |
| `world/` | World | `world` |
| `config/` | KubeMCConfig, KubeMCConsole | `kubemc-config`, `kubemc-console` |
| `backup/` | BackupSchedule, ServerBackup, WorldBackup | `backup-schedule`, `server-backup`, `world-backup` |
| — (frontend only) | — | `session` |

---

## 11. Import Rules & Linting

The rules below are mechanically enforceable. They are not suggestions.

### 11.1 Allowed import directions

```
app       → pages, widgets, features, entities, shared
pages     →         widgets, features, entities, shared
widgets   →                  features, entities, shared
features  →                            entities, shared
entities  →                                      shared
shared    →                                      (nothing above)
```

### 11.2 Cross-slice rules within a layer

Within a single layer, **slices do not import from each other**:

- `entities/minecraft-server` **cannot** import from
  `entities/plugin-binding`. If a component needs both, it is a
  widget, not an entity.
- `features/create-server` cannot import from
  `features/bind-plugin-to-server`. If one flow triggers another, the
  orchestration belongs in a widget.

### 11.3 Public API enforcement

- Every slice has exactly one `index.ts` that re-exports its public
  surface.
- Imports from outside the slice target the slice root, not deep
  paths: `import { ServerCard } from '@/entities/minecraft-server'`,
  **never** `from '@/entities/minecraft-server/ui/ServerCard.vue'`.
- Internal files of a slice have no stability guarantees.

### 11.4 Tooling

- **ESLint** with `@feature-sliced/eslint-config` (or
  `eslint-plugin-boundaries`) for layer and slice rules.
- **Steiger** — an FSD-specific architectural linter that catches
  violations the ESLint rules cannot.
- **TypeScript path aliases** — `@/app`, `@/pages`, `@/widgets`,
  `@/features`, `@/entities`, `@/shared`. No relative imports across
  slices.
- **CI check** — linters run on every PR; violations block merge.

---

## 12. API Layer — GraphQL in Detail

### 12.1 Directory layout

```
app/shared/api/
├── client/
│   ├── createUrqlClient.ts
│   ├── exchanges/
│   │   ├── authExchange.ts
│   │   ├── errorExchange.ts
│   │   └── subscriptionExchange.ts
│   └── index.ts
└── gql/
    ├── schema.graphql               ← pulled from backend, checked in
    ├── fragments/                   ← cross-entity fragments (rare)
    └── generated/                   ← codegen output, checked in
        ├── graphql.ts
        └── gql.ts

app/entities/<entity>/api/
├── fragments.graphql                ← entity-local fragments
├── <entityName>.graphql             ← queries for this entity
└── use<Entity>Query.ts              ← composable wrapping useQuery

app/features/<feature>/api/
└── <featureName>.graphql            ← mutation for this feature
```

### 12.2 Fragment colocation

Fragments are the contract between entities and features. An entity
owns fragments describing its fields; features and widgets compose by
spreading those fragments into their queries.

```graphql
# app/entities/minecraft-server/api/fragments.graphql
fragment MinecraftServerCard on MinecraftServer {
  name
  namespace
  phase
  core {
    ...ServerCoreArtifactRef
  }
}

# app/widgets/server-detail-panel/api/serverDetail.graphql
query ServerDetail($name: String!, $namespace: String!) {
  minecraftServer(name: $name, namespace: $namespace) {
    ...MinecraftServerCard
    pluginBindings { ...PluginBindingRow }
    world { ...WorldRef }
    currentInstallPlan { ...InstallPlanSummary }
  }
}
```

### 12.3 Codegen

- Tool: `@graphql-codegen/cli` with `client-preset`.
- Config lives at `config/codegen.ts`.
- Input: `app/shared/api/gql/schema.graphql` + all `*.graphql` files
  under `app/`.
- Output: `app/shared/api/gql/generated/` — read-only, regenerated on
  every change to `.graphql` files.
- A pre-commit hook runs codegen and fails the commit if the output
  is stale.

### 12.4 Schema sync with backend

The schema file is the source of truth for the frontend. The Quarkus
backend exposes its schema at a well-known endpoint; a script pulls
it into `app/shared/api/gql/schema.graphql`. CI verifies that the
checked-in schema matches the live backend schema on every PR — drift
is a merge blocker.

### 12.5 `authExchange` — JWT integration

The `authExchange` (in `app/shared/api/client/exchanges/authExchange.ts`)
reads the access token from `entities/session`:

- On every operation, adds `Authorization: Bearer <token>` header
- On 401 response, calls `POST /api/auth/refresh` (BFF endpoint)
- On successful refresh, retries the original operation with the new
  token
- On second 401 (refresh failed), clears the session store and
  redirects to `/login`

### 12.6 Error handling

Three error categories, handled at different layers:

| Category | Example | Handled by |
|---|---|---|
| Network | WebSocket drop, HTTP 502 | `retryExchange` + global toast |
| GraphQL validation | bad query, unknown field | should never reach prod; CI codegen catches it |
| Application | `ForbiddenError`, `NotFoundError` | `errorExchange` normalizes; feature decides UX |

`errorExchange` wraps responses and emits typed errors that features
consume through their mutation composables. No raw `combinedError`
objects leak into feature UI.

---

## 13. Real-time Layer — GraphQL Subscriptions

### 13.1 Transport

- Protocol: `graphql-ws` (not the legacy `subscriptions-transport-ws`).
- Transport: WebSocket directly to Console Backend (Quarkus).
- Implementation: `graphql-ws` client wired into urql's
  `subscriptionExchange` in
  `app/shared/api/client/exchanges/subscriptionExchange.ts`.

### 13.2 Authentication

JWT is sent via `connectionParams`:

```ts
const wsClient = createWSClient({
  url: WS_URL,
  connectionParams: () => ({
    Authorization: `Bearer ${useSessionStore().accessToken}`,
  }),
})
```

When `entities/session` rotates the access token (refresh flow), the
WebSocket connection is closed and re-opened with the new token in
`connectionParams`. urql re-establishes active subscriptions
automatically on reconnect.

### 13.3 What is subscribed to

- **Server phase changes** —
  `entities/minecraft-server/api/useServerStatusSubscription.ts`
- **InstallPlan progress** —
  `entities/install-plan/api/useInstallPlanProgressSubscription.ts`
- **Backup status** —
  `entities/server-backup/api/useBackupStatusSubscription.ts`
- **Log streaming** —
  `widgets/log-viewer/model/useLogStream.ts`

Subscription composables live alongside queries in the same entity's
`api/` folder.

### 13.4 Cache integration

Subscription events merge into urql's cache automatically when the
payload shape matches the query shape (via `__typename` and `id`).
Where the shapes differ, a manual `cache.updateQuery` handler lives
in the subscription composable, next to the subscription it owns.

### 13.5 Reconnect and lifecycle

- The `graphql-ws` client reconnects on network drop with exponential
  backoff.
- On reconnect, urql re-executes active subscriptions automatically.
- A global connection-state indicator lives in `shared/stores` and
  drives a banner widget when the connection is degraded.

### 13.6 Log streaming — special case

Logs are high-volume and unidirectional. The log viewer holds a
bounded ring buffer (e.g. last 5000 lines per server) in widget-local
state, not in urql's cache — caching every log line globally would
blow memory for no benefit (logs of server A are irrelevant to server
B). Older logs are queried on-demand from Loki via a paginated query.

---

## 14. State Management — Three Sources of Truth

State has three distinct homes, and each is exclusive.

### 14.1 Server state → urql document cache

Everything that comes from Console Backend lives in urql's cache. Full
stop.

- All domain objects from GraphQL — MinecraftServers, Proxies,
  InstallPlans, PluginBindings, ArtifactStores.
- Components read via `useQuery` / `useSubscription` composables from
  `entities/<entity>/api/`.
- Mutations in features invalidate or update the cache directly
  through urql's mechanisms.
- **Pinia is forbidden for server state.** Storing backend data in
  Pinia duplicates urql's cache and is an instant code-review reject.

This rule exists because server state has concerns (TTL, invalidation,
optimistic updates, subscription merging) that urql already solves
correctly. Reimplementing them in Pinia recreates Apollo one bug at
a time.

### 14.2 UI state → Pinia

Pinia handles everything that is **not** remote data.

**Global UI (in `app/shared/stores/`):**
- `useThemeStore` — dark/light mode
- `useToastStore` — toast queue
- `useCommandPaletteStore` — open/closed state of the command palette

**Local UI (inside the slice that owns it):**
- `widgets/install-plan-approval-wizard/model/useWizardStore.ts` —
  multi-step form state surviving route changes
- `widgets/log-viewer/model/useLogBufferStore.ts` — ring buffer and
  filter state for the log viewer

**Rule for placement:** a Pinia store goes in `shared/stores/` only
if it is used by **3 or more layers** or is a true application
singleton. Otherwise it lives next to the slice that uses it.

### 14.3 Session → `entities/session`

Session (current user, claims, access token) is a special case.
Technically it is server state, but:

- It is accessed synchronously from route middleware, from urql's
  `authExchange`, and from `graphql-ws` `connectionParams`.
- It is a singleton — there is always exactly one current user.
- It changes through explicit flows (login, logout, refresh), not
  through the normal query lifecycle.

Session lives in its own Pinia store at
`app/entities/session/model/useSessionStore.ts`.

**Critical:** the session store holds:
- `accessToken: string | null` — **in-memory only**, never persisted to
  localStorage or sessionStorage
- `user: { sub, email, roles, … } | null` — claims from the JWT
- `expiresAt: number | null` — token expiry timestamp

Nothing in this store is persisted across page reloads. On F5, the
store is empty, and the app calls `GET /api/auth/session` on startup
to repopulate it from the BFF (using the HttpOnly refresh cookie).

### 14.4 Route state → Vue Router

URL-derived state (selected server name, active tab, filter query
params) is read from `useRoute()` directly. Not duplicated into
Pinia. The URL is the source of truth.

### 14.5 Summary

| State kind | Where it lives | Example |
|---|---|---|
| Server data | urql cache | List of MinecraftServers |
| Server data (live) | urql cache, fed by subscriptions | `ServerPhase` changes |
| Auth / session | `entities/session` Pinia store, in-memory | Access token, user claims |
| Global UI | `shared/stores` Pinia | Theme, toasts |
| Local UI | Slice-local Pinia or `ref`s | Wizard step, log buffer |
| Route / URL | Vue Router | Selected server, filters |

---

## 15. Complete Project Structure

```
kubemc-console-frontend/
├── nuxt.config.ts                ← framework requires root
├── package.json
├── tsconfig.json
├── README.md
├── public/
│   └── favicon.ico
├── config/                       ← all non-Nuxt-required configs
│   ├── codegen.ts                ← GraphQL Code Generator
│   ├── eslint.config.ts
│   ├── vitest.config.ts
│   ├── playwright.config.ts
│   └── robots.ts                 ← @nuxtjs/robots config
├── server/                       ← Nitro BFF — auth only
│   ├── api/
│   │   └── auth/
│   │       ├── login.get.ts
│   │       ├── callback.get.ts
│   │       ├── refresh.post.ts
│   │       ├── logout.post.ts
│   │       └── session.get.ts
│   ├── plugins/
│   │   └── keycloak.ts
│   └── utils/
│       ├── keycloak.ts
│       ├── cookies.ts
│       └── pkce.ts
└── app/                          ← Nuxt 4 source root + FSD app layer
    ├── app.vue                   ← FSD app: root component
    ├── error.vue
    ├── layouts/                  ← FSD app: layouts
    ├── middleware/               ← FSD app: middleware
    ├── plugins/                  ← FSD app: urql, pinia
    ├── assets/
    ├── pages/                    ← FSD pages layer
    ├── widgets/                  ← FSD widgets layer
    ├── features/                 ← FSD features layer
    ├── entities/                 ← FSD entities layer (incl. session)
    └── shared/                   ← FSD shared layer
        ├── ui/
        ├── api/
        │   ├── client/
        │   └── gql/
        ├── lib/
        ├── config/
        └── stores/
```

The `config/` directory holds every config file that is not required
by its tool to live at the project root. Each consuming script in
`package.json` passes the explicit path:

```json
{
  "scripts": {
    "lint": "eslint --config config/eslint.config.ts .",
    "test": "vitest --config config/vitest.config.ts",
    "test:e2e": "playwright test --config config/playwright.config.ts",
    "codegen": "graphql-codegen --config config/codegen.ts"
  }
}
```

`nuxt.config.ts`, `package.json`, `tsconfig.json` stay at the root
because their tools require it. `nuxt.config.ts` imports from
`config/` where needed:

```ts
import robotsConfig from './config/robots'

export default defineNuxtConfig({
  modules: ['@nuxtjs/robots', '@pinia/nuxt', '@nuxt/ui'],
  robots: robotsConfig,
  ssr: false,
  components: { dirs: [] },
  imports: { dirs: [], autoImport: true },
})
```

---

## 16. Testing Strategy

| Layer | Tool | What to test |
|---|---|---|
| `shared/lib` | Vitest (unit) | Pure utilities — date, format, k8s helpers |
| `entities/*/model` | Vitest (unit) | Pure domain logic — predicates, derivations |
| `entities/*/ui`, `widgets`, `features` | Vue Test Utils + Vitest | Component behaviour with mocked urql |
| Full flows | Playwright | Critical user journeys end-to-end |

**Critical Playwright scenarios** (the minimum to guard):
- Login via Keycloak → session established → redirected to dashboard
- Create a MinecraftServer → server appears in list → phase transitions to Running
- Upload a plugin artifact → bind to server → InstallPlan completes → plugin active
- Trigger a world backup → backup appears in list with Succeeded status
- Approve a pending InstallPlan → actions execute → status reflects completion

GraphQL is mocked in component tests via urql's `mockClient`. No
network in unit or component tests.

---

## 17. Key Design Decisions

**Why Nuxt and not plain Vite + Vue.**
Nuxt provides file-based routing, scoped auto-imports, middleware,
layouts, and the `app` lifecycle out of the box. For a project of
this size with years of maintenance ahead, using a framework with
conventions saves significant custom bootstrap code and reduces the
surface for bugs.

**Why Nuxt 4 and not Nuxt 3.**
Nuxt 4 is the current stable major. The new directory structure
(`app/` source root) cleanly separates client and server contexts and
maps naturally onto FSD. Going against the framework's defaults on a
long-lived project costs more than it saves.

**Why we follow the Nuxt 4 directory layout.**
The Nuxt 4 default (`app/` for client code, `server/` for Nitro,
`public/` for static, configs at root) matches what we want anyway.
Overriding it with `srcDir: 'src/'` would create friction with the
framework forever.

**Why Nuxt `app/` and FSD `app` layer are merged.**
They contain the same things — root component, layouts, middleware,
plugins. Treating them as one avoids a confusing `app/app/` nesting
without losing FSD discipline. The other FSD layers (`pages`,
`widgets`, `features`, `entities`, `shared`) live as siblings inside
`app/`.

**Why SPA rendering and not SSR.**
Console is an authenticated admin tool. SSR would add server-side
hydration concerns for live subscriptions without a single matching
benefit for this audience.

**Why we have a thin BFF despite SPA mode.**
OIDC with PKCE requires a confidential client — secrets cannot live
in the browser. HttpOnly cookies for refresh tokens cannot be set by
JavaScript. These needs alone justify the BFF. We do **not** use it
for anything else (no proxying, no caching, no domain logic).

**Why frontend talks to Quarkus directly, not through BFF proxy.**
Proxying GraphQL through Nitro would duplicate Quarkus's GraphQL
gateway with no benefit and force every domain change through two
services. The frontend hits Quarkus directly with a JWT in the
`Authorization` header (HTTP) or `connectionParams` (WebSocket).

**Why access tokens are in-memory and refresh tokens are HttpOnly cookies.**
Storing access tokens in localStorage exposes them to XSS — a single
compromised dependency could exfiltrate every user's credentials. The
in-memory + HttpOnly cookie pattern is the OAuth 2.0 Browser-Based
Apps recommendation. The cost (silent refresh on F5) is paid once per
page load, transparently.

**Why GraphQL and not REST.**
The domain is a graph. The operator's CRDs reference each other via
dozens of `*Ref` fields. Screens need cross-entity aggregations.
GraphQL represents this natively; REST forces either N+1 round trips
or bespoke aggregate endpoints that drift from the underlying model.

**Why urql and not Apollo.**
Apollo's opinions (normalized cache as default, bundle size, lock-in)
are heavier than the project benefits from. urql gives a composable
exchanges pipeline that maps cleanly onto FSD, a light default cache,
and first-class Vue + codegen support.

**Why urql and not Villus.**
Villus is excellent but has a bus factor of one. For an
infrastructure product with a multi-year horizon, urql's larger
commercial user base and active maintenance team are worth the small
extra weight.

**Why FSD and not flat feature folders.**
FSD provides a linear, lintable dependency graph. Flat feature folders
degrade to an unmaintainable web of cross-imports within a year on a
project this size.

**Why entities map to operator bounded contexts.**
Because they share the domain. The operator has done the DDD work; the
boundaries of `MinecraftServer`, `ServerNetwork`, and `InstallPlan`
are well-defined there. Mirroring them on the frontend means the same
words mean the same things on both sides of the wire.

**Why server state is forbidden in Pinia.**
urql's cache already solves invalidation, subscription merging, and
optimistic updates. Duplicating state between the two is a source of
bugs with no upside. The one exception — session — is explicitly
scoped and documented.

**Why Public API via `index.ts` is mandatory.**
Without enforced Public APIs, the FSD structure becomes decorative.
Teams add a deep import "just this once", the import graph fills in,
and six months later the refactor cost is prohibitive.

**Why auto-imports are disabled for user code.**
Nuxt's global auto-import is incompatible with FSD's Public API model.
We keep auto-imports for framework primitives only; everything
domain-shaped is imported explicitly from a Public API.

**Why `robots.txt` goes through `@nuxtjs/robots` and not the BFF.**
The module is declarative, typed, and integrated with Nuxt's build.
The BFF stays focused on auth — its single reason for existing.

**Why config files live in `config/`.**
A clean root makes the project easier to navigate. Tools that don't
require their config at the root (codegen, ESLint, Vitest, Playwright,
robots) live together in `config/`. Tools that do require root
placement (Nuxt, TypeScript, npm) stay at the root. The cost is one
explicit `--config` flag in each script.

**Why log buffers are not in urql's cache.**
Logs are append-only high-volume streams. Caching them globally
provides no reuse benefit and would blow memory. Widget-local ring
buffers are the correct fit.

---

## 18. Future Work

Items intentionally **out of scope** for the MVP, with their planned
future home noted so the boundary is clear:

- **Frontend observability** — metrics, error tracking, session
  replay. Will go through a dedicated solution (OpenTelemetry
  collector, PostHog, Sentry, or similar). **Not** through the BFF.
  Adding `/metrics` to `server/` is explicitly disallowed; that
  decision was made to keep the BFF focused on auth.
- **Health-check endpoint** — currently relies on the platform
  default (a successful `GET /` indicates the app loads). If a
  semantic distinction between liveness and readiness becomes needed,
  a dedicated `GET /healthz` endpoint will be added to `server/`.
- **Internationalization (i18n)** — Console is English-only at MVP.
  When added, will use `@nuxtjs/i18n` with locale files under
  `app/shared/lib/i18n/`.
- **Accessibility audit** — to be performed before public release.
  Nuxt UI 4 components are accessible by default, but composed
  widgets need explicit verification.
- **Public marketplace pages** — if a public plugin/mod marketplace
  is added later, it will be hosted as a separate Nuxt app with SSR
  enabled, not bolted onto Console. Console stays SPA.
- **Workspace package for shared types** — currently we duplicate
  small constants between `app/` and `server/`. If duplication grows
  painful (more than a handful of files), a shared package will be
  introduced.

This section is expected to grow. Items added here should always
specify both the future scope **and** the explicit boundary that
keeps them out of the current architecture.

---

## 19. MVP Scope

Building every entity up front is not necessary. The minimum viable
Console covers the first four items from the operator's MVP
(`OPERATOR_ARCHITECTURE.md` §7) plus their surrounding UI:

1. **Auth flow** — login via Keycloak, session in `entities/session`,
   token refresh through BFF
2. **`entities/minecraft-server`** + basic features —
   list, detail, create, delete
3. **`entities/server-core-catalog` + `entities/server-core-artifact`** —
   browse cores, select one for a server
4. **`entities/artifact-store`** — list stores, see what's in them
5. **`entities/plugin-catalog` + `entities/plugin-artifact` +
   `entities/plugin-binding`** — browse plugins, bind one to a
   server, watch the InstallPlan progress
6. **`entities/install-plan`** + `widgets/install-plan-progress-tracker`
   with subscription-driven live updates

This covers the "log in, launch a Minecraft server with a plugin from
a catalog, and watch it come online" user journey end-to-end. Every
subsequent entity (proxies, networks, backups, worlds, databases,
config files) is added independently once the first loop is proven.

---

## 20. References

- **Feature-Sliced Design** — https://feature-sliced.design
- **Nuxt 4 docs** — https://nuxt.com
- **Nuxt 4 directory structure** — https://nuxt.com/docs/getting-started/directory-structure
- **urql docs** — https://commerce.nearform.com/open-source/urql
- **graphql-ws** — https://the-guild.dev/graphql/ws
- **GraphQL Code Generator** — https://the-guild.dev/graphql/codegen
- **Steiger (FSD linter)** — https://github.com/feature-sliced/steiger
- **`@nuxtjs/robots`** — https://nuxtseo.com/robots
- **Keycloak** — https://www.keycloak.org
- **OAuth 2.0 for Browser-Based Apps (BCP)** — https://datatracker.ietf.org/doc/draft-ietf-oauth-browser-based-apps

Companion documents:

- **`OPERATOR_ARCHITECTURE.md`** — operator bounded contexts and CRDs;
  source of truth for the entity list in section 10.
- **`STORAGE_ARCHITECTURE.md`** — storage stack (Longhorn, Garage,
  Zot, Loki); relevant to the frontend only as the backing for
  backup-related entities and log streaming.