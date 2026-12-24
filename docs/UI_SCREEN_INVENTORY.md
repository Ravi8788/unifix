# UniFix UI Screen Inventory

Inventory captured before the current redesign. Counts refer to source declarations, not a claim that every route or state has been visually tested.

## Android screens

### Activity and navigation graphs

- [x] `MainActivity` — single activity host for role-based navigation and the shared bottom navigation.
- [x] `nav_graph.xml`, `nav_graph_student.xml`, `nav_graph_staff.xml`, `nav_graph_admin.xml`.

### Fragment destinations and previews

**Shared authentication/profile/utility**

- [x] `SplashFragment`
- [x] `LoginFragment`
- [x] `RegisterFragment`
- [x] `ForgotPasswordFragment`
- [x] `CompleteProfileFragment`
- [x] `ProfileFragment` — shared by student, staff and admin.
- [x] `NotificationsFragment` — shared role destination.

**Student**

- [x] `HomeFragment`
- [x] `StudentComplaintsFragment`
- [x] `ReportProblemFragment`
- [x] `ComplaintSubmittedFragment`
- [x] `ComplaintDetailFragment` — shared complaint detail destination.
- [x] `LostFoundDashboardFragment`
- [x] `LostFoundItemsFragment` — browse and my reports.
- [x] `LostFoundReportFragment` — lost and found report variants.
- [x] `LostFoundReportSuccessFragment`
- [x] `LostFoundDetailsFragment` — item and own-report detail variants.
- [x] `LostFoundSectionFragment` — possible matches, match detail, claim form, verification requests and request detail.

**Maintenance staff**

- [x] `StaffDashboardFragment`
- [x] `StaffWorkListFragment`
- [x] `StaffWorkDetailFragment`
- [x] Shared `NotificationsFragment` and `ProfileFragment`.

**Admin**

- [x] `AdminDashboardFragment`
- [x] `AdminComplaintListFragment`
- [x] Shared `ComplaintDetailFragment`
- [x] `AdminManagementFragment`
- [x] `StaffManagementFragment`
- [x] `StudentManagementFragment`
- [x] `CatalogManagementFragment` — categories, item categories and locations.
- [x] `AdminLostFoundFragment`
- [x] `AdminFeedbackFragment`
- [x] `ReportsFragment`
- [x] Shared `NotificationsFragment` and `ProfileFragment`.

**Preview/placeholder fragments (not complete business screens)**

- [x] `ComingSoonFragment`
- [x] `FeaturePlaceholderFragment`

### Android XML layout resources

**Activity and shared components**

- [x] `activity_main.xml`
- [x] `action_notification_badge.xml`
- [x] `component_app_toolbar.xml`
- [x] `component_bottom_navigation.xml`
- [x] `component_complaint_card.xml`
- [x] `component_confirmation_dialog.xml`
- [x] `component_dropdown_selector.xml`
- [x] `component_empty_state.xml`
- [x] `component_error_state.xml`
- [x] `component_filter_controls.xml`
- [x] `component_loading_indicator.xml`
- [x] `component_lost_found_action_card.xml`
- [x] `component_lost_found_actions.xml`
- [x] `component_lost_found_card.xml`
- [x] `component_lost_found_dashboard_row.xml`
- [x] `component_notification_card.xml`
- [x] `component_photo_attachment.xml`
- [x] `component_primary_button.xml`
- [x] `component_priority_indicator.xml`
- [x] `component_profile_information_card.xml`
- [x] `component_search_field.xml`
- [x] `component_secondary_button.xml`
- [x] `component_stat_card.xml`
- [x] `component_staff_stat_card.xml`
- [x] `component_status_badge.xml`
- [x] `component_success_message.xml`
- [x] `component_text_input.xml`
- [x] `component_timeline_entry.xml`

**Fragment layouts**

- [x] `fragment_admin_complaints.xml`
- [x] `fragment_admin_dashboard.xml`
- [x] `fragment_admin_feedback.xml`
- [x] `fragment_admin_lost_found.xml`
- [x] `fragment_admin_management.xml`
- [x] `fragment_catalog_management.xml`
- [x] `fragment_complaint_detail.xml`
- [x] `fragment_complaint_submitted.xml`
- [x] `fragment_complete_profile.xml`
- [x] `fragment_feature_placeholder.xml`
- [x] `fragment_forgot_password.xml`
- [x] `fragment_home.xml`
- [x] `fragment_login.xml`
- [x] `fragment_lost_found.xml`
- [x] `fragment_lost_found_dashboard.xml`
- [x] `fragment_lost_found_details.xml`
- [x] `fragment_lost_found_items.xml`
- [x] `fragment_lost_found_report.xml`
- [x] `fragment_lost_found_report_success.xml`
- [x] `fragment_lost_found_section.xml`
- [x] `fragment_notifications.xml`
- [x] `fragment_profile.xml`
- [x] `fragment_register.xml`
- [x] `fragment_report_problem.xml`
- [x] `fragment_reports.xml`
- [x] `fragment_splash.xml`
- [x] `fragment_staff_dashboard.xml`
- [x] `fragment_staff_management.xml`
- [x] `fragment_staff_work_detail.xml`
- [x] `fragment_staff_work_list.xml`
- [x] `fragment_student_complaints.xml`
- [x] `fragment_student_management.xml`

