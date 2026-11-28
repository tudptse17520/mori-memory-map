# Mori Android instructions

## Workflow
- Find the current repository root with `git rev-parse --show-toplevel`. The official repository is `tudptse17520/mori-memory-map`. Use the module list in `settings.gradle.kts` for the current checkout.
- Codex, Claude Code, Gemini CLI and Google Antigravity follow these same instructions. Read [the shared task rules](docs/engineering/AGENT_RULES.md) before member work. Older orchestration tools are retired.
- Older workflow documents (`docs/agent-handoff-protocol.md`, ownership/approval text in task packs, `MORI-POST-IMPLEMENTATION-REPORT.md`, `evidence/`) are history. The owner's current workflow decisions take priority. Their technical contracts and design decisions still apply.
- Do the work inside the assigned scope without asking again about each file or command the task already allows.
- Old Orchestrator-era checkpoints (Sol/Astra verdicts, READY states, per-task backups, Dashboard approval) are not preconditions for new work. A task may still ask for a specific review.
- Ask first before: expanding scope, deleting anything not authorized, changing the approved design, making a major architecture change, or any remote operation (push, remote, publish).
- Dependencies: if the task names a dependency the owner approved, add it within that scope without asking again. Present for the owner's decision any dependency that arises outside the task's scope, or that significantly changes the toolchain, architecture, cost or external services.

## Design
- The Figma design approved by the project owner is the visual source of truth. Preserve the Conditional Design Freeze, approved responsive fixes, motion and navigation. The foundation placeholder is not final UI.
- Follow the contracts in `docs/` (architecture, design-implementation, figma-to-compose-mapping, navigation, state-management, testing-strategy). Report a conflict instead of silently choosing.

## Code
- Features use ViewModel, immutable UI state, StateFlow and unidirectional events. Composables render; data operations live behind repositories.
- Preserve typed caller, audience and capture context across navigation, cancellation and restoration. Never use prototype fixtures as production logic.
- Never hardcode secrets, invent backend endpoints, or show production success before real acknowledgement.
- Keep dependency versions pinned. Use AGP built-in Kotlin; do not apply `org.jetbrains.kotlin.android`.

## Git and secrets
- Work on a branch for the task, not on `main`. Commit locally only when the task asks for it. Never push, add a remote, publish, or change Git identity or global configuration without approval.
- No `reset --hard`, `clean`, `stash` or forced deletion without approval.
- Never stage or print secrets, `local.properties`, `.claude/settings.local.json`, `evidence/`, build outputs or IDE data.

## Verification
- Run the checks that fit the change. For code, resource, manifest or Gradle changes: `.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug`, reporting the exit code and results. For Markdown or other documentation-only changes: no Gradle run; check the diff, whitespace and links instead.
- State exactly which level was done. A passing build/test is not a structural-review, visual or interaction pass, and no level implies another. Anything not run is NOT VERIFIED.
  - **Build/test**: Gradle result.
  - **Self-review**: the author's own review. It is not independent review.
  - **Independent review**: only when a separate reviewer's findings exist and are verified.
  - **Runtime**: the app ran on a named device or emulator and API level.
  - **Visual**: rendered output compared with Figma.
  - **Interaction**: touch, accessibility and lifecycle checked on a device.

## Reporting
- Put every report in `docs/MORI_REPORT.md` only. Read it first and update it in place. Do not create per-phase, per-date or per-run reports, and never record secrets.
- In chat, give a short summary and point to `docs/MORI_REPORT.md`.
