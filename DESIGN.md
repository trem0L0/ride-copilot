# Tafer Design System (`DESIGN.md`)

Anti-AI-slop design contract applied to Tafer (`ride-copilot`) following the structured workflow: **Typography → Colors → Layout & Hierarchy → Visuals & Icons → Motion & Micro-interactions**.

## 1. Design Principles
- **Utility First, Zero Decoration**: Every border, badge, and color shift encodes real driver decision state (`ACCEPT`, `MAYBE`, `SKIP`, GPS/route status). No neon glows, purple gradients, or gratuitous containers.
- **High Glanceability on the Road**: High-contrast neutrals, tabular numerals (`tnum`) on every currency/distance/duration figure, and a strict single focal figure per card.
- **Native Respect**: 48dp minimum touch targets on primary controls, system light & dark mode parity, WCAG-AA semantic contrast, and automatic respect for system reduced-motion settings (`ValueAnimator.areAnimatorsEnabled()`).

## 2. Typography (`Plus Jakarta Sans`)
Bundled locally in `app/src/main/res/font/` (`400`, `500`, `600`, `700`, `800`).

| Style (`TextAppearance.Tafer.*`) | Size | Weight | Tracking | Notes |
| --- | --- | --- | --- | --- |
| `HeroMetric` | `44sp` | ExtraBold (800) | `-0.035` | `fontFeatureSettings="tnum"` |
| `OverlayMetric` | `36sp` | ExtraBold (800) | `-0.03` | `fontFeatureSettings="tnum"` |
| `Display` | `28sp` | Bold (700) | `-0.025` | Onboarding & update titles |
| `Brand` | `22sp` | ExtraBold (800) | `-0.03` | Top bar wordmark |
| `SectionTitle` | `17sp` | Bold (700) | `-0.015` | Section & feed headers |
| `CardTitle` | `15sp` | SemiBold (600) | `-0.01` | Card titles |
| `Body` | `14sp` | Regular (400) | `0` | `lineSpacingExtra="3dp"` |
| `Label` | `12.5sp` | Medium (500) | `0` | Input labels & metadata |
| `Caption` | `12sp` | Regular (400) | `0` | Helper text & timestamps |
| `Badge` | `11.5sp` | Bold (700) | `0.01` | Exception-only semantic status pills |
| `KpiValue` | `17sp` | Bold (700) | `-0.015` | `fontFeatureSettings="tnum"` |

## 3. Color System (Light & Dark Mode)

| Token | Light | Dark | Role |
| --- | --- | --- | --- |
| `surface_bg` | `#F4F5F7` | `#090B0E` | App canvas |
| `surface_card` | `#FFFFFF` | `#13161C` | Primary cards & top bar |
| `surface_elevated` | `#EFF1F5` | `#1C2029` | Inputs, neutral callouts |
| `surface_nav` | `#FFFFFF` | `#101318` | Bottom nav / sticky action bar |
| `surface_track` | `#EAECEF` | `#191D25` | Segmented control track |
| `border_subtle` | `#E4E7EE` | `#232834` | 1dp hairline borders & dividers |
| `border_strong` | `#0F1115` | `#F5F7FA` | Selected strong outline |
| `primary` | `#0F1115` | `#F5F7FA` | Primary ink / CTA button fill |
| `on_primary` | `#FFFFFF` | `#090B0E` | Text/icon on `primary` |
| `accent` | `#1D5EFF` | `#5E93FF` | Focus ring, active switches, links |
| `btn_secondary_bg` | `#ECEEF3` | `#1F242E` | Secondary button fill |
| `btn_secondary_ink` | `#0F1115` | `#F5F7FA` | Secondary button text |
| `text_primary` | `#0F1115` | `#F5F7FA` | Primary copy |
| `text_secondary` | `#525866` | `#9FA6B8` | Supporting copy |
| `text_muted` | `#788091` | `#6D7588` | Captions, placeholders, inactive nav |

### Semantic Verdicts (WCAG-AA Calibrated)

| Verdict | Light (Dot / Text / Sub / Bg / Stroke) | Dark (Dot / Text / Sub / Bg / Stroke) |
| --- | --- | --- |
| Accept (Green) | `#0A8754` / `#066C42` / `#0D5C3B` / `#EAF7F1` / `#BAE6D0` | `#22B573` / `#5EE0A4` / `#8FEBC0` / `#0E241A` / `#1D4A35` |
| Maybe (Amber) | `#D97706` / `#9A4D00` / `#7C3E00` / `#FFF6E5` / `#F6D79A` | `#F59E0B` / `#FCD34D` / `#FDE68A` / `#271D0A` / `#4E3914` |
| Skip (Red) | `#DC2626` / `#B42318` / `#912018` / `#FEF0EE` / `#F8C5C0` | `#EF4444` / `#FCA5A5` / `#FECACA` / `#2A1214` / `#562328` |

## 4. Layout & Spacing Rhythm
- **Grid**: 4dp / 8dp base scale.
- **Outer horizontal padding**: `16dp` (`20dp` on onboarding/update screens).
- **Card padding**: `16dp–18dp`, vertical gap `12dp`.
- **Standard control height**: `48dp` for inputs, spinners, and standard buttons; `44dp` minimum for segmented controls and chips; `52dp` for full-width primary CTAs.
- **Corner radii**:
  - Overlay HUD: `18dp`
  - Primary cards: `16dp`
  - Status banners / chat bubbles: `14dp`
  - Segmented tracks: `12dp`
  - Buttons, inputs & unbordered inset callouts (`bg_inset_surface`): `10dp`
  - Active segment pill: `9dp`
  - Chips, badges, nav pills: `999dp`
- **Hairline borders**: `1dp` `@color/border_subtle` on primary cards and neutral controls; zero nested borders inside cards (use unbordered `bg_inset_surface`); `1.5dp` semantic stroke on floating overlay HUD + `4dp` top semantic accent stripe.
- **Exception-only badges**: Reserve colored status badges for states requiring attention (`Required`, `Recommended`, `Action needed`, `Filtered`, offer verdicts). Granted/healthy defaults use muted text (`Active`) or hide the card completely.
- **Empty states**: Dedicated centered `40dp–44dp` vector icon (`ic_radar_empty`), bold title, and muted guidance copy with `32dp` vertical breathing room.

## 5. Icons
- Navigation & UI vector icons standardized at `22dp × 22dp`, `1.8dp` stroke, rounded caps and joins, tintable `#FFFFFF` stroke (or `@color/verdict_green` / `@color/text_muted` for semantic anchors).

## 6. Motion & Micro-interactions (`UiMotion.kt`)
- **Easing**:
  - Enter / settle: `PathInterpolator(0.22f, 1f, 0.36f, 1f)` (crisp ease-out).
  - Exit: `PathInterpolator(0.4f, 0f, 1f, 1f)` (quick ease-in).
- **GPU-only properties**: `alpha`, `translationX`, `translationY`, `scaleX`, `scaleY`.
- **Timings**:
  - Press scale down: `90ms` (`0.97f`), restore `150ms`.
  - Overlay exit: `150ms`.
  - Tab switch enter: `180ms` (`+10dp` Y slide).
  - Onboarding step transition: `220ms` (`±18dp` X slide).
  - Overlay enter: `240ms` (`0.96f → 1f` scale + `±18dp` Y slide).
  - Progress bar fill: `260ms`.
- **Reduced Motion**: Every helper checks `ValueAnimator.areAnimatorsEnabled()` and applies final state immediately when disabled.
