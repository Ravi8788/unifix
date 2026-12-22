import { useState } from "react";
import { Outlet, useNavigate } from "react-router-dom";
import AdminSidebar from "../components/layout/AdminSidebar";
import TopNavigation from "../components/layout/TopNavigation";
import Dialog from "../components/ui/Dialog";
import { EmptyState } from "../components/ui/StatePanels";
import { useAuth } from "../context/AuthContext";

export default function AdminShell() {
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);
  const [notificationsOpen, setNotificationsOpen] = useState(false);
  const { profile, signOut } = useAuth();
  const navigate = useNavigate();

  async function logout() {
    await signOut();
    navigate("/login", { replace: true });
  }

  return (
    <div className="min-h-screen bg-background text-primary-text">
      <AdminSidebar
        mobileOpen={mobileMenuOpen}
        onNavigate={() => setMobileMenuOpen(false)}
      />
      <div className="min-h-screen min-w-0 lg:pl-64">
        <TopNavigation
          onOpenMenu={() => setMobileMenuOpen(true)}
          onOpenNotifications={() => setNotificationsOpen(true)}
          onLogout={() => void logout()}
          userName={profile?.name ?? "Administrator"}
        />
        <main className="mx-auto w-full max-w-[1600px] px-4 py-6 sm:px-6 lg:px-8 lg:py-8">
          <Outlet />
        </main>
      </div>
      <Dialog
        onClose={() => setNotificationsOpen(false)}
        open={notificationsOpen}
        title="Notifications"
      >
        <EmptyState
          description="Notifications will appear here when the account and notification services are connected."
          title="No notifications yet"
        />
      </Dialog>
    </div>
  );
}
