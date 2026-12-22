import { Navigate, Route, Routes } from "react-router-dom";
import RequireAdmin from "./components/auth/RequireAdmin";
import AdminShell from "./layouts/AdminShell";
import ForgotPasswordPage from "./pages/ForgotPasswordPage";
import HomePage from "./pages/HomePage";
import LoginPage from "./pages/LoginPage";
import StaffManagementPage from "./pages/StaffManagementPage";
import UnauthorizedPage from "./pages/UnauthorizedPage";
import ComplaintsPage from "./pages/ComplaintsPage";
import ComplaintDetailsPage from "./pages/ComplaintDetailsPage";
import CatalogPage from "./pages/CatalogPage";
import ProfilePage from "./pages/ProfilePage";
import SettingsPage from "./pages/SettingsPage";
import LostFoundPage from "./pages/LostFoundPage";
import FeedbackPage from "./pages/FeedbackPage";
import ReportsPage from "./pages/ReportsPage";
import StudentsPage from "./pages/StudentsPage";

export default function App() {
  return (
    <Routes>
      <Route element={<LoginPage />} path="/login" />
      <Route element={<ForgotPasswordPage />} path="/forgot-password" />
      <Route element={<UnauthorizedPage />} path="/unauthorized" />
      <Route element={<RequireAdmin />}>
        <Route element={<AdminShell />}>
          <Route index element={<HomePage />} />
          <Route element={<ComplaintsPage />} path="complaints" />
          <Route element={<ComplaintDetailsPage />} path="complaints/:complaintId" />
          <Route element={<StaffManagementPage />} path="maintenance-staff" />
          <Route element={<StudentsPage />} path="students" />
          <Route element={<CatalogPage kind="categories" />} path="categories" />
          <Route element={<CatalogPage kind="itemCategories" />} path="item-categories" />
          <Route element={<CatalogPage kind="locations" />} path="locations" />
          <Route element={<SettingsPage />} path="settings" />
          <Route element={<ProfilePage />} path="profile" />
          <Route element={<LostFoundPage />} path="lost-found" />
          <Route element={<FeedbackPage />} path="feedback" />
          <Route element={<ReportsPage />} path="reports" />
        </Route>
      </Route>
      <Route path="*" element={<Navigate replace to="/" />} />
    </Routes>
  );
}
