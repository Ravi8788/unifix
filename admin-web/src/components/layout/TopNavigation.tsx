import { Bell, LogOut, Menu } from "lucide-react";
import { Breadcrumbs } from "../ui/PageHeading";

type TopNavigationProps = {
  onOpenMenu: () => void;
  onOpenNotifications: () => void;
  onLogout: () => void;
  userName: string;
};

export default function TopNavigation({
  onOpenMenu,
  onOpenNotifications,
  onLogout,
  userName,
}: TopNavigationProps) {
  return (
    <header className="sticky top-0 z-30 border-b border-border bg-white/95 backdrop-blur">
      <div className="flex min-h-16 items-center justify-between gap-3 px-4 sm:px-6 lg:px-8">
        <div className="flex min-w-0 items-center gap-3">
          <button
            aria-label="Open navigation menu"
            className="flex size-11 shrink-0 items-center justify-center rounded-lg text-navy hover:bg-slate-100 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary lg:hidden"
            onClick={onOpenMenu}
            type="button"
          >
            <Menu aria-hidden="true" size={21} />
          </button>
          <div className="hidden min-w-0 sm:block">
            <Breadcrumbs />
          </div>
          <span className="truncate text-sm font-semibold text-navy sm:hidden">UniFix</span>
        </div>
        <div className="flex shrink-0 items-center gap-2 sm:gap-4">
          <span className="hidden max-w-48 truncate text-sm text-secondary md:block">{userName}</span>
          <button
            aria-label="Open notifications"
            className="relative flex size-11 items-center justify-center rounded-lg text-secondary hover:bg-slate-100 hover:text-navy focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary"
            onClick={onOpenNotifications}
            type="button"
          >
            <Bell aria-hidden="true" size={20} />
          </button>
          <button
            aria-label="Sign out"
            className="flex min-h-11 items-center gap-2 rounded-lg px-3 text-sm font-medium text-secondary hover:bg-slate-100 hover:text-navy focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary"
            onClick={onLogout}
            type="button"
          >
            <LogOut aria-hidden="true" size={18} />
            <span className="hidden sm:inline">Sign out</span>
          </button>
        </div>
      </div>
    </header>
  );
}
