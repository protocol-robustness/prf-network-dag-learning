# Rename checklist: `prf-network-dag-learning` to `prf-examinable-examples`

Status: **checklist only. Nothing has been renamed.** The local directory, the
Git remote, the dependency coordinates and the README title keep their current
names until the separate, approved rename day. Clone instructions keep working
at every step before that day.

Current remote: `https://github.com/protocol-robustness/prf-network-dag-learning.git`
Target remote: `https://github.com/protocol-robustness/prf-examinable-examples.git`

## 1. Inventory found (read-only search, 2026-12-29)

Searched `/home/user/Code` for the current name. Caches (`.gitlibs`, `.cache*`,
`.ws-checkouts`) are copies, not consumers, and are excluded below.

### Consumers that depend on the name or path

| Location | What refers to this repository | Action on rename |
|---|---|---|
| `infra/manifests/components.yml` (component `prf-network-dag-learning`, around line 277) | `repo:` URL, `revision:` pin, `git_tree_sha1`, `local_path`; listed in two release sets (around lines 442 and 456) and in a deployment path (around line 572) | Update `repo:`. Re-pin the revision deliberately. It currently pins `d58e5d7…`, which differs from `main` at `b983025`. |
| `infra/ansible/site.yml` (around line 450) | Sets `PRF_NETWORK_DAG_ROOT=/opt/prf/releases/…/components/prf-network-dag-learning` for the notebook service | Keep the env variable name for one release. Update the component path only with the manifest change. |
| `prf-workspace/workspace.edn` (around lines 60–70) | `:name`, `:url`, `:path "repos/clojure/prf-network-dag-learning"`, `:commands` | Update `:url` and `:name`. Move `:path` only in the same change as the local clone move. |
| `prf-workspace/generated/STATE.edn` (around line 90) | Generated local path and name | Regenerate. Do not hand-edit. |
| `tmp/prf-workspace-live-cases/workspace.edn` | Copy of the workspace entry | Treat as scratch. Update or delete with the workspace copy. |
| `prf-notebooks/notebooks/network_checkpoint_head_observation.clj` (lines 40–48) | Comments that tell readers to export `PRF_NETWORK_DAG_ROOT` and run from the checkout | Update the prose. Keep the env variable name. |
| `prf-notebooks/README.md` and `prf-notebooks/docs/notebooks/research-network-dag-learning-path.md` (line 32) | Links to this repo's walkthrough branch and the `prf-network-dag-learning` demo | Update the link text and URL. GitHub redirects blob links, but update them anyway. |
| `infra/docs/server-health-checklist.md` (line 64) | Loop over repository names that includes `prf-network-dag-learning` | Rename in the loop. |
| `infra/task.md` (line 387) | Table entry | Rename. |
| `prf-docs/` inventory and repository map (`catalog/sources.json`, `inventory/*.md`, `editorial/REPOSITORY_MAP.md`) | Catalogue entries | Rename in the catalogue. |
| `docs/specs/PRF_EXAMINABLE_EXAMPLES_V1.md` (4 URLs), `docs/specs/ESAP-1.0.0.md` (3), `docs/specs/PRF_NETWORK_DAG_LEARNING_V2.md` (3) | Pinned GitHub tree and blob URLs in this repository | Update to the new name. Keep the pinned revisions. These are evidence pins, not current links. |
| `README.md` | Title and the new lead section. There is no clone line and no badge. | Update the title and the example clone command, in the same commit as the remote move. |
| Sibling clone `prf-network-dag-learning-ow01-native` | Same origin URL | **Do not touch** unless the owner asks. It is another working copy. |

### Dependency pins

- This repository pins the PRF framework by SHA
  (`protocol-robustness/framework` at `aa46e0297779a37526bb2be69753677cc94ba9c7`
  in `deps.edn`). The rename does not change that pin.
- No sibling `deps.edn`, `project.clj`, `pom.xml` or `package.json` was found
  that declares a git dependency on this repository. The consumers above refer by
  path and manifest, not by coordinate.
- If a consumer adds a gitlib dependency later, it must pin a SHA, never `main`.

### CI and badges

- This repository has **no `.github/` directory**. Nothing in the repository
  runs on push.
