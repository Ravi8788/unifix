# UniFix Design System

Android XML and the React admin web app share the approved palette and concise, accessible campus-product styling.

Use the supplied UniFix logo artwork for Android and web brand surfaces, including login, navigation, splash, and launcher icons. Preserve its aspect ratio and provide an accessible name when the image conveys the brand.

## Colors

| Role | Light | Dark |
| --- | --- | --- |
| Background | `#F8FAFC` | `#0B1120` |
| Surface/card | `#FFFFFF` | `#111827` |
| Elevated surface | `#FFFFFF` | `#1E293B` |
| Primary text | `#0F172A` | `#F8FAFC` |
| Secondary text | `#475569` | `#CBD5E1` |
| Hint | `#64748B` | `#94A3B8` |
| Primary action | `#2563EB` with white text | `#2563EB` with white text |
| Link/selected icon | `#2563EB` | `#93C5FD` |
| Outline | `#64748B` | `#64748B` |
| Card border | `#E2E8F0` | `#334155` |
| Success text | `#15803D` | `#4ADE80` |
| Warning text | `#92400E` | `#FBBF24` |
| Error text | `#B91C1C` | `#FCA5A5` |

Android uses Material 3 DayNight resources to follow the device theme. Normal text must meet 4.5:1 contrast; inputs, dropdowns, dialogs, disabled controls, system bars, and navigation are checked in both resource modes. Complaint priority values are `low`, `medium`, and `high`; status badges map to consistent semantic colors.

## Layout and typography

- Android standard horizontal padding: 16dp; use a 4dp/8dp spacing rhythm.
- Maintain consistent toolbars, card radii, and button heights; interactive targets are at least 48dp.
- Use responsive ConstraintLayout constraints, scrollable forms, `adjustResize`, and system-bar insets.
- Use Android `sp` typography and web system sans-serif fonts; maintain a clear heading, body, label, and caption hierarchy.
- Avoid fixed screen widths, clipping, overlap, excessive shadows, gradients, or motion.
- Use Android vector drawables and Lucide web icons rather than emoji.

## Shared UI patterns

Toolbar/notifications, role navigation, dashboard and statistic cards, complaint cards, status/priority badges, text inputs, dropdowns, search and filters, primary/secondary buttons, confirmation dialogs, loading/empty/error/success states, tracking timeline, profile cards, and notification cards are reusable foundations.

Authentication screens reuse the established Material form layouts: login, password visibility, registration, password reset, profile completion, and profile editing. Loading and friendly error states are shown inline; role dashboards are selected from the authenticated active profile. The web panel is login-protected and displays a dedicated unauthorized state to non-admin accounts.

Complaint forms require one photo. Found reports require a photo and Lost reports may include one. A shared dashed-border picker offers camera and system gallery actions, a preview, Retake/Remove controls, and inline processing/validation states. Photos are corrected for EXIF rotation and compressed off the main thread; photo data is not embedded in list records. Do not photograph ID numbers, bank cards, or other private details. Category icons remain the fallback for hidden private-category thumbnails.

## Responsive web behavior

Use a responsive sidebar with mobile navigation, a top header, page titles/breadcrumbs, responsive data tables, form controls, status/priority badges, dialogs, confirmation modals, skeletons, empty/error states, and toast notifications. Support approximately 360, 768, 1024, and 1440 CSS pixel widths without unnecessary page-level horizontal scrolling.

Do not populate dashboard cards with fabricated production statistics. Unimplemented features remain clearly identified as previews.

## Accessibility and states

Maintain readable contrast, clear labels and focus behavior, keyboard-accessible web controls, visible loading/error messages, and retry affordances. Do not silently hide permission or network errors.

Firebase Storage is not used. Photo payloads use dedicated, rule-protected Realtime Database paths and server-confirmed atomic updates.
