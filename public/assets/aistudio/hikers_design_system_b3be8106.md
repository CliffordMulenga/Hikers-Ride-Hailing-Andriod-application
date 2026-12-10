---
name: "Hikers Design System"
description: "Mobile-first intercity ride-sharing design system derived from Hikers app design.fig, pairing crisp white surfaces with midnight navy, forest green, and high-contrast black actions."
---

## Overview

Hikers is an intercity ride-sharing and carpooling mobile application connecting passengers and drivers across routes such as Ndola, Lusaka, and Mpika. The interface is built around clarity, speed, and trust: clean white cards with crisp hairline borders keep trip details scannable, while high-contrast midnight navy (`#0E1724`), pure black (`#000000`), and forest green (`#146B50`) surfaces anchor primary actions, active role states, and key trip summaries.

The visual language blends **Modern Utility** with **High-Contrast Bold** accents—using generous pill and card radii, tabular numeric clarity for fares (`K 250`) and departure times, and a dual-role (`Passenger` / `Driver`) architecture that stays consistent across every screen.

## Colors

The palette preserves the exact brand colors defined in `Hikers app design.fig` and `colors.png`: **Midnight Navy** (`#0E1724`) for splash screens, onboarding backdrops, and verification badges; **Brand Emerald** (`#3BB770`) and **Logo Mint Green** (`#2ED573`) for the Hikers mark and positive highlights; **Forest Green** (`#146B50`) for search CTAs, route chips, location pins, and seat availability badges; **Soft Mint** (`#EBF5EF`) for subtle containers; and **Pure Black** (`#000000`) for primary pill CTAs, the hero search card, the `Passenger | Driver` role switch, and the bottom navigation dock.

- **Brand & Surface Anchors:** `#FFFFFF` primary canvas, `#000000` pure black action/dock/toggle surfaces, `#0E1724` midnight navy splash/onboarding surfaces, and `#EBF5EF` soft mint highlight containers.
- **Semantic Accents:** `#146B50` forest green for primary interactive controls and route accents, `#3BB770` / `#2ED573` emerald for brand identity, `#FBB03B` amber for ratings, and `#FC0013` crimson for destructive or cancel actions.

```yaml
colors:
  brand-navy: "#0E1724"
  brand-emerald: "#3BB770"
  brand-logo-green: "#2ED573"
  brand-forest: "#146B50"
  brand-mint: "#EBF5EF"
  brand-black: "#000000"
  brand-border: "#DCE4DF"
  brand-muted: "#5D655F"
  brand-star: "#FBB03B"
  brand-danger: "#FC0013"
  light:
    primary: "#146B50"
    on-primary: "#FFFFFF"
    primary-container: "#00513B"
    on-primary-container: "#99E9C6"
    secondary: "#006D3B"
    on-secondary: "#FFFFFF"
    secondary-container: "#EBF5EF"
    on-secondary-container: "#00391C"
    tertiary: "#0E1724"
    on-tertiary: "#FFFFFF"
    tertiary-container: "#28313F"
    on-tertiary-container: "#DAE3F5"
    error: "#C0000B"
    on-error: "#FFFFFF"
    error-container: "#FFDAD5"
    on-error-container: "#930006"
    background: "#FFFFFF"
    on-background: "#080A09"
    surface: "#FFFFFF"
    surface-dim: "#E8F0E8"
    surface-bright: "#FFFFFF"
    surface-container-lowest: "#FFFFFF"
    surface-container-low: "#F6FEF6"
    surface-container: "#EBF5EF"
    surface-container-high: "#E2EAE2"
    surface-container-highest: "#DDE5DD"
    on-surface: "#080A09"
    surface-variant: "#EBF5EF"
    on-surface-variant: "#5D655F"
    outline: "#6F7A73"
    outline-variant: "#DCE4DF"
    inverse-surface: "#0E1724"
    inverse-on-surface: "#FFFFFF"
    inverse-primary: "#87D6B5"
    shadow: "#000000"
    scrim: "#000000"
  dark:
    primary: "#87D6B5"
    on-primary: "#003828"
    primary-container: "#146B50"
    on-primary-container: "#99E9C6"
    secondary: "#65DD92"
    on-secondary: "#00391C"
    secondary-container: "#22A560"
    on-secondary-container: "#00220E"
    tertiary: "#BEC7D9"
    on-tertiary: "#28313F"
    tertiary-container: "#565F6F"
    on-tertiary-container: "#D0D9EC"
    error: "#FFB4AA"
    on-error: "#690003"
    error-container: "#930006"
    on-error-container: "#FFDAD5"
    background: "#0E1724"
    on-background: "#FFFFFF"
    surface: "#0E1724"
    surface-dim: "#09100C"
    surface-bright: "#28313F"
    surface-container-lowest: "#09100C"
    surface-container-low: "#131C29"
    surface-container: "#1A2332"
    surface-container-high: "#242E3E"
    surface-container-highest: "#2F394A"
    on-surface: "#FFFFFF"
    surface-variant: "#28313F"
    on-surface-variant: "#BEC7D9"
    outline: "#89938D"
    outline-variant: "#3E4756"
    inverse-surface: "#FFFFFF"
    inverse-on-surface: "#0E1724"
    inverse-primary: "#146B50"
    shadow: "#000000"
    scrim: "#000000"
```

