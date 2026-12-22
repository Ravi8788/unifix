import { Navigate, Route, Routes } from "react-router-dom";
import RequireAdmin from "./components/auth/RequireAdmin";
import AdminShell from "./layouts/AdminShell";
import ForgotPasswordPage from "./pages/ForgotPasswordPage";
import HomePage from "./pages/HomePage";
import LoginPage from "./pages/LoginPage";
import SectionPage from "./pages/SectionPage";
import StaffManagementPage from "./pages/StaffManagementPage";
import UnauthorizedPage from "./pages/UnauthorizedPage";

const sections = [
  ["complaints", "Complaints", "Review and follow campus reports."],
  ["categories", "Categories", "Organize complaint and lost item categories."],
  ["locations", "Locations", "Manage campus buildings and spaces."],
  ["lost-found", "Lost & Found", "Review lost and found item reports."],
  ["feedback", "Feedback", "Review student feedback when available."],
  ["reports", "Reports", "View operational reports when connected."],
  ["settings", "Settings", "Manage application preferences."],
] as const;

export default function App() {
  return (
    <Routes>
      <Route element={<LoginPage />} path="/login" />
      <Route element={<ForgotPasswordPage />} path="/forgot-password" />
      <Route element={<UnauthorizedPage />} path="/unauthorized" />
      <Route element={<RequireAdmin />}>
        <Route element={<AdminShell />}>
          <Route index element={<HomePage />} />
          <Route element={<StaffManagementPage />} path="maintenance-staff" />
          {sections.map(([path, title, description]) => (
            <Route
              element={<SectionPage description={description} title={title} />}
              key={path}
              path={path}
            />
          ))}
        </Route>
      </Route>
      <Route path="*" element={<Navigate replace to="/" />} />
    </Routes>
  );
}
