# Security Policy

## Reporting a vulnerability

**Do not open a public GitHub issue for security vulnerabilities.** Public disclosure before a fix is available puts every KubeMC Operator user at risk.

Instead, email a detailed report to **&lt;security@kubemc.io&gt;**. Include:

1. A description of the issue, including the affected component (operator, console/backend, console/frontend, catalog-backend, server-core, proxy-core).
2. Steps to reproduce, ideally with a minimal manifest or configuration.
3. The version (commit SHA, release tag, or container image digest) you tested against.
4. The impact you observed or believe is possible — credentials disclosure, RCE, container escape, privilege escalation, data loss, etc.
5. Any suggested mitigation.

If you prefer encrypted communication, request a PGP key at the same address and one will be sent back.

## Response

We aim to acknowledge your report within one week and provide an initial assessment within two weeks. Coordinated disclosure timelines — including the embargo window and the release date of any fix — are arranged on a per-report basis. Reporters are credited by name (or pseudonym) in the published advisory unless they prefer to remain anonymous.

These are aspirations, not contractual commitments: KubeMC Operator is a small project and response times may vary. If your report goes unanswered for longer than you think reasonable, please send a polite follow-up to the same address (&lt;security@kubemc.io&gt;).

## Scope

In scope:

- The KubeMC Operator operator and its CRDs (`kubemc.io`, `config.kubemc.io`).
- The KubeMC Operator Console backend and frontend.
- The catalog-backend service.
- Official container images published under the KubeMC Operator project.
- Any configuration that KubeMC Operator generates or manages on behalf of the cluster operator.

Out of scope:

- Bugs in Minecraft server implementations (Paper, Velocity, Fabric, etc.) that KubeMC Operator merely deploys — report those upstream.
- Bugs in third-party Kubernetes operators KubeMC Operator integrates with (CloudNativePG, Longhorn, Zot, Garage, Loki, etc.) — report those upstream.
- Denial-of-service caused by user misconfiguration (for example, scheduling more Minecraft servers than the cluster can host).
- Social-engineering attacks against project maintainers or contributors.
- Missing rate-limits or hardening on demo / development deployments run by individual users.

## Safe harbor

Good-faith security research on the in-scope components above, conducted in a way that avoids privacy violations, destruction of data, and disruption of other users' services, will not result in legal action from the project. Testing against infrastructure you do not own or operate yourself is **not** authorized.
