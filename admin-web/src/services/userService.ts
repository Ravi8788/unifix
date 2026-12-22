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
  orderByChild,
  query,
  ref,
  serverTimestamp,
  set,
  update,
} from "@firebase/database";
import { app, auth, database } from "../config/firebase";
import type { User, UserRole } from "../types/user";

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
  if (!auth.currentUser) {
    throw new StaffCreationError("database/permission-denied");
  }
  await ensureDatabaseConnected();

  const secondaryApp = initializeApp(app.options, `unifix-staff-${crypto.randomUUID()}`);
  const secondaryAuth = getAuth(secondaryApp);
  try {
    await setPersistence(secondaryAuth, inMemoryPersistence);
    const credential = await createUserWithEmailAndPassword(
      secondaryAuth,
      input.email.trim(),
      input.temporaryPassword,
    );
    try {
      await ensureDatabaseConnected();
      await set(ref(database, `users/${credential.user.uid}`), {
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
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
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

export async function deactivateStaff(uid: string): Promise<void> {
  if (!auth.currentUser) {
    throw new StaffCreationError("database/permission-denied");
  }
  await ensureDatabaseConnected();
  await update(ref(database, `users/${uid}`), {
    isActive: false,
    updatedAt: serverTimestamp(),
  });
}
