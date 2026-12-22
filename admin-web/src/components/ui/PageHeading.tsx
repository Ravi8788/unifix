import { ChevronRight } from "lucide-react";
import type { ReactNode } from "react";
import { Link, useLocation } from "react-router-dom";
import { adminSections } from "../../constants/navigation";

function titleFor(path: string): string {
  return adminSections.find((section) => section.path === path)?.label ?? "Page";
}

export function Breadcrumbs() {
  const { pathname } = useLocation();
  const currentTitle = titleFor(pathname);

  return (
    <nav aria-label="Breadcrumb" className="flex items-center gap-2 text-sm text-secondary">
      <Link className="rounded-sm hover:text-primary focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary" to="/">
        Home
      </Link>
      {pathname !== "/" && (
        <>
          <ChevronRight aria-hidden="true" size={15} />
          <span aria-current="page" className="font-medium text-navy">
            {currentTitle}
          </span>
        </>
      )}
    </nav>
  );
}

type PageHeadingProps = {
  title: string;
  description?: string;
  actions?: ReactNode;
};

export default function PageHeading({ title, description, actions }: PageHeadingProps) {
  return (
    <div className="mb-6 flex flex-col gap-4 sm:flex-row sm:items-end sm:justify-between">
      <div className="min-w-0">
        <div className="mb-2">
          <Breadcrumbs />
        </div>
        <h1 className="text-2xl font-bold tracking-tight text-navy sm:text-3xl">{title}</h1>
        {description && <p className="mt-2 max-w-3xl text-sm leading-6 text-secondary">{description}</p>}
      </div>
      {actions && <div className="flex shrink-0 flex-wrap gap-2">{actions}</div>}
    </div>
  );
}
