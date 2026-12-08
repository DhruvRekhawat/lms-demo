#!/usr/bin/env bash
# Fails if a name the brief forbids appears in code, content or UI.
# The pattern is split so this script does not match itself. CLAUDE.md (the brief) is exempt.
# Add the end client's and the department's names to PATTERNS locally if you know them.
set -euo pipefail
cd "$(dirname "$0")/.."

PATTERNS=("Gr""ey[[:space:]_-]*Platforms")

found=0
for p in "${PATTERNS[@]}"; do
  if git ls-files --cached --others --exclude-standard -z \
      | grep -zv '^CLAUDE.md$' \
      | xargs -0 grep -IinE "$p" 2>/dev/null; then
    found=1
  fi
done
if [ "$found" -ne 0 ]; then
  echo "Forbidden name found (see above). Use \"Practice Pal\"."
  exit 1
fi
echo "names ok"
