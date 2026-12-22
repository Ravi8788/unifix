import { useCallback, useEffect, useMemo, useState, type FormEvent } from "react";
import { useNavigate, useParams } from "react-router-dom";
import { serverTimestamp } from "@firebase/database";
import { auth } from "../config/firebase";
import Button from "../components/ui/Button";
import Dialog, { ConfirmationModal } from "../components/ui/Dialog";
import PageHeading from "../components/ui/PageHeading";
import { PriorityBadge, StatusBadge } from "../components/ui/StatusBadge";
import { ErrorState, InlineLoading } from "../components/ui/StatePanels";
import { useToast } from "../components/ui/ToastProvider";
import { useAdminData } from "../hooks/useAdminData";
import { authErrorMessage } from "../services/authErrors";
import {
  applyComplaintAction,
  getUser,
  observeComplaint,
  observeComplaintHistory,
  type ComplaintAction,
} from "../services/complaintService";
import type { Complaint, ComplaintStatus, ComplaintUpdate } from "../types/complaint";
import type { User } from "../types/user";

type DialogMode = "reject" | "assign" | "reassign" | null;
type ConfirmAction = { action: ComplaintAction; staff?: User } | null;

function dateTime(timestamp?: number) {
  return timestamp ? new Date(timestamp).toLocaleString() : "—";
}

