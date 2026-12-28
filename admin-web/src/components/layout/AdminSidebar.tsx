import { ChevronLeft, ChevronRight } from "lucide-react";
import { NavLink } from "react-router-dom";
import { adminNavigationGroups } from "../../constants/navigation";

type AdminSidebarProps = {
  mobileOpen: boolean;
  onNavigate: () => void;
  collapsed: boolean;
  isDarkTheme: boolean;
  onCollapseChange: (collapsed: boolean) => void;
};

export default function AdminSidebar({
  mobileOpen,
  onNavigate,
  collapsed,
  isDarkTheme,
  onCollapseChange,
}: AdminSidebarProps) {
  return (
    <>
      {mobileOpen && (
        <button
          aria-label="Close navigation menu"
          className="fixed inset-0 z-40 bg-navy/40 lg:hidden"
          onClick={onNavigate}
          type="button"
        />
      )}
      <aside
        aria-label="Main navigation"
        className={`fixed inset-y-0 left-0 z-50 flex w-[min(18rem,85vw)] flex-col border-r transition-[width,transform] duration-200 lg:translate-x-0 ${isDarkTheme ? "border-white/10 bg-navy text-white" : "border-border bg-white text-navy"} ${mobileOpen ? "translate-x-0" : "-translate-x-full"} ${collapsed ? "lg:w-18" : "lg:w-64"}`}
      >
        <div className={`flex h-16 shrink-0 items-center gap-3 border-b px-5 ${isDarkTheme ? "border-white/10" : "border-border"}`}>
          <img
            alt="UniFix"
            className={`${collapsed ? "size-8" : "size-12"} shrink-0 object-contain`}
            src="/unifix-symbol.png"
          />
          <div className="min-w-0">
            {!collapsed && (
              <p className={`text-xs ${isDarkTheme ? "text-white/75" : "text-secondary"}`}>
                Campus administration
              </p>
            )}
          </div>
        </div>

        <nav aria-label="Admin sections" className="flex-1 overflow-y-auto px-3 py-4">
          {adminNavigationGroups.map((group) => (
            <div className="mb-4" key={group.label}>
              {!collapsed && (
                <p className={`px-3 pb-2 text-xs font-semibold uppercase tracking-wider ${isDarkTheme ? "text-white/70" : "text-secondary"}`}>
                  {group.label}
                </p>
              )}
              <ul className="space-y-1">
                {group.items.map(({ label, path, icon: Icon }) => (
                  <li key={path}>
                    <NavLink
                      aria-label={collapsed ? label : undefined}
                      title={collapsed ? label : undefined}
                      className={({ isActive }) =>
                        `flex min-h-11 items-center gap-3 rounded-lg border-l-2 border-transparent px-3 text-sm font-medium transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-brand-cyan ${
                          isActive ? "border-orange bg-orange text-brand-navy" : isDarkTheme
                            ? "text-white/80 hover:border-white/20 hover:bg-white/10 hover:text-white"
                            : "text-secondary hover:border-border hover:bg-slate-50 hover:text-navy"
                        } ${collapsed ? "justify-center" : ""}`
                      }
                      end={path === "/"}
                      onClick={onNavigate}
                      to={path}
                    >
                      <Icon aria-hidden="true" size={19} strokeWidth={1.8} />
                      {!collapsed && <span>{label}</span>}
                    </NavLink>
                  </li>
                ))}
              </ul>
            </div>
          ))}
        </nav>
        <button
          aria-label={collapsed ? "Expand navigation" : "Collapse navigation"}
          className={`hidden min-h-12 items-center justify-center border-t lg:flex ${isDarkTheme ? "border-white/10 text-white/80 hover:bg-white/10 hover:text-white" : "border-border text-secondary hover:bg-slate-50 hover:text-navy"}`}
          onClick={() => onCollapseChange(!collapsed)}
          type="button"
        >
          {collapsed ? <ChevronRight size={18} /> : <ChevronLeft size={18} />}
        </button>
      </aside>
    </>
  );
}
