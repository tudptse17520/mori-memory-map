# State, media and acknowledgement contracts

2026-10-13 · Proposed native contracts; no CameraX, Media3, persistence or backend implementation yet. Route ownership: [navigation](navigation-contract.md). Visual constraints: [design implementation](design-implementation-contract.md).

## One coherent state model

Stateful features expose immutable UiState through StateFlow. UI emits typed events; ViewModels serialize conflicting operations, call repositories and reduce real outcomes into state. Lifecycle-aware consumers render state. Composables do not own uploads, authorization or media-file lifetime. Keep short-lived visual pressed/drag state local only when it has no durable business meaning.

Use typed errors (permission, revoked access, unavailable capability, invalid input, storage, offline, transport, missing media, cancellation) with a retryability flag and an approved Vietnamese presentation. Retrying preserves user input, origin and audience. Cancellation is a distinct outcome; it is not a save failure or permission grant.

## CaptureContext

One capture-session record owns the following fields; routes pass its stable ID. Prototype variables are not a domain model.

| Field | Type / invariant | Retention |
|---|---|---|
| `sessionId` | Opaque stable ID; one session owner | Graph state plus durable draft reference when recoverable. |
| `origin` | Typed Main, MemoryMode, SharedMemory, CloseFriends or ExistingMemoryCaller; includes caller request reference | Never reset by mode, preview or permissions. |
| `memoryId` | Optional authorized stable Memory ID | Required for an existing-memory origin; otherwise absent until acknowledged creation. |
| `audience` | Typed Private, SharedMemory(memory ID), ExplicitRecipients(subject IDs), or CloseFriends(selection reference) | Private default. No inference from a label/global Boolean; validate eligibility again at submit. |
| `photoRatio` | 3:4 default; 9:16,4:5,1:1 | Remember independently of video ratio. Width:height in current orientation. |
| `videoRatio` | 9:16 default;16:9 | Retain when switching modes; locked during recording. |
| `zoom` | Requested and actual applied ratio, capability bounds | Preserve request; if lens/device cannot apply it, show actual supported value rather than silently claiming 3×. |
| `selectedMediaId` | Optional stable draft-media ID | Set only after validated capture/finalization; not a Bitmap or temporary player instance. |
| `playbackPosition` | Nonnegative milliseconds associated with selected media ID | Clamp to real duration once known; reset for a different media result. |
| `mode` | Photo or Video | Retake returns in the same mode. |
| `overlay` | Exactly None, SmartMenu or ExpandedZoom | Transient; restoring None is safe. Menu↔Zoom transitions preserve selected values. |
| `operationId` | Optional active capture/save/share identifier | Prevent duplicate submission and reconcile late callbacks. |

Changing mode preserves origin, memory, audience, zoom and each mode's ratio. Changing recipient selection updates a draft only; Back/Cancel restores the committed selection. Restored IDs must be reauthorized. Shared/close capture does not automatically publish media or expose location history.

## Capture and playback transition contract

| Current → event | Next state / guard |
|---|---|
| Initial → permissions/capabilities checked | Ready or a specific permission/capability error; no automatic recording after returning from Settings. |
| Ready → OpenMenu / ExpandZoom | Replace the single overlay. Dismissed controls are not focusable/hit-testable during exit. |
| Photo Ready → Shutter | Capturing → validated Photo Preview, or recoverable failure. One in-flight capture. |
| Video Ready → Start | Close menu; Starting → Recording only after actual recorder start. Freeze ratio and capability-sensitive switching. |
| Recording → Zoom | Retain Recording/timer and Stop access; apply only supported zoom changes. |
| Recording → Stop | Stopping/Finalizing → Processing → Ready Preview after actual output validation; errors preserve recoverable draft/context. |
| Recording → interrupt/permission loss | Interrupted/failure. Release resources; do not silently resume recording or treat a partial file as valid success. |
| Preview → Play/Pause/Seek | Player state update within the same media/session; no preview entrance replay or duplicate player. |
| Preview → Retake / Back | Existing confirmation where data would be lost; Keep returns unchanged; confirmed Retake returns matching capture context. |
| Preview → Save/Add/Create/Share | Durable operation with explicit privacy confirmation when required; Saving/Committing → acknowledged outcome or retryable error. |

