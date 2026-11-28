# Approved design → native implementation contract

2026-10-13 · STEP 04 requirements, not final Compose components. [Architecture sources](architecture.md) and latest handoff govern. Preserve T01–T04/T06, C01-A, R01–R03, bounded Seek and successful R04/R05 context. Never replace Mori with default Material colors, typography or component geometry.

## Tokens and visual authority

| Family | Verified values / implementation requirement |
|---|---|
| Global warm aliases | `7:17 → 7:16 #CF4E39`; `7:19 → 7:18 #B83F2E`; `7:21 → 7:20 #FFE1D2`. Legacy “Violet” names do not mean purple. Global text `#1B1821`, secondary `#716B78`. |
| Camera scoped palette | Cream `#FFF8F2`, light peach `#FFE9DA`, soft peach `#FFD6C6`, gold `#FFC45E`, orange `#FF9470`, coral `#FF806A`, pink `#FF547C`, primary text `#2B2023`, secondary `#817775`, action `#BA304B`, white `#FFFFFF`, dark glass `#433731`, shadow `#754B3D`. |
| Primary gradient | Stops 0 `#FFC45E`, .5 `#FF9470`,1 `#FF547C`, alpha1; transform `[[1,0,0],[0,1,0]]`. Convert actual Figma coordinates to brush endpoints; do not guess direction from its name. |
| Highlight gradient | White alpha .22/.025/0 at0/.4/1; transform `[[0,1,0],[-1,0,1]]`. Retain independent highlight/elevation layers. |
| C01-A Save | Text/icon **dark `#2B2023`**, binding `VariableID:321:60`; unchanged warm gradient. Earlier white-Save snapshot concern is superseded. Scoped measured minima6.421:1 label /7.629:1 icon are evidence for that treatment only. |
| Typography | Inter: Display Bold36/44, H1 Bold28/36, H2 SemiBold24/32, Title SemiBold18/26, Body Regular16/24, Secondary Regular14/20, Caption Medium12/16, Button SemiBold16/24. Preserve actual text, tracking and alignment. Validate Vietnamese glyphs and native font metrics before sign-off. |
| Spacing / shapes | Spacing4,8,12,16,20,24,32,40,48,64; radii12,16,20,24,32,999. Read actual component binding rather than assigning one radius globally. |

Represent primitive, semantic and scoped component tokens without creating a parallel design system. Preserve existing future app package conventions. Figma logical px map to dp/sp at the reference viewport for comparison; Android physical pixels/density and font scaling are separate.

## Materials and asset requirements

| Material | Exact baseline |
|---|---|
| Dark Camera Glass | `#433731` alpha.64; background blur12; inner white.18 offset(0,1),blur1; warm shadow.16 offset(0,3),blur12. |
| Warm Cream Glass | `#FFF8F2` alpha.87; blur16; inner white.65 offset(0,1),blur1; warm shadow.10 offset(0,5),blur18. |
| Preview surface | `#FFF8F2` alpha.96; blur20; inner white.65 offset(0,1),blur1; warm shadow.10 offset(0,−3),blur24. |
| Gradient elevation | Inner white.75 offset(0,1),blur1; warm shadow.14 offset(0,5),blur16. |

Use full extraction arrays for unspecified properties. Native Figma `Mori Glass / Soft, Elevated, Interactive, Dark, Floating` effects are not interchangeable with background blur. Android blur/refraction availability, cost and API26 fallback require focused device comparison. If exact rendering is unsupported, document a scoped approximation for approval; do not silently reduce the entire app to flat/translucent white surfaces or tint photography.

No final assets are exported into Android yet. Before using each logo/icon/photo/font, record Figma source node, export file/format, intended dimensions, crop, license/provenance and account authorization. Use the official logo asset; do not redraw it. Keep vectors/text editable in source, preserve icon geometry/volume and natural photo colors. Complex glass assets may need a licensed raster export with density variants; do not flatten whole screens. Verify Inter weight files and Vietnamese coverage. No remote font/asset or dependency download is authorized in STEP 03.

## Reusable component requirements for STEP 04

Build only authorized design-system primitives before feature UI: theme tokens/typography/shapes/gradient/material specifications, common actions/inputs/chips/cards/navigation and scoped Camera/Preview controls. The [mapping](figma-to-compose-mapping.md) contains actual master IDs. Inspect a source dependency only when a binding is missing; avoid a broad rescan or global Figma change.

