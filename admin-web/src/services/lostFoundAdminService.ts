import {
  get,
  limitToLast,
  onValue,
  orderByChild,
  push,
  query,
  ref,
  serverTimestamp,
  update,
  type DataSnapshot,
  type Unsubscribe,
} from "@firebase/database";
import { auth, database } from "../config/firebase";
import { ensureActiveAdmin } from "./adminAuthorization";
import {
  LOST_FOUND_MATCH_ENGINE_VERSION,
  type MatchReasons,
} from "../utils/lostFoundMatching";

export type ItemStatus = "open" | "matched" | "returned";
export type MatchStatus = "possible" | "under_review" | "verified" | "rejected" | "returned";
export type ClaimStatus = "pending" | "more_evidence" | "approved" | "rejected" | "completed";

export type LostFoundItem = {
  itemId: string;
  reporterId: string;
  name: string;
  nameNormalized?: string;
  itemCategory: string;
  description: string;
  locationId: string;
  status: ItemStatus;
  createdAt: number;
  reference?: string;
  custodyStatus?: "pending_handover" | "received" | "reserved" | "returned";
  lostAt?: number;
  foundAt?: number;
};

export type LostItem = LostFoundItem & { lostAt: number };
export type FoundItem = LostFoundItem & { foundAt: number };

export type MatchRecord = {
  matchId: string;
  lostItemId: string;
  foundItemId: string;
  status: MatchStatus;
  createdAt: number;
  updatedAt: number;
  score?: number;
  reasons?: MatchReasons;
  matchingVersion?: string;
};

export type ClaimRecord = {
  foundItemId: string;
  claimantUid: string;
  evidence: string;
  status: ClaimStatus;
  createdAt: number;
  matchId?: string;
  lostItemId?: string;
  rejectionReason?: string;
  adminRequest?: string;
  additionalEvidence?: string;
  approvedAt?: number;
  rejectedAt?: number;
  completedAt?: number;
};

export type VerificationRequest = {
  requestId: string;
  foundItemId: string;
  claimantUid: string;
  message: string;
  status: "pending" | "responded" | "closed";
  createdAt: number;
  createdBy: string;
  response?: string;
  respondedAt?: number;
  closedAt?: number;
};

export type ItemCategory = {
  id: string;
  name: string;
  isActive: boolean;
};

export type CampusLocation = {
  id: string;
  building: string;
  floor?: string;
  room?: string;
  isActive: boolean;
};

export type OfficeSettings = {
  officeName: string;
  officeLocation: string;
  handoverInstructions: string;
  collectionInstructions: string;
};

export type UserProfile = {
  uid: string;
  name: string;
  email: string;
  rollNumber?: string;
};

export type CustodyRecord = {
  receivedAt?: number;
  receivedBy?: string;
  storageLocation?: string;
  internalNotes?: string;
  returnedAt?: number;
  returnedBy?: string;
  claimantUid?: string;
  returnNotes?: string;
};

export type CustodyEvent = {
  action: "received" | "returned";
  actorUid: string;
  createdAt: number;
};

export type FoundDetails = {
  reporter: UserProfile | null;
  custody: CustodyRecord | null;
  history: CustodyEvent[];
  winnerUid: string | null;
  claims: ClaimRecord[];
};

export type ClaimDetails = {
  claimant: UserProfile | null;
  custody: CustodyRecord | null;
  history: CustodyEvent[];
  winnerUid: string | null;
  linkedLostItem: LostItem | null;
  match: MatchRecord | null;
  otherClaims: ClaimRecord[];
  verificationRequests: VerificationRequest[];
  lostPhotoData: string | null;
  foundPhotoData: string | null;
  photoError: string | null;
};

export type ReturnContext = {
  lostItemId?: string;
  lostReporterUid?: string;
  matchId?: string;
};

const QUERY_LIMIT = 100;
const MATCH_WINDOW_MS = 14 * 24 * 60 * 60 * 1000;

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === "object" && value !== null && !Array.isArray(value);
}

function stringValue(value: unknown): string | undefined {
  return typeof value === "string" ? value : undefined;
}

function numberValue(value: unknown): number | undefined {
  return typeof value === "number" && Number.isFinite(value) ? value : undefined;
}

function requireRecord(snapshot: DataSnapshot, path: string): Record<string, unknown> {
  const value: unknown = snapshot.val();
  if (!isRecord(value)) throw new Error(`Invalid data at ${path}.`);
  return value;
}

function parseItem(snapshot: DataSnapshot, kind: "lost" | "found"): LostFoundItem {
  const path = `${kind}Items/${snapshot.key ?? "unknown"}`;
  const data = requireRecord(snapshot, path);
  const itemId = stringValue(data.itemId) ?? snapshot.key ?? undefined;
  const reporterId = stringValue(data.reporterId);
  const name = stringValue(data.name);
  const itemCategory = stringValue(data.itemCategory);
  const description = stringValue(data.description);
  const locationId = stringValue(data.locationId);
  const status = stringValue(data.status);
  const createdAt = numberValue(data.createdAt);
  const eventTime = numberValue(kind === "lost" ? data.lostAt : data.foundAt);
  if (!itemId || !reporterId || !name || !itemCategory || !description || !locationId
    || !createdAt || !eventTime
    || (status !== "open" && status !== "matched" && status !== "returned")) {
    throw new Error(`Invalid Lost & Found record at ${path}.`);
  }
  const record: LostFoundItem = {
    itemId,
    reporterId,
    name,
    itemCategory,
    description,
    locationId,
    status,
    createdAt,
  };
  const nameNormalized = stringValue(data.nameNormalized);
  const reference = stringValue(data.reference);
  if (nameNormalized !== undefined) record.nameNormalized = nameNormalized;
  if (reference !== undefined) record.reference = reference;
  if (kind === "lost") {
    record.lostAt = eventTime;
  } else {
    record.foundAt = eventTime;
    if (data.custodyStatus === "pending_handover" || data.custodyStatus === "received"
      || data.custodyStatus === "reserved" || data.custodyStatus === "returned") {
      record.custodyStatus = data.custodyStatus;
    }
  }
  return record;
}