**RecyclerView/list item layouts**

- [x] `item_admin_feedback.xml`
- [x] `item_catalog.xml`
- [x] `item_lost_found_dropdown.xml`
- [x] `item_lost_found_section.xml`
- [x] `item_notification.xml`
- [x] `item_staff_profile.xml`
- [x] `item_student_profile.xml`
- [x] Reused row/card layouts: `component_complaint_card.xml`, `component_lost_found_card.xml`, `component_lost_found_dashboard_row.xml`, `component_notification_card.xml`, `component_profile_information_card.xml`.

### Android dialogs and bottom sheets

- [x] `component_confirmation_dialog.xml` is the shared confirmation-dialog layout resource.
- [x] Dialogs are constructed in `AdminLostFoundFragment`, `CatalogManagementFragment`, `ComplaintDetailFragment`, `LostFoundFragment`, `LostFoundSectionFragment`, `ProfileFragment`, `StaffWorkDetailFragment`, `StaffManagementFragment` and `StudentManagementFragment`.
- [x] `dialog_complaint_filters.xml` is used by `StudentComplaintsFragment`.
- [x] `dialog_admin_complaint_filters.xml` is used by `AdminComplaintListFragment`.
- [x] `dialog_lost_found_filters.xml` is used by `LostFoundItemsFragment`.
- [x] `dialog_staff_work_filters.xml` is used by `StaffWorkListFragment`.
- [x] `dialog_staff_work_update.xml` is used by `StaffWorkDetailFragment`.

## Admin Web routes

- [x] `/login`
- [x] `/forgot-password`
- [x] `/unauthorized`
- [x] `/` — Dashboard
- [x] `/complaints`
- [x] `/complaints/:complaintId`
- [x] `/maintenance-staff`
- [x] `/students`
- [x] `/categories`
- [x] `/item-categories`
- [x] `/locations`
- [x] `/settings`
- [x] `/profile`
- [x] `/lost-found`
- [x] `/feedback`
- [x] `/reports`
- [x] `*` — redirects to `/`.

## Admin Web reusable components

- [x] Layout: `AdminSidebar`, `TopNavigation`.
- [x] Auth: `RequireAdmin`.
- [x] UI: `Button`, `DataTable`, `Dialog`, `FormControls`, `PageHeading`, `StatCard`, `StatePanels`, `StatusBadge`, `ToastProvider`.

## Missing or intentionally incomplete

- No About screen or route exists.
- No dedicated change-password screen/action was found in the Android profile flow.
- `ComingSoonFragment` and `FeaturePlaceholderFragment` are previews/placeholders, not complete business screens.
- Android filter and Staff work-update sheets use Material `BottomSheetDialog`; their layout resources are listed above.

## Maintenance Staff UI refresh status

- `StaffDashboardFragment`, `StaffWorkListFragment`, and `StaffWorkDetailFragment` layouts and hierarchy were refreshed while retaining existing destinations and RTDB flows.
- Assigned work/history filtering, task status actions, and update/resolution note entry are implemented.
- Build, lint, and unit-test tasks passed with JDK 17. Device installation and visual interaction are **NOT TESTED** because no device was connected.

## Admin Android UI refresh status

- Dashboard: refreshed greeting, four real-data summary cards, quick actions, recent complaints, and attention queues.
- Complaints: status-chip row, search, active filters, and a bottom sheet for priority, category, location, staff, and date.
- Management, staff/student directories, catalog management, Lost & Found, feedback, and reports: refreshed shared app bars, page hierarchy, filtering, and card surfaces while keeping existing destinations and data actions.
- Build, lint, and unit-test tasks passed with JDK 17. Device installation and screen-by-screen visual interaction are **NOT TESTED** because no device was connected.

## Admin Web layout refresh — current batch

- Shared shell: persistent sidebar/top bar, breadcrumb in the top bar, single page heading, responsive content width, theme control, and route transition.
- Dashboard: four real complaint metrics, status/category distributions, recent complaint activity, review queue, and live pending-claim count. No placeholder statistics were added.
- Complaint list and detail, Staff, Students, Categories, Item Categories, Locations, Lost & Found, Feedback, Reports, Settings, and Profile all rendered in the authenticated browser at 360px without horizontal overflow.
- Dashboard was checked at 360, 768, 1024, and 1440px with no horizontal overflow; light/dark switching and dark title/background contrast were checked.
- Complaint detail rendered from a real existing local record at 360px. The dashboard pending-claims action opened the existing Claims tab using the existing Lost & Found route.
- Web login, Forgot password, Unauthorized, dialogs, and write actions were **NOT TESTED** in this batch. The browser already had an authenticated admin session; no logout or data write was performed.

## Latest Android device launch

- The debug app was installed with `adb install -r` on `SM_S931B` (`RZCY717AXGB`) and `MainActivity` remained foreground with no fatal crash in the captured Logcat sample.
- This confirms package installation and launch only; individual Android screens, account roles, and workflows remain **NOT TESTED** in this pass.