- No sibling workflow in the search referenced this repository.
- The README has **no badges**. Check the GitHub repository's own badges, if
  any, in its settings page.

## 2. Before the rename day (no remote changes)

- [ ] Record the branch protection rules on `main` (required reviews, required
      status checks, force-push and deletion rules). Save a screenshot or export.
- [ ] List GitHub-side items that carry the name: releases, Pages, webhooks,
      deploy keys, secrets scoped to the repository, environments, topics,
      issue templates and any external integration.
- [ ] Record the exact clone commands that work today:
      `git clone https://github.com/protocol-robustness/prf-network-dag-learning.git`
      and `clojure -M:test` from that checkout. Use them as the smoke baseline.
- [ ] Decide whether the local directory and the workspace path move in the same
      change as the remote. Recommended: no. Move the remote first, then the path.
- [ ] Open one change that updates every consumer in section 1 except the remote
      itself. Keep the old names resolvable (for example by leaving the
      `PRF_NETWORK_DAG_ROOT` variable and the manifest component key unchanged)
      until the rename.
- [ ] Re-pin `components.yml` to a reviewed revision that contains this lead
      section and the view tests. Do not pin a branch.

## 3. Rename day (GitHub)

- [ ] Rename the repository in GitHub settings to `prf-examinable-examples`.
- [ ] Confirm the old URLs redirect:
      `git ls-remote https://github.com/protocol-robustness/prf-network-dag-learning.git`
      returns the same refs as the new URL.
- [ ] Confirm web blob links in `prf-notebooks` and the specs still resolve through
      the redirect.
- [ ] Confirm the branch protection rules on `main` are unchanged. Re-apply any
      that were lost.
- [ ] Do not create a new repository under the old name. That would break the
      redirect and cannot be undone cleanly.

## 4. After the rename (local and consumers)

- [ ] `git remote set-url origin https://github.com/protocol-robustness/prf-examinable-examples.git`
      in each clone that should follow the rename. Do not change the sibling
      `ow01-native` clone without its owner.
- [ ] Update the README title and clone command, and the spec pin links in section 1.
- [ ] Update `workspace.edn` `:url`, then regenerate `STATE.edn`.
- [ ] Update `components.yml` `repo:` and the release-set entries. Re-verify the
      component's `git_tree_sha1` against the pinned revision.
- [ ] Update the checkpoint notebook prose and the prf-notebooks links.

## 5. Consumer smoke tests (run from a clean checkout of the new URL)

- [ ] `git clone` the new URL into an empty directory. Confirm the revision and
      that the tree is clean.
- [ ] `clojure -M:test` passes (full suite, about 4 minutes).
- [ ] Focused OW tests pass:
      `clojure -M -e '(require (quote prf.network.dag.v2.over-withdrawal-test)) (let [r (clojure.test/run-tests (quote prf.network.dag.v2.over-withdrawal-test))] (System/exit (if (clojure.test/successful? r) 0 1)))'`
- [ ] `b/run!` writes a bundle to a new directory. `b/verify` in a fresh process
      returns `:valid? true` with the root printed by `run!`.
- [ ] A bundle saved before the rename still verifies against its recorded root.
      The bundle does not record the repository name, so this must not change.
- [ ] The notebook loads headless for valid, missing, tampered and wrong-root
      states. The valid state renders "Verified saved bundle".
- [ ] `prf-notebooks`' checkpoint notebook runs with `PRF_NETWORK_DAG_ROOT` set to
      the new checkout.

## 6. Keep clone instructions working until the rename

- Until section 3 is done, the old clone URL is the only one that is correct for
  this checkout. The README keeps the current clone and run commands.
- The new lead section uses only relative paths and `clojure -M` aliases, so it
  does not depend on the repository name.
- The local directory name is not part of any clone instruction.

## 7. Rollback

- [ ] Renaming the repository back in GitHub restores the old name. The redirect
      works in both directions as long as no new repository took the old name.
- [ ] Revert the consumer change in section 2 as one commit. Restore the
      `components.yml` revision and `workspace.edn` `:url` to their previous values.
- [ ] Run `git remote set-url origin` back to the old URL in every clone that
      moved, and re-run the smoke test in section 5 against the old URL.
- [ ] Re-open any protection rule that was re-applied in the wrong place.