function parseMatch(snapshot: DataSnapshot): MatchRecord {
  const path = `itemMatches/${snapshot.key ?? "unknown"}`;
  const data = requireRecord(snapshot, path);
  const matchId = stringValue(data.matchId) ?? snapshot.key ?? undefined;
  const lostItemId = stringValue(data.lostItemId);
  const foundItemId = stringValue(data.foundItemId);
  const status = stringValue(data.status);
  const createdAt = numberValue(data.createdAt);
  const updatedAt = numberValue(data.updatedAt);
  if (!matchId || !lostItemId || !foundItemId || !createdAt || !updatedAt
    || (status !== "possible" && status !== "under_review" && status !== "verified"
      && status !== "rejected" && status !== "returned")) {
    throw new Error(`Invalid match record at ${path}.`);
  }
  const record: MatchRecord = {
    matchId,
    lostItemId,
    foundItemId,
    status,
    createdAt,
    updatedAt,
  };
  if (data.score !== undefined) {
    const score = numberValue(data.score);
    if (score === undefined || !Number.isInteger(score) || score < 0 || score > 100) {
      throw new Error(`Invalid match score at ${path}.`);
    }
    record.score = score;
  }
  if (data.reasons !== undefined) {
    if (!isRecord(data.reasons)) throw new Error(`Invalid match reasons at ${path}.`);
    const reasons: MatchReasons = {};
    for (const key of ["category", "name", "description", "location", "time"] as const) {
      const value = stringValue(data.reasons[key]);
      if (value !== undefined) {
        if (value.length > 200) throw new Error(`Invalid match reason at ${path}/${key}.`);
        reasons[key] = value;
      }
    }
    if (Object.keys(data.reasons).some((key) => ![
      "category", "name", "description", "location", "time",
    ].includes(key))) {
      throw new Error(`Unexpected match reason at ${path}.`);
    }
    record.reasons = reasons;
  }
  if (data.matchingVersion !== undefined) {
    const matchingVersion = stringValue(data.matchingVersion);
    if (matchingVersion !== LOST_FOUND_MATCH_ENGINE_VERSION) {
      throw new Error(`Unsupported match scoring version at ${path}.`);
    }
    record.matchingVersion = matchingVersion;
  }
  return record;
}

function parseClaim(snapshot: DataSnapshot, foundItemId: string): ClaimRecord {
  const path = `claims/${foundItemId}/${snapshot.key ?? "unknown"}`;
  const data = requireRecord(snapshot, path);
  const claimantUid = snapshot.key;
  const evidence = stringValue(data.evidence);
  const status = stringValue(data.status);
  const createdAt = numberValue(data.createdAt);
  if (!claimantUid || !evidence || !createdAt
    || (status !== "pending" && status !== "more_evidence"
      && status !== "approved" && status !== "rejected" && status !== "completed")) {
    throw new Error(`Invalid claim record at ${path}.`);
  }
  const claim: ClaimRecord = { foundItemId, claimantUid, evidence, status, createdAt };
  const optionalFields = [
    "matchId", "lostItemId", "rejectionReason", "adminRequest", "additionalEvidence",
  ] as const;
  for (const field of optionalFields) {
    const value = stringValue(data[field]);
    if (value !== undefined) claim[field] = value;
  }
  for (const field of ["approvedAt", "rejectedAt", "completedAt"] as const) {
    const value = numberValue(data[field]);
    if (value !== undefined) claim[field] = value;
  }
  return claim;
}

function parseVerificationRequest(
  snapshot: DataSnapshot,
  claim: ClaimRecord,
): VerificationRequest {
  const path = `verificationRequests/${claim.claimantUid}/${snapshot.key ?? "unknown"}`;
  const data = requireRecord(snapshot, path);
  const requestId = stringValue(data.requestId);
  const foundItemId = stringValue(data.foundItemId);
  const claimantUid = stringValue(data.claimantUid);
  const message = stringValue(data.message);
  const status = stringValue(data.status);
  const createdAt = numberValue(data.createdAt);
  const createdBy = stringValue(data.createdBy);
  if (!requestId || requestId !== snapshot.key || foundItemId !== claim.foundItemId
    || claimantUid !== claim.claimantUid || !message || !createdAt || !createdBy
    || (status !== "pending" && status !== "responded" && status !== "closed")) {
    throw new Error(`Invalid verification request at ${path}.`);
  }
  const request: VerificationRequest = {
    requestId, foundItemId, claimantUid, message, status, createdAt, createdBy,
  };
  const response = stringValue(data.response);
  const respondedAt = numberValue(data.respondedAt);
  const closedAt = numberValue(data.closedAt);
  if (response !== undefined) request.response = response;
  if (respondedAt !== undefined) request.respondedAt = respondedAt;
  if (closedAt !== undefined) request.closedAt = closedAt;
  if (status === "responded" && (!response || !respondedAt)) {
    throw new Error(`Incomplete verification response at ${path}.`);
  }
  return request;
}

