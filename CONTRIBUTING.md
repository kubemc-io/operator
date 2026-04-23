# Contributing to KubeMC Operator

Thanks for your interest in KubeMC Operator. This document explains how to propose changes and how your contributions are licensed.

## Before you open a pull request

- For anything beyond a small fix, please open an issue first so we can agree on the approach.
- Each module has its own dev tooling. Follow the module's own `README.md` and `Makefile`. In particular, the operator uses Maven with a pre-commit hook that must be installed once after cloning:

  ```sh
  cd operator && ./mvnw initialize
  ```

- Commit messages follow the [Conventional Commits](https://www.conventionalcommits.org/) specification. Enforcement is rolled out per-module (the `website` module currently runs `commitlint`); follow the convention everywhere, including modules that don't yet gate on it.

## Sign your commits (DCO)

KubeMC Operator uses the [Developer Certificate of Origin (DCO) 1.1](https://developercertificate.org/). Every commit MUST carry a `Signed-off-by` trailer. Adding it is a one-time git flag:

```sh
git commit -s -m "feat(operator): add ServerNetwork reconciler"
```

which appends a line like:

```
Signed-off-by: Your Name <your.email@example.com>
```

By adding that line, you are making the following certification:

> ### Developer Certificate of Origin 1.1
>
> By making a contribution to this project, I certify that:
>
> (a) The contribution was created in whole or in part by me and I have the right to submit it under the open source license indicated in the file; or
>
> (b) The contribution is based upon previous work that, to the best of my knowledge, is covered under an appropriate open source license and I have the right under that license to submit that work with modifications, whether created in whole or in part by me, under the same open source license (unless I am permitted to submit under a different license), as indicated in the file; or
>
> (c) The contribution was provided directly to me by some other person who certified (a), (b) or (c) and I have not modified it.
>
> (d) I understand and agree that this project and the contribution are public and that a record of the contribution (including all personal information I submit with it, including my sign-off) is maintained indefinitely and may be redistributed consistent with this project or the open source license(s) involved.

Pull requests without a `Signed-off-by` trailer on every commit will be asked to rebase with `git rebase --signoff`.

The `git commit -s` flag uses your configured `user.name` and `user.email`. If you need to set them:

```sh
git config --global user.name  "Your Name"
git config --global user.email "your.email@example.com"
```

To avoid forgetting `-s` on future commits, you can make sign-off the default in this repository:

```sh
git config format.signOff true
```

After that, plain `git commit` appends the trailer automatically.

## Licensing of contributions (inbound == outbound)

KubeMC Operator is licensed under the [Business Source License 1.1](./LICENSE), with a Change License of GNU Affero General Public License version 3.0 or later.

By submitting a contribution to KubeMC Operator you agree that:

1. Your contribution is licensed to the Licensor (Mykola Kharchenko &lt;mykola.kharchenko@kubemc.io&gt;) and to all recipients of the Licensed Work under the same terms as the project, namely the Business Source License 1.1 as stated in [`LICENSE`](./LICENSE), and after the Change Date under the Change License stated therein.
2. You have the right to grant that license (as certified by your DCO sign-off above).
3. You are not entitled to any compensation for your contribution.
4. You grant the Licensor a non-exclusive, irrevocable, worldwide right to relicense your contribution under any license approved by the Open Source Initiative or the Free Software Foundation, or under a separate commercial license. This grant ensures the project can evolve — for example, transitioning to a pure open-source license earlier than the Change Date, or offering commercial terms to users whose use case falls outside the Additional Use Grant — without needing to re-contact every past contributor. It does **not** permit the Licensor to impose new restrictions on your original contribution: the rights already granted under (1) remain in force regardless of any future relicensing.

If your employer has rights to intellectual property you create, you are responsible for ensuring you have permission to contribute on the terms above before opening a pull request.

## License headers on new files

New source files SHOULD carry an SPDX identifier in the first comment of the file. This is not required, but it helps license scanners and keeps the origin of each file unambiguous:

```java
// SPDX-License-Identifier: BUSL-1.1
```

```typescript
// SPDX-License-Identifier: BUSL-1.1
```

```yaml
# SPDX-License-Identifier: BUSL-1.1
```

Do not add full license headers to individual files; the top-level `LICENSE` covers the whole repository.

## Reporting security issues

Do not report security vulnerabilities via public issues. Email &lt;security@kubemc.io&gt; instead. See [`SECURITY.md`](./SECURITY.md) for the full disclosure policy, response handling, and scope.

## Licensing inquiries

For commercial licensing, alternative licensing arrangements, or any question about the terms under which you may use KubeMC Operator beyond what the [`LICENSE`](./LICENSE) permits, email &lt;licensing@kubemc.io&gt;. This is a role alias that routes to the Licensor (Mykola Kharchenko &lt;mykola.kharchenko@kubemc.io&gt;) or whoever they have designated to handle commercial terms.

## Code of conduct

A formal code of conduct will be added before the project accepts external contributions at scale. Until then: be kind, be specific, and assume good faith.
