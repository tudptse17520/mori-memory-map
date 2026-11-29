# Native testing and acceptance strategy

2026-10-13 · Future test plan, not executed Android feature tests. Reuse the existing69-scenario Figma ledger (64 PASS,0 FAIL,five limitations) and existing build/unit evidence. Do not rerun complete Figma QA to establish Android readiness.

Current Android foundation tests/build passed previously. Host visible launch is user-reported in STEP 03; no new agent runtime/logcat proof was collected. Every feature test below starts **NOT IMPLEMENTED / NOT RUN**, regardless of Figma fixture status.

## Test layers

| Layer | Required focused coverage / evidence |
|---|---|
| Pure Kotlin unit | State reducers, audience validation, mode/ratio/zoom retention, overlay mutual exclusion, operation deduplication, LocalDate/leap validation, committed versus draft edits, streak qualification/day policy after approval. Fake clock and repositories; test outcomes rather than UI implementation details. |
| ViewModel/repository contract | Loading/success/failure/cancel/late callback; repeated save/send/retry; permission recovery; durable draft and pending-operation reconciliation; access revocation and logout. Inject explicit local/remote acknowledgement distinctions. |
| Navigation Compose instrumentation | Actual typed graphs, tab restoration, authenticated entry, exact caller/result delivery, Calendar internal Back, Search/Chat return, memory/gallery/viewer stack and Capture graph origin. No assertions based only on route ID existence. |
| Compose component/UI | Selected/disabled semantics, hit regions/focus, menu/Zoom exclusion, sheet/playback geometry, privacy labels, Vietnamese typography, loading/error controls and draft Cancel. |
| Device/integration | CameraX actual outputs/capabilities, Media3 duration/seek/permissions, OS picker/clipboard/export/share, storage/network failures, app restoration, notifications/widgets. Real platform success/failure signals recorded. |
| Performance/motion/accessibility | Representative low/mid/high capability devices; insets/density/font-scale/TalkBack, rapid taps, interrupted gestures and system motion scale zero. Collect actual frame/timing evidence only once feature code exists. |

Do not create tests that simply mirror constants. Run scoped unit and build checks after authorized implementation; broaden when new failures/dependencies justify it. Test artifacts must label device/API, commit or source state, scenario, expected/actual, evidence and PASS/FAIL/BLOCKED. A mocked service test is not a real backend or OS acceptance result.

## Camera/media matrix

Use source anchors `18:477` Main Photo, `18:506` Memory Photo, `156:417` Shared Photo, `169:4554` Close Photo; Video `404:1967`, `404:2189`, `404:2391`, `404:2601`; Preview `18:535`, `419:3986` and landscape `441:2327`. Cross-feature contracts: [state](state-management-contract.md), [navigation](navigation-contract.md).

| Dimension | Coverage |
|---|---|
| Origin / privacy | Main, Memory Mode, existing shared memory and close-friend caller; Private/shared/eligible-recipient context. Repeat permission/error/Back paths for each, not only a direct preview fixture entry. |
| Mode / framing | Photo3:4 default,9:16,4:5,1:1; Video9:16 default,16:9. Mode switches retain per-mode ratio and audience. Verify real output dimensions and preview framing, including orientation changes. |
| Zoom | Supported0.5/1/3 presets and intermediate1.2/1.5/2; actual device range fallback. Gesture→collapse/expand→menu preserves value. Unsupported lens is not displayed as applied. |
| Overlay | Menu→Zoom; Zoom→Menu; either→record; recording→Zoom→return. Ratio/menu unavailable during recording; no active hidden controls. |
| Capture / playback | Start→recording→Stop→finalize→Preview; Play/Pause/Seek/end/error; Retake Keep/Discard; Back; Save/Add/Create/recipients. No fake max duration or timer-based output completion. |
| Failure / permissions | Camera/microphone denial, permanent denial/Settings return, interruption, storage, unsupported setting, invalid/missing URI, processing/save/upload failure, cancellation and retry. |
| Lifecycle | Configuration change at idle/preview/save; background/foreground; process death during recording and after finalized media; revoked permission/session/audience. No implicit recording/autoplay restart. |

Unit tests can cover the full reducer transition matrix. Device tests prioritize each source origin and critical cross-products (shared16:9 Retake; close9:16 Save; Memory Mode permission return), plus every distinct capability/error path. Record omitted device combinations explicitly; “69 Figma scenarios passed” is not complete native coverage.

## Responsive and touch regression