function parseCategory(snapshot: DataSnapshot): ItemCategory {
  const path = `itemCategories/${snapshot.key ?? "unknown"}`;
  const data = requireRecord(snapshot, path);
  const id = stringValue(data.categoryId) ?? snapshot.key ?? undefined;
  const name = stringValue(data.name);
  if (!id || !name || typeof data.isActive !== "boolean") {
    throw new Error(`Invalid item category at ${path}.`);
  }
  return { id, name, isActive: data.isActive };
}

function parseLocation(snapshot: DataSnapshot): CampusLocation {
  const path = `locations/${snapshot.key ?? "unknown"}`;
  const data = requireRecord(snapshot, path);
  const id = stringValue(data.locationId) ?? snapshot.key ?? undefined;
  const building = stringValue(data.building);
  if (!id || !building || typeof data.isActive !== "boolean") {
    throw new Error(`Invalid campus location at ${path}.`);
  }
  const location: CampusLocation = { id, building, isActive: data.isActive };
  const floor = stringValue(data.floor);
  const room = stringValue(data.room);
  if (floor !== undefined) location.floor = floor;
  if (room !== undefined) location.room = room;
  return location;
}

function parseUser(snapshot: DataSnapshot): UserProfile | null {
  if (!snapshot.exists()) return null;
  const data = requireRecord(snapshot, `users/${snapshot.key ?? "unknown"}`);
  const uid = stringValue(data.uid) ?? snapshot.key ?? undefined;
  const name = stringValue(data.name);
  const email = stringValue(data.email);
  if (!uid || !name || !email) {
    throw new Error(`Invalid user profile at users/${snapshot.key ?? "unknown"}.`);
  }
  const user: UserProfile = { uid, name, email };
  const rollNumber = stringValue(data.rollNumber);
  if (rollNumber !== undefined) user.rollNumber = rollNumber;
  return user;
}

function parseCustody(snapshot: DataSnapshot): CustodyRecord | null {
  if (!snapshot.exists()) return null;
  const data = requireRecord(snapshot, `custody/${snapshot.key ?? "unknown"}`);
  const custody: CustodyRecord = {};
  const receivedAt = numberValue(data.receivedAt);
  const receivedBy = stringValue(data.receivedBy);
  const storageLocation = stringValue(data.storageLocation);
  const internalNotes = stringValue(data.internalNotes);
  const returnedAt = numberValue(data.returnedAt);
  const returnedBy = stringValue(data.returnedBy);
  const claimantUid = stringValue(data.claimantUid);
  const returnNotes = stringValue(data.returnNotes);
  if (receivedAt !== undefined) custody.receivedAt = receivedAt;
  if (receivedBy !== undefined) custody.receivedBy = receivedBy;
  if (storageLocation !== undefined) custody.storageLocation = storageLocation;
  if (internalNotes !== undefined) custody.internalNotes = internalNotes;
  if (returnedAt !== undefined) custody.returnedAt = returnedAt;
  if (returnedBy !== undefined) custody.returnedBy = returnedBy;
  if (claimantUid !== undefined) custody.claimantUid = claimantUid;
  if (returnNotes !== undefined) custody.returnNotes = returnNotes;
  return custody;
}

function parseHistory(snapshot: DataSnapshot): CustodyEvent[] {
  const events: CustodyEvent[] = [];
  snapshot.forEach((child) => {
    const path = `custodyHistory/${snapshot.key ?? "unknown"}/${child.key ?? "unknown"}`;
    const data = requireRecord(child, path);
    const action = stringValue(data.action);
    const actorUid = stringValue(data.actorUid);
    const createdAt = numberValue(data.createdAt);
    if ((action !== "received" && action !== "returned") || !actorUid || !createdAt) {
      throw new Error(`Invalid custody history event at ${path}.`);
    }
    events.push({ action, actorUid, createdAt });
  });
  return events.sort((left, right) => left.createdAt - right.createdAt);
}

function readItems(snapshot: DataSnapshot, kind: "lost" | "found"): LostFoundItem[] {
  const rows: LostFoundItem[] = [];
  snapshot.forEach((child) => {
    rows.push(parseItem(child, kind));
  });
  return rows.sort((left, right) => right.createdAt - left.createdAt);
}

function readMatches(snapshot: DataSnapshot): MatchRecord[] {
  const rows: MatchRecord[] = [];
  snapshot.forEach((child) => {
    rows.push(parseMatch(child));
  });
  return rows.sort((left, right) => right.createdAt - left.createdAt);
}

function notification(
  notificationId: string,
  type: string,
  relatedRecordId: string,
  message: string,
) {
  return {
    notificationId,
    title: "Lost & Found update",
    message,
    type,
    relatedRecordId,
    isRead: false,
    createdAt: serverTimestamp(),
  };
}

function setNotification(
  updates: Record<string, unknown>,
  uid: string,
  id: string,
  type: string,
  relatedRecordId: string,
  message: string,
) {
  updates[`notifications/${uid}/${id}`] = notification(id, type, relatedRecordId, message);
}

async function closeOpenVerificationRequests(
  claimantUid: string,
  foundItemId: string,
  updates: Record<string, unknown>,
): Promise<void> {
  const snapshot = await get(ref(database, `verificationRequests/${claimantUid}`));
  snapshot.forEach((child) => {
    if (child.child("foundItemId").val() === foundItemId
      && child.child("status").val() === "pending" && child.key) {
      updates[`verificationRequests/${claimantUid}/${child.key}/status`] = "closed";
      updates[`verificationRequests/${claimantUid}/${child.key}/closedAt`] = serverTimestamp();
    }
  });
}

