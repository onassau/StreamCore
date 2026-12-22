# Priority arbitration · v0.6.7 code 82

![Priority execution](diagrams/priority-execution.svg)

Code 80 introduced a ten-second metadata mutex timeout; it did not constrain the lock owner. In background metadata cleanup a cancelled dispatcher return could skip lock release and terminal completion. Code 82 always releases the mutex and records the terminal outcome even when cleanup throws. Lock admission itself no longer causes per-title timeout suppression. The existing IPC request deadlines and cancellation remain unchanged.

P0 (details), P1 (visible), P2 (ahead), P3 (category), P4 (rest) use strict priority admission across enabled queues. Active lower-priority cooperative coroutine children are cancelled when higher work appears, with a 50 ms scheduler check; cancellation and resource cleanup may take longer. WorkManager and the foreground identity runner retain pending identity rows, and viewport work retries after priority preemption. Explicit title decisions and guarded cache writes remain protected. Local matching may coexist with metadata at the same priority; no extra parallel Companion calls are added. P3/4 require minimized state and at least 600 seconds free of observed enabled P0–P2 demand. Existing battery/network/consent gates still apply. The priority clock is conservative on process recreation. Android can delay background dispatch.

Resources: independent persistent execution pause per level, Play resumes; Stop cancels the active cooperative attempt and keeps that level paused. Queue records are not deleted. Display filters/opacity are separate; provider sync is independent. A human-review wait releases the metadata gate. Manual lookup uses the same gate.

## Acceptance
- P4 IPC in progress, P1 becomes runnable: P4 yields/cancels, P1 proceeds without a contention timeout or stale active trace.
- P0 interrupts P1/P2; P1 must precede P2, and P3 must precede P4 among enabled pending work.
- Foreground P3/P4 cannot start, including after ten minutes; minimized P3/P4 cannot start before ten minutes with no high demand.
- Pause/Stop each level during a request, confirm terminal completion and released mutex; Play resumes pending work; restart preserves settings.
- Verify opening detail, scroll, poster rules, explicit matches, background opt-ins and import/playback independently.

Exact Android CI and physical owner UAT pending.
