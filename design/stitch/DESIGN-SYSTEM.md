---
name: "Negotiation Arena — Apple Pro & OLED Studio"
description: "Calm, precise Material 3 mobile design system for Negotiation Arena and Contraprova credit & negotiation training."
---

## Overview

Negotiation Arena (with **Contraprova** as its credit-analysis mode) is a personal training academy for Brazilian small-and-mid-size business (PJ) bank relationship managers. The interface is built to encourage slow, deliberate, outside-the-box thinking rather than rushed reactions.

The visual language follows an **Apple Pro** light-first aesthetic: crisp `#F8FAFC` canvas, pure `#FFFFFF` elevated cards with generous whitespace, `#E2E8F0` hairline dividers, `#0F172A` high-contrast ink, and `#2563EB` cobalt primary actions. Numeric figures—revenue, EBITDA, debt service, ratios, and scores—are always rendered in tabular monospace (`JetBrains Mono`) with explicit units and periods. An **OLED Studio** dark variant (`#000000` canvas, `#0A0D10` surface, `#12171E` containers, `#06B6D4` cyan primary) is defined in the token layer for later theme switching.

## Colors

The palette pairs neutral slate surfaces with a focused cobalt primary (`#2563EB`) and strictly semantic status tones: emerald (`#10B981`) for unlocked evidence and positive signals, rose (`#E11D48`) for contradictions, missing documents, and risk, and amber (`#D97706`) for investigation alerts and overconfidence warnings.

- **Primary:** Cobalt (`#2563EB`) in light mode; Cyan (`#06B6D4`) in OLED Studio dark mode.
- **Semantic Status:** Emerald, Rose, and Amber are reserved exclusively for status, evidence state, risk indicators, and chart series—never decorative.
- **Surfaces:** Light mode steps from `#F8FAFC` canvas to `#FFFFFF` cards and `#F1F5F9` recessed containers.

```yaml
colors:
  light:
    canvas: "#F8FAFC"
    on-canvas: "#0F172A"
    surface: "#FFFFFF"
    on-surface: "#0F172A"
    surface-container: "#F1F5F9"
    on-surface-variant: "#64748B"
    outline: "#E2E8F0"
    outline-strong: "#CBD5E1"
    primary: "#2563EB"
    on-primary: "#FFFFFF"
    primary-container: "#EFF6FF"
    on-primary-container: "#1D4ED8"
    success: "#10B981"
    on-success: "#022C22"
    success-container: "#ECFDF5"
    on-success-container: "#047857"
    danger: "#E11D48"
    on-danger: "#FFFFFF"
    danger-container: "#FFF1F2"
    on-danger-container: "#BE123C"
    warning: "#D97706"
    on-warning: "#2A2A2A"
    warning-container: "#FFFBEB"
    on-warning-container: "#B45309"
  dark:
    canvas: "#000000"
    on-canvas: "#F1F5F9"
    surface: "#0A0D10"
    on-surface: "#F1F5F9"
    surface-container: "#12171E"
    on-surface-variant: "#94A3B8"
    outline: "#1E293B"
    outline-strong: "#334155"
    primary: "#06B6D4"
    on-primary: "#001F26"
    primary-container: "#083344"
    on-primary-container: "#67E8F9"
    success: "#34D399"
    on-success: "#022C22"
    success-container: "#064E3B"
    on-success-container: "#A7F3D0"
    danger: "#FB7185"
    on-danger: "#4C0519"
    danger-container: "#4C0519"
    on-danger-container: "#FECDD3"
    warning: "#FBBF24"
    on-warning: "#451A03"
    warning-container: "#451A03"
    on-warning-container: "#FDE68A"
```

## Typography

**Inter** handles all display, headline, and body copy (substituting for SF Pro Display on web/Android) with tight tracking on display headers and open legibility at 15–16px body sizes. **JetBrains Mono** renders all financial figures, ratios, scores, and turn counters with `tabular-nums` alignment.