async function ensureOnline(): Promise<void> {
  await new Promise<void>((resolve, reject) => {
    let unsubscribe: Unsubscribe = () => undefined;
    const timer = window.setTimeout(() => {
      unsubscribe();
      reject(Object.assign(new Error("The database is offline."), { code: "database/offline" }));
    }, 5000);
    unsubscribe = onValue(
      ref(database, ".info/connected"),
      (snapshot) => {
        if (snapshot.val() !== true) return;
        window.clearTimeout(timer);
        unsubscribe();
        resolve();
      },
      (error) => {
        window.clearTimeout(timer);
        unsubscribe();
        reject(error);
      },
    );
  });
}

async function commit(updates: Record<string, unknown>): Promise<void> {
  await ensureActiveAdmin();
  if (!auth.currentUser) throw new Error("database/permission-denied");
  await ensureOnline();
  await update(ref(database), updates);
}

export function observeItems(
  kind: "lost" | "found",
  onChange: (items: LostFoundItem[]) => void,
  onError: (error: Error) => void,
): Unsubscribe {
  const itemsQuery = query(
    ref(database, `${kind}Items`),
    orderByChild("createdAt"),
    limitToLast(QUERY_LIMIT),
  );
  return onValue(itemsQuery, (snapshot) => {
    try {
      onChange(readItems(snapshot, kind));
    } catch (error) {
      onError(error instanceof Error ? error : new Error("Invalid Lost & Found data."));
    }
  }, onError);
}

export function observeMatches(
  onChange: (matches: MatchRecord[]) => void,
  onError: (error: Error) => void,
): Unsubscribe {
  const matchesQuery = query(
    ref(database, "itemMatches"),
    orderByChild("createdAt"),
    limitToLast(QUERY_LIMIT),
  );
  return onValue(matchesQuery, (snapshot) => {
    try {
      onChange(readMatches(snapshot));
    } catch (error) {
      onError(error instanceof Error ? error : new Error("Invalid match data."));
    }
  }, onError);
}

export function observeItemCategories(
  onChange: (categories: ItemCategory[]) => void,
  onError: (error: Error) => void,
): Unsubscribe {
  return onValue(ref(database, "itemCategories"), (snapshot) => {
    try {
      const categories: ItemCategory[] = [];
      snapshot.forEach((child) => {
        categories.push(parseCategory(child));
      });
      onChange(categories);
    } catch (error) {
      onError(error instanceof Error ? error : new Error("Invalid item category data."));
    }
  }, onError);
}

export function observeLocations(
  onChange: (locations: CampusLocation[]) => void,
  onError: (error: Error) => void,
): Unsubscribe {
  return onValue(ref(database, "locations"), (snapshot) => {
    try {
      const locations: CampusLocation[] = [];
      snapshot.forEach((child) => {
        locations.push(parseLocation(child));
      });
      onChange(locations);
    } catch (error) {
      onError(error instanceof Error ? error : new Error("Invalid location data."));
    }
  }, onError);
}

export function observeOfficeSettings(
  onChange: (settings: OfficeSettings) => void,
  onError: (error: Error) => void,
): Unsubscribe {
  return onValue(ref(database, "settings/lostFound"), (snapshot) => {
    if (!snapshot.exists()) {
      onChange({
        officeName: "",
        officeLocation: "",
        handoverInstructions: "",
        collectionInstructions: "",
      });
      return;
    }
    try {
      const data = requireRecord(snapshot, "settings/lostFound");
      const fields = ["officeName", "officeLocation", "handoverInstructions", "collectionInstructions"] as const;
      const settings = {} as OfficeSettings;
      for (const field of fields) {
        const value = stringValue(data[field]);
        if (value === undefined) throw new Error(`Invalid settings/lostFound/${field}.`);
        settings[field] = value;
      }
      onChange(settings);
    } catch (error) {
      onError(error instanceof Error ? error : new Error("Invalid Lost & Found office settings."));
    }
  }, onError);
}

export function observeMatchThreshold(
  onChange: (threshold: number) => void,
  onError: (error: Error) => void,
): Unsubscribe {
  return onValue(ref(database, "settings/appConfig"), (snapshot) => {
    if (!snapshot.exists()) {
      onChange(50);
      return;
    }
    const value = snapshot.child("lostFoundMatchThreshold").val();
    if (typeof value !== "number" || !Number.isInteger(value) || value < 10 || value > 100) {
      onError(new Error("Invalid settings/appConfig/lostFoundMatchThreshold."));
      return;
    }
    onChange(value);
  }, onError);
}

export function observeClaims(
  foundItemIds: string[],
  onChange: (claims: Record<string, ClaimRecord[]>) => void,
  onError: (error: Error) => void,
  onReady: () => void,
): Unsubscribe {
  const current: Record<string, ClaimRecord[]> = {};
  if (foundItemIds.length === 0) {
    onChange(current);
    onReady();
    return () => undefined;
  }
  const pending = new Set(foundItemIds);
  const subscriptions = foundItemIds.map((foundItemId) => onValue(
    ref(database, `claims/${foundItemId}`),
    (snapshot) => {
      try {
        const rows: ClaimRecord[] = [];
        snapshot.forEach((child) => {
          rows.push(parseClaim(child, foundItemId));
        });
        current[foundItemId] = rows.sort((left, right) => right.createdAt - left.createdAt);
        onChange({ ...current });
        pending.delete(foundItemId);
        if (pending.size === 0) onReady();
      } catch (error) {
        onError(error instanceof Error ? error : new Error("Invalid claim data."));
      }
    },
    onError,
  ));
  return () => subscriptions.forEach((unsubscribe) => unsubscribe());
}

