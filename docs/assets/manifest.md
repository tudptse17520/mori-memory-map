# STEP 04 asset provenance manifest

2026-10-24 · **Current fonts: Inter 3.19 (four static OTF weights), replacing Inter 4.1.** Owner decision recorded in [MORI_REPORT](../MORI_REPORT.md) 1Q.6/1T (option A): match the Figma rendering, which uses Inter 3.x. The Inter 4.1 section below is kept as history and is **superseded**.

## Current Inter 3.19 font entries (2026-10-24)

**Authorization:** the owner's “MORI — PHÊ DUYỆT CHUYỂN FONT SANG INTER 3.19” instruction approves replacing the four shared Inter resources with the official Inter 3.19 release and updating the related documents. No other asset, dependency or Figma change is authorized.

- Official release: https://github.com/rsms/inter/releases/tag/v3.19
- Downloaded archive: https://github.com/rsms/inter/releases/download/v3.19/Inter-3.19.zip, retained at `evidence/inter-3.19/Inter-3.19.zip` (outside Git).
- Archive: **22,187,206 bytes**, **129 entries**; SHA-256 `150AB6230D1762A57BEBF35DFC04D606FF91598A31D785F7F100356ECDCC0032`.
- Selected members: `Inter Desktop/Inter-{Regular,Medium,SemiBold,Bold}.otf`, the release's canonical static desktop fonts (OpenType/CFF, unmodified). Not used: hinted Windows TTF, web WOFF/WOFF2, variable, italic, ExtraBold. **Not** taken from any JetBrains/Android Studio bundle (those were used only for measurement in 1O.5).
- Format change: the resources are now `.otf` (CFF). Android `res/font` supports OpenType/CFF; resource names are unchanged, so `R.font.inter_*`, `MoriTypography` (family mapping, weights, sizes, line heights, letter spacing) and tests are unchanged. The old `.ttf` files were removed, not renamed.

| Purpose | Original archive member | Android resource path | Internal family/style metadata | OS/2 weight | Bytes | SHA-256 (archive = resource = debug APK) |
|---|---|---|---|---:|---:|---|
| Body / Secondary | `Inter Desktop/Inter-Regular.otf` | `app/src/main/res/font/inter_regular.otf` | ID1 Inter; ID2 Regular; ID4 Inter Regular; PostScript Inter-Regular | 400 | 258992 | `A7E791E8F5A0FB02B65663F7FCA73E1D1CA9543F772AD480CBD76F4E3FE3F8CC` |
| Caption | `Inter Desktop/Inter-Medium.otf` | `app/src/main/res/font/inter_medium.otf` | ID1 Inter Medium; ID2 Regular; ID16 Inter / ID17 Medium; PostScript Inter-Medium | 500 | 269692 | `99DAB2BDCB613C4C8264000A94351D1227F74DC95A86D1249493AEEE0C0179C4` |
| H2 / Title / Button | `Inter Desktop/Inter-SemiBold.otf` | `app/src/main/res/font/inter_semibold.otf` | ID1 Inter Semi Bold; ID2 Regular; ID16 Inter / ID17 Semi Bold; PostScript Inter-SemiBold | 600 | 270760 | `8C1990B6012254EA2B487161697D107357DD0EE55811CFD91C8C11227BBEF457` |
| Display / H1 | `Inter Desktop/Inter-Bold.otf` | `app/src/main/res/font/inter_bold.otf` | ID1 Inter; ID2 Bold; ID4 Inter Bold; PostScript Inter-Bold | 700 | 271436 | `1E9DFD6A6E33AC63A8FE3B4ED7AE0DF9EAC2D0B25E444E8E7DAEF4AC77943FC1` |

- Verification (`evidence/inter-3.19/verify_inter319.py`, output `verify-inter319.txt`):
  - sfnt signature `OTTO`; required tables present; no `fvar`/`gvar` (static), so no synthetic or variable weights.
  - name ID5 `Version 3.019;git-0a5106e0b`; head revision 3.019; 2548 glyphs.
  - OS/2 usWeightClass 400/500/600/700; fsType 0.
  - Name IDs 13/14 identify SIL OFL 1.1.
  - The 167 Vietnamese/sample code points tested in M04-02 plus the V1 labels: **168/168 present in every weight**.
- Vertical metrics: upm 2816, hhea/typo 2728/−680/0, USE_TYPO_METRICS. These are the same ratios as Inter 4.1 (0.96875 / 0.2415), so line height and baseline are unchanged.
- The OTFs contain PostScript hinting data (BlueValues, StdHW/StdVW); the Inter 4.1 TTFs were unhinted. A possible rendering effect is recorded in MORI_REPORT 1T.

### License (Inter 3.19)

