# Typed Navigation Compose contract

2026-10-13 · Proposed implementation; no navigation dependency, plugin or route code added.

Use typed Navigation Compose destinations backed by serializable route types, not assembled URL strings. Pin compatible Navigation/serialization versions during the authorized navigation step; preserve AGP built-in Kotlin. Route arguments carry stable identifiers, not Bitmaps, media bytes, access tokens, full audience lists or profile/message objects. See [official type-safe navigation](https://developer.android.com/guide/navigation/design/type-safety).

## Graphs and shell

| Graph / entry | Behavior |
|---|---|
| Root → `SessionEntry` | Resolve durable session/first-run status before showing Main. Retry session failures without flashing authenticated content. |
| Onboarding/Auth | Existing onboarding, Login, Register, PasswordRecovery and permission education. Successful authentication replaces the auth stack; Back must not return to credentials after login. No permission granted by completing education. |
| Main shell | Tab order from source `10:92`: Map / Timeline / Camera / Friends / Profile. Preserve displayed Vietnamese labels and central unlabeled Camera control; give Camera an accessibility label. |
| Tab graphs | Map; Timeline/Calendar/Search; Friends/Profile/Chat/Shared Map; personal Profile/Settings/Recap. Save/restore each tab's state and avoid stacking duplicate tab entries. |
| Capture graph | Enter through the central Camera action or an existing feature action. Return to the exact invoking tab/screen. Photo/Video/Memory Mode are capture state, not parallel top-level tabs. |
| Memory graph | Detail → Gallery → Viewer; Detail → Route/History; import/editor/picker paths return with a result. One authorized Memory Detail destination serves private/shared contexts. |

Treat the central Camera as a transient capture entry rather than clearing another tab's back stack. Preserve selected mode for the current session; a new session's initial mode follows the calling action/default, not a stale global variable.

## Route inputs and returns

All route names and contracts correspond to the [mapping](figma-to-compose-mapping.md).

| Route family | Minimal arguments | Back / Cancel / result |
|---|---|---|
| Capture / MediaPreview | `captureSessionId`; optional selected draft-media ID only if needed to identify the preview | Preview Back/Retake resolves the session's capture origin, mode, audience, ratios and zoom. Confirm loss when an unsaved recording/draft would be discarded. |
| Memory Detail/Gallery/Route/History | `memoryId`; Viewer also `mediaId` | Pop to exact caller: Map, Search, Calendar, Chat or another memory screen. Do not always navigate to Map. |
| MemoryEditor / MemoryPicker / MediaImport | `requestId`, optional `memoryId`, durable draft reference | Cancel returns unchanged draft/context; acknowledged completion returns operation/result IDs. |
| Calendar / Streak Calendar | Month/date, streak kind + subject ID where relevant | Day → existing memory → Back to selected date/calendar. Internal graph only; no browser tab. |
| Search | Optional initial query; feature owns current query/category/results | Detail/Profile Back restores query, filters and scroll. Ordinary Friends return remains separate. |
| FriendProfile / SharedMap / SharedMemory | Friend or shared-memory ID | Resolve current authorization and relationship; Back to actual caller. |
| Conversations / Chat / ConversationMedia | Conversation ID, optional target message ID | Shared memory/media → Back to same conversation, retaining reply/card/scroll. A group and direct chat are not interchangeable audiences. |
| Recap / LifeStatistics / OnThisDay | Year/date or authorized memory reference | Ordered replay and Back preserve originating Profile/Notifications/Timeline. Share opens an OS operation, not a fake saved destination. |
| EditProfile / AvatarCrop / Birthday | Edit session/request + draft reference; committed account read from session | Cancel discards draft; errors retain committed avatar/date/privacy. Successful commit returns version/result, not a photo object. |
| Permissions / Settings subroutes / WidgetSetup | Capability/section/request or widget ID | Rationale/settings/permission return goes to invoking feature. Recheck OS state on resume, then show real outcome. |

## Result delivery and context lifetime

- Assign a stable `requestId` when launching a result-producing destination. Its caller owns a pending request in feature state/SavedStateHandle; a typed result envelope contains outcome (`Completed`, `Cancelled`, `Failed`), relevant stable IDs and `operationId` where applicable.
- Deliver to the matching back-stack entry, not whichever entry is currently visible. Consume/acknowledge each result once; process restoration reconciles completed operations from a repository. A callback or transient channel alone cannot be the source of durable success.
- Scope Capture ViewModel to the capture graph. Camera, preview and editor integration share its session or durable reference; leaving the graph releases hardware while retaining only explicitly owned recoverable drafts.
- When a destination is entered from two features, preserve stack/caller identity naturally; use typed request context only where a return result is necessary. Do not recreate Page10's global caller flags.
- UI event handling must survive interruptions without replaying a completed save/navigation after recreation; [Android UI-event guidance](https://developer.android.com/topic/architecture/ui-layer/events) supports representing meaningful outcomes in state.

## Back, cancellation and restoration

Back first dismisses the active sheet/menu/Zoom, then navigates. Recording Back requests an explicit cancel decision; confirmed Stop waits for finalization, whereas Discard clears only owned draft files after recorder release. Retake does not silently erase a saved memory. Preview Save disables duplicate submissions and returns only after the documented acknowledgement.

Restoration persists stable arguments, selected tab/date/query, capture-session references and permitted draft state. Never serialize a camera/player/Activity into saved state. Process death cannot resume a live recording; reopen a validated finalized draft or show interruption/recovery. Recheck session/permissions/access before restoration. Deleted/revoked records produce an authorized empty/no-access state and a safe Back path.

Deep links, if authorized later, require authentication and current resource authorization; route parameters cannot confer audience access. Account switch/sign-out clears account-scoped navigation and pending results. External Settings/Share/Photo Picker returns retain caller and verify actual outcome; system cancellation is not success.

## Acceptance checkpoints

Test every source origin Main/Memory/shared/close, Photo↔Video, both video ratios, multiple zoom values, Preview Retake/Back/Save, permission return, Calendar memory return, Search result return and Chat shared-memory return. Exercise tab reselection, nested Back, process/configuration restoration and repeated taps. Preserve R04/R05 context without reproducing Figma bridge frames. Detailed native gates: [testing strategy](testing-strategy.md).