At **393×852,360×800,360×720,393×720 logical viewports**, test Camera idle, both menus, expanded Zoom, recording/Memory recording and Video Preview9:16/16:9.

- R01: menu width353/320 according to width,20dp insets; internal labels/options visible, correct selected state and bounded vertical scroll.
- R02: at most one active Menu/Zoom overlay through transitions and rapid alternating taps; preserve ratios/zoom, timer and Stop. No overlapping independent hit regions.
- R03: playback remains above sheet with20dp reference gap when applicable; test actual Play and Seek bounds as well as surface bounds. Video aspect maintained with fit/letterboxing.
- Preserve T01–T04/T06 and C01-A. Do not enlarge Seek into Play/Sheet or replay rejected T05 work. Native continuous seek must preserve bounded gestures and expose accessible alternatives without overlapping input regions.
- Measure rendered geometry and interactive bounds separately, including hidden/exiting layers. No accidental1dp collision, out-of-safe-area control, clipping or unexpected text wrapping at reference size. Use real insets and font scales; scaled screenshots cannot prove constraints.

## Five Figma limitations → Android acceptance gates

| Gate / reused Figma limitation | Native requirement | Evidence required before PASS |
|---|---|---|
| N01 Invite / Copy | Generate a valid authorized invite through the chosen provider; real clipboard copy or OS handoff; distinguish cancellation/unavailable/failure. No “sent” merely from opening a chooser. | Actual provider/OS result, link validation and caller-return checks; no secrets in evidence. |
| N02 Share / Save Image / Export | Real readable output with correct media/memory identity, scoped URI access and authorized save/export. Share launched is distinct from recipient delivery. | Exported file metadata/readback, OS share/cancel/error behavior, permission/storage failures and privacy validation. |
| N03 Calendar cross-tab return | Internal Calendar→date→existing memory→Back to selected date/calendar, preserving authorized content. | Navigation instrumentation and visible runtime result; no external browser-tab workaround. |
| N04 sub260ms input / replay | Rapid taps inside active transitions, repeated Preview entry, interruption/retargeting, no duplicate operation or invisible/displaced sheet. Entrance once per new media/session; same-media playback changes do not restart it. | Deterministic test-clock input plus real-device observations/timing. Figma call latency or resting screenshot is not this evidence. |
| N05 full Reduced Motion | Respect OS scale zero across all native motion families: Camera/Zoom, Preview, Memories/Chat, Recap and Profile; suppress nonessential staging/path/translation, keep final states and functional feedback. | Scale0/normal runtime and semantics tests, including manual Preview-equivalent entrance and staged Recap. Optional product preference only if approved. |

Figma Boolean820:33 coverage remains partial, and the rejected441-node Figma expansion remains untouched. These five native gates are prerequisites for production sign-off; they are not five newly discovered Figma defects.

## Other feature acceptance

| Feature | Focused cases / source references |
|---|---|
| Auth/session | Actual auth success/failure, recovery, no credential stack after login, logout isolation; source `15:159`, `15:227`. |
| Memories/map/search | Authorized IDs, no public historical location, deleted/revoked records, offline/empty, Search query/filter/caller retained; `21:59`, `22:108`, `22:159`. |
| Chat/reactions | Actual conversation/card/message identity, double Send→one operation, pending/ack/failure, retry/reaction/remove, shared-memory return; `160:294`, `503:1120`. |
| Avatar | Provider selection/crop matches saved image; Cancel/fail retain committed avatar, deny→Permissions→same caller; `486:246`, `486:378`, `486:418`, `486:438`. |
| Birthday |31Apr invalid,29Feb non-leap/leap, future/missing date, Save/Cancel/privacy, no unapproved age eligibility/year sharing; `485:203`, `488:297`, `488:317`, `488:459`. |
| Streaks/reminders | Photo versus Chat qualification, retries/day dedup, timezone/travel/offline/late ack policy, milestones, private history, actual scheduling permission and recovery policy only after approval; `466:4132`, `468:1576`, `470:5339`, `472:75`. |
| Recap/widgets/settings | Authorized statistics/assets, share cancellation, widget permission/revocation/no media, settings draft commit/cancel and exact permission caller; `27:84`, `500:583`, `1006:608`, `28:242`. |

## Exit and sign-off

For each future step, attach focused results to its existing documentation rather than creating duplicate QA ledgers. A build PASS proves compilation, not visible runtime, camera output, delivery, accessibility or native animation performance. Mark untested/blocked cases explicitly. Approve a feature only when its implemented contracts pass; retain Conditional Design Freeze until all applicable native/platform gates are evidenced.
