#!/usr/bin/env python3
"""Guard migrated card reads and shared publication SQL against new screen-specific paths."""
from pathlib import Path
import re
import sys

root = Path(__file__).resolve().parents[1]
source = root / "app/src/main/java/nl/streamcore"
# The DAO bridge and engine are the only production callers of migrated card queries.
allowed = {"CatalogWindowPagingSource.kt", "CardEngine.kt"}
pattern = re.compile(r"\b(?:readRailCard|readRailProjection|PhysicalPages|CatalogWindowPagingSource|readPhysicalWindow)\s*\(|\.(?:railProjection|railCard|railRows|libraryPage|groupedLibraryPage|groupedDayPage|observeGroupedDayCounts|guidePage|guidePageManual|guideHitTimes|candidatesByTitle)\s*\(")
violations = [
    f"{p.relative_to(root)}:{i}"
    for p in source.rglob("*.kt")
    if p.name not in allowed
    for i, line in enumerate(p.read_text().splitlines(), 1)
    if pattern.search(line) or (p.name in {"CinematicBillboard.kt", "SwipeScreen.kt"} and (".shownRow(" in line or ".playableRow(" in line)) or (p.name in {"CollectionEngine.kt", "FilmSeries.kt", "PeopleUi.kt"} and ".playableRow(" in line) or (p.name == "MyLibraryScreen.kt" and ".confirmedLogicalId(" in line) or (p.name == "CatalogTimelineScreen.kt" and re.search(r"\bdao\.(?:page|groupedDayPage|observeDayCounts|observeGroupedDayCounts|playableRow)\s*\(", line))
]
# The two migrated DAO projections must reference the identity owner's fragments.
# The separate provisional and confirmed policies are deliberate; do not make a
# presentation guess count as saved-state or historical evidence.
sql_owners = {"CatalogDb.kt", "CatalogTimeline.kt"}
duplicated = (
    "p.kind=m.kind AND p.identityTitle=m.identityTitle AND p.evidence=m.evidence",
    "m.confidence IN ('CONFIRMED','USER_CONFIRMED','POSTER_CONFIRMED')",
    "m.logicalId LIKE 'canonical:%'",
    "p.catalogStamp=(",
)
for p in source.rglob("*.kt"):
    if p.name not in sql_owners:
        continue
    for i, line in enumerate(p.read_text().splitlines(), 1):
        if any(fragment in line for fragment in duplicated):
            violations.append(f"{p.relative_to(root)}:{i} (reuse publication SQL from ProgressiveIdentityDb.kt)")
if violations:
    print("Published-card reads must go through CardEngine:\n" + "\n".join(violations), file=sys.stderr)
    sys.exit(1)
print("Published-card read boundary passed")
