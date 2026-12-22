import { onValue, ref, type DataSnapshot, type Unsubscribe } from "@firebase/database";
import { useEffect, useMemo, useState } from "react";
import { database } from "../config/firebase";
import { authErrorMessage } from "../services/authErrors";
import { observeClaims } from "../services/lostFoundAdminService";

type Source = "users" | "lostItems" | "foundItems" | "claims" | "feedback";
type SourceState = Record<Source, { ready: boolean; error: string | null }>;

export type AdminMetrics = {
  activeStudents: number;
  activeStaff: number;
  lostReports: number;
  foundReports: number;
  pendingHandovers: number;
  pendingClaims: number;
  returnedItems: number;
  feedbackCount: number;
  feedbackAverage: number;
  ratingDistribution: number[];
};

const SOURCES: Source[] = ["users", "lostItems", "foundItems", "claims", "feedback"];

const EMPTY_STATE: SourceState = {
  users: { ready: false, error: null },
  lostItems: { ready: false, error: null },
  foundItems: { ready: false, error: null },
  claims: { ready: false, error: null },
  feedback: { ready: false, error: null },
};

const EMPTY_METRICS: AdminMetrics = {
  activeStudents: 0,
  activeStaff: 0,
  lostReports: 0,
  foundReports: 0,
  pendingHandovers: 0,
  pendingClaims: 0,
  returnedItems: 0,
  feedbackCount: 0,
  feedbackAverage: 0,
  ratingDistribution: [0, 0, 0, 0, 0],
};

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === "object" && value !== null && !Array.isArray(value);
}

function records(snapshot: DataSnapshot, path: string) {
  const values: Record<string, unknown>[] = [];
  snapshot.forEach((child) => {
    const value: unknown = child.val();
    if (!isRecord(value)) {
      throw new Error(`Invalid record at ${path}/${child.key ?? "unknown"}.`);
    }
    values.push(value);
  });
  return values;
}

function parseSource(source: Source, snapshot: DataSnapshot, current: AdminMetrics): AdminMetrics {
  if (source === "users") {
    let activeStudents = 0;
    let activeStaff = 0;
    snapshot.forEach((child) => {
      const value: unknown = child.val();
      if (!isRecord(value)) throw new Error(`Invalid user profile at users/${child.key ?? "unknown"}.`);
      if (value.role !== "student" && value.role !== "staff") return;
      if (typeof value.isActive !== "boolean") {
        throw new Error(`Invalid activation field at users/${child.key ?? "unknown"}/isActive.`);
      }
      if (!value.isActive) return;
      if (value.role === "student") activeStudents++;
      else activeStaff++;
    });
    return { ...current, activeStudents, activeStaff };
  }

  if (source === "lostItems") {
    const items = records(snapshot, "lostItems");
    return { ...current, lostReports: items.length };
  }

  if (source === "foundItems") {
    const items = records(snapshot, "foundItems");
    return {
      ...current,
      foundReports: items.length,
      pendingHandovers: items.filter((item) =>
        item.status !== "returned" && item.custodyStatus !== "received").length,
      returnedItems: items.filter((item) => item.status === "returned").length,
    };
  }

  if (source === "claims") {
    let pendingClaims = 0;
    snapshot.forEach((item) => item.forEach((claim) => {
      const value: unknown = claim.val();
      if (!isRecord(value) || typeof value.status !== "string") {
        throw new Error(`Invalid ownership claim at claims/${item.key ?? "unknown"}/${claim.key ?? "unknown"}.`);
      }
      if (value.status === "pending" || value.status === "more_evidence") pendingClaims++;
    }));
    return { ...current, pendingClaims };
  }

  const distribution = [0, 0, 0, 0, 0];
  let feedbackCount = 0;
  let ratingTotal = 0;
  snapshot.forEach((child) => {
    const value: unknown = child.val();
    if (!isRecord(value) || typeof value.rating !== "number"
      || !Number.isInteger(value.rating) || value.rating < 1 || value.rating > 5) {
      throw new Error(`Invalid feedback record at feedback/${child.key ?? "unknown"}.`);
    }
    feedbackCount++;
    ratingTotal += value.rating;
    const index = value.rating - 1;
    distribution[index] = (distribution[index] ?? 0) + 1;
  });
  return {
    ...current,
    feedbackCount,
    feedbackAverage: feedbackCount ? ratingTotal / feedbackCount : 0,
    ratingDistribution: distribution,
  };
}

export function useAdminMetrics() {
  const [metrics, setMetrics] = useState(EMPTY_METRICS);
  const [sources, setSources] = useState(EMPTY_STATE);
  const [retryKey, setRetryKey] = useState(0);

  useEffect(() => {
    let active = true;
    let claimIds: string | null = null;
    let claimGeneration = 0;
    let stopClaims: Unsubscribe | undefined;
    setMetrics(EMPTY_METRICS);
    setSources(EMPTY_STATE);
    const complete = (source: Source) => {
      if (active) {
        setSources((current) => ({
          ...current,
          [source]: { ready: true, error: null },
        }));
      }
    };
    const fail = (source: Source, error: Error) => {
      if (active) {
        setSources((current) => ({
          ...current,
          [source]: { ready: true, error: authErrorMessage(error) },
        }));
      }
    };
    const startClaims = (ids: string[]) => {
      const nextClaimIds = ids.slice().sort().join("|");
      if (nextClaimIds === claimIds) return;
      claimIds = nextClaimIds;
      const generation = ++claimGeneration;
      stopClaims?.();
      setMetrics((current) => ({ ...current, pendingClaims: 0 }));
      setSources((current) => ({
        ...current,
        claims: { ready: false, error: null },
      }));
      stopClaims = observeClaims(
        ids,
        (claimsByItem) => {
          if (!active || generation !== claimGeneration) return;
          const pendingClaims = Object.values(claimsByItem)
            .flat()
            .filter((claim) => claim.status === "pending" || claim.status === "more_evidence")
            .length;
          setMetrics((current) => ({ ...current, pendingClaims }));
        },
        (error) => {
          if (active && generation === claimGeneration) fail("claims", error);
        },
        () => {
          if (active && generation === claimGeneration) complete("claims");
        },
      );
    };
    const stops = SOURCES.filter((source) => source !== "claims").map((source) => onValue(
      ref(database, source),
      (snapshot) => {
        if (!active) return;
        try {
          setMetrics((current) => parseSource(source, snapshot, current));
          if (source === "foundItems") {
            const foundItemIds: string[] = [];
            snapshot.forEach((child) => {
              if (child.key) foundItemIds.push(child.key);
            });
            startClaims(foundItemIds);
          }
          complete(source);
        } catch (error) {
          fail(source, error instanceof Error ? error : new Error(authErrorMessage(error)));
        }
      },
      (error) => {
        if (!active) return;
        fail(source, error);
        if (source === "foundItems") fail("claims", error);
      },
    ));
    return () => {
      active = false;
      claimGeneration++;
      stopClaims?.();
      stops.forEach((stop) => stop());
    };
  }, [retryKey]);

  const loading = useMemo(() => SOURCES.some((source) => !sources[source].ready), [sources]);
  const error = useMemo(
    () => SOURCES.map((source) => sources[source].error).find(Boolean) ?? null,
    [sources],
  );

  return { metrics, loading, error, retry: () => setRetryKey((value) => value + 1) };
}