export async function getFoundDetails(foundItem: FoundItem): Promise<FoundDetails> {
  const foundItemId = foundItem.itemId;
  const [reporterSnapshot, custodySnapshot, historySnapshot, winnerSnapshot, claimsSnapshot] =
    await Promise.all([
      get(ref(database, `users/${foundItem.reporterId}`)),
      get(ref(database, `custody/${foundItemId}`)),
      get(ref(database, `custodyHistory/${foundItemId}`)),
      get(ref(database, `claimWinners/${foundItemId}`)),
      get(ref(database, `claims/${foundItemId}`)),
    ]);
  const claims: ClaimRecord[] = [];
  claimsSnapshot.forEach((child) => {
    claims.push(parseClaim(child, foundItemId));
  });
  return {
    reporter: parseUser(reporterSnapshot),
    custody: parseCustody(custodySnapshot),
    history: parseHistory(historySnapshot),
    winnerUid: stringValue(winnerSnapshot.val()) ?? null,
    claims,
  };
}

export async function getClaimDetails(claim: ClaimRecord): Promise<ClaimDetails> {
  const [
    claimantSnapshot,
    custodySnapshot,
    historySnapshot,
    winnerSnapshot,
    claimsSnapshot,
    verificationRequestsSnapshot,
  ] =
    await Promise.all([
      get(ref(database, `users/${claim.claimantUid}`)),
      get(ref(database, `custody/${claim.foundItemId}`)),
      get(ref(database, `custodyHistory/${claim.foundItemId}`)),
      get(ref(database, `claimWinners/${claim.foundItemId}`)),
      get(ref(database, `claims/${claim.foundItemId}`)),
      get(query(
        ref(database, `verificationRequests/${claim.claimantUid}`),
        orderByChild("createdAt"),
        limitToLast(100),
      )),
    ]);
  const otherClaims: ClaimRecord[] = [];
  const verificationRequests: VerificationRequest[] = [];
  claimsSnapshot.forEach((child) => {
    if (child.key !== claim.claimantUid) {
      otherClaims.push(parseClaim(child, claim.foundItemId));
    }
  });
  verificationRequestsSnapshot.forEach((child) => {
    if (child.child("foundItemId").val() === claim.foundItemId) {
      verificationRequests.push(parseVerificationRequest(child, claim));
    }
  });
  const matchSnapshot = claim.matchId
    ? await get(ref(database, `itemMatches/${claim.matchId}`))
    : null;
  const match = matchSnapshot?.exists() ? parseMatch(matchSnapshot) : null;
  const linkedLostId = claim.lostItemId ?? match?.lostItemId;
  const linkedSnapshot = linkedLostId
    ? await get(ref(database, `lostItems/${linkedLostId}`))
    : null;
  const linkedLostItem = linkedSnapshot?.exists()
    ? parseItem(linkedSnapshot, "lost") as LostItem
    : null;
  const photoReads = await Promise.allSettled([
    linkedLostId
      ? get(ref(database, `images/lostItems/${linkedLostId}`))
      : Promise.resolve(null),
    get(ref(database, `images/foundItems/${claim.foundItemId}`)),
  ]);
  const photoData = photoReads.map((result) => {
    if (result.status === "rejected") return null;
    const snapshot = result.value;
    return snapshot?.exists() ? stringValue(snapshot.child("data").val()) ?? null : null;
  });
  return {
    claimant: parseUser(claimantSnapshot),
    custody: parseCustody(custodySnapshot),
    history: parseHistory(historySnapshot),
    winnerUid: stringValue(winnerSnapshot.val()) ?? null,
    linkedLostItem,
    match,
    otherClaims: otherClaims.sort((left, right) => right.createdAt - left.createdAt),
    verificationRequests: verificationRequests.sort(
      (left, right) => left.createdAt - right.createdAt,
    ),
    lostPhotoData: photoData[0] ?? null,
    foundPhotoData: photoData[1] ?? null,
    photoError: photoReads.some((result) => result.status === "rejected")
      ? "One or more report photos could not be loaded."
      : null,
  };
}

export async function getUser(uid: string): Promise<UserProfile | null> {
  return parseUser(await get(ref(database, `users/${uid}`)));
}

export async function getLostItem(itemId: string): Promise<LostItem | null> {
  const snapshot = await get(ref(database, `lostItems/${itemId}`));
  return snapshot.exists() ? parseItem(snapshot, "lost") as LostItem : null;
}

export async function getMatch(matchId: string): Promise<MatchRecord | null> {
  const snapshot = await get(ref(database, `itemMatches/${matchId}`));
  return snapshot.exists() ? parseMatch(snapshot) : null;
}

