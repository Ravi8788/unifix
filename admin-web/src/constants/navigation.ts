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
  UserRound,
  type LucideIcon,
} from "lucide-react";

export type AdminSection = {
  label: string;
  path: string;
  icon: LucideIcon;
};

export type AdminNavigationGroup = {
  label: string;
  items: AdminSection[];
};

export const adminSections: AdminSection[] = [
  { label: "Dashboard", path: "/", icon: LayoutDashboard },
  { label: "Complaints", path: "/complaints", icon: ClipboardList },
  { label: "Students", path: "/students", icon: UsersRound },
  { label: "Maintenance Staff", path: "/maintenance-staff", icon: UsersRound },
  { label: "Categories", path: "/categories", icon: Boxes },
  { label: "Locations", path: "/locations", icon: MapPin },
  { label: "Lost & Found", path: "/lost-found", icon: PackageSearch },
  { label: "Feedback", path: "/feedback", icon: MessageSquareText },
  { label: "Reports", path: "/reports", icon: BarChart3 },
  { label: "Settings", path: "/settings", icon: Settings },
  { label: "Profile", path: "/profile", icon: UserRound },
];

export const adminNavigationGroups: AdminNavigationGroup[] = [
  { label: "Overview", items: [
    { label: "Dashboard", path: "/", icon: LayoutDashboard },
  ] },
  { label: "Operations", items: [
    { label: "Complaints", path: "/complaints", icon: ClipboardList },
    { label: "Lost & Found", path: "/lost-found", icon: PackageSearch },
    { label: "Feedback", path: "/feedback", icon: MessageSquareText },
  ] },
  { label: "Users", items: [
    { label: "Students", path: "/students", icon: UsersRound },
    { label: "Maintenance Staff", path: "/maintenance-staff", icon: UsersRound },
  ] },
  { label: "Campus", items: [
    { label: "Categories", path: "/categories", icon: Boxes },
    { label: "Item Categories", path: "/item-categories", icon: Boxes },
    { label: "Locations", path: "/locations", icon: MapPin },
  ] },
  { label: "Administration", items: [
    { label: "Reports", path: "/reports", icon: BarChart3 },
    { label: "Settings", path: "/settings", icon: Settings },
    { label: "Profile", path: "/profile", icon: UserRound },
  ] },
];
