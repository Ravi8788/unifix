export type ComplaintPriority = "low" | "medium" | "high";

export type ComplaintStatus =
  | "submitted"
  | "under_review"
  | "assigned"
  | "in_progress"
  | "resolved"
  | "closed"
  | "rejected";

export interface Complaint {
  complaintId: string;
  complaintReference: string;
  studentId: string;
  studentName: string;
  title: string;
  description: string;
  categoryId: string;
  locationId: string;
  priority: ComplaintPriority;
  status: ComplaintStatus;
  assignedStaffId?: string;
  assignedStaffName?: string;
  createdAt: number;
  updatedAt: number;
  reviewedAt?: number;
  verifiedAt?: number;
  verifiedBy?: string;
  assignedAt?: number;
  acceptedAt?: number;
  resolvedAt?: number;
  closedAt?: number;
  rejectedAt?: number;
  rejectedBy?: string;
  rejectionReason?: string;
  resolutionNotes?: string;
}

export interface ComplaintUpdate {
  updateId: string;
  complaintId: string;
  updatedBy: string;
  previousStatus: ComplaintStatus | "";
  newStatus: ComplaintStatus;
  notes: string;
  createdAt: number;
}
