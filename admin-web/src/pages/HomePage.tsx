import { useMemo } from "react";
import { useNavigate } from "react-router-dom";
import { Activity, ArrowRight, Clock3, ListTodo, RotateCcw, ShieldCheck } from "lucide-react";
import Button from "../components/ui/Button";
import PageHeading from "../components/ui/PageHeading";
import { PriorityBadge, StatusBadge } from "../components/ui/StatusBadge";
import StatCard from "../components/ui/StatCard";
import { ErrorState, LoadingSkeleton } from "../components/ui/StatePanels";
import { useAuth } from "../context/AuthContext";
import { useAdminData } from "../hooks/useAdminData";
import { useAdminMetrics } from "../hooks/useAdminMetrics";
import type { ComplaintStatus } from "../types/complaint";

const statuses: ComplaintStatus[] = [
  "submitted", "under_review", "assigned", "in_progress", "resolved", "closed", "rejected",
];

function dateLabel(value: number) {
  return value ? new Date(value).toLocaleDateString() : "—";
}

export default function HomePage() {
  const { profile } = useAuth();
  const { complaints, categories, locations, loading, error, retry } = useAdminData();
  const overview = useAdminMetrics();
  const navigate = useNavigate();
  const complaintMetrics = useMemo(() => {
    const count = (status: ComplaintStatus) =>
      complaints.filter((complaint) => complaint.status === status).length;
    return {
      total: complaints.length,
      pending: count("submitted") + count("under_review"),
      inProgress: count("in_progress"),
      resolved: count("resolved") + count("closed"),
      needsAttention: complaints.filter((complaint) =>
        complaint.status === "submitted"
        || complaint.status === "under_review" && complaint.verifiedAt == null).length,
      statusCounts: statuses.map((status) => ({ status, count: count(status) })),
      categoryCounts: categories.map((category) => ({
        label: category.label,
        count: complaints.filter((complaint) => complaint.categoryId === category.id).length,
      })).filter((category) => category.count > 0).sort((a, b) => b.count - a.count).slice(0, 5),
    };
  }, [complaints, categories]);
  const dashboardLoading = loading || overview.loading;
  const dashboardError = error ?? overview.error;
  const categoryLabels = useMemo(
    () => new Map(categories.map((item) => [item.id, item.label])),
    [categories],
  );
  const locationLabels = useMemo(
    () => new Map(locations.map((item) => [item.id, item.label])),
    [locations],
  );
  const recent = useMemo(
    () => [...complaints].sort((left, right) => right.createdAt - left.createdAt).slice(0, 5),
    [complaints],
  );
  const needsAttention = useMemo(
    () => complaints
      .filter((complaint) => complaint.status === "submitted"
        || complaint.status === "under_review" && complaint.verifiedAt == null)
      .sort((left, right) => right.createdAt - left.createdAt)
      .slice(0, 4),
    [complaints],
  );
  const maxStatus = Math.max(1, ...complaintMetrics.statusCounts.map(({ count }) => count));
  const maxCategory = Math.max(1, ...complaintMetrics.categoryCounts.map(({ count }) => count));
  const shown = (value: number) => dashboardLoading ? "…" : dashboardError ? "—" : String(value);

  return (
    <>
      <PageHeading description="A live overview of campus reports and response." title="Dashboard" />
      {dashboardError && <ErrorState description={dashboardError} title="Dashboard data unavailable" />}
      {dashboardError && (
        <button
          className="mt-3 inline-flex min-h-11 items-center gap-2 rounded-lg border border-border px-4 text-sm font-semibold text-navy hover:bg-slate-50"
          onClick={() => { retry(); overview.retry(); }}
          type="button"
        >
          <RotateCcw aria-hidden="true" size={16} /> Retry
        </button>
      )}

      <section className="dashboard-welcome relative mb-6 overflow-hidden rounded-welcome border border-border px-5 py-6 sm:px-7">
        <p className="text-xs font-semibold uppercase tracking-[0.16em] text-primary">Campus overview</p>
        <h2 className="mt-2 text-2xl font-bold tracking-tight text-navy">
          Welcome back{profile?.name ? `, ${profile.name}` : ""}
        </h2>
        <p className="mt-2 max-w-xl text-sm leading-6 text-secondary">
          Campus reports and response activity at a glance.
        </p>
        <div className="relative z-10 mt-5 flex flex-wrap gap-2">
          <Button onClick={() => navigate("/complaints")} size="small">
            Review complaints <ArrowRight aria-hidden="true" size={16} />
          </Button>
          <Button onClick={() => navigate("/lost-found")} size="small" variant="secondary">
            Lost &amp; Found
          </Button>
        </div>
        <svg
          aria-hidden="true"
          className="pointer-events-none absolute -right-2 bottom-0 hidden h-full w-72 text-primary/15 sm:block"
          fill="none"
          viewBox="0 0 288 120"
        >
          <path d="M8 106h268M34 106V55l37-22 38 22v51m-36 0V70h16v36m38 0V43l42-24 42 24v63m-62-37h16v18h-16zm31 0h16v18h-16zm31 0h16v18h-16z" stroke="currentColor" strokeWidth="2" />
          <path d="m22 55 49-29 49 29m-36-12 62-35 62 35m15 72c-42-15-72-14-108 0" stroke="currentColor" strokeWidth="2" />
        </svg>
      </section>

      <section aria-label="Complaint overview" className="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
        <StatCard helper="All submitted reports" icon={ListTodo} label="Total complaints" value={shown(complaintMetrics.total)} />
        <StatCard helper="Submitted or awaiting review" icon={Clock3} label="Pending" value={shown(complaintMetrics.pending)} />
        <StatCard helper="Currently being handled" icon={Activity} label="In progress" value={shown(complaintMetrics.inProgress)} />
        <StatCard helper="Resolved or closed reports" icon={ShieldCheck} label="Resolved" value={shown(complaintMetrics.resolved)} />
      </section>

      {dashboardLoading ? <div className="mt-6"><LoadingSkeleton rows={4} /></div>
        : dashboardError ? null : (
          <section className="mt-6 grid items-start gap-4 xl:grid-cols-[minmax(0,1.15fr)_minmax(20rem,0.85fr)]">
            <div className="grid gap-4 lg:grid-cols-2 xl:grid-cols-1">
              <article className="rounded-xl border border-border bg-white p-5 shadow-card sm:p-6">
                <h2 className="text-lg font-semibold text-navy">Complaints by status</h2>
                <div className="mt-5 space-y-4">
                  {complaintMetrics.statusCounts.map(({ status, count }) => (
                    <div className="grid grid-cols-[minmax(6rem,8rem)_1fr_2rem] items-center gap-3" key={status}>
                      <span className="text-sm capitalize text-secondary">{status.replaceAll("_", " ")}</span>
                      <div aria-label={`${count} ${status.replaceAll("_", " ")} complaints`} className="h-2.5 overflow-hidden rounded-full bg-slate-100">
                        <div className="h-full rounded-full bg-primary" style={{ width: `${count / maxStatus * 100}%` }} />
                      </div>
                      <span className="text-right text-sm font-semibold text-navy">{count}</span>
                    </div>
                  ))}
                </div>
              </article>

              <article className="rounded-xl border border-border bg-white p-5 shadow-card sm:p-6">
                <h2 className="text-lg font-semibold text-navy">Top categories</h2>
                {complaintMetrics.categoryCounts.length === 0 ? (
                  <p className="mt-5 text-sm text-secondary">No categorized complaints yet.</p>
                ) : (
                  <div className="mt-5 space-y-4">
                    {complaintMetrics.categoryCounts.map(({ label, count }) => (
                      <div className="grid grid-cols-[minmax(0,8rem)_1fr_2rem] items-center gap-3" key={label}>
                        <span className="truncate text-sm text-secondary">{label}</span>
                        <div aria-label={`${count} complaints in ${label}`} className="h-2.5 overflow-hidden rounded-full bg-slate-100">
                          <div className="h-full rounded-full bg-orange" style={{ width: `${count / maxCategory * 100}%` }} />
                        </div>
                        <span className="text-right text-sm font-semibold text-navy">{count}</span>
                      </div>
                    ))}
                  </div>
                )}
              </article>
            </div>

            <div className="grid gap-4">
              <article className="overflow-hidden rounded-xl border border-border bg-white shadow-card">
                <div className="flex flex-wrap items-center justify-between gap-3 border-b border-border px-4 py-4 sm:px-5">
                  <div>
                    <h2 className="text-lg font-semibold text-navy">Recent activity</h2>
                    <p className="mt-1 text-sm text-secondary">Latest complaint updates from campus.</p>
                  </div>
                  <button className="min-h-11 rounded-lg px-3 text-sm font-semibold text-primary hover:bg-blue-50 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary" onClick={() => navigate("/complaints")} type="button">
                    View all
                  </button>
                </div>
                {recent.length === 0 ? (
                  <p className="p-5 text-sm text-secondary">No complaints have been submitted.</p>
                ) : (
                  <ul className="divide-y divide-border">
                    {recent.map((complaint) => (
                      <li key={complaint.complaintId}>
                        <button className="w-full p-4 text-left transition-colors hover:bg-slate-50 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-primary sm:px-5" onClick={() => navigate(`/complaints/${complaint.complaintId}`)} type="button">
                          <span className="flex flex-wrap items-center justify-between gap-2">
                            <span className="font-semibold text-primary">{complaint.complaintReference}</span>
                            <StatusBadge status={complaint.status} />
                          </span>
                          <span className="mt-2 block break-words font-medium text-navy">{complaint.title}</span>
                          <span className="mt-2 flex flex-wrap items-center gap-2 text-xs text-secondary">
                            {categoryLabels.get(complaint.categoryId) ?? "—"} · {locationLabels.get(complaint.locationId) ?? "—"} · {dateLabel(complaint.createdAt)}
                            <PriorityBadge priority={complaint.priority} />
                          </span>
                        </button>
                      </li>
                    ))}
                  </ul>
                )}
              </article>

              <article className="rounded-xl border border-border bg-white p-5 shadow-card sm:p-6">
                <div className="flex items-start justify-between gap-3">
                  <div>
                    <h2 className="text-lg font-semibold text-navy">Needs attention</h2>
                    <p className="mt-1 text-sm text-secondary">Records waiting for admin review.</p>
                  </div>
                  <span className="rounded-full bg-warning-soft px-3 py-1 text-sm font-semibold text-warning">
                    {complaintMetrics.needsAttention}
                  </span>
                </div>
                {needsAttention.length === 0 ? (
                  <p className="mt-4 text-sm text-secondary">No complaints are waiting for review.</p>
                ) : (
                  <ul className="mt-4 divide-y divide-border">
                    {needsAttention.map((complaint) => (
                      <li key={complaint.complaintId}>
                        <button className="flex min-h-12 w-full items-center justify-between gap-3 py-3 text-left hover:text-primary focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary" onClick={() => navigate(`/complaints/${complaint.complaintId}`)} type="button">
                          <span className="min-w-0">
                            <span className="block truncate text-sm font-semibold text-navy">{complaint.title}</span>
                            <span className="mt-1 block text-xs text-secondary">{complaint.complaintReference}</span>
                          </span>
                          <StatusBadge status={complaint.status} />
                        </button>
                      </li>
                    ))}
                  </ul>
                )}
                <div className="mt-3 border-t border-border pt-3">
                  <button className="flex min-h-11 w-full items-center justify-between gap-3 rounded-lg px-2 text-left text-sm hover:bg-slate-50 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary" onClick={() => navigate("/lost-found?tab=claims")} type="button">
                    <span className="flex items-center gap-2 text-navy"><Clock3 aria-hidden="true" className="text-primary" size={17} /> Pending ownership claims</span>
                    <span className="font-semibold text-primary">{shown(overview.metrics.pendingClaims)}</span>
                  </button>
                </div>
              </article>
            </div>
          </section>
        )}
    </>
  );
}