CameraX adapter contract: bind/release with visible lifecycle; capability reporting, photo capture and video events remain outside rendering. Recorder callbacks provide start/status/finalization; finalize errors and file validity govern preview readiness, not elapsed UI time. Query supported settings before promising output ratio/zoom; preview crop and output framing must match or require an approved export pipeline. Do not invent a maximum duration. [CameraX video guidance](https://developer.android.com/media/camera/camerax/video-capture).

Media3 adapter contract: own one appropriate player for active Preview; report preparation, playback, buffering, end/error and actual duration/position. Clamp seek and respond to player outcomes, not sample Figma timestamps. Pause/release when the UI leaves its allowed lifecycle; restoration prepares media again at the valid saved position without surprise autoplay. Seek and Play gesture geometry remains bounded. [Player-event guidance](https://developer.android.com/media/media3/exoplayer/listening-to-player-events).

Whether video continues in background, pause/resume recording or silent video is supported remains a product/platform decision. Until approved, do not add such behavior; surface interruption or microphone denial using the existing states.

## URI ownership and save semantics

| Media source / stage | Required ownership and outcome |
|---|---|
| Camera draft | Repository allocates an app-owned pending URI/file with session/media ID. The camera adapter writes; repository validates after completion. Do not publish partial output as saved. |
| Library / avatar selection | Preserve provider URI access for the required lifetime or copy to owned draft storage if necessary; validate type/readability. Selection Cancel must leave committed avatar/memories untouched. |
| Preview | Reads validated draft; player/UI never deletes it. Access failures become recoverable errors, not a blank successful preview. |
| Save to Mori | Persist acknowledged record + durable media reference according to chosen storage policy. “Saved locally” is distinct from server acceptance. Offline queued upload, if approved, must be visibly pending. |
| Shared save/upload | Verify audience and resource access immediately before commit. Server acceptance, upload completion and recipient delivery are separate facts. Do not report delivery from file creation. |
| Export/share externally | OS-supported URI grants and real export/clipboard operations; Share chooser launch/cancel is not recipient delivery. No unconditional success message. |
| Cancel/discard/retake cleanup | Delete only owned, uncommitted drafts after recorder/player release; never delete provider originals, already saved memories or files retained by a pending operation. |

Photo Picker integrations must account for URI-access lifetime; this contract does not request broad media access merely to select one avatar. [Official Photo Picker guidance](https://developer.android.com/training/data-storage/shared/photo-picker).

Use stable operation IDs and atomic local bookkeeping to prevent double-save/send/create from rapid taps, retries and late callbacks. For remote retries, idempotency requires a backend contract; do not claim exactly-once transport without it. On timeout show pending/unknown or failure according to authoritative status, and reconcile before resubmitting. Cancellation after a confirmed commit cannot undo it implicitly. Storage retention, upload worker and conflict-resolution implementations remain proposals.

## Restoration and permissions

| Boundary | Save / restore rule |
|---|---|
| Recomposition | No new capture/player/save or sheet entrance from rendering alone. |
| Configuration change | Graph-scoped state retains context and operations; rebind hardware safely, respecting actual lifecycle. |
| Process death | SavedStateHandle stores small IDs/selections/draft pointers. Repository storage restores recoverable media/operations. Do not trust saved permission, auth or access flags. |
| Recording at process death | Cannot resume live hardware recording. Validate finalized output if available; otherwise show Interrupted and safe retry/discard. |
| Permission recovery | Reread OS grant on resume; return to actual caller, preserving mode/audience. Distinguish limited photos, denied microphone/camera and notifications. Request only necessary capabilities. |
| Logout/account change | Release hardware, clear private transient state and invalidate old-account results; clean or quarantine drafts per approved retention policy. |

Saved state is not durable storage for large media or business records; use the respective state mechanisms according to [Android state-saving guidance](https://developer.android.com/topic/libraries/architecture/saving-states).

## Other feature contracts

- **Avatar/birthday:** edit session separates committed data from draft URI/crop/date/visibility. Confirm commits only on actual repository acknowledgement; Cancel/upload failure retains committed values. Validate day/month/year, leap dates and future dates, with no invented age rule. Default birthday private; year is not automatically shared. Optional birthday notifications require an explicit preference.
- **Chat:** conversation/message/media IDs survive picker, memory detail and reaction return. Send uses a stable operation ID; render pending/acknowledged/failed distinctly. Reactions belong to the target message, not a global viewer flag. Retry does not duplicate reply/card context.
- **Search/calendar:** feature state retains query/filter/scroll or selected month/day across navigation. Multiple memories open the existing selection/history flow. Data must remain authorized after access changes.
- **Photo streak:** qualifying Mori-origin photo saved/shared as a memory with acknowledgement; imported photos, video, failed operations and duplicate retries do not count under the current handoff. **Chat streak:** both eligible users contribute qualifying human messages in the day; three-day unlock, pair-private history. No invented word quota.
- **Streak day/recovery:** prototype timezone `Asia/Ho_Chi_Minh` is an assumption pending travel/offline/late-ack rules. Milestones 3/7/30/100/365 retain separate systems. A 48-hour recovery window is a proposal; no payment or limit is approved. Recovery success requires an authoritative policy decision and operation result.
- **Reminders/widgets:** preferences and consent are authoritative; scheduling/provider display must honor OS grants and privacy. Revoked relationship/expired session removes protected widget data. Do not use prototype sample notifications as actual scheduled events.

## Observable acceptance

Each transition exposes enough state to test origin, audience, selected ratios, applied zoom, media ID, operation status and safe return. Structured diagnostics redact identifiers/personal content as appropriate; do not log access tokens, message bodies, birthdates or raw location history. Test matrix and native platform gates: [testing strategy](testing-strategy.md).
