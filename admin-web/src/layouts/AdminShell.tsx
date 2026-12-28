import { useEffect, useState } from "react";
import { Outlet, useLocation, useNavigate } from "react-router-dom";
import { onValue, ref, update } from "@firebase/database";
import AdminSidebar from "../components/layout/AdminSidebar";
import TopNavigation from "../components/layout/TopNavigation";
import Dialog from "../components/ui/Dialog";
import { EmptyState } from "../components/ui/StatePanels";
import { useAuth } from "../context/AuthContext";
import { database } from "../config/firebase";
import { authErrorMessage } from "../services/authErrors";
import { useToast } from "../components/ui/ToastProvider";
import { applyTheme, getInitialTheme } from "../utils/theme";

type AdminNotification = {
  notificationId: string;
  title: string;
  message: string;
  relatedRecordId: string;
  isRead: boolean;
  createdAt: number;
};

export default function AdminShell() {
  const [theme, setTheme] = useState(getInitialTheme);
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);
  const [sidebarCollapsed, setSidebarCollapsed] = useState(false);
  const [notificationsOpen, setNotificationsOpen] = useState(false);
  const { profile, signOut } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const toast = useToast();
  const [notifications, setNotifications] = useState<AdminNotification[]>([]);
  const [notificationsError, setNotificationsError] = useState<string | null>(null);
  const [markingNotificationId, setMarkingNotificationId] = useState<string | null>(null);
  const [markingAllRead, setMarkingAllRead] = useState(false);

  useEffect(() => {
    applyTheme(theme);
  }, [theme]);

  useEffect(() => {
    if (!profile?.uid) return;
    return onValue(ref(database, `notifications/${profile.uid}`), (snapshot) => {
      const records: AdminNotification[] = [];
      snapshot.forEach((child) => {
        const record = child.val() as AdminNotification | null;
        if (record?.notificationId) records.push(record);
      });
      setNotifications(records.sort((left, right) => right.createdAt - left.createdAt));
      setNotificationsError(null);
    }, (error) => {
      setNotificationsError(authErrorMessage(error));
    });
  }, [profile?.uid]);

  async function logout() {
    await signOut();
    navigate("/login", { replace: true });
  }

  async function markAllNotificationsRead() {
    if (!profile?.uid || markingAllRead || markingNotificationId) return;
    const updates: Record<string, boolean> = {};
    notifications.forEach((item) => {
      if (!item.isRead) {
        updates[`notifications/${profile.uid}/${item.notificationId}/isRead`] = true;
      }
    });
    if (Object.keys(updates).length === 0) return;
    setMarkingAllRead(true);
    try {
      await update(ref(database), updates);
    } catch (error) {
      toast(authErrorMessage(error), "error");
    } finally {
      setMarkingAllRead(false);
    }
  }

  async function openNotification(notification: AdminNotification) {
    const uid = profile?.uid;
    if (!uid || markingAllRead || markingNotificationId) return;
    if (!notification.isRead) {
      setMarkingNotificationId(notification.notificationId);
      try {
        await update(ref(database, `notifications/${uid}/${notification.notificationId}`), {
          isRead: true,
        });
      } catch (error) {
        toast(authErrorMessage(error), "error");
        return;
      } finally {
        setMarkingNotificationId(null);
      }
    }
    setNotificationsOpen(false);
    if (notification.relatedRecordId) navigate(`/complaints/${notification.relatedRecordId}`);
  }

  return (
    <div className="min-h-screen bg-background text-primary-text">
      <AdminSidebar
        collapsed={sidebarCollapsed}
        isDarkTheme={theme === "dark"}
        mobileOpen={mobileMenuOpen}
        onCollapseChange={setSidebarCollapsed}
        onNavigate={() => setMobileMenuOpen(false)}
      />
      <div className={`min-h-screen min-w-0 ${sidebarCollapsed ? "lg:pl-16" : "lg:pl-64"}`}>
        <TopNavigation
          onOpenMenu={() => setMobileMenuOpen(true)}
          onOpenNotifications={() => setNotificationsOpen(true)}
          onToggleTheme={() => setTheme((current) => current === "dark" ? "light" : "dark")}
          isDarkTheme={theme === "dark"}
          onProfile={() => navigate("/profile")}
          onLogout={() => void logout()}
          userName={profile?.name ?? "Administrator"}
          {...(profile?.email ? { userEmail: profile.email } : {})}
          unreadCount={notifications.filter((item) => !item.isRead).length}
        />
        <main className="admin-main mx-auto w-full max-w-[1600px] px-4 py-6 sm:px-6 lg:px-8 lg:py-8">
          <div className="admin-page-enter" key={location.pathname}>
            <Outlet />
          </div>
        </main>
      </div>
      <Dialog
        onClose={() => setNotificationsOpen(false)}
        open={notificationsOpen}
        title="Notifications"
        footer={notifications.some((item) => !item.isRead) ? (
          <button
            className="min-h-11 rounded-lg border border-border px-4 text-sm font-semibold text-navy hover:bg-slate-50"
            disabled={markingAllRead || markingNotificationId !== null}
            onClick={() => void markAllNotificationsRead()}
            type="button"
          >
            {markingAllRead ? "Marking…" : "Mark all read"}
          </button>
        ) : undefined}
      >
        {notificationsError ? (
          <p className="rounded-lg border border-red-200 bg-red-50 p-3 text-sm text-error" role="alert">{notificationsError}</p>
        ) : notifications.length === 0 ? (
          <EmptyState description="Complaint updates for your account will appear here." title="No notifications yet" />
        ) : (
          <ul className="max-h-[min(60vh,32rem)] divide-y divide-border overflow-y-auto">
            {notifications.slice(0, 50).map((notification) => (
              <li key={notification.notificationId}>
                <button
                  className={`min-h-16 w-full px-1 py-3 text-left hover:bg-slate-50 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-primary ${notification.isRead ? "" : "bg-blue-50/50"}`}
                  disabled={markingAllRead || markingNotificationId !== null}
                  onClick={() => void openNotification(notification)}
                  type="button"
                >
                  <span className="flex items-start justify-between gap-3">
                    <span className="font-semibold text-navy">{notification.title}</span>
                    {!notification.isRead && <span aria-label="Unread" className="mt-1.5 size-2 shrink-0 rounded-full bg-primary" />}
                  </span>
                  <span className="mt-1 block text-sm leading-5 text-secondary">{notification.message}</span>
                  <time className="mt-1 block text-xs text-secondary">{notification.createdAt ? new Date(notification.createdAt).toLocaleString() : ""}</time>
                </button>
              </li>
            ))}
          </ul>
        )}
      </Dialog>
    </div>
  );
}
