# KubeMC — Authentication & Authorization Architecture

This document describes the authentication and authorization (AuthN/AuthZ)
architecture of KubeMC: the chosen identity provider, the authorization
model, how they integrate with the rest of the stack, and the reasoning
behind each decision.

This document is a companion to `OPERATOR_ARCHITECTURE.md`,
`STORAGE_ARCHITECTURE.md`, and `CONSOLE_FRONTEND_ARCHITECTURE.md`. Those
documents cover the operator bounded contexts, the storage stack, and the
Console frontend respectively. This document covers the **auth layer**
that sits underneath all three.

---

## 1. Design Principles

The auth architecture was designed around four constraints:

- **Don't write auth primitives ourselves** — password hashing, OAuth
  flows, JWT signing, refresh rotation, MFA, session management. These
  are well-understood solved problems with high security stakes. Any
  self-built implementation is a liability.
- **Kubernetes-native authorization** — reuse the Kubernetes RBAC model
  and API rather than reinventing one. Permissions should be inspectable
  with `kubectl` and manageable via GitOps.
- **Federation-first identity** — users already have identities in
  GitHub / GitLab / Google / corporate IdPs. KubeMC should consume those,
  not create a parallel user store.
- **Minimum operational surface** — one component for identity, one
  component for authorization, one pod for the BFF. No bespoke identity
  database, no parallel RBAC system.

The result: **Dex** for identity federation, **Kubernetes RBAC** for
authorization, **Console Backend impersonation** as the bridge.

---

## 2. The Two Halves — AuthN vs AuthZ

The single most important conceptual split in this architecture:

| Concern | Question answered | Component |
|---|---|---|
| **AuthN** (Authentication) | Who is this user? | Dex + upstream IdP (GitHub, etc.) |
| **AuthZ** (Authorization) | What is this user allowed to do? | Kubernetes RBAC |

These two concerns are deliberately separated and handled by different
components. Conflating them — for example, by storing permissions inside
the IdP or by doing identity checks inside the Console Backend — produces
systems that are hard to audit, hard to evolve, and inconsistent with
`kubectl`.

Every subsequent section in this document follows from that split.

---

## 3. AuthN — Dex as OIDC Provider

### 3.1 Why Dex

Dex is a federated OpenID Connect (OIDC) provider — a single Go binary
that sits in front of upstream identity sources (GitHub, GitLab, Google,
LDAP, SAML, generic OIDC) and exposes them as a standard OIDC issuer.

**Why Dex over alternatives:**

| | Dex | Keycloak | Zitadel | Self-built |
|---|---|---|---|---|
| RAM footprint | ~30–50 MB | ~500–1000 MB | ~150–300 MB | n/a |
| Database | Optional (k8s CRDs) | PostgreSQL required | PostgreSQL required | any |
| Kubernetes-native config | Yes (CRDs) | Helm + manual | Helm + API | n/a |
| User store | None (federation only) | Built-in | Built-in | Built-in |
| Federation connectors | Extensive | Extensive | Extensive | n/a |
| CNCF project | Yes (Sandbox) | No (Red Hat) | No (company) | n/a |
| Own UI for user mgmt | No | Yes | Yes | you write it |
| Production usage in k8s | OpenShift, ArgoCD, many | Enterprise | Smaller | n/a |

The decisive property for KubeMC is that Dex **has no user store of its
own**. Users live in upstream providers (GitHub teams, Google Workspace,
LDAP directories). Dex's role is to translate those upstream identities
into standard OIDC tokens that the rest of the stack can consume.

This aligns with the KubeMC design principle of not owning data we don't
need to own. We don't own Minecraft worlds' storage (Longhorn does). We
don't own databases (`DatabaseBinding` adapts external ones). We don't
own identity either.

### 3.2 What Dex provides

- **OIDC endpoints** — standard `/auth`, `/token`, `/keys`,
  `/.well-known/openid-configuration`