- Origin: archive root `LICENSE.txt`, **4426 bytes**, SHA-256 `4D7D9C95E7D7F2F0EBF76D5E0B344826B74E903A34028EE18AB54BB639E45906`.
- Copyright: `Copyright (c) 2016-2020 The Inter Project Authors.` / `"Inter" is trademark of Rasmus Andersson.` / `https://github.com/rsms/inter`.
- License: **SIL Open Font License 1.1**. The license body is identical to the previously shipped 4.1 text; only the copyright header differs.
- Packaged unchanged (byte-identical) as `app/src/main/res/raw/inter_ofl_license.txt` → APK `res/raw/inter_ofl_license.txt`, SHA-256 `4D7D9C95…45906`. It replaces the 4.1 license text, because the OFL notice must accompany the fonts actually distributed. Note: the repository uses `core.autocrlf=true`, so a later checkout may write this text file with CRLF line endings. The text stays equivalent, but its byte hash will then differ from the archive hash above. The fonts are binary and unaffected.

### Packaging, build and rollback

- Debug APK `6F21087383CD3E4128140B0BD8347AB8EF05B2D14215C117AF16214AA37D54E8` contains exactly the four `res/font/inter_*.otf` entries and the license, with hashes matching the resources.
- `:app:testDebugUnitTest :app:assembleDebug`: exit 0; 28 unit tests, 0 failed/skipped (forced rerun 2026-10-24 19:33 +07:00).
- Previous Inter 4.1 TTFs and license are retained with SHA-256 in `evidence/baseline-fonts-inter-4.1/` (outside Git) for comparison or rollback.

---

## Superseded: Inter 4.1 (2026-10-16, replaced 2026-10-24)

2026-10-16 · **M04-02 PASS — approved four-weight Inter 4.1 resource integration, Codex self-review.** Font format/metadata/glyph coverage and APK packaging verified; native typography rendering/geometry remain NOT VERIFIED. *(History: these files are no longer in the app; see the current section above.)*

## Scope and evidence

Approved Figma file `TgTBKmnQhyOccTuHJ6qtlF`, connection Figma, is unchanged. Reused typography evidence: Foundations `7:2` / `12:32`, [design contract](../design-implementation-contract.md), original `docs/mori-audit/DESIGN.md` and latest design-to-code handoff. No 69-scenario rerun or live Figma call.

Initial discovery found no font binaries in either workspace. The current approved integration adds only four static Inter TTFs and the accompanying license. Logo/icon/photographic assets remain outside this task.

## Verified Inter 4.1 font entries

**Authorization:** the user's “STEP 04 / M04-02 — Approved Inter 4.1 Font Integration” instruction explicitly approves only the four unmodified static TTFs and original OFL-1.1 copyright/license. No other download, dependency or asset import is authorized.

- Official release: https://github.com/rsms/inter/releases/tag/v4.1
- Sole downloaded archive: https://github.com/rsms/inter/releases/download/v4.1/Inter-4.1.zip
- Local retained archive: `evidence/step04/M04-02/Inter-4.1.zip`.
- Archive: **33,707,794 bytes**, **157 entries**; SHA-256 `9883FDD4A49D4FB66BD8177BA6625EF9A64AA45899767DDE3D36AA425756B11E`.
- Selected members are under `extras/ttf/`; no InterDisplay, italic, variable, OTF, WOFF or TTC file was imported. No synthesis/conversion.
- Figma typography source: Foundations `7:2/12:32`, approved Inter styles in the design contract. Resources contain font outlines, not raster dimensions/density; no crop/tint/transformation. Native metrics and rendering remain NOT VERIFIED.

| Purpose | Original archive member | Android resource path | Internal family/style metadata | OS/2 weight | Bytes | Status |
|---|---|---|---|---:|---:|---|
| Body / Secondary | `extras/ttf/Inter-Regular.ttf` | `app/src/main/res/font/inter_regular.ttf` | name ID1 Inter; ID2 Regular; full name Inter Regular; PostScript Inter-Regular | 400 | 411640 | **VERIFIED** |
| Caption | `extras/ttf/Inter-Medium.ttf` | `app/src/main/res/font/inter_medium.ttf` | ID1 Inter Medium; ID2 Regular; typographic ID16 Inter / ID17 Medium; PostScript Inter-Medium | 500 | 417300 | **VERIFIED** |
| H2 / Title / Button | `extras/ttf/Inter-SemiBold.ttf` | `app/src/main/res/font/inter_semibold.ttf` | ID1 Inter SemiBold; ID2 Regular; typographic ID16 Inter / ID17 SemiBold; PostScript Inter-SemiBold | 600 | 419744 | **VERIFIED** |
| Display / H1 | `extras/ttf/Inter-Bold.ttf` | `app/src/main/res/font/inter_bold.ttf` | ID1 Inter; ID2 Bold; full name Inter Bold; PostScript Inter-Bold | 700 | 420428 | **VERIFIED** |

Legacy subfamily Regular in Medium/SemiBold is the original font metadata, not evidence of weight 400. Typographic family/style and OS/2 usWeightClass confirm 500/600. IDs16/17 are absent in Regular/Bold; their IDs1/2 identify them correctly.

All four files retain name ID5 **`Version 4.001;git-9221beed3`**, head revision 4.001007080078125, and 2937 glyphs. This is the actual embedded metadata in the approved release 4.1 archive; no version fields were rewritten.

### Original and integrated TTF SHA-256

