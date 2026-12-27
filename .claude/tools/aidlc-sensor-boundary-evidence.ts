// aidlc-sensor-boundary-evidence.ts: advisory check that a unit's
// logical-components.md states its component boundaries and the check that
// guards them (booster-design plugin). Self-contained: a plugin tool ships in
// its own delta and must not import a sibling core tool.
import { existsSync, readFileSync } from "node:fs";

interface Result {
  pass: boolean;
  findings_count: number;
  missing: string[];
}

export function evaluate(markdown: string): Result {
  const lines = markdown.split(/\r?\n/);
  const start = lines.findIndex((l) => /^##\s+Component Boundaries\s*$/i.test(l));
  const missing: string[] = [];
  if (start < 0) {
    missing.push("## Component Boundaries heading");
  } else {
    let end = lines.findIndex((l, i) => i > start && /^##\s/.test(l));
    if (end < 0) end = lines.length;
    const body = lines.slice(start + 1, end).join("\n");
    if (body.trim().length === 0) missing.push("a body under Component Boundaries");
    else if (!/\b(test|check|lint|rule|deviation)\b/i.test(body)) {
      missing.push("the automated check that guards the boundaries, or a stated deviation");
    }
  }
  return { pass: missing.length === 0, findings_count: missing.length, missing };
}

export function main(argv: string[]): void {
  const i = argv.indexOf("--output-path");
  const outputPath = i >= 0 ? argv[i + 1] : undefined;
  if (!outputPath) {
    process.stderr.write("aidlc-sensor-boundary-evidence: --output-path is required\n");
    process.exit(1);
  }
  const owned = outputPath.endsWith("logical-components.md") && existsSync(outputPath);
  const result: Result = owned
    ? evaluate(readFileSync(outputPath, "utf-8"))
    : { pass: true, findings_count: 0, missing: [] };
  process.stdout.write(`${JSON.stringify(result)}\n`);
}

if (import.meta.main) main(process.argv.slice(2));