- **Federation** — pluggable upstream connectors (GitHub, GitLab,
  Google, LDAP, SAML, generic OIDC, Microsoft Entra ID)
- **JWT issuance** — signed access and ID tokens with configurable
  lifetimes
- **Refresh token handling** — standard OAuth2 refresh flow with
  rotation and reuse detection
- **Group claims** — translates upstream group membership (GitHub teams,
  LDAP `memberOf`, etc.) into a standard `groups` claim in the JWT

### 3.3 What Dex deliberately does NOT provide

- **Local user accounts** (beyond a limited static-password mode unsuited
  for production)
- **Roles, permissions, or policies** — Dex is identity, not
  authorization
- **A user management API** — no "create user", no "assign role", because
  these concepts don't exist in Dex's model
- **A user management UI** — admins manage identity in the upstream
  provider (GitHub org membership, LDAP, etc.)

These are not shortcomings. Dex is **federation + token issuance, full
stop**. Permissions and authorization are handled by Kubernetes RBAC
(see §4), which already solves them at cluster scope.

### 3.4 Supported upstream providers

KubeMC Helm chart exposes a curated set of providers as first-class
options with documented setup:

**Recommended (green zone):**
- **GitHub** — strong security defaults, mandatory MFA for contributors,
  enterprise SSO wrap. Default recommendation for DevOps teams.
- **GitLab** — equivalent to GitHub, suitable for self-hosted
  environments.
- **Google Workspace** — enterprise identity with strong security
  defaults.
- **Microsoft Entra ID (Azure AD)** — enterprise Microsoft stack.
- **Generic OIDC** — for corporate IdPs (Okta, Auth0, Keycloak, Zitadel
  if users prefer it).
- **LDAP** — legacy enterprise environments.

**Not recommended (red zone):**
- Consumer social providers (Facebook, Twitter/X, Instagram, TikTok) —
  not designed for production access.
- **Discord** — community platform; account security (MFA uptake,
  recovery flows, token stealer prevalence) is insufficient for admin
  access to production infrastructure.
- Any provider without enforced MFA.
- Any provider without audit logging.
- Any provider with SMS-based account recovery (SIM-swap attacks).

KubeMC does not technically block red-zone providers — it's self-hosted
infrastructure and operators are sovereign over their deployments. But
red-zone providers require explicit `acknowledgeRisk: true` in Helm
values and surface a warning in the Console UI (see §10).

### 3.5 Transitive security from upstream

Federation to a strong upstream provider (GitHub, Google, corporate SSO)
is a major security win that is easy to underestimate:

- MFA enforcement is the upstream's problem, not ours.
- Password policies are the upstream's problem, not ours.
- Credential-leak monitoring, device verification, suspicious-login
  detection — all the upstream's problem.
- Account recovery flows — the upstream's problem.
- When a user's upstream account is compromised, the upstream notifies
  them and invalidates sessions. Our cached JWTs expire within minutes,
  and refresh fails.

This "transitive security" is effectively a large security team working
for KubeMC for free. Writing our own identity store forfeits all of it.

---

## 4. AuthZ — Kubernetes RBAC

### 4.1 Why Kubernetes RBAC

Kubernetes already has a mature, well-understood authorization model:
`Role` / `ClusterRole` (what can be done) and `RoleBinding` /
`ClusterRoleBinding` (who can do it, scoped to namespace or cluster).
Since every KubeMC concept already **is** a Kubernetes resource — a
`MinecraftServer` CRD, a `PluginArtifact` CRD, etc. — the authorization
story comes for free: permissions on KubeMC resources are just
permissions on CRDs.

**What this gives us:**

- **`kubectl` and Console agree on permissions.** Any permission visible
  in the UI corresponds exactly to a `RoleBinding` visible via `kubectl
  get rolebindings`.
- **GitOps-friendly.** Bindings live in Git, ArgoCD applies them, the
  cluster's authorization state is reproducible.
- **Audit is built in.** The Kubernetes API server audit log captures
  every permission check and every resource mutation.