export async function resolveReturnContext(
  foundItem: FoundItem,
  claim: ClaimRecord,
): Promise<ReturnContext> {
  const candidateMatchId = claim.matchId
    ?? (claim.lostItemId ? `${claim.lostItemId}_${foundItem.itemId}` : undefined);
  const match = candidateMatchId ? await getMatch(candidateMatchId) : null;
  if (match && (match.foundItemId !== foundItem.itemId
    || (claim.lostItemId && match.lostItemId !== claim.lostItemId))) {
    throw new Error(`Match ${candidateMatchId} does not belong to this claim.`);
  }
  const lostItemId = claim.lostItemId ?? match?.lostItemId;
  const lostItem = lostItemId ? await getLostItem(lostItemId) : null;
  if (lostItemId && !lostItem) {
    throw new Error(`Linked Lost report ${lostItemId} could not be found.`);
  }
  const context: ReturnContext = {};
  if (lostItem) {
    context.lostItemId = lostItem.itemId;
    context.lostReporterUid = lostItem.reporterId;
  }
  if (match && (match.status === "possible" || match.status === "under_review"
    || match.status === "verified")) {
    context.matchId = match.matchId;
  }
  return context;
}

export async function confirmItemReceived(
  item: FoundItem,
  adminUid: string,
  storageLocation: string,
  internalNotes: string,
): Promise<void> {
  const updates: Record<string, unknown> = {
    [`foundItems/${item.itemId}/custodyStatus`]: "received",
    [`custody/${item.itemId}`]: {
      receivedAt: serverTimestamp(),
      receivedBy: adminUid,
      storageLocation: storageLocation.trim(),
      internalNotes: internalNotes.trim(),
    },
    [`custodyHistory/${item.itemId}/received`]: {
      action: "received",
      actorUid: adminUid,
      createdAt: serverTimestamp(),
    },
  };
  const id = `found_received_${item.itemId}`;
  setNotification(
    updates,
    item.reporterId,
    id,
    "found_received",
    item.itemId,
    "Your found-item handover was confirmed.",
  );
  await commit(updates);
}

export async function confirmPossibleMatch(
  lostItem: LostItem,
  foundItem: FoundItem,
  score: number,
  reasons: MatchReasons,
): Promise<void> {
  if (lostItem.status !== "open" || foundItem.status !== "open"
    || foundItem.custodyStatus !== "received"
    || !Number.isInteger(score) || score < 0 || score > 100
    || Object.keys(reasons).length === 0) {
    throw new Error("This pair is not an eligible possible match.");
  }
  const actor = auth.currentUser;
  if (!actor) throw new Error("database/permission-denied");
  const matchId = `${lostItem.itemId}_${foundItem.itemId}`;
  const updates: Record<string, unknown> = {
    [`itemMatches/${matchId}`]: {
      matchId,
      lostItemId: lostItem.itemId,
      foundItemId: foundItem.itemId,
      status: "possible",
      score,
      reasons,
      matchingVersion: LOST_FOUND_MATCH_ENGINE_VERSION,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    },
    [`userMatches/${lostItem.reporterId}/${matchId}`]: true,
    [`userMatches/${foundItem.reporterId}/${matchId}`]: true,
  };
  const id = `match_found_${matchId}`;
  const message = "The campus administrator found a possible Lost & Found match.";
  setNotification(updates, lostItem.reporterId, id, "match_found", matchId, message);
  setNotification(updates, foundItem.reporterId, id, "match_found", matchId, message);
  try {
    await commit(updates);
  } catch (writeError) {
    const currentSnapshot = await get(ref(database, `itemMatches/${matchId}`));
    if (!currentSnapshot.exists()) throw writeError;
    const current = parseMatch(currentSnapshot);
    if (current.lostItemId !== lostItem.itemId || current.foundItemId !== foundItem.itemId
      || (current.status !== "possible" && current.status !== "under_review"
        && current.status !== "verified")) {
      throw writeError;
    }
  }
}

export async function updatePossibleMatchScore(
  match: MatchRecord,
  score: number,
  reasons: MatchReasons,
): Promise<void> {
  if (match.status !== "possible" || !Number.isInteger(score) || score < 0 || score > 100) {
    return;
  }
  const previousReasons = match.reasons ?? {};
  const reasonsUnchanged = Object.keys(previousReasons).length === Object.keys(reasons).length
    && Object.entries(reasons).every(([key, value]) => (
      previousReasons[key as keyof MatchReasons] === value
    ));
  if (match.score === score && reasonsUnchanged
    && match.matchingVersion === LOST_FOUND_MATCH_ENGINE_VERSION) {
    return;
  }
  try {
    await commit({
      [`itemMatches/${match.matchId}/score`]: score,
      [`itemMatches/${match.matchId}/reasons`]: reasons,
      [`itemMatches/${match.matchId}/matchingVersion`]: LOST_FOUND_MATCH_ENGINE_VERSION,
      [`itemMatches/${match.matchId}/updatedAt`]: serverTimestamp(),
    });
  } catch (writeError) {
    const currentSnapshot = await get(ref(database, `itemMatches/${match.matchId}`));
    if (!currentSnapshot.exists()) throw writeError;
    const current = parseMatch(currentSnapshot);
    if (current.status !== "possible") return;
    const currentReasons = current.reasons ?? {};
    const currentMatches = current.score === score
      && current.matchingVersion === LOST_FOUND_MATCH_ENGINE_VERSION
      && Object.keys(currentReasons).length === Object.keys(reasons).length
      && Object.entries(reasons).every(([key, value]) => (
        currentReasons[key as keyof MatchReasons] === value
      ));
    if (!currentMatches) throw writeError;
  }
}