Stateless components render supplied state and expose semantic events. Shared components must not absorb screen-specific repositories or navigation. Preserve selected/pressed/disabled/loading/error distinctions without generating unused variants. No final Camera, Profile or other product screens in STEP 04 unless the user's next instruction authorizes them.

## Responsive acceptance

Camera reference393×852: topbar(20,70,353,48), menu(20,134,353,348), expanded Zoom(20,490,353,104), Capture(154.5,610,84,84), Gallery(44,628,48,48), Switch(301,628,48,48), Mode(85.5,710,222,48), Privacy(66.5,774,260,48). Preview Sheet(0,520,393,332), Playback(20,438,353,62). These are reference geometry, not instructions to hardcode every phone coordinate.

| Correction | Native acceptance |
|---|---|
| R01 | Menu available width minus20dp insets on each side; internal rows resize. Width353 at393,320 at360. Short-screen overflow scrolls within the available region, with no clipped ratios. Specimen height H−504 is evidence, not a universal constant. |
| R02 | Single overlay None/Menu/Zoom; opening one deactivates the other's hit/focus regions, including during animation. Preserve selected ratio/zoom. Recording closes menu, locks ratio and leaves timer/Stop accessible. |
| R03 | Playback tracks the Sheet top with20dp reference gap. Baseline top H−414 versus Sheet H−332 for62dp playback height. Play/Seek are separate source siblings; lay out and test their actual interactive geometry, not just the decorative Playback container. |
| Media framing | Photo3:4 default plus9:16/4:5/1:1; Video9:16 default and16:9. Maintain media aspect and approved fit/letterbox; do not stretch landscape into portrait. Device-supported output must match stated framing. |
| Insets / text | Actual status/navigation/IME insets consumed once. Preserve safe regions; support font scaling, scrolling and landscape without moving essential controls out of reach. Do not shrink touch targets to hide overflow. |

Test logical viewports393×852,360×800,360×720,393×720 plus actual density/insets. No accidental overlap, including1dp, between independent interactive controls. Camera/viewfinder overlays are intentional; hidden/transparent layers must not intercept unrelated actions.

## Touch and accessibility

Preserve prior invisible hit-region fixes and visible UI. Target comfortable native touch regions (normally48dp) where nonoverlapping space permits; never blindly inflate a target into its neighbors. Specifically **do not expand Seek**: source `419:4050` is329×24, with2px gap to Play and18px to Sheet in the verified specimen. Keep bounded Play/Seek gesture semantics; accessible increment/decrement or focused actions may provide an alternative without a conflicting rectangle, subject to native validation.

Provide localized semantic labels, selected/disabled state, logical TalkBack order, focus restoration after sheets, font-scale support and state announcements. Decorative highlights are not focusable. Lock/privacy labels convey audience in addition to color. Camera/playback must not autoplay unexpectedly on restoration. Verify rendered contrast on actual backgrounds, including gradients/glass; scoped C01-A results do not certify other text. Any visible color/typography correction outside this contract requires approval.

## Motion and Reduced Motion

Use exact source tracks/reactions from the existing motion ledger. Representative approved reference: touch/Play120ms, Zoom160ms (drag samples120), contextual navigation240, overlay/Preview entrance260, Seek Dissolve/EaseOut180, existing Recap500/600. Do not replace all durations with one generic token or treat a spring as a fixed-duration tween.

Gesture values track input directly; settle after release and retarget from current state on interruption. Commit semantic state independently of animation completion. Preview entrance runs once per new media/session result, not on Play/Pause, seek, ordinary recomposition or unchanged-media re-entry. Prevent double-save/send and queueing obsolete navigation. Preserve approved warm surfaces during animations.

Respect native system animation scale; nonessential displacement/path/count staging is removed at scale zero while essential feedback remains visible. An app preference is optional only after product approval. Figma Boolean `820:33` is a partial demonstration, not a native accessibility implementation. The rejected441-node Figma expansion stays untouched. Validate every native family, including Preview manual tracks and staged Recap, as specified in [testing strategy](testing-strategy.md).

## STEP 04 exit gate

Authorized tokens/components must match source values, expose required semantics/states and pass focused visual/geometry/accessibility checks without altering navigation or product behavior. Asset provenance and device material limitations must be explicit. No claim of pixel fidelity from scaled screenshots; compare logical geometry and rendered pixels separately. Feature implementation and native performance remain later gates in the [roadmap](implementation-roadmap.md).