- **Standards-based.** Anyone who has operated a Kubernetes cluster
  already knows this model.
- **Namespace isolation is native.** Per-team, per-environment scoping
  works without inventing new concepts.

**What we explicitly reject:** building a parallel authorization engine
inside Console Backend. This would create a second source of truth,
break `kubectl` parity, and force us to reimplement what the Kubernetes
API server already does correctly.

### 4.2 Predefined roles shipped with KubeMC

The KubeMC Helm chart ships a set of `ClusterRole`s covering the common
operational personas. These are stable, versioned, and form the public
contract between Console UI labels and underlying permissions.

| Role | Scope | Permissions |
|---|---|---|
| `kubemc-super-admin` | Cluster | All operations on all KubeMC CRDs |
| `kubemc-server-admin` | Namespace | Full CRUD on servers, proxies, networks |
| `kubemc-plugin-manager` | Namespace | Full CRUD on plugins, mods, resource packs, catalogs, artifacts |
| `kubemc-backup-operator` | Namespace | Create/restore backups; read servers & worlds |
| `kubemc-viewer` | Namespace or cluster | Read-only on all KubeMC CRDs |

These roles are **static** — defined once in the Helm chart. They do not
change per-user. What changes per-user are `RoleBinding`s — which user /
group gets which role in which namespace.

### 4.3 Role bindings — the per-user layer

A `RoleBinding` ties a subject (user or group) to a `ClusterRole` in a
namespace. These are the objects the Console UI creates when an admin
invites a team member.

```yaml
apiVersion: rbac.authorization.k8s.io/v1
kind: RoleBinding
metadata:
  name: alice-server-admin-in-prod
  namespace: kubemc-prod
subjects:
- kind: User
  name: "alice"                    # the `sub` or `preferred_username` claim from Dex JWT
  apiGroup: rbac.authorization.k8s.io
roleRef:
  kind: ClusterRole
  name: kubemc-server-admin
  apiGroup: rbac.authorization.k8s.io
```

Binding a **group** (e.g. a GitHub team propagated through Dex as a
`groups` claim) rather than an individual user is the preferred pattern
for teams:

```yaml
subjects:
- kind: Group
  name: "my-org:operators"         # GitHub team, propagated via Dex groups claim
  apiGroup: rbac.authorization.k8s.io
```

Group bindings scale: adding a new teammate means adding them to the
GitHub team, not touching KubeMC at all.

### 4.4 Reading "who has access"

There is **no separate user database** in KubeMC. The answer to "who has
access to this cluster" is derived from the set of `RoleBinding`s and
`ClusterRoleBinding`s in the cluster:

```
kubectl get rolebindings,clusterrolebindings --all-namespaces \
  -o jsonpath='{range .items[*]}{.metadata.name}{"\t"}{.subjects}{"\n"}{end}'
```

The Console UI's "Team" page is a view over this data. A user who has
never logged in but has a binding is "invited" — they'll get access the
first time they authenticate through Dex. A user who has logged in but
whose binding has been removed loses access on their next request.

This is a simpler and more honest model than maintaining a separate
user table that has to stay in sync with RBAC state.

---

## 5. The Bridge — Console Backend Impersonation

The AuthN and AuthZ systems meet in the **Console Backend** (Quarkus).
When a request comes in from the browser, the Console Backend:

1. **Validates the JWT** — via JWKS discovery against Dex. Uses
   `smallrye-jwt` (built into Quarkus). No custom crypto.
2. **Extracts identity claims** — `sub` (or `preferred_username`) as the
   user ID, `groups` as the group list.
3. **Impersonates the user** when talking to the Kubernetes API — sends
   `Impersonate-User` and `Impersonate-Group` headers on every request.
4. **Lets Kubernetes decide.** The API server applies RBAC rules as if
   the user themselves had made the request. If denied, returns 403.

### 5.1 Impersonation in detail

Console Backend runs under its own `ServiceAccount` with one special
permission: it can impersonate other users.