export async function changeMatchStatus(
  matchId: string,
  status: MatchStatus,
): Promise<void> {
  if (status !== "under_review" && status !== "verified" && status !== "rejected") {
    throw new Error(`Unsupported match status transition: ${status}.`);
  }
  const actor = auth.currentUser;
  if (!actor) throw new Error("database/permission-denied");
  const auditId = push(ref(database, "auditLogs")).key;
  if (!auditId) throw new Error("database/unavailable");
  const action = status === "under_review"
    ? "possible_match_review_started"
    : status === "verified" ? "possible_match_verified" : "possible_match_dismissed";
  await commit({
    [`itemMatches/${matchId}/status`]: status,
    [`itemMatches/${matchId}/updatedAt`]: serverTimestamp(),
    [`auditLogs/${auditId}`]: {
      logId: auditId,
      actorId: actor.uid,
      actorRole: "admin",
      action,
      entityType: "item_match",
      entityId: matchId,
      summary: action.replaceAll("_", " "),
      createdAt: serverTimestamp(),
    },
  });
}

export async function requestClaimEvidence(
  claim: ClaimRecord,
  message: string,
): Promise<void> {
  await ensureActiveAdmin();
  const actor = auth.currentUser;
  if (!actor) throw new Error("database/permission-denied");
  const requestReference = push(ref(database, `verificationRequests/${claim.claimantUid}`));
  const requestId = requestReference.key;
  if (!requestId) throw new Error("database/unavailable");
  const notificationId =
    `claim_more_evidence_${claim.foundItemId}_${claim.claimantUid}`;
  const updates: Record<string, unknown> = {
    [`claims/${claim.foundItemId}/${claim.claimantUid}/status`]: "more_evidence",
    [`claims/${claim.foundItemId}/${claim.claimantUid}/adminRequest`]: message.trim(),
    [`verificationRequests/${claim.claimantUid}/${requestId}`]: {
      requestId,
      foundItemId: claim.foundItemId,
      claimantUid: claim.claimantUid,
      message: message.trim(),
      status: "pending",
      createdAt: serverTimestamp(),
      createdBy: actor.uid,
    },
  };
  const notificationPath = `notifications/${claim.claimantUid}/${notificationId}`;
  const notificationRef = ref(database, notificationPath);
  const existingNotification = await get(notificationRef);
  if (existingNotification.exists()) {
    updates[`${notificationPath}/isRead`] = false;
    updates[`${notificationPath}/createdAt`] = serverTimestamp();
  } else {
    setNotification(
      updates,
      claim.claimantUid,
      notificationId,
      "claim_more_evidence",
      claim.foundItemId,
      "The administrator requested more ownership evidence.",
    );
  }
  await commit(updates);
}

export async function rejectClaim(claim: ClaimRecord, reason: string): Promise<void> {
  await ensureActiveAdmin();
  const currentClaim = await get(ref(
    database, `claims/${claim.foundItemId}/${claim.claimantUid}`,
  ));
  const currentStatus = stringValue(currentClaim.child("status").val());
  if (!currentClaim.exists() || (currentStatus !== "pending" && currentStatus !== "more_evidence")) {
    throw new Error("database/claim-no-longer-reviewable");
  }
  const notificationId = `claim_rejected_${claim.foundItemId}_${claim.claimantUid}`;
  const updates: Record<string, unknown> = {
    [`claims/${claim.foundItemId}/${claim.claimantUid}/status`]: "rejected",
    [`claims/${claim.foundItemId}/${claim.claimantUid}/rejectionReason`]: reason.trim(),
    [`claims/${claim.foundItemId}/${claim.claimantUid}/rejectedAt`]: serverTimestamp(),
  };
  setNotification(
    updates,
    claim.claimantUid,
    notificationId,
    "claim_rejected",
    claim.foundItemId,
    "The ownership claim was rejected. Open Verification Requests for details.",
  );
  await closeOpenVerificationRequests(claim.claimantUid, claim.foundItemId, updates);
  await commit(updates);
}

export async function approveClaim(claim: ClaimRecord): Promise<void> {
  await ensureActiveAdmin();
  const [claimSnapshot, foundSnapshot, winnerSnapshot] = await Promise.all([
    get(ref(database, `claims/${claim.foundItemId}/${claim.claimantUid}`)),
    get(ref(database, `foundItems/${claim.foundItemId}`)),
    get(ref(database, `claimWinners/${claim.foundItemId}`)),
  ]);
  const currentStatus = stringValue(claimSnapshot.child("status").val());
  const found = foundSnapshot.exists()
    ? parseItem(foundSnapshot, "found") as FoundItem
    : null;
  if (!found || !claimSnapshot.exists()
    || (currentStatus !== "pending" && currentStatus !== "more_evidence")
    || found.status === "returned" || found.custodyStatus !== "received"
    || winnerSnapshot.exists()) {
    throw new Error("database/claim-no-longer-eligible");
  }
  const matchId = stringValue(claimSnapshot.child("matchId").val());
  const lostItemId = stringValue(claimSnapshot.child("lostItemId").val());
  if (matchId) {
    const matchSnapshot = await get(ref(database, `itemMatches/${matchId}`));
    const match = matchSnapshot.exists() ? parseMatch(matchSnapshot) : null;
    const linkedLostId = lostItemId ?? match?.lostItemId;
    const lostSnapshot = linkedLostId
      ? await get(ref(database, `lostItems/${linkedLostId}`))
      : null;
    if (!match || match.foundItemId !== claim.foundItemId
      || !["possible", "under_review", "verified"].includes(match.status)
      || !lostSnapshot?.exists()
      || stringValue(lostSnapshot.child("reporterId").val()) !== claim.claimantUid
      || match.lostItemId !== linkedLostId) {
      throw new Error("database/claim-match-ineligible");
    }
  }
  const settingsSnapshot = await get(ref(database, "settings/lostFound"));
  const settingsData: unknown = settingsSnapshot.val();
  const officeLocation = isRecord(settingsData)
    ? stringValue(settingsData.officeLocation)
    : undefined;
  const collectionMessage = officeLocation
    ? `Your ownership has been verified. Please collect your item from ${officeLocation}.`
    : "Your ownership has been verified. Contact the campus administrator for collection instructions.";
  const notificationId = `claim_approved_${claim.foundItemId}_${claim.claimantUid}`;
  const updates: Record<string, unknown> = {
    [`claims/${claim.foundItemId}/${claim.claimantUid}/status`]: "approved",
    [`claims/${claim.foundItemId}/${claim.claimantUid}/approvedAt`]: serverTimestamp(),
    [`claimWinners/${claim.foundItemId}`]: claim.claimantUid,
    [`foundItems/${claim.foundItemId}/custodyStatus`]: "reserved",
  };
  setNotification(
    updates,
    claim.claimantUid,
    notificationId,
    "claim_approved",
    claim.foundItemId,
    collectionMessage,
  );
  await commit(updates);
}

