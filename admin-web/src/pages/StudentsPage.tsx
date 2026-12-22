import { useEffect, useMemo, useState } from "react";
import { SearchField } from "../components/ui/FormControls";
import PageHeading from "../components/ui/PageHeading";
import Button from "../components/ui/Button";
import Dialog, { ConfirmationModal } from "../components/ui/Dialog";
import { EmptyState, ErrorState, LoadingSkeleton } from "../components/ui/StatePanels";
import { useToast } from "../components/ui/ToastProvider";
import { authErrorMessage } from "../services/authErrors";
import {
  getStudentHistory,
  observeStudentProfiles,
  setStudentActive,
  type StudentHistory,
} from "../services/userService";
import type { User } from "../types/user";

export default function StudentsPage() {
  const [students, setStudents] = useState<User[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [search, setSearch] = useState("");
  const [status, setStatus] = useState<"all" | "active" | "inactive">("all");
  const [selectedUid, setSelectedUid] = useState<string | null>(null);
  const [history, setHistory] = useState<StudentHistory | null>(null);
  const [historyLoading, setHistoryLoading] = useState(false);
  const [historyError, setHistoryError] = useState<string | null>(null);
  const [toggleTarget, setToggleTarget] = useState<User | null>(null);
  const [busy, setBusy] = useState(false);
  const [refreshKey, setRefreshKey] = useState(0);
  const toast = useToast();

  const selected = students.find((student) => student.uid === selectedUid) ?? null;

  function refresh() {
    setLoading(true);
    setError(null);
    setRefreshKey((current) => current + 1);
  }

  useEffect(() => {
    setLoading(true);
    setError(null);
    return observeStudentProfiles((profiles) => {
      setStudents(profiles);
      setLoading(false);
    }, (reason) => {
      setError(authErrorMessage(reason));
      setLoading(false);
    });
  }, [refreshKey]);

  useEffect(() => {
    if (!selectedUid) {
      setHistory(null);
      return;
    }
    let current = true;
    setHistory(null);
    setHistoryError(null);
    setHistoryLoading(true);
    void getStudentHistory(selectedUid).then((result) => {
      if (current) setHistory(result);
    }).catch((reason: unknown) => {
      if (current) setHistoryError(authErrorMessage(reason));
    }).finally(() => {
      if (current) setHistoryLoading(false);
    });
    return () => { current = false; };
  }, [selectedUid]);

  const visible = useMemo(() => {
    const needle = search.trim().toLocaleLowerCase();
    return students.filter((student) => {
      if (status === "active" && !student.isActive) return false;
      if (status === "inactive" && student.isActive) return false;
      if (!needle) return true;
      return [student.name, student.email, student.phone, student.department, student.rollNumber, student.academicYear]
        .some((value) => value?.toLocaleLowerCase().includes(needle));
    });
  }, [search, status, students]);

  async function toggleStudent() {
    if (!toggleTarget || busy) return;
    setBusy(true);
    try {
      await setStudentActive(toggleTarget.uid, !toggleTarget.isActive);
      toast(`Student ${toggleTarget.isActive ? "deactivated" : "activated"}.`);
      setToggleTarget(null);
    } catch (reason) {
      toast(authErrorMessage(reason), "error");
    } finally {
      setBusy(false);
    }
  }

  return (
    <>
      <PageHeading
        description="Search campus student accounts and manage account access."
        title="Students"
      />
      <div className="mb-4 flex flex-col gap-3 sm:flex-row">
        <div className="max-w-xl flex-1">
          <SearchField
            label="Search students"
            onChange={(event) => setSearch(event.target.value)}
            placeholder="Search name, email, roll, department..."
            value={search}
          />
        </div>
        <label className="min-h-12 rounded-lg border border-border bg-white px-3 py-2 text-sm text-navy">
          <span className="sr-only">Status</span>
          <select
            className="h-8 w-full bg-transparent outline-none"
            onChange={(event) => setStatus(event.target.value as "all" | "active" | "inactive")}
            value={status}
          >
            <option value="all">All statuses</option>
            <option value="active">Active</option>
            <option value="inactive">Inactive</option>
          </select>
        </label>
      </div>
      {loading ? <LoadingSkeleton rows={5} />
        : error ? <ErrorState description={error} onRetry={() => void refresh()} title="Student directory unavailable" />
          : visible.length === 0 ? <EmptyState description={search || status !== "all" ? "No students match these filters." : "No student accounts are available."} title="No students" />
            : (
              <section className="overflow-hidden rounded-xl border border-border bg-white">
                <ul className="divide-y divide-border">
                  {visible.map((student) => (
                    <li className="flex flex-wrap items-center justify-between gap-4 p-4 sm:px-5" key={student.uid}>
                      <button className="min-w-0 text-left" onClick={() => setSelectedUid(student.uid)} type="button">
                        <p className="break-words font-semibold text-navy">{student.name}</p>
                        <p className="mt-1 break-words text-sm text-secondary">{student.email}</p>
                        <p className="mt-1 text-xs text-secondary">
                          {[student.department, student.rollNumber, student.academicYear].filter(Boolean).join(" · ") || "Academic details not set"}
                        </p>
                      </button>
                      <div className="flex items-center gap-2">
                        <span className={`rounded-full px-2.5 py-1 text-xs font-medium ${student.isActive ? "bg-green-50 text-green-700" : "bg-slate-100 text-secondary"}`}>
                          {student.isActive ? "Active" : "Inactive"}
                        </span>
                        <Button
                          onClick={() => setToggleTarget(student)}
                          size="small"
                          variant="secondary"
                        >
                          {student.isActive ? "Deactivate" : "Activate"}
                        </Button>
                      </div>
                    </li>
                  ))}
                </ul>
              </section>
            )}
      <Dialog
        footer={<Button onClick={() => setSelectedUid(null)} variant="secondary">Close</Button>}
        onClose={() => setSelectedUid(null)}
        open={selected !== null}
        title={selected?.name ?? "Student details"}
      >
        {selected && (
          <dl className="grid gap-3 text-sm sm:grid-cols-2">
            <div><dt className="text-secondary">Email</dt><dd className="mt-1 break-words font-medium text-navy">{selected.email}</dd></div>
            <div><dt className="text-secondary">Mobile</dt><dd className="mt-1 font-medium text-navy">{selected.phone || "Not set"}</dd></div>
            <div><dt className="text-secondary">Department</dt><dd className="mt-1 font-medium text-navy">{selected.department || "Not set"}</dd></div>
            <div><dt className="text-secondary">Roll number</dt><dd className="mt-1 font-medium text-navy">{selected.rollNumber || "Not set"}</dd></div>
            <div><dt className="text-secondary">Academic year</dt><dd className="mt-1 font-medium text-navy">{selected.academicYear || "Not set"}</dd></div>
            <div><dt className="text-secondary">Status</dt><dd className="mt-1 font-medium text-navy">{selected.isActive ? "Active" : "Inactive"}</dd></div>
          </dl>
        )}
        {selected && (
          <section className="mt-6 border-t border-border pt-5">
            <h3 className="font-semibold text-navy">Report history</h3>
            {historyLoading ? <p className="mt-3 text-sm text-secondary">Loading report history…</p>
              : historyError ? <p className="mt-3 text-sm text-error" role="alert">{historyError}</p>
                : history ? (
                  <div className="mt-4 grid gap-5 sm:grid-cols-3">
                    {([
                      ["Complaints", history.complaints],
                      ["Lost reports", history.lostItems],
                      ["Found reports", history.foundItems],
                    ] as const).map(([label, entries]) => (
                      <div key={label}>
                        <h4 className="text-sm font-semibold text-navy">{label} ({entries.length})</h4>
                        {entries.length === 0 ? <p className="mt-2 text-sm text-secondary">No records.</p> : (
                          <ul className="mt-2 max-h-56 space-y-2 overflow-y-auto text-sm">
                            {entries.map((entry) => (
                              <li className="rounded-lg bg-slate-50 p-3" key={entry.id}>
                                <p className="font-medium text-navy">{entry.reference ? `${entry.reference} · ` : ""}{entry.title}</p>
                                <p className="mt-1 capitalize text-secondary">{entry.status.replaceAll("_", " ")}</p>
                                <time className="mt-1 block text-xs text-secondary">{new Date(entry.createdAt).toLocaleString()}</time>
                              </li>
                            ))}
                          </ul>
                        )}
                      </div>
                    ))}
                  </div>
                ) : null}
          </section>
        )}
      </Dialog>
      <ConfirmationModal
        confirmLabel={toggleTarget?.isActive ? "Deactivate" : "Activate"}
        description={`${toggleTarget?.name ?? "This student"} will ${toggleTarget?.isActive ? "lose UniFix access" : "regain UniFix access"}.`}
        onCancel={() => setToggleTarget(null)}
        onConfirm={() => void toggleStudent()}
        open={toggleTarget !== null}
        title={`${toggleTarget?.isActive ? "Deactivate" : "Activate"} student`}
      />
    </>
  );
}