```yaml
typography:
  display-lg:
    fontFamily: "Inter"
    fontSize: 40px
    fontWeight: 800
    lineHeight: 44px
    letterSpacing: -0.8px
  display-lg-mobile:
    fontFamily: "Inter"
    fontSize: 32px
    fontWeight: 800
    lineHeight: 36px
    letterSpacing: -0.6px
  headline-lg:
    fontFamily: "Inter"
    fontSize: 28px
    fontWeight: 700
    lineHeight: 34px
    letterSpacing: -0.4px
  title-lg:
    fontFamily: "Inter"
    fontSize: 20px
    fontWeight: 700
    lineHeight: 26px
    letterSpacing: -0.2px
  title-md:
    fontFamily: "Inter"
    fontSize: 17px
    fontWeight: 600
    lineHeight: 24px
    letterSpacing: -0.1px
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
  label-lg:
    fontFamily: "Inter"
    fontSize: 14px
    fontWeight: 600
    lineHeight: 20px
    letterSpacing: 0px
  label-sm:
    fontFamily: "Inter"
    fontSize: 12px
    fontWeight: 600
    lineHeight: 16px
    letterSpacing: 0.2px
  mono-lg:
    fontFamily: "JetBrains Mono"
    fontSize: 24px
    fontWeight: 700
    lineHeight: 28px
    letterSpacing: -0.5px
  mono-md:
    fontFamily: "JetBrains Mono"
    fontSize: 15px
    fontWeight: 600
    lineHeight: 20px
    letterSpacing: -0.2px
  mono-sm:
    fontFamily: "JetBrains Mono"
    fontSize: 12px
    fontWeight: 500
    lineHeight: 16px
    letterSpacing: 0px
```

## Layout & Spacing

Designed for a `412x915` portrait Android Material 3 viewport with generous outer margins (`16px`–`20px`), `16px` card padding, and `12px`–`16px` vertical rhythm between cards. All interactive touch targets (buttons, chips, list rows, bottom navigation items) are at least `48px` (`48dp`) tall to ensure effortless thumb reachability.

```yaml
spacing:
  xs: 4px
  sm: 8px
  md: 12px
  lg: 16px
  xl: 20px
  2xl: 24px
  3xl: 32px
```

## Elevation & Depth

Light mode relies on crisp `1px` `#E2E8F0` borders over `#FFFFFF` cards sitting on a `#F8FAFC` canvas, paired with ultra-subtle ambient shadows (`0 1px 3px rgba(15, 23, 42, 0.04)`) rather than heavy drop shadows. Dividers are `1px` thin hairlines (`#E2E8F0`). No glassmorphism or backdrop blur is used on content cards.

## Shapes

Cards use generous `16px` to `20px` rounded corners (`rounded-lg` / `rounded-xl`), buttons and inputs use `12px` (`rounded-md`), and status chips/pills use `9999px` (`rounded-full`).

```yaml
rounded:
  sm: 8px
  DEFAULT: 12px
  md: 12px
  lg: 16px
  xl: 20px
  full: 9999px
```

## Motion & Micro-interaction

Transitions are crisp and purposeful: button presses and chip selections settle in `120ms`, while step transitions and bottom sheets decelerate smoothly in `240ms`. No decorative looping animations; only active voice indicators or progress bars animate when state changes.

```yaml
motion:
  state-change:
    duration: 120ms
    delay: 0ms
    timingFunction: ease-out
  surface-enter:
    duration: 240ms
    delay: 0ms
    timingFunction: cubic-bezier(0.2, 0, 0, 1)
```

## Voice & Content Strategy

- **Language:** 100% Brazilian Portuguese (`pt-BR`) across all visible labels, headers, buttons, empty states, and charts.
- **Tone:** Direct, analytical, respectful, never gamified or patronizing. No punitive streaks or public rankings.
- **Fictionality & Units:** All companies, people, and financial figures are explicitly marked as fictional (`(fictícia)` / `fictício`). Every financial card displays its unit and period (e.g., `R$ mil · 12m Out/25–Set/26`).
- **Action Labels:** Clear verb-driven labels (`Analisar`, `Conversar`, `Ir para investigação`, `Sustento`, `Reviso`).

## Components

Component implementations live as individual HTML sticker sheet files in
`components/`. Each file contains the canonical, styled HTML components with
`<!-- COMPONENT: name -->` comment markers. Read each file before use.

- **Button** → `@components/button.html` — `button-primary`, `button-icon`, `button-with-icon`
- **Card** → `@components/card.html` — `card-elevated`, `card-action`, `card-interactive`, `card-interactive-2`
- **Chip** → `@components/chip.html` — `chip-action`, `chip-input`, `chip-with-icon`
- **Tabs** → `@components/tabs.html` — `tabs-horizontal`, `tabs-with-icon`
- **Typography** → `@components/typography.html` — `typography-display`, `typography-body`, `typography-label`
