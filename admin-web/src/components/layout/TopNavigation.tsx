import { Bell, ChevronDown, LogOut, Menu, Moon, Sun, UserRound } from "lucide-react";
import { Breadcrumbs } from "../ui/PageHeading";
import { useState } from "react";

type TopNavigationProps = {
  onOpenMenu: () => void;
  onOpenNotifications: () => void;
  onToggleTheme: () => void;
  isDarkTheme: boolean;
  onLogout: () => void;
  onProfile: () => void;
  userName: string;
  userEmail?: string;
  unreadCount?: number;
};

export default function TopNavigation({
  onOpenMenu,
  onOpenNotifications,
  onToggleTheme,
  isDarkTheme,
  onLogout,
  onProfile,
  userName,
  userEmail,
  unreadCount = 0,
}: TopNavigationProps) {
  const [profileOpen, setProfileOpen] = useState(false);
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
          <img alt="UniFix" className="size-10 shrink-0 object-contain sm:hidden" src="/unifix-symbol.png" />
        </div>
        <div className="flex shrink-0 items-center gap-1 sm:gap-3">
          <button
            aria-label={`Switch to ${isDarkTheme ? "light" : "dark"} theme`}
            className="flex size-11 items-center justify-center rounded-lg text-secondary hover:bg-slate-100 hover:text-navy focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary"
            onClick={onToggleTheme}
            title={`Switch to ${isDarkTheme ? "light" : "dark"} theme`}
            type="button"
          >
            {isDarkTheme
              ? <Sun aria-hidden="true" size={19} />
              : <Moon aria-hidden="true" size={19} />}
          </button>
          <button
            aria-label="Open notifications"
            className="relative flex size-11 items-center justify-center rounded-lg text-secondary hover:bg-slate-100 hover:text-navy focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary"
            onClick={onOpenNotifications}
            type="button"
          >
            <Bell aria-hidden="true" size={20} />
            {unreadCount > 0 && <span className="absolute right-1 top-1 flex size-4 items-center justify-center rounded-full bg-error text-[10px] font-bold text-white">{unreadCount > 99 ? "99+" : unreadCount}</span>}
          </button>
          <div className="relative">
            <button
              aria-expanded={profileOpen}
              aria-haspopup="menu"
              className="flex min-h-11 items-center gap-2 rounded-lg px-2 text-sm font-medium text-secondary hover:bg-slate-100 hover:text-navy focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary sm:px-3"
              onClick={() => setProfileOpen((open) => !open)}
              type="button"
            >
              <span className="flex size-8 items-center justify-center rounded-full bg-blue-50 text-primary"><UserRound aria-hidden="true" size={17} /></span>
              <span className="hidden max-w-32 truncate md:block">{userName}</span>
              <ChevronDown aria-hidden="true" size={16} />
            </button>
            {profileOpen && (
              <div className="absolute right-0 top-full z-50 mt-2 w-64 rounded-xl border border-border bg-white p-2 shadow-lg" role="menu">
                <div className="border-b border-border px-3 py-2">
                  <p className="truncate text-sm font-semibold text-navy">{userName}</p>
                  {userEmail && <p className="truncate text-xs text-secondary">{userEmail}</p>}
                </div>
                <button className="mt-1 flex min-h-11 w-full items-center gap-2 rounded-lg px-3 text-left text-sm text-navy hover:bg-slate-50 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary" onClick={() => { setProfileOpen(false); onProfile(); }} role="menuitem" type="button">
                  <UserRound aria-hidden="true" size={17} /> Profile
                </button>
                <button className="flex min-h-11 w-full items-center gap-2 rounded-lg px-3 text-left text-sm text-navy hover:bg-slate-50 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary" onClick={() => { setProfileOpen(false); onLogout(); }} role="menuitem" type="button">
                  <LogOut aria-hidden="true" size={17} /> Sign out
                </button>
              </div>
            )}
          </div>
        </div>
      </div>
    </header>
  );
}
