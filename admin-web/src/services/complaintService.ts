import {
  get,
  onValue,
  push,
  ref,
  serverTimestamp,
  update,
  type DataSnapshot,
  type Unsubscribe,
} from "@firebase/database";
import { auth, database } from "../config/firebase";
import type { Complaint, ComplaintStatus, ComplaintUpdate } from "../types/complaint";
import type { User } from "../types/user";
import { ensureActiveAdmin } from "./adminAuthorization";

export type CatalogRecord = {
  categoryId?: string;
  locationId?: string;
  name?: string;
  building?: string;
  floor?: string;
  room?: string;
  description?: string;
  isActive: boolean;
  createdAt: number;
  updatedAt: number;
};

export type ComplaintAction =
  | "review"
  | "verify"
  | "reject"
  | "assign"
  | "reassign"
  | "close";

export function parseComplaints(snapshot: DataSnapshot): Complaint[] {
  const complaints: Complaint[] = [];
  snapshot.forEach((child) => {
    const complaint = child.val() as Complaint | null;
    if (complaint && typeof complaint.complaintId === "string") {
      complaints.push(complaint);
    }
  });
  return complaints.sort((left, right) => right.createdAt - left.createdAt);
}

export function observeComplaints(
  onChange: (complaints: Complaint[]) => void,
  onError: (error: Error) => void,
): Unsubscribe {
  return onValue(
    ref(database, "complaints"),
    (snapshot) => onChange(parseComplaints(snapshot)),
    onError,
  );
}

export function observeComplaint(
  complaintId: string,
  onChange: (complaint: Complaint | null) => void,
  onError: (error: Error) => void,
): Unsubscribe {
  return onValue(
    ref(database, `complaints/${complaintId}`),
    (snapshot) => onChange(snapshot.exists() ? snapshot.val() as Complaint : null),
    onError,
  );
}

export function observeComplaintHistory(
  complaintId: string,
  onChange: (updates: ComplaintUpdate[]) => void,
  onError: (error: Error) => void,
): Unsubscribe {
  return onValue(
    ref(database, `complaintUpdates/${complaintId}`),
    (snapshot) => {
      const updates: ComplaintUpdate[] = [];
      snapshot.forEach((child) => {
        const value = child.val() as ComplaintUpdate | null;
        if (value) updates.push(value);
      });
      onChange(updates.sort((left, right) => left.createdAt - right.createdAt));
    },
    onError,
  );
}

export async function getUser(uid: string): Promise<User | null> {
  const snapshot = await get(ref(database, `users/${uid}`));
  return snapshot.exists() ? snapshot.val() as User : null;
}

function notificationType(status: ComplaintStatus): string {
  switch (status) {
    case "submitted": return "complaint_submitted";
    case "under_review": return "complaint_under_review";
    case "assigned": return "complaint_assigned";
    case "in_progress": return "work_started";
    case "resolved": return "complaint_resolved";
    case "closed": return "complaint_closed";
    case "rejected": return "complaint_rejected";
  }
}

export async function applyComplaintAction(
  complaint: Complaint,
  status: ComplaintStatus,
  fields: Record<string, unknown>,
  notes: string,
  audit: { action: string; summary: string },
): Promise<void> {
  await ensureActiveAdmin();
  const actor = auth.currentUser;
  if (!actor) throw new Error("database/permission-denied");

  const root = ref(database);
  const updateId = push(ref(database, `complaintUpdates/${complaint.complaintId}`)).key;
  const notificationId = push(ref(database, `notifications/${complaint.studentId}`)).key;
  const auditId = push(ref(database, "auditLogs")).key;
  if (!updateId || !notificationId || !auditId) {
    throw new Error("database/unavailable");
  }
  const timestamp = serverTimestamp();
  const updates: Record<string, unknown> = {};
  for (const [field, value] of Object.entries(fields)) {
    updates[`complaints/${complaint.complaintId}/${field}`] = value;
  }
  updates[`complaints/${complaint.complaintId}/status`] = status;
  updates[`complaints/${complaint.complaintId}/updatedAt`] = timestamp;
  updates[`studentComplaints/${complaint.studentId}/${complaint.complaintId}`] = true;

  const previousStaffId = complaint.assignedStaffId;
  const nextStaffId = typeof fields.assignedStaffId === "string"
    ? fields.assignedStaffId
    : previousStaffId;
  if (previousStaffId !== nextStaffId) {
    if (previousStaffId) {
      updates[`staffAssignments/${previousStaffId}/${complaint.complaintId}`] = null;
    }
    if (nextStaffId) {
      updates[`staffAssignments/${nextStaffId}/${complaint.complaintId}`] = true;
    }
  }

  updates[`complaintUpdates/${complaint.complaintId}/${updateId}`] = {
    updateId,
    complaintId: complaint.complaintId,
    updatedBy: actor.uid,
    previousStatus: complaint.status,
    newStatus: status,
    notes,
    createdAt: timestamp,
  };
  updates[`notifications/${complaint.studentId}/${notificationId}`] = {
    notificationId,
    title: "Complaint update",
    message: `Your complaint has been updated: ${status.replaceAll("_", " ")}.`,
    type: notificationType(status),
    relatedRecordId: complaint.complaintId,
    isRead: false,
    createdAt: timestamp,
  };
  updates[`complaintCommits/${complaint.complaintId}`] = {
    updateId,
    notificationId,
    updatedAt: timestamp,
  };
  updates[`auditLogs/${auditId}`] = {
    logId: auditId,
    actorId: actor.uid,
    actorRole: "admin",
    action: audit.action,
    entityType: "complaint",
    entityId: complaint.complaintId,
    summary: audit.summary,
    createdAt: timestamp,
  };
  await update(root, updates);
}
