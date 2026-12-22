import {
  BarChart3,
  Boxes,
  ClipboardList,
  LayoutDashboard,
  MapPin,
  MessageSquareText,
  PackageSearch,
  Settings,
  UsersRound,
  type LucideIcon,
} from "lucide-react";

export type AdminSection = {
  label: string;
  path: string;
  icon: LucideIcon;
};

export const adminSections: AdminSection[] = [
  { label: "Dashboard", path: "/", icon: LayoutDashboard },
  { label: "Complaints", path: "/complaints", icon: ClipboardList },
  { label: "Maintenance Staff", path: "/maintenance-staff", icon: UsersRound },
  { label: "Categories", path: "/categories", icon: Boxes },
  { label: "Locations", path: "/locations", icon: MapPin },
  { label: "Lost & Found", path: "/lost-found", icon: PackageSearch },
  { label: "Feedback", path: "/feedback", icon: MessageSquareText },
  { label: "Reports", path: "/reports", icon: BarChart3 },
  { label: "Settings", path: "/settings", icon: Settings },
];