| Resource | SHA-256, identical in archive, resource and debug APK |
|---|---|
| `inter_regular.ttf` | `40D692FCE188E4471E2B3CBA937BE967878F631AD3EBBBDCD587687C7EBE0C82` |
| `inter_medium.ttf` | `97AD806F526E41546D46365BB3A393145F75B7B1568913DB74549AD8B8DBA872` |
| `inter_semibold.ttf` | `78A843FADE9D4612A5567302FB595B56976EB5FCEBF4FEA5A5912D638BAFCDE3` |
| `inter_bold.ttf` | `288316099B1E0A47A4716D159098005EEF7C0066921F34E3200393DBDB01947F` |

### Metadata, format and Vietnamese verification

Existing JDK 21 only; no fontTools/tool installation or new dependency. Reproducible local inspector: `evidence/step04/M04-02/VerifyInterFonts.java`; results and complete tested-code-point set: `evidence/step04/M04-02/font-verification.json`.

For each archive member, inspection verified single-face sfnt signature `00010000`, required TrueType `glyf/loca/head/maxp/hhea/hmtx/name/cmap/OS/2` tables, table bounds/alignment/checksums, whole-font checksum `B1B0AFBA`, and absence of `fvar/gvar/CFF/CFF2`. JDK `Font.createFont(TRUETYPE_FONT, stream)` parsed every file; no variable instantiation or synthetic weights. OS/2 fsType is 0; embedded copyright is “Copyright 2016 The Inter Project Authors”; name IDs13/14 identify OFL-1.1.

Physical font `canDisplay` checks passed **167/167 code points per weight**, missing **0**. The set includes Vietnamese uppercase/lowercase accented Latin letters, every precomposed code point U+1EA0–U+1EF9, Ă/ă, Đ/đ, Ơ/ơ, Ư/ư, and combining U+0300/U+0301/U+0303/U+0309/U+0323/U+0302/U+0306/U+031B, plus characters in Vietnamese samples such as “Nền tảng Android”, “Bản đồ”, “Kỷ niệm” and “ĐẮK LẮK”. This checks glyph availability in each actual font, not native shaping, marks placement, geometry or visual fidelity.

### Original copyright/license and Android packaging

- Origin: archive root `LICENSE.txt`, **4380 bytes**, SHA-256 `262481E844521B326F5ECD053E59B98C8B2DA78C8EE1BDBB6E8174305E54935A`.
- Copyright: `Copyright (c) 2016 The Inter Project Authors (https://github.com/rsms/inter)`.
- License: **SIL Open Font License 1.1**, original text read and preserved.
- Packaged resource: `app/src/main/res/raw/inter_ofl_license.txt` → APK `res/raw/inter_ofl_license.txt`.
- IDE normalized LF to CRLF: packaged text **4472 bytes**, SHA-256 `B3195AF0FB14368D1B3B10FB9D3FE503B7163EA083859D2EE553BC74DA07C320`. Text equivalence after newline normalization and expected CRLF-byte hash were both verified. No copyright/license wording changed; this text-file newline change does not alter any TTF.
- Debug APK contains all four `res/font/inter_*.ttf` entries and the license resource with hashes matching their integrated resource files. Status: **VERIFIED**.
- Actual Gradle tool command `:app:testDebugUnitTest :app:assembleDebug`: **PASS**, 4 unit tests / 0 failed / 0 skipped. XML timestamps 2026-10-16T15:00:41Z.
- APK SHA-256: `28C4A9329C2A86AA92D0548FAFA2A02BAAB38FD995A74D1E3CC88B89270B7F39`.

## Logo and icons

| Purpose | Source / export identity | File / format / dimensions / density | Crop / tint policy | Ownership / license / authorization | SHA-256 | Status |
|---|---|---|---|---|---|---|
| Official Mori logo, when required | Splash `15:33` / Cover page `0:1` are usage anchors; exact asset child/export not yet selected | Missing; format, intrinsic size and densities unknown | Preserve original aspect and appearance; no redraw | Account export authorization and distribution permission not recorded for an actual file | Not available | **MISSING** |
| STEP 04 component icons, only if packaged | Core `10:2`; Save `323:90` are component anchors, not inferred child asset IDs | Missing; exact vectors, bounds and export format not selected | Preserve approved geometry/material; tint only with verified component binding | Actual asset provenance and permission pending selection/approval | Not available | **MISSING** |

No logo is needed for M04-01 or typography. Later actions/chips may accept icon slots; do not import the full app asset set. Photos, maps, feature imagery and unrelated fonts remain deferred to their milestones.

## Review checkpoint

M04-02 approved font scope: **PASS — Codex self-review, not independent external review**. No additional approval is required for these four font/license resources; the user's explicit approval is recorded above. Unrelated logos/icons remain excluded and are not claimed as integrated.

No typography styles, FontFamily wiring, shapes, spacing, layout, feature code, dependencies, toolchain or Figma changes were made. M04-03/M04-07 must verify actual Android glyph rendering, metrics, font scaling and Figma geometry. **Stop after M04-02 for review; M04-03 has not started and needs explicit authorization.**

Existing task evidence: `evidence/step04/M04-02/report.md`. The earlier overall post-implementation report and previous task manifests are historical snapshots and were not rewritten.