## Typography

Hikers pairs **Poppins** for expressive headings, screen titles, route names, and pill labels with **Inter** for body copy, form values, tabular fares, and numeric keypads. Both families are loaded from Google Fonts.

Icons use **Material Symbols Outlined** (20px–24px inside inputs and buttons, 28px–36px inside the bottom navigation bar) with clean 1.5px–2px stroke weight matching the vector icons in `Hikers app design.fig`.

```yaml
typography:
  display-lg:
    fontFamily: "Poppins"
    fontSize: 40px
    fontWeight: 600
    lineHeight: 48px
    letterSpacing: -0.5px
  display-lg-mobile:
    fontFamily: "Poppins"
    fontSize: 32px
    fontWeight: 600
    lineHeight: 40px
    letterSpacing: -0.25px
  headline-lg:
    fontFamily: "Poppins"
    fontSize: 24px
    fontWeight: 600
    lineHeight: 32px
    letterSpacing: -0.25px
  headline-md:
    fontFamily: "Poppins"
    fontSize: 20px
    fontWeight: 600
    lineHeight: 28px
    letterSpacing: 0px
  title-lg:
    fontFamily: "Poppins"
    fontSize: 18px
    fontWeight: 600
    lineHeight: 24px
    letterSpacing: 0px
  title-md:
    fontFamily: "Poppins"
    fontSize: 16px
    fontWeight: 500
    lineHeight: 22px
    letterSpacing: 0px
  label-lg:
    fontFamily: "Poppins"
    fontSize: 14px
    fontWeight: 500
    lineHeight: 20px
    letterSpacing: 0px
  label-md:
    fontFamily: "Poppins"
    fontSize: 12px
    fontWeight: 500
    lineHeight: 18px
    letterSpacing: 0.1px
  label-sm:
    fontFamily: "Poppins"
    fontSize: 11px
    fontWeight: 400
    lineHeight: 16px
    letterSpacing: 0.1px
  body-lg:
    fontFamily: "Inter"
    fontSize: 16px
    fontWeight: 400
    lineHeight: 24px
    letterSpacing: 0px
  body-md:
    fontFamily: "Inter"
    fontSize: 15px
    fontWeight: 400
    lineHeight: 22px
    letterSpacing: 0px
  body-sm:
    fontFamily: "Inter"
    fontSize: 14px
    fontWeight: 400
    lineHeight: 20px
    letterSpacing: 0px
  numeric-lg:
    fontFamily: "Inter"
    fontSize: 24px
    fontWeight: 700
    lineHeight: 28px
    letterSpacing: -0.25px
```

## Layout & Spacing