export default function ComplaintDetailsPage() {
  const { complaintId = "" } = useParams();
  const navigate = useNavigate();
  const toast = useToast();
  const { categories, locations, staff, complaints } = useAdminData();
  const [complaint, setComplaint] = useState<Complaint | null>(null);
  const [student, setStudent] = useState<User | null>(null);
  const [history, setHistory] = useState<ComplaintUpdate[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [mode, setMode] = useState<DialogMode>(null);
  const [reason, setReason] = useState("");
  const [selectedStaff, setSelectedStaff] = useState("");
  const [confirm, setConfirm] = useState<ConfirmAction>(null);
  const [busy, setBusy] = useState(false);

  const categoryLabel = useMemo(
    () => categories.find((item) => item.id === complaint?.categoryId)?.label ?? "—",
    [categories, complaint?.categoryId],
  );
  const locationLabel = useMemo(
    () => locations.find((item) => item.id === complaint?.locationId)?.label ?? "—",
    [locations, complaint?.locationId],
  );
  const activeStaff = staff.filter((item) => item.isActive && item.role === "staff");

  const loadStudent = useCallback(async (uid: string) => {
    try {
      const profile = await getUser(uid);
      setStudent(profile);
    } catch (reason) {
      setError(authErrorMessage(reason));
    }
  }, []);

  useEffect(() => {
    setLoading(true);
    setError(null);
    const stopComplaint = observeComplaint(complaintId, (record) => {
      setComplaint(record);
      setLoading(false);
      if (!record) {
        setError("This complaint could not be found or is no longer available.");
        setStudent(null);
      } else {
        void loadStudent(record.studentId);
      }
    }, (reason) => {
      setLoading(false);
      setError(authErrorMessage(reason));
    });
    const stopHistory = observeComplaintHistory(complaintId, setHistory, (reason) => {
      setError(authErrorMessage(reason));
    });
    return () => {
      stopComplaint();
      stopHistory();
    };
  }, [complaintId, loadStudent]);

  async function runAction(action: ComplaintAction, values?: { reason?: string; staff?: User }) {
    if (!complaint || busy) return;
    setBusy(true);
    try {
      let nextStatus: ComplaintStatus = complaint.status;
      let fields: Record<string, unknown> = {};
      let notes = "";
      let summary = "";
      switch (action) {
        case "review":
          nextStatus = "under_review";
          fields = { reviewedAt: serverTimestamp() };
          notes = "Complaint moved to under review.";
          summary = "Complaint review started.";
          break;
        case "verify":
          fields = {
            verifiedAt: serverTimestamp(),
            verifiedBy: auth.currentUser?.uid,
          };
          if (!fields.verifiedBy) throw new Error("database/permission-denied");
          notes = "Complaint verified for assignment.";
          summary = "Complaint verified.";
          break;
        case "reject":
          nextStatus = "rejected";
          notes = values?.reason?.trim() ?? "";
          fields = {
            rejectionReason: notes,
            rejectedAt: serverTimestamp(),
            rejectedBy: auth.currentUser?.uid,
          };
          if (!fields.rejectedBy) throw new Error("database/permission-denied");
          summary = "Complaint rejected with a reason.";
          break;
        case "assign":
        case "reassign": {
          const staffMember = values?.staff;
          if (!staffMember?.isActive || staffMember.role !== "staff") {
            throw new Error("database/permission-denied");
          }
          nextStatus = "assigned";
          fields = {
            assignedStaffId: staffMember.uid,
            assignedStaffName: staffMember.name,
            assignedAt: serverTimestamp(),
            ...(action === "reassign" ? { acceptedAt: null } : {}),
          };
          notes = action === "reassign"
            ? `Reassigned to ${staffMember.name}. Reason: ${values?.reason?.trim() ?? ""}`
            : `Assigned to ${staffMember.name}.`;
          summary = notes;
          break;
        }
        case "close":
          nextStatus = "closed";
          fields = { closedAt: serverTimestamp() };
          notes = "Complaint closed by an administrator.";
          summary = "Complaint closed.";
          break;
      }
      await applyComplaintAction(
        complaint,
        nextStatus,
        fields,
        notes,
        { action: `complaint_${action === "review" ? "review_started" : action}`, summary },
      );
      toast("Complaint updated.");
      setMode(null);
      setConfirm(null);
      setReason("");
      setSelectedStaff("");
    } catch (reason) {
      toast(authErrorMessage(reason), "error");
    } finally {
      setBusy(false);
    }
  }

  function submitDialog(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (mode === "reject") {
      const trimmed = reason.trim();
      if (trimmed.length < 5 || trimmed.length > 500) {
        toast("Enter a rejection reason between 5 and 500 characters.", "error");
        return;
      }
      setMode(null);
      setConfirm({ action: "reject" });
      return;
    }
    if (mode === "assign" || mode === "reassign") {
      if (mode === "reassign") {
        const trimmed = reason.trim();
        if (trimmed.length < 5 || trimmed.length > 500) {
          toast("Enter a reassignment reason between 5 and 500 characters.", "error");
          return;
        }
      }
      const member = activeStaff.find((item) => item.uid === selectedStaff);
      if (!member) {
        toast("Choose an active staff member.", "error");
        return;
      }
      setMode(null);
      setConfirm({
        action: complaint?.assignedStaffId ? "reassign" : "assign",
        staff: member,
        ...(mode === "reassign" ? {} : {}),
      });
    }
  }

  if (loading) return <InlineLoading label="Loading complaint details…" />;
  if (error || !complaint) {
    return <ErrorState description={error ?? "The complaint is unavailable."} onRetry={() => window.location.reload()} title="Unable to load complaint" />;
  }

  const openCount = (uid: string) => complaints.filter((item) =>
    item.assignedStaffId === uid && (item.status === "assigned" || item.status === "in_progress")).length;

  return (
    <>
      <PageHeading
        actions={<Button onClick={() => navigate("/complaints")} variant="secondary">Back to complaints</Button>}
        description={complaint.complaintReference}
        title="Complaint details"
      />
      <div className="grid gap-5 xl:grid-cols-[minmax(0,1.6fr)_minmax(18rem,0.8fr)]">
        <div className="space-y-5">
          <section className="rounded-xl border border-border bg-white p-5 sm:p-6">
            <div className="flex flex-wrap items-start justify-between gap-4">
              <div className="min-w-0">
                <p className="text-sm font-semibold text-primary">{complaint.complaintReference}</p>
                <h2 className="mt-2 break-words text-xl font-bold text-navy">{complaint.title}</h2>
              </div>
              <div className="flex flex-wrap gap-2"><StatusBadge status={complaint.status} /><PriorityBadge priority={complaint.priority} /></div>
            </div>
            <p className="mt-5 whitespace-pre-wrap break-words text-sm leading-6 text-secondary">{complaint.description}</p>
            <dl className="mt-6 grid gap-4 border-t border-border pt-5 sm:grid-cols-2">
              <Info label="Category" value={categoryLabel} />
              <Info label="Location" value={locationLabel} />
              <Info label="Submitted" value={dateTime(complaint.createdAt)} />
              <Info label="Last updated" value={dateTime(complaint.updatedAt)} />
              <Info label="Assigned staff" value={complaint.assignedStaffName ?? "Unassigned"} />
              <Info label="Reviewed" value={dateTime(complaint.reviewedAt)} />
              <Info label="Verified" value={dateTime(complaint.verifiedAt)} />
              <Info label="Assigned" value={dateTime(complaint.assignedAt)} />
              <Info label="Accepted" value={dateTime(complaint.acceptedAt)} />
              <Info label="Resolved" value={dateTime(complaint.resolvedAt)} />
              <Info label="Closed" value={dateTime(complaint.closedAt)} />
              <Info label="Rejected" value={dateTime(complaint.rejectedAt)} />
            </dl>
            {complaint.resolutionNotes && <Info className="mt-5 border-t border-border pt-4" label="Resolution notes" value={complaint.resolutionNotes} />}
            {complaint.rejectionReason && <Info className="mt-5 border-t border-border pt-4" label="Rejection reason" value={complaint.rejectionReason} />}
          </section>

          <section className="rounded-xl border border-border bg-white p-5 sm:p-6">
            <h2 className="text-base font-semibold text-navy">Complaint history</h2>
            {history.length === 0 ? <p className="mt-4 text-sm text-secondary">No history entries yet.</p> : (
              <ol className="mt-5 space-y-5">
                {history.map((item) => (
                  <li className="relative flex gap-3" key={item.updateId}>
                    <span aria-hidden="true" className="mt-1.5 size-2.5 shrink-0 rounded-full bg-primary ring-4 ring-blue-50" />
                    <div className="min-w-0">
                      <p className="font-medium capitalize text-navy">{item.newStatus.replaceAll("_", " ")}</p>
                      <p className="mt-1 whitespace-pre-wrap break-words text-sm text-secondary">{item.notes}</p>
                      <time className="mt-1 block text-xs text-secondary">{dateTime(item.createdAt)}</time>
                    </div>
                  </li>
                ))}
              </ol>
            )}
          </section>
        </div>

        <aside className="space-y-5">
          <section className="rounded-xl border border-border bg-white p-5">
            <h2 className="text-base font-semibold text-navy">Student information</h2>
            <dl className="mt-4 space-y-4">
              <Info label="Name" value={student?.name ?? complaint.studentName} />
              <Info label="Email" value={student?.email ?? "—"} />
              <Info label="Phone" value={student?.phone ?? "—"} />
              <Info label="Department" value={student?.department ?? "—"} />
              <Info label="Roll number" value={student?.rollNumber ?? "—"} />
              <Info label="Academic year" value={student?.academicYear ?? "—"} />
            </dl>
          </section>
          <section className="rounded-xl border border-border bg-white p-5">
            <h2 className="text-base font-semibold text-navy">Admin actions</h2>
            <div className="mt-4 grid gap-2">
              {complaint.status === "submitted" && <Button disabled={busy} onClick={() => setConfirm({ action: "review" })}>Start review</Button>}
              {complaint.status === "under_review" && complaint.verifiedAt == null && <Button disabled={busy} onClick={() => setConfirm({ action: "verify" })}>Verify complaint</Button>}
              {complaint.status === "under_review" && complaint.verifiedAt != null && <Button disabled={busy} onClick={() => { setSelectedStaff(""); setMode("assign"); }}>Assign staff</Button>}
              {(complaint.status === "assigned" || complaint.status === "in_progress") && <Button disabled={busy} onClick={() => { setSelectedStaff(""); setReason(""); setMode("reassign"); }}>Reassign staff</Button>}
              {complaint.status === "under_review" && <Button disabled={busy} onClick={() => { setReason(""); setMode("reject"); }} variant="danger">Reject complaint</Button>}
              {complaint.status === "resolved" && <Button disabled={busy} onClick={() => setConfirm({ action: "close" })}>Close complaint</Button>}
              {["closed", "rejected"].includes(complaint.status) && <p className="text-sm text-secondary">No further actions are available.</p>}
            </div>
          </section>
        </aside>
      </div>

      <Dialog
        footer={<><Button disabled={busy} onClick={() => setMode(null)} variant="secondary">Cancel</Button><Button disabled={busy} form="complaint-action-form" type="submit">{busy ? "Saving…" : "Continue"}</Button></>}
        onClose={() => setMode(null)}
        open={mode !== null}
        title={mode === "reject" ? "Reject complaint" : mode === "reassign" ? "Reassign staff" : "Assign staff"}
      >
        {mode && (
          <form className="space-y-4" id="complaint-action-form" onSubmit={submitDialog}>
            {mode === "reject" ? (
              <label className="block space-y-2 text-sm font-medium text-navy">
                Reason (5–500 characters)
                <textarea className="min-h-32 w-full resize-y rounded-lg border border-border p-3 text-sm font-normal focus:border-primary focus:outline-none focus:ring-2 focus:ring-primary/20" maxLength={500} minLength={5} onChange={(event) => setReason(event.target.value)} required value={reason} />
              </label>
            ) : (
              <>
                {mode === "reassign" && (
                  <label className="block space-y-2 text-sm font-medium text-navy">
                    Reassignment reason (5–500 characters)
                    <textarea className="min-h-32 w-full resize-y rounded-lg border border-border p-3 text-sm font-normal focus:border-primary focus:outline-none focus:ring-2 focus:ring-primary/20" maxLength={500} minLength={5} onChange={(event) => setReason(event.target.value)} required value={reason} />
                  </label>
                )}
                <label className="block space-y-2 text-sm font-medium text-navy">
                  Active staff
                  <select className="min-h-12 w-full rounded-lg border border-border bg-white px-3 text-sm focus:border-primary focus:outline-none focus:ring-2 focus:ring-primary/20" onChange={(event) => setSelectedStaff(event.target.value)} required value={selectedStaff}>
                    <option value="">Select staff member</option>
                    {activeStaff.filter((item) => item.uid !== complaint.assignedStaffId).map((member) => (
                      <option key={member.uid} value={member.uid}>{member.name} · {member.department ?? "No department"} · {member.specialization ?? "No specialization"} · Open: {openCount(member.uid)}</option>
                    ))}
                  </select>
                  {activeStaff.length === 0 && <span className="block text-sm text-error">No active staff members are available.</span>}
                </label>
              </>
            )}
          </form>
        )}
      </Dialog>
      <ConfirmationModal
        confirmLabel={confirm?.action === "reject" ? "Reject" : confirm?.action === "close" ? "Close complaint" : "Confirm"}
        description={confirm?.action === "assign" || confirm?.action === "reassign"
          ? `Assign this complaint to ${confirm.staff?.name}?`
          : confirm?.action === "reject"
            ? `Reject this complaint with reason: ${reason.trim()}`
            : confirm?.action === "verify"
              ? "Confirm that this complaint is verified and ready for assignment."
              : confirm?.action === "review"
                ? "Move this complaint to under review?"
                : "Close this resolved complaint?"}
        onCancel={() => setConfirm(null)}
        onConfirm={() => {
          if (!confirm) return;
          void runAction(
            confirm.action,
            confirm.staff ? { reason, staff: confirm.staff } : { reason },
          );
        }}
        open={confirm !== null}
        title={confirm?.action ? confirm.action.replaceAll("_", " ").replace(/^\w/, (letter) => letter.toUpperCase()) : "Confirm"}
      />
    </>
  );
}

function Info({ label, value, className = "" }: { label: string; value: string; className?: string }) {
  return (
    <div className={className}>
      <dt className="text-xs font-medium uppercase tracking-wide text-secondary">{label}</dt>
      <dd className="mt-1 whitespace-pre-wrap break-words text-sm leading-6 text-navy">{value}</dd>
    </div>
  );
}