export async function confirmItemReturned(input: {
  foundItem: FoundItem;
  claimantUid: string;
  adminUid: string;
  notes: string;
  lostItemId?: string;
  lostReporterUid?: string;
  matchId?: string;
}): Promise<void> {
  const { foundItem, claimantUid, adminUid } = input;
  await ensureActiveAdmin();
  const [foundSnapshot, winnerSnapshot, claimsSnapshot] = await Promise.all([
    get(ref(database, `foundItems/${foundItem.itemId}`)),
    get(ref(database, `claimWinners/${foundItem.itemId}`)),
    get(ref(database, `claims/${foundItem.itemId}`)),
  ]);
  if (!foundSnapshot.exists() || foundSnapshot.child("status").val() === "returned"
    || foundSnapshot.child("custodyStatus").val() !== "reserved"
    || winnerSnapshot.val() !== claimantUid
    || claimsSnapshot.child(claimantUid).child("status").val() !== "approved") {
    throw new Error("database/return-no-longer-eligible");
  }
  if (auth.currentUser?.uid !== adminUid) throw new Error("database/permission-denied");
  const updates: Record<string, unknown> = {
    [`foundItems/${foundItem.itemId}/status`]: "returned",
    [`foundItems/${foundItem.itemId}/custodyStatus`]: "returned",
    [`custody/${foundItem.itemId}/returnedAt`]: serverTimestamp(),
    [`custody/${foundItem.itemId}/returnedBy`]: adminUid,
    [`custody/${foundItem.itemId}/claimantUid`]: claimantUid,
    [`custody/${foundItem.itemId}/returnNotes`]: input.notes.trim(),
    [`custodyHistory/${foundItem.itemId}/returned`]: {
      action: "returned",
      actorUid: adminUid,
      createdAt: serverTimestamp(),
    },
    [`claims/${foundItem.itemId}/${claimantUid}/status`]: "completed",
    [`claims/${foundItem.itemId}/${claimantUid}/completedAt`]: serverTimestamp(),
  };
  const claimUids: string[] = [];
  claimsSnapshot.forEach((child) => {
    if (child.key) claimUids.push(child.key);
  });
  for (const otherUid of claimUids) {
    if (otherUid === claimantUid) continue;
    const otherClaim = claimsSnapshot.child(otherUid);
    const status = stringValue(otherClaim.child("status").val());
    if (status === "pending" || status === "more_evidence") {
      updates[`claims/${foundItem.itemId}/${otherUid}/status`] = "rejected";
      updates[`claims/${foundItem.itemId}/${otherUid}/rejectionReason`] =
        "The item was returned to another verified claimant.";
      updates[`claims/${foundItem.itemId}/${otherUid}/rejectedAt`] = serverTimestamp();
      setNotification(
        updates,
        otherUid,
        `claim_rejected_${foundItem.itemId}_${otherUid}`,
        "claim_rejected",
        foundItem.itemId,
        "This item was returned to another verified claimant.",
      );
    }
    await closeOpenVerificationRequests(otherUid, foundItem.itemId, updates);
  }
  await closeOpenVerificationRequests(claimantUid, foundItem.itemId, updates);
  if (input.lostItemId) {
    updates[`lostItems/${input.lostItemId}/status`] = "returned";
  }
  if (input.matchId) {
    updates[`itemMatches/${input.matchId}/status`] = "returned";
    updates[`itemMatches/${input.matchId}/updatedAt`] = serverTimestamp();
  }
  const message = "The item was returned to its verified owner.";
  setNotification(
    updates,
    claimantUid,
    `item_returned_${foundItem.itemId}_${claimantUid}`,
    "item_returned",
    foundItem.itemId,
    "Your claimed item was returned to you.",
  );
  setNotification(
    updates,
    foundItem.reporterId,
    `item_returned_${foundItem.itemId}_${foundItem.reporterId}`,
    "item_returned",
    foundItem.itemId,
    message,
  );
  if (input.lostReporterUid) {
    setNotification(
      updates,
      input.lostReporterUid,
      `item_returned_${foundItem.itemId}_${input.lostReporterUid}`,
      "item_returned",
      foundItem.itemId,
      message,
    );
  }
  await commit(updates);
}

export async function saveOfficeSettings(settings: OfficeSettings): Promise<void> {
  await commit({ "settings/lostFound": settings });
}

export const matchWindowMs = MATCH_WINDOW_MS;