Screens target a **430px mobile frame** (matching iPhone 14 & 15 Pro Max frames in `Hikers app design.fig`, scaling gracefully down to 390px viewports) with **18px–20px horizontal page margins**, **16px–20px internal card padding**, and a **4px / 8px spacing rhythm**. Primary content scrolls vertically above a fixed **bottom navigation dock** (`116px` dark bar with centered elevated `+` action button).

```yaml
spacing:
  gutter-xs: 4px
  gutter-sm: 8px
  gutter-md: 12px
  gutter-lg: 16px
  gutter-xl: 20px
  section: 24px
  page-margin: 18px
```

## Elevation & Depth

Hierarchy relies on **tonal surface contrast and crisp 1px borders** rather than heavy drop shadows:

- **Standard Cards:** White (`#FFFFFF`) surface with a `1px solid #DCE4DF` border.
- **Highlight & Summary Cards:** High-contrast Midnight Navy (`#0E1724`) or Soft Mint (`#EBF5EF`) containers that separate key actions (hero ride search, active trip summary, fare total) from surrounding white cards.
- **Floating Navigation Dock:** Solid `#000000` bottom bar with a centered circular `+` action button outlined in white (`#FFFFFF`) for clear separation over scrolling lists.

## Shapes

Rounded geometry gives Hikers an approachable, modern mobility feel:

- **Cards & Hero Containers:** `16px` (`lg`) to `24px` (`xl`) corner radius.
- **Inputs & Rectangular Buttons:** `12px` (`md`) to `16px` (`lg`) corner radius.
- **Role Toggle, Route Chips, Status Badges & Icon Buttons:** Full pill (`9999px`) radius.

```yaml
rounded:
  sm: 6px
  DEFAULT: 12px
  md: 12px
  lg: 16px
  xl: 24px
  full: 9999px
```

## Motion & Micro-interaction

Motion is crisp and purposeful: button presses, role toggle switches (`Passenger` ↔ `Driver`), and date chip selections respond immediately without bounce, while bottom sheets and screen transitions decelerate smoothly. Respect `prefers-reduced-motion` and animate only `transform` and `opacity`.

```yaml
motion:
  state-change:
    duration: 120ms
    delay: 0ms
    timingFunction: ease-out
  toggle-slide:
    duration: 200ms
    delay: 0ms
    timingFunction: cubic-bezier(0.2, 0, 0, 1)
  surface-enter:
    duration: 250ms
    delay: 0ms
    timingFunction: cubic-bezier(0.2, 0, 0, 1)
  surface-exit:
    duration: 150ms
    delay: 0ms
    timingFunction: cubic-bezier(0.3, 0, 1, 1)
```

## Voice & Content Strategy

- **Tone:** Direct, friendly, and practical—focused on getting riders and drivers matched quickly.
- **Capitalisation:** Sentence case for headings, form labels, helper text, and secondary buttons (`Find an intercity ride`, `Search rides going your way.`); concise action phrases on primary CTAs (`Confirm booking`, `Add Request`, `Send your offer`).
- **Terminology:** Use **Pickup**, **Destination**, **Requests**, **Bookings**, **Passenger**, and **Driver** consistently across all screens.
- **Formatting:** Display fares with a space after the currency symbol (`K 250`), dates as `Fri, 4 Dec 2026 · 07:00 CAT`, and seat counts explicitly (`1 seat(s) Needed`, `3 seats left`).

## Components

Component implementations live as individual HTML sticker sheet files in
`components/`. Each file contains the canonical, styled HTML components with
`<!-- COMPONENT: name -->` comment markers. Read each file before use.

- **Button** → `@components/button.html` — `button-primary`, `button-icon`, `button-with-icon`
- **Card** → `@components/card.html` — `card-elevated`, `card-action`, `card-interactive`, `card-interactive-2`
- **Input Field** → `@components/input-field.html` — `input-field-text`, `input-field-icon`
- **Tabs** → `@components/tabs.html` — `tabs-horizontal`, `tabs-with-icon`
- **Typography** → `@components/typography.html` — `typography-display`, `typography-body`, `typography-label`
