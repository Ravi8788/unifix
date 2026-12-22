# UniFix Design System

Android XML and the React admin web app share the approved palette and concise, accessible campus-product styling.

## Colors

| Token | Hex | Use |
| --- | --- | --- |
| Primary | `#2563EB` | Actions, links, active navigation |
| Primary Dark | `#1D4ED8` | Pressed/hover states |
| Navy | `#0F172A` | Headings, primary text |
| Background | `#F8FAFC` | Screen/page background |
| Surface | `#FFFFFF` | Cards, fields, dialogs |
| Secondary Text | `#64748B` | Labels and supporting text |
| Border | `#E2E8F0` | Separators and outlines |
| Success | `#16A34A` | Successful/resolved states |
| Warning | `#D97706` | Review and in-progress states |
| Error | `#DC2626` | Rejected and validation states |

Complaint priority values are `low`, `medium`, and `high`; there is no `critical` priority. Status badges map to consistent semantic colors.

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

All complaint and Lost & Found forms are text-based. There are no camera/gallery controls, photo previews, upload progress indicators, or empty image containers. Item/category icons are vector illustrations, not item photographs.

## Responsive web behavior

Use a responsive sidebar with mobile navigation, a top header, page titles/breadcrumbs, responsive data tables, form controls, status/priority badges, dialogs, confirmation modals, skeletons, empty/error states, and toast notifications. Support approximately 360, 768, 1024, and 1440 CSS pixel widths without unnecessary page-level horizontal scrolling.

Do not populate dashboard cards with fabricated production statistics. Unimplemented features remain clearly identified as previews.

## Accessibility and states

Maintain readable contrast, clear labels and focus behavior, keyboard-accessible web controls, visible loading/error messages, and retry affordances. Do not silently hide permission or network errors.

Photograph upload is future scope only; it is not part of the current Spark-plan design.