```yaml
apiVersion: v1
kind: ServiceAccount
metadata:
  name: kubemc-console-backend
  namespace: kubemc-system
---
apiVersion: rbac.authorization.k8s.io/v1
kind: ClusterRole
metadata:
  name: kubemc-impersonator
rules:
- apiGroups: [""]
  resources: ["users", "groups", "serviceaccounts"]
  verbs: ["impersonate"]
---
apiVersion: rbac.authorization.k8s.io/v1
kind: ClusterRoleBinding
metadata:
  name: kubemc-console-impersonator
subjects:
- kind: ServiceAccount
  name: kubemc-console-backend
  namespace: kubemc-system
roleRef:
  kind: ClusterRole
  name: kubemc-impersonator
  apiGroup: rbac.authorization.k8s.io
```

Every request the Console Backend makes to the Kubernetes API on behalf
of an authenticated user carries:

```
Impersonate-User: alice
Impersonate-Group: my-org:operators
Impersonate-Group: my-org:devs
```

The API server applies **alice's** RBAC, not the Console Backend's. If
the request is allowed, it proceeds. If not, 403 bubbles back to the
user.

**This is the entire authorization logic of Console Backend.** No
`if (user.role == ...)` in application code. No permissions table in a
local database. No in-memory authorization cache. The Kubernetes API
server is the authorization engine; Console Backend is the translator.

### 5.2 Pre-flight permission checks via `SubjectAccessReview`

