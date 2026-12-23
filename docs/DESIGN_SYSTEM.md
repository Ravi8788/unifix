# UniFix Design System

Android XML and the React admin web app share the approved palette and concise, accessible campus-product styling.

Use the supplied UniFix logo artwork for Android and web brand surfaces, including login, navigation, splash, and launcher icons. Preserve its aspect ratio and provide an accessible name when the image conveys the brand.

## Colors

| Role | Light | Dark |
| --- | --- | --- |
| Background | `#F1F6FC` | `#0B1220` |
| Surface/card | `#FFFFFF` | `#142033` |
| Elevated surface | `#F8FAFF` | `#1B2A40` |
| Deep brand navy | `#08245C` | `#061A45` |
| Dark brand navy | `#061A45` | `#061A45` |
| Royal blue action | `#0755D9` with white text | `#0755D9` with white text |
| Cyan accent | `#08CDEB` | `#08CDEB` |
| Primary text | `#0F172A` | `#F1F5F9` |
| Secondary text | `#64748B` | `#A3B2C6` |
| Hint | `#64748B` | `#94A3B8` |
| Link/selected icon | `#0755D9` | `#86BFFF` |
| Outline | `#64748B` | `#72839B` |
| Card border | `#DCE5F0` | `#2B3B52` |
| Success text | `#15803D` | `#86EFAC` |
| Warning text | `#B45309` | `#FDE68A` |
| Error text | `#B91C1C` | `#FDA4AF` |

Android uses Material 3 DayNight resources to follow the device theme. Normal text should meet 4.5:1 contrast; verify inputs, dropdowns, dialogs, disabled controls, system bars, and navigation in both resource modes during device QA. Complaint priority values are `low`, `medium`, and `high`; status badges map to consistent semantic colors.

## Layout and typography

- Android standard horizontal padding: 16dp; use a 4dp/8dp spacing rhythm.
- Maintain consistent toolbars, card radii, and button heights; interactive targets are at least 48dp.
- Use responsive ConstraintLayout constraints, scrollable forms, `adjustResize`, and system-bar insets.
- Use Android `sp` typography and web system sans-serif fonts; maintain a clear heading, body, label, and caption hierarchy.
- Android display, title, and section headings use the built-in rounded sans-serif family; body text stays in the standard sans-serif for readability.
- Avoid fixed screen widths, clipping, overlap, excessive shadows, gradients, or motion.
- Use Android vector drawables and Lucide web icons rather than emoji.
- Keep the official logo asset consistent across Android authentication/splash/launcher and the web login/sidebar/favicon; preserve its proportions and accessible name.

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
