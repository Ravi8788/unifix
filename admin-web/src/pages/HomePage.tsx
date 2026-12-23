import { useMemo } from "react";
import { useNavigate } from "react-router-dom";
import { Activity, ClipboardCheck, Clock3, ListTodo, RotateCcw, ShieldCheck } from "lucide-react";
import { PriorityBadge, StatusBadge } from "../components/ui/StatusBadge";
import PageHeading from "../components/ui/PageHeading";
import StatCard from "../components/ui/StatCard";
import { ErrorState, LoadingSkeleton } from "../components/ui/StatePanels";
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
  const { complaints, categories, locations, loading, error, retry } = useAdminData();
  const overview = useAdminMetrics();
  const navigate = useNavigate();
  const complaintMetrics = useMemo(() => {
    const count = (status: ComplaintStatus) =>
      complaints.filter((complaint) => complaint.status === status).length;
    return {
      total: complaints.length,
      pending: count("submitted") + count("under_review") + count("assigned"),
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
  const maxStatus = Math.max(1, ...complaintMetrics.statusCounts.map(({ count }) => count));
  const maxCategory = Math.max(1, ...complaintMetrics.categoryCounts.map(({ count }) => count));
  const recent = complaints.slice(0, 6);
  const shown = (value: number) => dashboardLoading ? "…" : dashboardError ? "—" : String(value);
  const statusCount = (status: ComplaintStatus) =>
    complaintMetrics.statusCounts.find((row) => row.status === status)?.count ?? 0;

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
      <section aria-label="Campus overview" className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
        <StatCard helper="All submitted reports" icon={ListTodo} label="Total complaints" value={shown(complaintMetrics.total)} />
        <StatCard helper="Submitted complaints" icon={Clock3} label="Pending" value={shown(statusCount("submitted"))} />
        <StatCard helper="Awaiting administrator review" icon={ClipboardCheck} label="Under review" value={shown(statusCount("under_review"))} />
        <StatCard helper="Waiting for staff work" icon={Activity} label="Assigned" value={shown(statusCount("assigned"))} />
        <StatCard helper="Currently being handled" icon={Activity} label="In progress" value={shown(complaintMetrics.inProgress)} />
        <StatCard helper="Resolved and awaiting closure" icon={ShieldCheck} label="Resolved" value={shown(statusCount("resolved"))} />
        <StatCard helper="Confirmed completed reports" icon={ShieldCheck} label="Closed" value={shown(statusCount("closed"))} />
        <StatCard helper="Rejected reports" icon={ClipboardCheck} label="Rejected" value={shown(statusCount("rejected"))} />
        <StatCard helper="Active campus accounts" icon={ShieldCheck} label="Active students" value={shown(overview.metrics.activeStudents)} />
        <StatCard helper="Eligible for assignments" icon={Activity} label="Active maintenance staff" value={shown(overview.metrics.activeStaff)} />
        <StatCard helper="All submitted lost reports" icon={ListTodo} label="Lost reports" value={shown(overview.metrics.lostReports)} />
        <StatCard helper="All submitted found reports" icon={ListTodo} label="Found reports" value={shown(overview.metrics.foundReports)} />
        <StatCard helper="Awaiting physical handover" icon={Clock3} label="Pending handovers" value={shown(overview.metrics.pendingHandovers)} />
        <StatCard helper="Pending or awaiting more evidence" icon={ClipboardCheck} label="Ownership claims" value={shown(overview.metrics.pendingClaims)} />
        <StatCard helper="Physical returns confirmed" icon={ShieldCheck} label="Returned items" value={shown(overview.metrics.returnedItems)} />
        <StatCard helper="Submitted student ratings" icon={Activity} label="Student feedback" value={shown(overview.metrics.feedbackCount)} />
      </section>

      {dashboardLoading ? (
        <div className="mt-8"><LoadingSkeleton rows={3} /></div>
      ) : dashboardError ? null : (
        <section className="mt-8 grid gap-5 xl:grid-cols-2">
          <article className="rounded-xl border border-border bg-white p-5 sm:p-6">
            <h2 className="text-base font-semibold text-navy">Complaints by status</h2>
            <div className="mt-5 space-y-4">
              {complaintMetrics.statusCounts.map(({ status, count }) => (
                <div className="grid grid-cols-[7rem_1fr_2rem] items-center gap-3" key={status}>
                  <span className="text-sm capitalize text-secondary">{status.replaceAll("_", " ")}</span>
                  <div aria-label={`${count} ${status.replaceAll("_", " ")} complaints`} className="h-2.5 overflow-hidden rounded-full bg-slate-100">
                    <div className="h-full rounded-full bg-primary" style={{ width: `${count / maxStatus * 100}%` }} />
                  </div>
                  <span className="text-right text-sm font-semibold text-navy">{count}</span>
                </div>
              ))}
            </div>
          </article>
          <article className="rounded-xl border border-border bg-white p-5 sm:p-6">
            <h2 className="text-base font-semibold text-navy">Top categories</h2>
            {complaintMetrics.categoryCounts.length === 0 ? (
              <p className="mt-5 text-sm text-secondary">No categorized complaints yet.</p>
            ) : (
              <div className="mt-5 space-y-4">
                {complaintMetrics.categoryCounts.map(({ label, count }) => (
                  <div className="grid grid-cols-[minmax(0,8rem)_1fr_2rem] items-center gap-3" key={label}>
                    <span className="truncate text-sm text-secondary">{label}</span>
                    <div aria-label={`${count} complaints in ${label}`} className="h-2.5 overflow-hidden rounded-full bg-slate-100">
                      <div className="h-full rounded-full bg-brand-cyan" style={{ width: `${count / maxCategory * 100}%` }} />
                    </div>
                    <span className="text-right text-sm font-semibold text-navy">{count}</span>
                  </div>
                ))}
              </div>
            )}
          </article>
        </section>
      )}

      <section className="mt-8 overflow-hidden rounded-xl border border-border bg-white">
        <div className="flex flex-wrap items-center justify-between gap-3 border-b border-border px-4 py-4 sm:px-5">
          <div>
            <h2 className="text-base font-semibold text-navy">Recent complaints</h2>
            <p className="mt-1 text-sm text-secondary">Latest records across all statuses.</p>
          </div>
          <button className="min-h-11 rounded-lg px-3 text-sm font-semibold text-primary hover:bg-blue-50 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary" onClick={() => navigate("/complaints")} type="button">
            View all
          </button>
        </div>
        {dashboardLoading ? <div className="p-5"><LoadingSkeleton rows={3} /></div> : dashboardError ? null : recent.length === 0 ? (
          <div className="p-6 text-center text-sm text-secondary">No complaints have been submitted.</div>
        ) : (
          <>
            <div className="hidden overflow-x-auto md:block">
              <table className="w-full min-w-[780px] text-left text-sm">
                <thead className="bg-slate-50 text-xs uppercase text-secondary"><tr>
                  {["Reference", "Title", "Category", "Location", "Priority", "Status", "Date"].map((item) => <th className="px-4 py-3 font-semibold" key={item}>{item}</th>)}
                </tr></thead>
                <tbody className="divide-y divide-border">
                  {recent.map((complaint) => (
                    <tr className="cursor-pointer hover:bg-slate-50" key={complaint.complaintId} onClick={() => navigate(`/complaints/${complaint.complaintId}`)}>
                      <td className="px-4 py-4 font-semibold text-primary">{complaint.complaintReference}</td>
                      <td className="max-w-56 truncate px-4 py-4">{complaint.title}</td>
                      <td className="px-4 py-4">{categoryLabels.get(complaint.categoryId) ?? "—"}</td>
                      <td className="px-4 py-4">{locationLabels.get(complaint.locationId) ?? "—"}</td>
                      <td className="px-4 py-4"><PriorityBadge priority={complaint.priority} /></td>
                      <td className="px-4 py-4"><StatusBadge status={complaint.status} /></td>
                      <td className="px-4 py-4">{dateLabel(complaint.createdAt)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <div className="divide-y divide-border md:hidden">
              {recent.map((complaint) => (
                <button className="block min-h-11 w-full p-4 text-left hover:bg-slate-50 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-primary" key={complaint.complaintId} onClick={() => navigate(`/complaints/${complaint.complaintId}`)} type="button">
                  <span className="flex flex-wrap items-center justify-between gap-2">
                    <span className="font-semibold text-primary">{complaint.complaintReference}</span>
                    <StatusBadge status={complaint.status} />
                  </span>
                  <span className="mt-2 block font-medium text-navy">{complaint.title}</span>
                  <span className="mt-2 flex flex-wrap items-center gap-2 text-xs text-secondary">
                    {categoryLabels.get(complaint.categoryId) ?? "—"} · {locationLabels.get(complaint.locationId) ?? "—"} · {dateLabel(complaint.createdAt)}
                    <PriorityBadge priority={complaint.priority} />
                  </span>
                </button>
              ))}
            </div>
          </>
        )}
      </section>
    </>
  );
}
