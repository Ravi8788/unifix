import { deleteApp, initializeApp } from "@firebase/app";
import {
  createUserWithEmailAndPassword,
  deleteUser,
  getAuth,
  inMemoryPersistence,
  sendPasswordResetEmail,
  setPersistence,
  signOut,
} from "@firebase/auth";
import {
  equalTo,
  get,
  limitToLast,
  onValue,
  orderByChild,
  push,
  query,
  ref,
  serverTimestamp,
  update as updateDatabase,
  type DataSnapshot,
  type Unsubscribe,
} from "@firebase/database";
import { app, auth, database } from "../config/firebase";
import type { User, UserRole } from "../types/user";
import { ensureActiveAdmin } from "./adminAuthorization";

const roles: UserRole[] = ["student", "admin", "staff"];

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === "object" && value !== null && !Array.isArray(value);
}

export function parseUserProfile(value: unknown): User | null {
  if (!isRecord(value)) return null;
  const { uid, name, email, role, isActive, createdAt, updatedAt } = value;
  if (
    typeof uid !== "string" ||
    typeof name !== "string" ||
    typeof email !== "string" ||
    typeof role !== "string" ||
    !roles.includes(role as UserRole) ||
    typeof isActive !== "boolean" ||
    typeof createdAt !== "number" ||
    typeof updatedAt !== "number"
  ) {
    return null;
  }
  return {
    uid,
    name,
    email,
    role: role as UserRole,
    isActive,
    createdAt,
    updatedAt,
    ...(typeof value.phone === "string" ? { phone: value.phone } : {}),
    ...(typeof value.department === "string" ? { department: value.department } : {}),
    ...(typeof value.rollNumber === "string" ? { rollNumber: value.rollNumber } : {}),
    ...(typeof value.academicYear === "string" ? { academicYear: value.academicYear } : {}),
    ...(typeof value.specialization === "string"
      ? { specialization: value.specialization }
      : {}),
  };
}

export async function getUserProfile(uid: string): Promise<User | null> {
  const snapshot = await get(ref(database, `users/${uid}`));
  if (!snapshot.exists()) return null;
  return parseUserProfile(snapshot.val());
}

export type UserProfileResult =
  | { exists: false; profile: null; invalid: false }
  | { exists: true; profile: User; invalid: false }
  | { exists: true; profile: null; invalid: true };

export async function getUserProfileResult(uid: string): Promise<UserProfileResult> {
  const snapshot = await get(ref(database, `users/${uid}`));
  if (!snapshot.exists()) return { exists: false, profile: null, invalid: false };
  const profile = parseUserProfile(snapshot.val());
  return profile
    ? { exists: true, profile, invalid: false }
    : { exists: true, profile: null, invalid: true };
}

export type StaffCreationInput = {
  name: string;
  email: string;
  phone: string;
  department: string;
  specialization: string;
  temporaryPassword: string;
};

export type StaffCreationResult = {
  resetEmailSent: boolean;
};

export class StaffCreationError extends Error {
  readonly code: string;

  constructor(code: string, cause?: unknown) {
    super(code, cause === undefined ? undefined : { cause });
    this.code = code;
    this.name = "StaffCreationError";
  }
}

async function ensureDatabaseConnected(): Promise<void> {
  if (!navigator.onLine) {
    throw new StaffCreationError("database/offline");
  }
  const connection = await get(ref(database, ".info/connected"));
  if (connection.val() !== true) {
    throw new StaffCreationError("database/offline");
  }
}

