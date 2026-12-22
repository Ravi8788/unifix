import { useMemo, useState } from "react";
import { useNavigate } from "react-router-dom";
import { FilterControl, SearchField } from "../components/ui/FormControls";
import PageHeading from "../components/ui/PageHeading";
import Button from "../components/ui/Button";
import { PriorityBadge, StatusBadge } from "../components/ui/StatusBadge";
import { EmptyState, ErrorState, LoadingSkeleton } from "../components/ui/StatePanels";
import { useAdminData } from "../hooks/useAdminData";
import type { ComplaintStatus } from "../types/complaint";

const statuses: ComplaintStatus[] = [
  "submitted", "under_review", "assigned", "in_progress", "resolved", "closed", "rejected",
];
const pageSize = 10;

function day(value: number) {
  return value ? new Date(value).toLocaleDateString() : "—";
}

export default function ComplaintsPage() {
  const { complaints, categories, locations, staff, loading, error } = useAdminData();
  const navigate = useNavigate();
  const [search, setSearch] = useState("");
  const [status, setStatus] = useState("");
  const [priority, setPriority] = useState("");
  const [category, setCategory] = useState("");
  const [location, setLocation] = useState("");
  const [staffId, setStaffId] = useState("");
  const [from, setFrom] = useState("");
  const [to, setTo] = useState("");
  const [page, setPage] = useState(0);
  const categoryLabels = useMemo(() => new Map(categories.map((item) => [item.id, item.label])), [categories]);
  const locationLabels = useMemo(() => new Map(locations.map((item) => [item.id, item.label])), [locations]);
  const staffLabels = useMemo(() => new Map(staff.map((item) => [item.uid, item.name])), [staff]);

  const filtered = useMemo(() => {
    const needle = search.trim().toLowerCase();
    const after = from ? new Date(`${from}T00:00:00`).getTime() : Number.NEGATIVE_INFINITY;
    const before = to ? new Date(`${to}T23:59:59.999`).getTime() : Number.POSITIVE_INFINITY;
    return complaints.filter((item) =>
      (!needle || item.complaintReference.toLowerCase().includes(needle) || item.title.toLowerCase().includes(needle))
      && (!status || item.status === status)
      && (!priority || item.priority === priority)
      && (!category || item.categoryId === category)
      && (!location || item.locationId === location)
      && (!staffId || item.assignedStaffId === staffId)
      && item.createdAt >= after && item.createdAt <= before);
  }, [complaints, search, status, priority, category, location, staffId, from, to]);

  const pageCount = Math.max(1, Math.ceil(filtered.length / pageSize));
  const currentPage = Math.min(page, pageCount - 1);
  const visible = filtered.slice(currentPage * pageSize, (currentPage + 1) * pageSize);

  function resetFilters() {
    setSearch("");
    setStatus("");
    setPriority("");
    setCategory("");
    setLocation("");
    setStaffId("");
    setFrom("");
    setTo("");
    setPage(0);
  }

  const statusOptions = statuses.map((value) => ({ value, label: value.replaceAll("_", " ") }));

  return (
    <>
      <PageHeading description="Search, filter, and review campus reports." title="Complaints" />
      <section aria-label="Complaint filters" className="rounded-xl border border-border bg-white p-4 sm:p-5">
        <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
          <SearchField label="Search reference or title" onChange={(event) => { setSearch(event.target.value); setPage(0); }} placeholder="Reference or title" value={search} />
          <FilterControl label="Status" onChange={(event) => { setStatus(event.target.value); setPage(0); }} options={statusOptions} value={status} />
          <FilterControl label="Priority" onChange={(event) => { setPriority(event.target.value); setPage(0); }} options={["low", "medium", "high"].map((value) => ({ value, label: value }))} value={priority} />
          <FilterControl label="Category" onChange={(event) => { setCategory(event.target.value); setPage(0); }} options={categories.map(({ id, label }) => ({ value: id, label }))} value={category} />
          <FilterControl label="Location" onChange={(event) => { setLocation(event.target.value); setPage(0); }} options={locations.map(({ id, label }) => ({ value: id, label }))} value={location} />
          <FilterControl label="Staff member" onChange={(event) => { setStaffId(event.target.value); setPage(0); }} options={staff.map((item) => ({ value: item.uid, label: item.name }))} value={staffId} />
          <label className="block space-y-1 text-xs font-medium text-secondary">From date<input className="min-h-12 w-full rounded-lg border border-border px-3 text-sm text-navy focus:border-primary focus:outline-none focus:ring-2 focus:ring-primary/20" onChange={(event) => { setFrom(event.target.value); setPage(0); }} type="date" value={from} /></label>
          <label className="block space-y-1 text-xs font-medium text-secondary">To date<input className="min-h-12 w-full rounded-lg border border-border px-3 text-sm text-navy focus:border-primary focus:outline-none focus:ring-2 focus:ring-primary/20" onChange={(event) => { setTo(event.target.value); setPage(0); }} type="date" value={to} /></label>
        </div>
        <div className="mt-4 flex flex-wrap items-center justify-between gap-3">
          <p aria-live="polite" className="text-sm text-secondary">{filtered.length} complaint{filtered.length === 1 ? "" : "s"}</p>
          <Button onClick={resetFilters} size="small" variant="secondary">Clear filters</Button>
        </div>
      </section>

      <section className="mt-5 overflow-hidden rounded-xl border border-border bg-white">
        {loading ? <div className="p-5"><LoadingSkeleton rows={5} /></div>
          : error ? <ErrorState description={error} title="Could not load complaints" />
            : filtered.length === 0 ? <EmptyState description="Try adjusting the search or filters." title="No matching complaints" />
              : (
                <>
                  <div className="hidden overflow-x-auto lg:block">
                    <table className="w-full min-w-[1050px] text-left text-sm">
                      <thead className="bg-slate-50 text-xs uppercase text-secondary"><tr>
                        {["Reference", "Title", "Category", "Location", "Priority", "Status", "Staff", "Date", "Action"].map((label) => <th className="px-3 py-3 font-semibold" key={label}>{label}</th>)}
                      </tr></thead>
                      <tbody className="divide-y divide-border">
                        {visible.map((item) => (
                          <tr className="hover:bg-slate-50" key={item.complaintId}>
                            <td className="px-3 py-4 font-semibold text-primary">{item.complaintReference}</td>
                            <td className="max-w-52 truncate px-3 py-4 font-medium text-navy">{item.title}</td>
                            <td className="px-3 py-4">{categoryLabels.get(item.categoryId) ?? "—"}</td>
                            <td className="px-3 py-4">{locationLabels.get(item.locationId) ?? "—"}</td>
                            <td className="px-3 py-4"><PriorityBadge priority={item.priority} /></td>
                            <td className="px-3 py-4"><StatusBadge status={item.status} /></td>
                            <td className="px-3 py-4">{item.assignedStaffId ? staffLabels.get(item.assignedStaffId) ?? "—" : "Unassigned"}</td>
                            <td className="px-3 py-4">{day(item.createdAt)}</td>
                            <td className="px-3 py-4"><Button onClick={() => navigate(`/complaints/${item.complaintId}`)} size="small" variant="secondary">Details</Button></td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                  <div className="divide-y divide-border lg:hidden">
                    {visible.map((item) => (
                      <article className="space-y-3 p-4" key={item.complaintId}>
                        <div className="flex flex-wrap items-center justify-between gap-2">
                          <span className="font-semibold text-primary">{item.complaintReference}</span><StatusBadge status={item.status} />
                        </div>
                        <h2 className="font-semibold text-navy">{item.title}</h2>
                        <p className="text-sm text-secondary">{categoryLabels.get(item.categoryId) ?? "—"} · {locationLabels.get(item.locationId) ?? "—"}</p>
                        <div className="flex flex-wrap items-center justify-between gap-3">
                          <span className="flex items-center gap-2"><PriorityBadge priority={item.priority} /><span className="text-xs text-secondary">{day(item.createdAt)}</span></span>
                          <Button onClick={() => navigate(`/complaints/${item.complaintId}`)} size="small" variant="secondary">Details</Button>
                        </div>
                      </article>
                    ))}
                  </div>
                  <div className="flex flex-wrap items-center justify-between gap-3 border-t border-border px-4 py-3">
                    <p className="text-sm text-secondary">Page {currentPage + 1} of {pageCount}</p>
                    <div className="flex gap-2">
                      <Button disabled={currentPage === 0} onClick={() => setPage(currentPage - 1)} size="small" variant="secondary">Previous</Button>
                      <Button disabled={currentPage + 1 >= pageCount} onClick={() => setPage(currentPage + 1)} size="small" variant="secondary">Next</Button>
                    </div>
                  </div>
                </>
              )}
      </section>
    </>
  );
}
