---
name: booster-flow-lean
plugin: booster-flow
depth: Standard
keywords:
  - booster flow lean
  - lean mvp
description: The mvp stages with a lighter ceremony; plan approval stays on
skeleton: on
guard_policy: off
runner: true
sensors: on
learnings: off
summary_confirmation: off
plan_approval: on
collaborators: off
---

# booster-flow-lean scope

The same stages as `mvp`, with the ceremony inside them trimmed: no separate
summary confirmation before each output, and no learnings read/write ritual.
Sensors stay on, and the person still approves every code plan before Code
Generation builds it. Guard Policy is `off`, as in `mvp`, so the only difference
from `mvp` is the ceremony. Operation is skipped, as in `mvp`.

## Why these stages, why skip those

Membership is copied from `mvp`, so the comparison between the two is a
comparison of ceremony alone. Promote to `feature` when the MVP graduates.

## Membership

Keyword triggers: `booster flow lean`, `lean mvp`. The stages that declare `mvp`
also declare this scope through this plugin's contributions.