export async function createStaffAccount(
  input: StaffCreationInput,
): Promise<StaffCreationResult> {
  await ensureActiveAdmin();
  if (!auth.currentUser) {
    throw new StaffCreationError("database/permission-denied");
  }
  await ensureDatabaseConnected();

  const secondaryApp = initializeApp(app.options, `unifix-staff-${crypto.randomUUID()}`);
  const secondaryAuth = getAuth(secondaryApp);
  const auditId = push(ref(database, "auditLogs")).key;
  if (!auditId) {
    await deleteApp(secondaryApp);
    throw new StaffCreationError("database/unavailable");
  }
  try {
    await setPersistence(secondaryAuth, inMemoryPersistence);
    const credential = await createUserWithEmailAndPassword(
      secondaryAuth,
      input.email.trim(),
      input.temporaryPassword,
    );
    try {
      await ensureDatabaseConnected();
      const timestamp = serverTimestamp();
      await updateDatabase(ref(database), {
        [`users/${credential.user.uid}`]: {
          uid: credential.user.uid,
          name: input.name.trim(),
          email: credential.user.email ?? input.email.trim(),
          phone: input.phone.trim(),
          role: "staff",
          department: input.department.trim(),
          rollNumber: "",
          academicYear: "",
          specialization: input.specialization.trim(),
          isActive: true,
          createdAt: timestamp,
          updatedAt: timestamp,
        },
        [`auditLogs/${auditId}`]: {
          logId: auditId,
          actorId: auth.currentUser.uid,
          actorRole: "admin",
          action: "staff_created",
          entityType: "user",
          entityId: credential.user.uid,
          summary: "Staff account created",
          createdAt: timestamp,
        },
      });
    } catch (writeError) {
      try {
        await deleteUser(credential.user);
      } catch (cleanupError) {
        throw new StaffCreationError(
          "staff/profile-save-rollback-failed",
          new AggregateError([writeError, cleanupError]),
        );
      }
      throw writeError;
    }

    try {
      await sendPasswordResetEmail(secondaryAuth, credential.user.email ?? input.email.trim());
      return { resetEmailSent: true };
    } catch {
      return { resetEmailSent: false };
    }
  } finally {
    try {
      await signOut(secondaryAuth);
    } finally {
      await deleteApp(secondaryApp);
    }
  }
}

export async function getStaffProfiles(): Promise<User[]> {
  const snapshot = await get(
    query(ref(database, "users"), orderByChild("role"), equalTo("staff")),
  );
  const profiles: User[] = [];
  snapshot.forEach((child) => {
    const profile = parseUserProfile(child.val());
    if (profile?.role === "staff") {
      profiles.push(profile);
    }
  });
  return profiles.sort((left, right) => left.name.localeCompare(right.name));
}

export async function getStudentProfiles(): Promise<User[]> {
  const snapshot = await get(
    query(ref(database, "users"), orderByChild("role"), equalTo("student")),
  );
  const profiles: User[] = [];
  snapshot.forEach((child) => {
    const profile = parseUserProfile(child.val());
    if (profile?.role === "student") profiles.push(profile);
  });
  return profiles.sort((left, right) => left.name.localeCompare(right.name));
}

export function observeStudentProfiles(
  onChange: (profiles: User[]) => void,
  onError: (error: Error) => void,
): Unsubscribe {
  const studentsQuery = query(
    ref(database, "users"),
    orderByChild("role"),
    equalTo("student"),
  );
  return onValue(studentsQuery, (snapshot) => {
    try {
      const profiles: User[] = [];
      snapshot.forEach((child) => {
        const profile = parseUserProfile(child.val());
        if (!profile || profile.role !== "student" || profile.uid !== child.key) {
          throw new Error(`Invalid student profile at users/${child.key ?? "unknown"}.`);
        }
        profiles.push(profile);
      });
      onChange(profiles.sort((left, right) => left.name.localeCompare(right.name)));
    } catch (error) {
      onError(error instanceof Error ? error : new Error("Invalid student profile data."));
    }
  }, onError);
}

export type StudentHistoryEntry = {
  id: string;
  title: string;
  status: string;
  createdAt: number;
  reference?: string;
};

export type StudentHistory = {
  complaints: StudentHistoryEntry[];
  lostItems: StudentHistoryEntry[];
  foundItems: StudentHistoryEntry[];
};