For UI responsiveness (e.g. hiding buttons the user can't click), the
Console Backend exposes a `/api/me/permissions` endpoint. It answers
"can I do X?" by calling `SubjectAccessReview` on the Kubernetes API —
asking the API server "would this user be allowed to do this?" without
actually performing the operation.

The frontend caches these answers in the `entities/session` Pinia store
and uses them to control UI affordances. This is performance and UX
only — enforcement still happens server-side through impersonation.

### 5.3 Why not SubjectAccessReview for everything

`SubjectAccessReview` could replace impersonation: check permission,
then make the call as the service account. But impersonation has two
advantages:

- **Atomic.** One request to the API server does both check and action.
  No TOCTOU window between check and action.
- **Audit fidelity.** The Kubernetes audit log attributes the action to
  the real user, not to "Console Backend acting on behalf of user".

Impersonation is the right default. `SubjectAccessReview` is used only
for UI affordance queries where no action follows.

---

## 6. Token Flow & Session Management

### 6.1 Token model

| Token | Lifetime | Storage | Purpose |
|---|---|---|---|
| Access token (JWT) | 5–15 min | In-memory in Pinia session store | Authenticate each request to Console Backend |
| Refresh token | Hours to days | HttpOnly Secure SameSite=Strict cookie set by BFF | Obtain new access tokens silently |
| ID token | Discarded after callback | n/a | Claims extracted once into session |

See `CONSOLE_FRONTEND_ARCHITECTURE.md` §9.3 for the full rationale on
why access tokens are in-memory only and refresh tokens are HttpOnly
cookies — the reasoning there applies to any OIDC provider and does not
change with Dex.

### 6.2 Login flow (with Dex)

```
1. Browser visits kubemc.example.com
2. User clicks "Login" → browser navigates to /api/auth/login (BFF)
3. BFF generates PKCE verifier + state, stores in signed short-lived cookie
4. BFF 302-redirects to Dex /oidc/auth with client_id, PKCE challenge, state
5. Dex shows connector-selection page (or skips if only one connector)
6. User clicks "Login with GitHub"
7. Dex 302-redirects to github.com OAuth
8. GitHub authenticates the user (with MFA), redirects to Dex /oidc/callback
9. Dex receives upstream tokens, looks up GitHub teams, builds its own JWT
10. Dex 302-redirects to BFF /api/auth/callback with Dex authorization code
11. BFF exchanges code at Dex /oidc/token with PKCE verifier
12. BFF receives Dex access_token + refresh_token + id_token
13. BFF sets refresh_token in HttpOnly cookie, redirects to /
14. Frontend calls GET /api/auth/session
15. BFF returns access_token + user claims (extracted from id_token)
16. Frontend stores access_token in entities/session Pinia store
17. Frontend begins authenticated requests to Console Backend
```

### 6.3 Refresh flow

```
1. Access token nears expiry, OR Console Backend returns 401
2. urql authExchange calls POST /api/auth/refresh (BFF)
3. BFF reads refresh_token from HttpOnly cookie
4. BFF calls Dex /oidc/token with grant_type=refresh_token
5. Dex validates refresh token, optionally rotates it, returns new access_token
6. BFF updates HttpOnly cookie (if refresh was rotated)
7. BFF returns new access_token to frontend
8. Frontend updates Pinia session, retries failed request
```

### 6.4 WebSocket subscriptions

The access token is sent via `connectionParams` on the `graphql-ws`
handshake. Native browser WebSocket cannot set `Authorization` headers,
so the token travels as the first protocol message. On token rotation,
the WebSocket is closed and reopened with the new token; urql
re-establishes active subscriptions automatically.

This is transport-agnostic — it would work the same with any OIDC
provider. See `CONSOLE_FRONTEND_ARCHITECTURE.md` §9.4 and §13.2 for
details.

---

## 7. Dex Has No Management API — and Why That's Fine

A key structural difference between Dex and heavier IdPs (Keycloak,
Zitadel):

| Operation | Dex API | Keycloak/Zitadel API |
|---|---|---|
| Validate JWT | JWKS endpoint ✓ | JWKS endpoint ✓ |
| Create OAuth client | gRPC ✓ | gRPC / REST ✓ |
| Create user | **Not possible** — users come from upstream | REST ✓ |
| Assign role | **Not a Dex concept** — roles live in k8s RBAC | REST ✓ |
| Link federation | Config / ConfigMap | REST ✓ |
| Audit log | **External** — Kubernetes audit captures actions | Built in |

In a conventional "heavy IdP + application" architecture, the
application's admin UI calls the IdP's management API to create users,
assign roles, and so on. In KubeMC's architecture this is unnecessary:

- **Users** come from the upstream provider. Adding a user to a GitHub
  team gives them potential access; their actual permissions come from
  RBAC bindings.
- **Roles** are Kubernetes `ClusterRole`s, managed by the KubeMC Helm
  chart.
- **Role assignments** are `RoleBinding` objects in the cluster. The
  Console UI creates, edits, and deletes these via the Kubernetes API.
- **Audit** is handled by the Kubernetes API server's audit log,
  shipped to Loki (see `STORAGE_ARCHITECTURE.md` §3.4).

Console Backend uses the **Kubernetes API** as its primary management
surface, not the Dex API. This keeps the architecture consistent: every
management action in the UI has an equivalent `kubectl` command, and
every state change is visible in the Kubernetes audit log.

---

## 8. Single-Domain Deployment Model

KubeMC is deployed under a **single domain** with path-based routing,
not with separate subdomains per component. This is a deliberate choice
to minimize operational friction at install time.

### 8.1 Topology

```
kubemc.example.com/              → Console Frontend (SPA, Nuxt)
kubemc.example.com/api/auth/*    → Console BFF (Nitro, OIDC flow)
kubemc.example.com/api/graphql   → Console Backend (Quarkus, GraphQL + WS)
kubemc.example.com/oidc/*        → Dex (OIDC endpoints + login pages)
```

One DNS record. One TLS certificate (typically via cert-manager +
Let's Encrypt). One Ingress (or `HTTPRoute` with Gateway API). One
entry in `values.yaml`:

```yaml
kubemc:
  domain: kubemc.example.com
  tls:
    enabled: true
    issuer: letsencrypt-prod
```

### 8.2 Why single-domain

The DevOps-facing alternative is a subdomain per component
(`console.kubemc…`, `api.kubemc…`, `dex.kubemc…`). For a self-hosted
infrastructure tool, the cost of that model is noticeable:

- Three DNS records to provision (or a wildcard).
- Three TLS certs (or a wildcard — with its own DNS-01 challenge
  complexity).
- Cross-domain cookie semantics for session management.
- Three distinct URLs to register in upstream OAuth apps and document.

All of that friction happens at install time — exactly when we want
the experience to be frictionless. Single-domain collapses it to one
DNS record, one cert, one Ingress, one URL in GitHub OAuth App setup.

### 8.3 Dex under a path prefix — implementation notes

Running Dex under `/oidc` rather than at the root requires a few
specific configuration points. These are documented here because they
are easy to get subtly wrong:

**1. Dex issuer must include the path prefix.**

```yaml
# Dex config
issuer: https://kubemc.example.com/oidc
```

All URLs in Dex's `.well-known/openid-configuration` (authorization
endpoint, token endpoint, JWKS URI) will then include `/oidc` in the
path. The Console Backend's `smallrye-jwt` configuration must use the
same issuer URL for discovery.

**2. Ingress must preserve the prefix when forwarding to Dex.**

The simplest and most reliable configuration passes `/oidc/*` requests
to Dex without rewriting. Dex receives the full path and routes
internally. Example with nginx-ingress:

```yaml
rules:
- host: kubemc.example.com
  http:
    paths:
    - path: /oidc
      pathType: Prefix
      backend:
        service:
          name: dex
          port:
            number: 5556
```

If Dex does not support serving under a non-root path directly in a
given version, the fallback is to rewrite on the Ingress (strip `/oidc`
before forwarding), while keeping the issuer URL with `/oidc`. This
must be verified against the deployed Dex version during setup.

**3. Upstream OAuth App callback URLs include the prefix.**

When a cluster operator creates an OAuth App in GitHub (or any other
upstream provider), the callback URL to register is:

```
https://kubemc.example.com/oidc/callback
```

The KubeMC installation documentation surfaces this URL explicitly
because it is the single most common setup mistake.

**4. Issuer URLs with a path — verify client compatibility.**

The OIDC specification permits an issuer URL with a path component, and
modern OIDC libraries (including `smallrye-jwt` used by Console Backend)
handle it correctly. This is validated during the initial KubeMC
prototype phase. If any upstream client proves incompatible, the
fallback is to host Dex under a subdomain (`dex.kubemc.example.com`)
while keeping the rest of the stack under the main domain.

### 8.4 Dex login pages under the KubeMC domain

Dex serves its own HTML login pages (connector selection, upstream
redirect, post-callback screens) under `/oidc/auth`, `/oidc/approval`,
and so on. During login, the user briefly sees these pages between the
KubeMC UI and the upstream provider's UI.

**MVP behaviour:** Dex default templates are used as-is. They are
functional and only visible during the login moment, which happens
rarely for an admin tool.

**Future work (not MVP):**
- **Themed Dex templates.** Dex supports custom HTML templates that can
  be mounted via ConfigMap. Branding these to match the KubeMC Console
  aesthetic is a low-effort post-MVP improvement.
- **Headless mode with custom login UI.** Dex can be driven through its
  gRPC API so that the login UI is implemented entirely in the KubeMC
  Console frontend, and the user never sees Dex-rendered pages. This is
  substantially more work and is deferred until the Console is mature.

---

## 9. Bootstrap — The First Super-Admin

A classic bootstrapping problem: before any user has a `RoleBinding`,
no one can log in and do anything. KubeMC solves this in the Helm chart.

### 9.1 Bootstrap via Helm values

```yaml
auth:
  provider: dex
  dex:
    connectors:
    - type: github
      id: github
      config:
        clientID: ...
        clientSecret: ...
        orgs:
        - name: my-github-org

bootstrap:
  superAdmins:
    users:
    - "kirill"                        # GitHub username
    groups:
    - "my-github-org:kubemc-admins"   # GitHub team
```

On install, the Helm chart creates `ClusterRoleBinding`s attaching each
listed user/group to the `kubemc-super-admin` role. The first login
works; from that point on, super-admins can grant access to others
through the Console UI.

### 9.2 Bootstrap via `kubectl`

Operators who prefer to manage RBAC directly can skip the Helm
bootstrap section and create the initial binding by hand:

```bash
kubectl create clusterrolebinding kubemc-admin-kirill \
  --clusterrole=kubemc-super-admin \
  --user=kirill
```

Both paths are documented and supported. The Helm path is the default
recommendation for convenience; the `kubectl` path is the "power user"
option for operators already fluent in Kubernetes RBAC.

---

## 10. Security Posture & Operational Responsibilities

### 10.1 What KubeMC is responsible for

- Correct JWT validation against Dex's JWKS.
- Correct impersonation headers on every Kubernetes API call on behalf
  of a user.
- Secure BFF implementation (PKCE, HttpOnly cookies, SameSite=Strict,
  no refresh token leakage).
- Shipping sensible default `ClusterRole` definitions.
- Making the recommended configuration the easiest configuration.

### 10.2 What the cluster operator is responsible for

- Keeping Dex up to date. All identity providers receive security
  advisories; Dex publishes them through GitHub Security Advisories and
  the CNCF Slack channel. Operators must subscribe and apply updates.
- Choosing an appropriate upstream provider (green-zone vs red-zone per
  §3.4).
- Configuring TLS correctly (cert-manager, valid cert for the chosen
  domain).
- Keeping upstream OAuth App credentials secret (not committing them to
  Git).
- Managing `RoleBinding`s — either through the Console UI or via GitOps.

### 10.3 What is explicitly out of scope for KubeMC

- Preventing the operator from configuring a low-security upstream
  provider. Self-hosted infrastructure implies operator sovereignty.
  KubeMC surfaces warnings and documentation; it does not enforce.
- Managing users in upstream providers. We do not add/remove people
  from GitHub orgs or LDAP groups.
- Password policy, MFA enforcement, session management for human users
  — these are the upstream provider's responsibility.
- Defending against a compromised Kubernetes cluster. If the cluster is
  compromised, KubeMC's auth layer is not the meaningful defence.

### 10.4 Security considerations around non-recommended providers

The KubeMC Helm chart exposes green-zone providers as first-class
options. To configure a generic OIDC connector (which could point at an
arbitrary provider, including a red-zone one), the operator must
explicitly set:

```yaml
auth:
  providers:
    oidc:
      enabled: true
      issuer: https://some-provider.example/
      acknowledgeRisk: true
```

Without `acknowledgeRisk: true`, the operator reconciler logs a warning
and the Console UI displays a banner indicating a non-standard auth
provider is in use. This is "friction, not prevention" — the operator
remains in control, but the default path leads to the secure choice.

---

## 11. Comparison With Alternatives Considered

### 11.1 Keycloak

Feature-rich, battle-tested, Red Hat backed. Rejected for KubeMC
because:

- Resource footprint (~500 MB–1 GB RAM plus required PostgreSQL) is
  disproportionate to KubeMC's single-node-capable design principle.
- Built-in user store duplicates upstream providers' user stores for
  no benefit in our federation-first model.
- Management API surface is large; most of it is unused because KubeMC
  does authorization in Kubernetes RBAC, not Keycloak.

Keycloak remains a valid choice for operators who already run it. The
generic OIDC connector in Dex can point at a Keycloak instance —
effectively making Dex a thin bridge between Keycloak and KubeMC. But
we do not recommend deploying Keycloak specifically for KubeMC.

### 11.2 Zitadel

Modern, Go-based, good API surface. Rejected as the default for KubeMC
because:

- It has a local user store and identity-linking features we don't
  need given the federation-first model.
- It requires a database (PostgreSQL or CockroachDB), adding an
  operational component.
- Its role/permission features overlap with Kubernetes RBAC, creating
  two places where authorization could live.

Zitadel is an excellent choice for applications that need a first-party
identity store with optional federation ("KubeMC ID" semantics). KubeMC
does not need that model — identity is federated, authorization is
Kubernetes-native. Zitadel is documented as a supported generic OIDC
source for operators who prefer it.

### 11.3 Building authentication ourselves

Rejected without serious consideration. The list of primitives that
would need correct implementation — password hashing with appropriate
parameters, OAuth2 flows with PKCE, JWT signing and key rotation,
refresh token rotation with reuse detection, MFA (TOTP and passkeys),
account recovery flows resistant to enumeration attacks, session
fixation defences, CSRF protection, rate limiting on login, lockout
policies without DoS attack vectors, credential-leak monitoring, audit
logging for security events — is a full product in itself, not a
feature.

Identity and authentication are high-stakes, well-understood problems
with published attack patterns. The correct move for a project of
KubeMC's scope is to consume a mature, open-source implementation.

---

## 12. References

Standards and specifications:

- **OpenID Connect Core 1.0** — https://openid.net/specs/openid-connect-core-1_0.html
- **OAuth 2.0** — RFC 6749
- **OAuth 2.0 for Browser-Based Apps (BCP)** — https://datatracker.ietf.org/doc/draft-ietf-oauth-browser-based-apps
- **PKCE** — RFC 7636

Components:

- **Dex** — https://dexidp.io
- **Dex Security Advisories** — https://github.com/dexidp/dex/security/advisories
- **Kubernetes RBAC** — https://kubernetes.io/docs/reference/access-authn-authz/rbac/
- **Kubernetes Impersonation** — https://kubernetes.io/docs/reference/access-authn-authz/authentication/#user-impersonation
- **SubjectAccessReview** — https://kubernetes.io/docs/reference/generated/kubernetes-api/v1.32/#subjectaccessreview-v1-authorization-k8s-io
- **SmallRye JWT (Quarkus)** — https://quarkus.io/guides/security-jwt

Companion documents:

- **`OPERATOR_ARCHITECTURE.md`** — operator bounded contexts and CRDs.
  The `ClusterRole`s listed in §4.2 operate on the CRDs defined there.
- **`STORAGE_ARCHITECTURE.md`** — storage stack including Loki, which
  receives Kubernetes audit logs referenced in §7.
- **`CONSOLE_FRONTEND_ARCHITECTURE.md`** — frontend architecture.
  The BFF (§9 there) implements the OIDC flow described in §6.2 here.
  The session store (§14.3 there) holds the access token received
  through that flow.

---

## 13. MVP Scope

The minimum viable auth implementation for KubeMC:

1. **Dex deployed under `<domain>/oidc`** with a single upstream
   connector (GitHub, as the most common case).
2. **GitHub OAuth App setup documented** — one page, one callback URL.
3. **Helm bootstrap** — `bootstrap.superAdmins` in values.yaml creates
   initial `ClusterRoleBinding`s.
4. **`kubemc-super-admin` and `kubemc-viewer` ClusterRoles** — minimum
   viable role set. Additional roles (server-admin, plugin-manager,
   backup-operator) added incrementally.
5. **Console Backend JWT validation + impersonation middleware** —
   every Kubernetes API call goes through impersonation.
6. **`/api/me/permissions` endpoint** — batch `SubjectAccessReview` for
   UI affordance.
7. **Console UI "Team" page** — list, create, delete `RoleBinding`s for
   users and groups in selected namespaces.

Deferred to post-MVP:

- Additional upstream connectors (GitLab, Google, LDAP) — trivial to
  add once GitHub path is proven.
- Themed Dex login pages.
- Machine/service account flows for CI/CD integration.
- Trust-level tiers (see §3.4) — restricting high-privilege roles to
  users authenticated through high-trust providers.
- Headless Dex with custom login UI in Nuxt.

The MVP implements the same architecture as the full system. Everything
deferred is an additive feature, not a structural change.