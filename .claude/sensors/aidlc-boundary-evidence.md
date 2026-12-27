---
id: boundary-evidence
kind: deterministic
command: bun .claude/tools/aidlc-sensor-boundary-evidence.ts
default_severity: advisory
fire_on: gate
description: Reports a unit's logical-components.md that has no Component Boundaries section naming the check that guards them (booster-design plugin, advisory)
category: document-shape
matches: "**/{aidlc-docs,intents}/**"
input_schema:
  output_path: string
  stage_slug: string
output_schema:
  pass: boolean
  findings_count: integer
  missing: string[]
timeout_seconds: 5
---

# boundary-evidence sensor (booster-design)

ADVISORY. For `logical-components.md` only, passes when the file has a
`## Component Boundaries` heading with a body, and that body names an automated
check (the word `test`, `check`, `lint` or `rule`) or states a deviation
(`deviation`). Any other file passes through. It reads the document and nothing
else, so it never runs the project's own code.