function readStudentHistory(
  snapshot: DataSnapshot,
  path: string,
  titleField: "title" | "name",
): StudentHistoryEntry[] {
  const entries: StudentHistoryEntry[] = [];
  snapshot.forEach((child) => {
    const record: unknown = child.val();
    if (!isRecord(record)
      || typeof record.status !== "string"
      || typeof record.createdAt !== "number"
      || typeof record[titleField] !== "string") {
      throw new Error(`Invalid student history record at ${path}/${child.key ?? "unknown"}.`);
    }
    entries.push({
      id: child.key ?? "",
      title: record[titleField],
      status: record.status,
      createdAt: record.createdAt,
      ...(typeof record.complaintReference === "string"
        ? { reference: record.complaintReference }
        : typeof record.reference === "string" ? { reference: record.reference } : {}),
    });
  });
  return entries.sort((left, right) => right.createdAt - left.createdAt);
}

export async function getStudentHistory(uid: string): Promise<StudentHistory> {
  const [complaints, lostItems, foundItems] = await Promise.all([
    get(query(
      ref(database, "complaints"),
      orderByChild("studentId"),
      equalTo(uid),
      limitToLast(100),
    )),
    get(query(
      ref(database, "lostItems"),
      orderByChild("reporterId"),
      equalTo(uid),
      limitToLast(100),
    )),
    get(query(
      ref(database, "foundItems"),
      orderByChild("reporterId"),
      equalTo(uid),
      limitToLast(100),
    )),
  ]);
  return {
    complaints: readStudentHistory(complaints, "complaints", "title"),
    lostItems: readStudentHistory(lostItems, "lostItems", "name"),
    foundItems: readStudentHistory(foundItems, "foundItems", "name"),
  };
}

export async function setStudentActive(uid: string, isActive: boolean): Promise<void> {
  if (!auth.currentUser) throw new StaffCreationError("database/permission-denied");
  await ensureDatabaseConnected();
  await updateStaff(uid, {
    isActive,
    action: isActive ? "student_activated" : "student_deactivated",
  });
}

export async function deactivateStaff(uid: string): Promise<void> {
  await ensureActiveAdmin();
  if (!auth.currentUser) {
    throw new StaffCreationError("database/permission-denied");
  }
  await ensureDatabaseConnected();
  await updateStaff(uid, { isActive: false, action: "staff_deactivated" });
}

export async function activateStaff(uid: string): Promise<void> {
  await ensureActiveAdmin();
  await updateStaff(uid, { isActive: true, action: "staff_activated" });
}

export async function updateStaffProfile(
  uid: string,
  fields: Pick<User, "name" | "phone" | "department" | "specialization">,
): Promise<void> {
  await ensureActiveAdmin();
  await updateStaff(uid, { ...fields, action: "staff_profile_updated" });
}

async function updateStaff(
  uid: string,
  change: Partial<Pick<User, "name" | "phone" | "department" | "specialization" | "isActive">>
    & { action: string },
): Promise<void> {
  await ensureActiveAdmin();
  if (!auth.currentUser) throw new StaffCreationError("database/permission-denied");
  await ensureDatabaseConnected();
  const auditId = push(ref(database, "auditLogs")).key;
  if (!auditId) throw new StaffCreationError("database/unavailable");
  const { action, ...fields } = change;
  const timestamp = serverTimestamp();
  const updates: Record<string, unknown> = {
    [`users/${uid}/updatedAt`]: timestamp,
    [`auditLogs/${auditId}`]: {
      logId: auditId,
      actorId: auth.currentUser.uid,
      actorRole: "admin",
      action,
      entityType: "user",
      entityId: uid,
      summary: action.replaceAll("_", " "),
      createdAt: timestamp,
    },
  };
  for (const [field, value] of Object.entries(fields)) {
    updates[`users/${uid}/${field}`] = value;
  }
  await updateDatabase(ref(database), updates);
}
