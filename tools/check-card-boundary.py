#!/usr/bin/env python3
"""The first CardEngine boundary: lightweight published-card reads have a single owner."""
from pathlib import Path
import re
import sys

root = Path(__file__).resolve().parents[1]
source = root / "app/src/main/java/nl/streamcore"
# The low-level implementation may define/read the two operations; the engine is their sole caller.
allowed = {"CatalogWindowPagingSource.kt", "CardEngine.kt"}
pattern = re.compile(r"\b(?:readRailCard|readRailProjection)\s*\(|\b(?:dao|catalog\(\))\.(?:libraryPage|groupedLibraryPage)\s*\(")
violations = [
    f"{p.relative_to(root)}:{i}"
    for p in source.rglob("*.kt")
    if p.name not in allowed
    for i, line in enumerate(p.read_text().splitlines(), 1)
    if pattern.search(line) or (p.name == "MyLibraryScreen.kt" and ".confirmedLogicalId(" in line) or (p.name == "CatalogTimelineScreen.kt" and re.search(r"\bdao\.(?:page|groupedDayPage|observeDayCounts|observeGroupedDayCounts|playableRow)\s*\(", line))
]
if violations:
    print("Published-card reads must go through CardEngine:\n" + "\n".join(violations), file=sys.stderr)
    sys.exit(1)
print("Published-card read boundary passed")
