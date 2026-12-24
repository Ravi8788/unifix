# UniFix Design System

The Android Java/XML clients and React/Vite admin web app share this visual system. Use the approved supplied artwork at `design/unifix-logo.png`; do not redraw, recolor, or stretch it. The launcher, favicon, and compact navigation use the symbol-only crop from that artwork. Full-logo surfaces use the original asset.

## Color tokens

| Role | Light | Dark |
| --- | --- | --- |
| Background | `#F6F8FD` | `#07152E` |
| Secondary background | `#EAF3FF` | `#0D1E3A` |
| Card | `#FFFFFF` | `#122644` |
| Elevated surface | `#FFFFFF` | `#193252` |
| Primary text | `#0F2345` | `#F8FAFC` |
| Secondary text | `#5B6B84` | `#A9BBD2` |
| Border | `#E3EAF4` | `#263D5C` |
| Royal blue primary | `#0755C9` | `#0755C9` |
| Link/focus | `#0755C9` | `#60A5FA` |
| Navy | `#041C48` | `#041C48` |
| Dark navy | `#041C48` | `#041C48` |
| Electric blue | `#009DF5` | `#009DF5` |
| Orange | `#FF9800` | `#FFB547` |
| Deep orange | `#E87900` | `#E87900` |
| Yellow | `#FFC107` | `#FFC107` |
| Success text/background | `#166534` / `#DCFCE7` | `#86EFAC` / `#123A2A` |
| Warning text/background | `#92400E` / `#FEF3C7` | `#FDE68A` / `#3B2D12` |
| Error text/background | `#B91C1C` / `#FEE2E2` | `#FDA4AF` / `#3C1B25` |
| Info text/background | `#1D4ED8` / `#DBEAFE` | `#93C5FD` / `#10274A` |
| Neutral text/background | `#475569` / `#EEF2F7` | `#CBD5E1` / `#263D5C` |

Use navy for app bars and brand panels, royal blue with white text for primary actions, and orange with dark navy text for highlighted report/staff actions. Electric blue and yellow are decorative accents, not small-text foregrounds. Status colors retain semantic meaning in both themes.

Android tokens live in `res/values`, `res/values-night`, `res/color`, and `res/font`; Material 3 follows the device light/dark mode. Web tokens are CSS variables exposed through Tailwind v4 `@theme`. Do not add a competing palette or hardcode color literals in screens.

## Typography, shape, spacing

- Plus Jakarta Sans is used for headings and prominent values; Inter is used for body text. Both are bundled locally with system fallbacks and OFL license files.
- Android: screen title 22sp, greeting 24sp, section 17sp, card title 15sp, body 15sp, support 13sp, and chips/navigation labels 12sp. Stat numbers use 28sp; target touch areas are at least 48dp.
- Web: page titles 28px, sections 20px, body 15px, table text 14px, and prominent values 32px.
- Use a 4/8/12/16/24/32 spacing rhythm, 14dp controls, 18dp cards, 20dp welcome panels, and pill-shaped status chips. Android buttons/inputs are 52dp high and bottom navigation is 72dp plus the system inset.
- Use soft blue-tinted shadows sparingly, one outline icon family per platform, keyboard-visible focus, and reduced-motion-aware transitions.

## Shared patterns and data integrity

Shared foundations include buttons, inputs, dropdowns, cards, semantic chips, dialogs, toolbars, bottom navigation, the Web sidebar/tables, and loading/empty/error states. Keep them token-driven in both themes.

Dashboards display real Firebase Realtime Database data only. Preserve existing authentication, role checks, listeners, navigation, photo upload/compression/display, validation, and privacy restrictions. Do not change database schema/rules, add fake content, or introduce Firebase Storage/Firestore.

## Responsive and accessibility checks

Support Android 320–411dp devices, font scaling, keyboard/insets, and 48dp touch targets. Check Web at 360, 768, 1024, 1440, and 1920 CSS pixels without page-level horizontal overflow. Maintain readable text contrast, visible errors, labeled inputs, keyboard navigation, and reduced-motion behavior in light and dark themes.

The current app has no About screen; do not invent one just to display the logo. Document missing screens instead.
