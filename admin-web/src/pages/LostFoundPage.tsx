import { useEffect, useMemo, useState, type FormEvent } from "react";
import { useSearchParams } from "react-router-dom";
import { SearchField, TextField } from "../components/ui/FormControls";
import Button from "../components/ui/Button";
import Dialog from "../components/ui/Dialog";
import PageHeading from "../components/ui/PageHeading";
import { EmptyState, ErrorState, LoadingSkeleton } from "../components/ui/StatePanels";
import { useToast } from "../components/ui/ToastProvider";
import { authErrorMessage } from "../services/authErrors";
import {
  approveClaim as approveClaimWrite,
  changeMatchStatus,
  confirmItemReceived,
  confirmItemReturned,
  confirmPossibleMatch,
  getClaimDetails,
  getFoundDetails,
  getUser,
  observeClaims,
  observeItemCategories,
  observeItems,
  observeLocations,
  observeMatchThreshold,
  observeMatches,
  observeOfficeSettings,
  rejectClaim as rejectClaimWrite,
  requestClaimEvidence,
  resolveReturnContext,
  saveOfficeSettings,
  updatePossibleMatchScore,
  type CampusLocation,
  type ClaimDetails,
  type ClaimRecord,
  type CustodyEvent,
  type FoundDetails,
  type FoundItem,
  type ItemCategory,
  type LostItem,
  type MatchRecord,
  type MatchStatus,
  type OfficeSettings,
  type ReturnContext,
  type UserProfile,
} from "../services/lostFoundAdminService";
import { auth } from "../config/firebase";
import {
  meetsLostFoundMatchThreshold,
  scoreLostFoundPair,
  type MatchReasons,
} from "../utils/lostFoundMatching";

type TabId = "lost" | "found" | "matches" | "claims" | "settings";
type DataSource = "lost" | "found" | "matches" | "categories" | "locations" | "settings" | "matchThreshold";
type MatchCandidate = {
  lostItem: LostItem;
  foundItem: FoundItem;
  matchId: string;
  score: number;
  reasons: MatchReasons;
};
type ReturnTarget = {
  foundItem: FoundItem;
  claim: ClaimRecord;
  context: ReturnContext;
  claimant: UserProfile | null;
};

const INITIAL_READY: Record<DataSource, boolean> = {
  lost: false,
  found: false,
  matches: false,
  categories: false,
  locations: false,
  settings: false,
  matchThreshold: false,
};
const EMPTY_SETTINGS: OfficeSettings = {
  officeName: "",
  officeLocation: "",
  handoverInstructions: "",
  collectionInstructions: "",
};
function normalize(value: string) {
  return value.trim().replace(/\s+/g, " ").toLowerCase();
}

function formatTime(value?: number) {
  return value ? new Date(value).toLocaleString() : "—";
}

function formatStatus(value: string) {
  return value.replaceAll("_", " ");
}

function formatMatchStatus(value: MatchStatus) {
  return value === "returned" ? "Completed" : formatStatus(value);
}

function getLocationLabel(location: CampusLocation | undefined, fallback: string) {
  if (!location) return fallback || "Location unavailable";
  const parts = [location.building, location.floor, location.room]
    .map((part) => part?.trim())
    .filter((part): part is string => Boolean(part));
  return parts.length > 0 ? parts.join(", ") : fallback || "Location unavailable";
}

function eventLabel(event: CustodyEvent) {
  return event.action === "received" ? "Item received" : "Item returned";
}

function requestedTab(value: string | null): TabId | null {
  switch (value) {
    case "lost":
    case "found":
    case "matches":
    case "claims":
    case "settings":
      return value;
    default:
      return null;
  }
}

export default function LostFoundPage() {
  const toast = useToast();
  const [searchParams] = useSearchParams();
  const tabFromUrl = requestedTab(searchParams.get("tab"));
  const [lostItems, setLostItems] = useState<LostItem[]>([]);
  const [foundItems, setFoundItems] = useState<FoundItem[]>([]);
  const [matches, setMatches] = useState<MatchRecord[]>([]);
  const [claimsByItem, setClaimsByItem] = useState<Record<string, ClaimRecord[]>>({});
  const [categories, setCategories] = useState<ItemCategory[]>([]);
  const [locations, setLocations] = useState<CampusLocation[]>([]);
  const [officeSettings, setOfficeSettings] = useState<OfficeSettings>(EMPTY_SETTINGS);
  const [settingsForm, setSettingsForm] = useState<OfficeSettings>(EMPTY_SETTINGS);
  const [matchThreshold, setMatchThreshold] = useState(50);
  const [ready, setReady] = useState(INITIAL_READY);
  const [claimsLoading, setClaimsLoading] = useState(true);
  const [loadingError, setLoadingError] = useState<string | null>(null);
  const [claimsError, setClaimsError] = useState<string | null>(null);
  const [refreshKey, setRefreshKey] = useState(0);
  const [activeTab, setActiveTab] = useState<TabId>("found");
  const [search, setSearch] = useState("");
  const [claimStatusFilter, setClaimStatusFilter] = useState("all");
  const [busy, setBusy] = useState(false);

  const [selectedFound, setSelectedFound] = useState<FoundItem | null>(null);
  const [foundDetails, setFoundDetails] = useState<FoundDetails | null>(null);
  const [foundDetailsLoading, setFoundDetailsLoading] = useState(false);
  const [foundDetailsError, setFoundDetailsError] = useState<string | null>(null);
  const [selectedClaim, setSelectedClaim] = useState<ClaimRecord | null>(null);
  const [claimDetails, setClaimDetails] = useState<ClaimDetails | null>(null);
  const [claimDetailsLoading, setClaimDetailsLoading] = useState(false);
  const [claimDetailsError, setClaimDetailsError] = useState<string | null>(null);
  const [selectedMatch, setSelectedMatch] = useState<MatchRecord | null>(null);
  const [candidateToConfirm, setCandidateToConfirm] = useState<MatchCandidate | null>(null);
  const [receiptTarget, setReceiptTarget] = useState<FoundItem | null>(null);
  const [evidenceTarget, setEvidenceTarget] = useState<ClaimRecord | null>(null);
  const [rejectTarget, setRejectTarget] = useState<ClaimRecord | null>(null);
  const [approveTarget, setApproveTarget] = useState<ClaimRecord | null>(null);
  const [returnTarget, setReturnTarget] = useState<ReturnTarget | null>(null);
  const [receiptForm, setReceiptForm] = useState({ storageLocation: "", internalNotes: "" });
  const [evidenceRequest, setEvidenceRequest] = useState("");
  const [rejectionReason, setRejectionReason] = useState("");
  const [returnNotes, setReturnNotes] = useState("");

  const loading = Object.values(ready).some((value) => !value);

  useEffect(() => {
    if (tabFromUrl) {
      setActiveTab(tabFromUrl);
      setSearch("");
    }
  }, [tabFromUrl]);

  useEffect(() => {
    setReady(INITIAL_READY);
    setLoadingError(null);
    const markReady = (source: DataSource) => {
      setReady((current) => ({ ...current, [source]: true }));
    };
    const fail = (source: DataSource, error: Error) => {
      setLoadingError(authErrorMessage(error));
      markReady(source);
    };
    const stopLost = observeItems(
      "lost",
      (items) => {
        setLostItems(items as LostItem[]);
        markReady("lost");
      },
      (error) => fail("lost", error),
    );
    const stopFound = observeItems(
      "found",
      (items) => {
        setFoundItems(items as FoundItem[]);
        markReady("found");
      },
      (error) => fail("found", error),
    );
    const stopMatches = observeMatches(
      (records) => {
        setMatches(records);
        markReady("matches");
      },
      (error) => fail("matches", error),
    );
    const stopCategories = observeItemCategories(
      (records) => {
        setCategories(records);
        markReady("categories");
      },
      (error) => fail("categories", error),
    );
    const stopLocations = observeLocations(
      (records) => {
        setLocations(records);
        markReady("locations");
      },
      (error) => fail("locations", error),
    );
    const stopSettings = observeOfficeSettings(
      (settings) => {
        setOfficeSettings(settings);
        setSettingsForm(settings);
        markReady("settings");
      },
      (error) => fail("settings", error),
    );
    const stopMatchThreshold = observeMatchThreshold(
      (threshold) => {
        setMatchThreshold(threshold);
        markReady("matchThreshold");
      },
      (error) => fail("matchThreshold", error),
    );
    return () => {
      stopLost();
      stopFound();
      stopMatches();
      stopCategories();
      stopLocations();
      stopSettings();
      stopMatchThreshold();
    };
  }, [refreshKey]);

  const foundItemKey = foundItems.map((item) => item.itemId).join("|");
  useEffect(() => {
    const ids = foundItemKey ? foundItemKey.split("|") : [];
    setClaimsByItem({});
    setClaimsError(null);
    setClaimsLoading(true);
    return observeClaims(
      ids,
      setClaimsByItem,
      (error) => {
        setClaimsError(authErrorMessage(error));
        setClaimsLoading(false);
      },
      () => setClaimsLoading(false),
    );
  }, [foundItemKey, refreshKey]);

  const categoryNames = useMemo(
    () => new Map(categories.map((category) => [category.id, category.name])),
    [categories],
  );
  const locationLookup = useMemo(
    () => new Map(locations.map((location) => [location.id, location])),
    [locations],
  );
  const lostLookup = useMemo(
    () => new Map(lostItems.map((item) => [item.itemId, item])),
    [lostItems],
  );
  const foundLookup = useMemo(
    () => new Map(foundItems.map((item) => [item.itemId, item])),
    [foundItems],
  );
  const claimRows = useMemo(
    () => Object.values(claimsByItem).flat(),
    [claimsByItem],
  );

  const candidates = useMemo(() => {
    const results: MatchCandidate[] = [];
    const existing = new Set(matches.map((match) => match.matchId));
    for (const lostItem of lostItems) {
      if (lostItem.status !== "open") continue;
      for (const foundItem of foundItems) {
        const matchId = `${lostItem.itemId}_${foundItem.itemId}`;
        if (existing.has(matchId) || foundItem.status !== "open"
          || foundItem.custodyStatus !== "received") continue;
        const score = scoreLostFoundPair(lostItem, foundItem);
        if (!meetsLostFoundMatchThreshold(score, matchThreshold) || !score) continue;
        results.push({
          lostItem,
          foundItem,
          matchId,
          score: score.score,
          reasons: score.reasons,
        });
      }
    }
    return results;
  }, [categoryNames, foundItems, locationLookup, lostItems, matches, matchThreshold]);

  const foundRows = useMemo(() => {
    const needle = normalize(search);
    return foundItems.filter((item) => !needle
      || normalize(`${item.name} ${item.reference ?? ""}`).includes(needle));
  }, [foundItems, search]);
  const lostRows = useMemo(() => {
    const needle = normalize(search);
    return lostItems.filter((item) => !needle
      || normalize(`${item.name} ${item.reference ?? ""} ${item.reporterId}`).includes(needle));
  }, [lostItems, search]);
  const visibleCandidates = useMemo(() => {
    const needle = normalize(search);
    return candidates.filter((candidate) => !needle || normalize(
      `${candidate.lostItem.name} ${candidate.foundItem.name} ${candidate.matchId}`,
    ).includes(needle));
  }, [candidates, search]);
  const visibleMatches = useMemo(() => {
    const needle = normalize(search);
    return matches.filter((match) => !needle || normalize(
      `${match.matchId} ${lostLookup.get(match.lostItemId)?.name ?? ""} ${foundLookup.get(match.foundItemId)?.name ?? ""} ${match.status}`,
    ).includes(needle));
  }, [foundLookup, lostLookup, matches, search]);
  const visibleClaims = useMemo(() => {
    const needle = normalize(search);
    return claimRows.filter((claim) => (claimStatusFilter === "all"
      || claim.status === claimStatusFilter) && (!needle || normalize(
        `${claim.foundItemId} ${claim.claimantUid} ${claim.status} ${foundLookup.get(claim.foundItemId)?.name ?? ""}`,
      ).includes(needle)));
  }, [claimRows, claimStatusFilter, foundLookup, search]);
  const selectedMatchClaims = selectedMatch
    ? (claimsByItem[selectedMatch.foundItemId] ?? []).filter(
      (claim) => claim.matchId === selectedMatch.matchId,
    )
    : [];

  function retryData() {
    setRefreshKey((current) => current + 1);
  }

  async function openFoundDetails(item: FoundItem) {
    setSelectedFound(item);
    setFoundDetails(null);
    setFoundDetailsError(null);
    setFoundDetailsLoading(true);
    try {
      setFoundDetails(await getFoundDetails(item));
    } catch (error) {
      setFoundDetailsError(authErrorMessage(error));
    } finally {
      setFoundDetailsLoading(false);
    }
  }

  async function openClaimDetails(claim: ClaimRecord) {
    setSelectedClaim(claim);
    setClaimDetails(null);
    setClaimDetailsError(null);
    setClaimDetailsLoading(true);
    try {
      setClaimDetails(await getClaimDetails(claim));
    } catch (error) {
      setClaimDetailsError(authErrorMessage(error));
    } finally {
      setClaimDetailsLoading(false);
    }
  }

  async function beginReturn(foundItem: FoundItem, claim: ClaimRecord) {
    setBusy(true);
    try {
      const [context, claimant] = await Promise.all([
        resolveReturnContext(foundItem, claim),
        getUser(claim.claimantUid),
      ]);
      setSelectedFound(null);
      setSelectedClaim(null);
      setReturnNotes("");
      setReturnTarget({ foundItem, claim, context, claimant });
    } catch (error) {
      toast(authErrorMessage(error), "error");
    } finally {
      setBusy(false);
    }
  }

  async function saveReceipt(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!receiptTarget || busy) return;
    const storageLocation = receiptForm.storageLocation.trim();
    if (!storageLocation || storageLocation.length > 200
      || receiptForm.internalNotes.trim().length > 1000) {
      toast("Enter a storage location (up to 200 characters) and notes (up to 1,000).", "error");
      return;
    }
    const adminUid = auth.currentUser?.uid;
    if (!adminUid) {
      toast("Your administrator session is required.", "error");
      return;
    }
    setBusy(true);
    try {
      await confirmItemReceived(
        receiptTarget,
        adminUid,
        storageLocation,
        receiptForm.internalNotes,
      );
      setReceiptTarget(null);
      toast("Item receipt confirmed by the server.");
    } catch (error) {
      toast(authErrorMessage(error), "error");
    } finally {
      setBusy(false);
    }
  }

  async function confirmCandidate() {
    if (!candidateToConfirm || busy) return;
    setBusy(true);
    try {
      await confirmPossibleMatch(
        candidateToConfirm.lostItem,
        candidateToConfirm.foundItem,
        candidateToConfirm.score,
        candidateToConfirm.reasons,
      );
      setCandidateToConfirm(null);
      toast("Possible match saved by the server.");
    } catch (error) {
      toast(authErrorMessage(error), "error");
    } finally {
      setBusy(false);
    }
  }

  async function refreshMatching() {
    if (busy) return;
    setBusy(true);
    let updated = 0;
    try {
      for (const match of matches) {
        if (match.status !== "possible") continue;
        const lostItem = lostLookup.get(match.lostItemId);
        const foundItem = foundLookup.get(match.foundItemId);
        if (!lostItem || !foundItem || lostItem.status !== "open"
          || foundItem.status !== "open" || foundItem.custodyStatus !== "received") continue;
        const score = scoreLostFoundPair(lostItem, foundItem);
        if (!meetsLostFoundMatchThreshold(score, matchThreshold) || !score) continue;
        await updatePossibleMatchScore(match, score.score, score.reasons);
        updated += 1;
      }
      retryData();
      toast(`Matching data refreshed. ${candidates.length} candidate(s); ${updated} existing match score(s) checked.`);
    } catch (error) {
      toast(authErrorMessage(error), "error");
    } finally {
      setBusy(false);
    }
  }

  async function updateMatch(status: MatchStatus) {
    if (!selectedMatch || busy) return;
    setBusy(true);
    try {
      await changeMatchStatus(selectedMatch.matchId, status);
      setSelectedMatch(null);
      toast(`Match status updated to ${formatStatus(status)}.`);
    } catch (error) {
      toast(authErrorMessage(error), "error");
    } finally {
      setBusy(false);
    }
  }

  async function submitEvidenceRequest(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!evidenceTarget || busy) return;
    const message = evidenceRequest.trim();
    if (message.length < 5 || message.length > 1000) {
      toast("Enter an evidence request between 5 and 1,000 characters.", "error");
      return;
    }
    setBusy(true);
    try {
      await requestClaimEvidence(evidenceTarget, message);
      setEvidenceTarget(null);
      setEvidenceRequest("");
      toast("Evidence request sent.");
    } catch (error) {
      toast(authErrorMessage(error), "error");
    } finally {
      setBusy(false);
    }
  }

  async function submitRejection(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!rejectTarget || busy) return;
    const reason = rejectionReason.trim();
    if (reason.length < 5 || reason.length > 500) {
      toast("Enter a rejection reason between 5 and 500 characters.", "error");
      return;
    }
    setBusy(true);
    try {
      await rejectClaimWrite(rejectTarget, reason);
      setRejectTarget(null);
      setRejectionReason("");
      toast("Claim rejected.");
    } catch (error) {
      toast(authErrorMessage(error), "error");
    } finally {
      setBusy(false);
    }
  }

  async function submitApproval() {
    if (!approveTarget || busy) return;
    setBusy(true);
    try {
      await approveClaimWrite(approveTarget);
      setApproveTarget(null);
      setSelectedClaim(null);
      toast("Ownership verified. The claimant can collect the item from the campus office.");
    } catch (error) {
      toast(authErrorMessage(error), "error");
    } finally {
      setBusy(false);
    }
  }

  async function submitReturn(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!returnTarget || busy) return;
    if (returnNotes.trim().length > 500) {
      toast("Return notes must be 500 characters or fewer.", "error");
      return;
    }
    const adminUid = auth.currentUser?.uid;
    if (!adminUid) {
      toast("Your administrator session is required.", "error");
      return;
    }
    setBusy(true);
    try {
      await confirmItemReturned({
        foundItem: returnTarget.foundItem,
        claimantUid: returnTarget.claim.claimantUid,
        adminUid,
        notes: returnNotes,
        ...returnTarget.context,
      });
      setReturnTarget(null);
      toast("Item return confirmed by the server.");
    } catch (error) {
      toast(authErrorMessage(error), "error");
    } finally {
      setBusy(false);
    }
  }

  async function submitOfficeSettings(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (busy) return;
    if (settingsForm.officeName.trim().length > 120
      || settingsForm.officeLocation.trim().length > 300
      || settingsForm.handoverInstructions.trim().length > 1000
      || settingsForm.collectionInstructions.trim().length > 1000) {
      toast("One or more office settings exceed the allowed length.", "error");
      return;
    }
    setBusy(true);
    try {
      const settings = {
        officeName: settingsForm.officeName.trim(),
        officeLocation: settingsForm.officeLocation.trim(),
        handoverInstructions: settingsForm.handoverInstructions.trim(),
        collectionInstructions: settingsForm.collectionInstructions.trim(),
      };
      await saveOfficeSettings(settings);
      toast("Office settings saved by the server.");
    } catch (error) {
      toast(authErrorMessage(error), "error");
    } finally {
      setBusy(false);
    }
  }

  const allFoundClaims = selectedFound && foundDetails
    ? foundDetails.claims
    : [];
  const selectedClaimFound = selectedClaim
    ? foundLookup.get(selectedClaim.foundItemId)
    : undefined;
  const selectedClaimCanDecide = Boolean(
    selectedClaim
    && claimDetails
    && (selectedClaim.status === "pending" || selectedClaim.status === "more_evidence")
    && !claimDetails.winnerUid,
  );
  const selectedClaimIsWinner = Boolean(
    selectedClaim && claimDetails?.winnerUid === selectedClaim.claimantUid,
  );
  const foundTitle = selectedFound?.name || "Found item details";

  if (loading) return <LoadingSkeleton rows={5} />;
  if (loadingError) {
    return <ErrorState description={loadingError} onRetry={retryData} title="Lost & Found data unavailable" />;
  }

  const tabButtons: Array<{ id: TabId; label: string; count?: number }> = [
    { id: "lost", label: "Lost Reports", count: lostItems.length },
    { id: "found", label: "Found Items", count: foundItems.length },
    { id: "matches", label: "Matching", count: candidates.length },
    { id: "claims", label: "Claims", count: claimRows.length },
    { id: "settings", label: "Office Settings" },
  ];

  return (
    <>
      <PageHeading
        description="Manage handovers, explainable possible matches, private ownership claims, returns, and campus office instructions."
        title="Lost & Found"
      />

      <div aria-label="Lost & Found administration" className="mb-5 flex flex-wrap gap-2" role="tablist">
        {tabButtons.map((tab) => (
          <button
            aria-selected={activeTab === tab.id}
            className={`min-h-11 rounded-lg border px-4 text-sm font-semibold focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary ${activeTab === tab.id ? "border-primary bg-blue-50 text-primary" : "border-border bg-white text-secondary hover:bg-slate-50"}`}
            key={tab.id}
            onClick={() => {
              setActiveTab(tab.id);
              setSearch("");
            }}
            role="tab"
            type="button"
          >
            {tab.label}{tab.count !== undefined ? ` (${tab.count})` : ""}
          </button>
        ))}
      </div>

      {activeTab !== "settings" && (
        <div className="mb-4 max-w-xl">
          <SearchField
            label={`Search ${activeTab === "found" ? "Found items" : activeTab === "lost" ? "Lost reports" : activeTab}`}
            onChange={(event) => setSearch(event.target.value)}
            placeholder={activeTab === "found" || activeTab === "lost" ? "Search by item name, reference, or student" : "Search records"}
            value={search}
          />
        </div>
      )}

      {activeTab === "lost" && (
        <section className="overflow-hidden rounded-xl border border-border bg-white">
          <div className="border-b border-border px-4 py-4 sm:px-5">
            <h2 className="font-semibold text-navy">Lost reports</h2>
            <p className="mt-1 text-sm text-secondary">Latest {lostItems.length} records, ordered by report time.</p>
          </div>
          {lostRows.length === 0 ? (
            <EmptyState description="New Lost reports will appear here." title="No Lost reports" />
          ) : (
            <ul className="divide-y divide-border">
              {lostRows.map((item) => (
                <li className="flex flex-wrap items-start justify-between gap-4 p-4 sm:px-5" key={item.itemId}>
                  <div className="min-w-0">
                    <p className="break-words font-semibold text-navy">{item.name}</p>
                    <p className="mt-1 break-words text-sm text-secondary">
                      {item.reference ?? item.itemId} · {categoryNames.get(item.itemCategory) ?? item.itemCategory}
                      {" · "}{getLocationLabel(locationLookup.get(item.locationId), item.locationId)}
                    </p>
                    <p className="mt-1 text-xs text-secondary">
                      Lost {formatTime(item.lostAt)} · Reporter {item.reporterId}
                    </p>
                    <p className="mt-2 max-w-3xl whitespace-pre-wrap text-sm text-secondary">{item.description}</p>
                  </div>
                  <span className="rounded-full bg-slate-100 px-2.5 py-1 text-xs font-medium capitalize text-secondary">
                    {item.status === "returned" ? "Resolved" : formatStatus(item.status)}
                  </span>
                </li>
              ))}
            </ul>
          )}
        </section>
      )}

      {activeTab === "found" && (
        <section className="overflow-hidden rounded-xl border border-border bg-white">
          <div className="border-b border-border px-4 py-4 sm:px-5">
            <h2 className="font-semibold text-navy">Found item handovers</h2>
            <p className="mt-1 text-sm text-secondary">Latest {foundItems.length} records, ordered by report time.</p>
          </div>
          {foundRows.length === 0 ? (
            <EmptyState description="New found reports will appear here." title="No Found items" />
          ) : (
            <ul className="divide-y divide-border">
              {foundRows.map((item) => (
                <li className="flex flex-wrap items-center justify-between gap-4 p-4 sm:px-5" key={item.itemId}>
                  <div className="min-w-0">
                    <p className="break-words font-semibold text-navy">{item.name}</p>
                    <p className="mt-1 break-words text-sm text-secondary">
                      {item.reference ?? item.itemId} · {categoryNames.get(item.itemCategory) ?? item.itemCategory}
                      {" · "}{getLocationLabel(locationLookup.get(item.locationId), item.locationId)}
                    </p>
                    <p className="mt-1 text-xs text-secondary">
                      Found {formatTime(item.foundAt)} · Reporter {item.reporterId}
                    </p>
                  </div>
                  <div className="flex shrink-0 flex-wrap items-center gap-2">
                    <span className={`rounded-full px-2.5 py-1 text-xs font-medium ${item.custodyStatus === "received" || item.custodyStatus === "returned" ? "bg-green-50 text-green-700" : item.custodyStatus === "reserved" ? "bg-blue-50 text-blue-800" : "bg-amber-50 text-amber-900"}`}>
                      {item.custodyStatus === "returned" ? "Returned"
                        : item.custodyStatus === "reserved" ? "Reserved for claimant"
                          : item.custodyStatus === "received" ? "Received by Admin"
                            : "Awaiting Handover"}
                    </span>
                    <Button onClick={() => void openFoundDetails(item)} size="small" variant="secondary">
                      Details
                    </Button>
                  </div>
                </li>
              ))}
            </ul>
          )}
        </section>
      )}

      {activeTab === "matches" && (
        <div className="space-y-5">
          <section className="overflow-hidden rounded-xl border border-border bg-white">
            <div className="border-b border-border px-4 py-4 sm:px-5">
              <h2 className="font-semibold text-navy">Candidate matches</h2>
              <p className="mt-1 text-sm text-secondary">Weighted scores compare category, name, description, location, and event time. Found items must be received by an administrator. A score is a lead, not proof of ownership.</p>
              <Button className="mt-3" disabled={busy || loading} onClick={() => void refreshMatching()} size="small" variant="secondary">
                {busy ? "Refreshing…" : "Refresh matches"}
              </Button>
            </div>
            {visibleCandidates.length === 0 ? (
              <EmptyState description="No unconfirmed pairs meet the configured score threshold and event-time window." title="No possible matches" />
            ) : (
              <ul className="divide-y divide-border">
                {visibleCandidates.map((candidate) => (
                  <li className="flex flex-wrap items-center justify-between gap-4 p-4 sm:px-5" key={candidate.matchId}>
                    <div className="min-w-0">
                      <p className="font-semibold text-navy">{candidate.lostItem.name} <span className="text-secondary">↔</span> {candidate.foundItem.name}</p>
                      <p className="mt-1 text-sm text-secondary">
                        Lost {formatTime(candidate.lostItem.lostAt)} · Found {formatTime(candidate.foundItem.foundAt)}
                      </p>
                      <p className="mt-2 text-sm font-medium text-navy">Score: {candidate.score}/100</p>
                      <p className="mt-1 text-sm leading-5 text-secondary">{Object.values(candidate.reasons).join(" · ")}</p>
                    </div>
                    <Button disabled={busy} onClick={() => setCandidateToConfirm(candidate)} size="small" variant="secondary">
                      Confirm possible match
                    </Button>
                  </li>
                ))}
              </ul>
            )}
          </section>
          <section className="overflow-hidden rounded-xl border border-border bg-white">
            <div className="border-b border-border px-4 py-4 sm:px-5">
              <h2 className="font-semibold text-navy">Existing matches</h2>
            </div>
            {visibleMatches.length === 0 ? (
              <EmptyState description="Confirmed possible matches will appear here." title="No matches yet" />
            ) : (
              <ul className="divide-y divide-border">
                {visibleMatches.map((match) => (
                  <li className="flex flex-wrap items-center justify-between gap-4 p-4 sm:px-5" key={match.matchId}>
                    <div>
                      <p className="font-semibold text-navy">
                        {lostLookup.get(match.lostItemId)?.name ?? match.lostItemId}
                        {" ↔ "}
                        {foundLookup.get(match.foundItemId)?.name ?? match.foundItemId}
                      </p>
                      <p className="mt-1 text-sm text-secondary">
                        {match.matchId} · {match.score === undefined ? "Legacy match" : `Score ${match.score}/100`}
                      </p>
                    </div>
                    <div className="flex items-center gap-2">
                      <span className="rounded-full bg-slate-100 px-2.5 py-1 text-xs font-medium capitalize text-secondary">{formatMatchStatus(match.status)}</span>
                      <Button onClick={() => setSelectedMatch(match)} size="small" variant="secondary">Review</Button>
                    </div>
                  </li>
                ))}
              </ul>
            )}
          </section>
        </div>
      )}

      {activeTab === "claims" && (
        <section className="overflow-hidden rounded-xl border border-border bg-white">
          <div className="border-b border-border px-4 py-4 sm:px-5">
            <h2 className="font-semibold text-navy">Ownership claims</h2>
            <p className="mt-1 text-sm text-secondary">Private evidence is visible only to authorized administrators and the claimant.</p>
            <label className="mt-3 block max-w-xs space-y-1 text-sm font-medium text-navy">
              Filter by status
              <select
                className="w-full rounded-lg border border-border bg-white p-2"
                onChange={(event) => setClaimStatusFilter(event.target.value)}
                value={claimStatusFilter}
              >
                <option value="all">All statuses</option>
                <option value="pending">Pending</option>
                <option value="more_evidence">Verification required</option>
                <option value="approved">Approved</option>
                <option value="rejected">Rejected</option>
                <option value="completed">Completed</option>
              </select>
            </label>
          </div>
          {claimsError ? (
            <ErrorState description={claimsError} onRetry={retryData} title="Claims unavailable" />
          ) : claimsLoading ? (
            <div className="p-5"><LoadingSkeleton rows={3} /></div>
          ) : visibleClaims.length === 0 ? (
            <EmptyState description="Submitted claims will appear here for Found reports." title="No claims yet" />
          ) : (
            <ul className="divide-y divide-border">
              {visibleClaims.map((claim) => (
                <li className="flex flex-wrap items-center justify-between gap-4 p-4 sm:px-5" key={`${claim.foundItemId}_${claim.claimantUid}`}>
                  <div className="min-w-0">
                    <p className="font-semibold text-navy">
                      {foundLookup.get(claim.foundItemId)?.name ?? claim.foundItemId}
                    </p>
                    <p className="mt-1 text-sm text-secondary">
                      Claimant {claim.claimantUid} · {formatStatus(claim.status)} · Submitted {formatTime(claim.createdAt)}
                    </p>
                    <p className="mt-1 break-words text-sm text-secondary">Private evidence: {claim.evidence}</p>
                  </div>
                  <Button onClick={() => void openClaimDetails(claim)} size="small" variant="secondary">
                    Review claim
                  </Button>
                </li>
              ))}
            </ul>
          )}
        </section>
      )}

      {activeTab === "settings" && (
        <section className="max-w-3xl rounded-xl border border-border bg-white p-4 sm:p-6">
          <h2 className="font-semibold text-navy">Campus Lost & Found office</h2>
          <p className="mt-1 text-sm leading-6 text-secondary">These instructions are shown to students. Leave fields blank only when the campus administrator should be contacted for details.</p>
          <form className="mt-5 grid gap-4" onSubmit={(event) => void submitOfficeSettings(event)}>
            <TextField
              label="Office name"
              maxLength={120}
              onChange={(event) => setSettingsForm((value) => ({ ...value, officeName: event.target.value }))}
              value={settingsForm.officeName}
            />
            <TextField
              label="Office location"
              maxLength={300}
              onChange={(event) => setSettingsForm((value) => ({ ...value, officeLocation: event.target.value }))}
              value={settingsForm.officeLocation}
            />
            <label className="block space-y-2 text-sm font-medium text-navy">
              Handover instructions
              <textarea
                className="min-h-24 w-full rounded-lg border border-border bg-white p-3 text-sm font-normal text-navy focus:border-primary focus:outline-none focus:ring-2 focus:ring-primary/20"
                maxLength={1000}
                onChange={(event) => setSettingsForm((value) => ({ ...value, handoverInstructions: event.target.value }))}
                value={settingsForm.handoverInstructions}
              />
            </label>
            <label className="block space-y-2 text-sm font-medium text-navy">
              Collection instructions
              <textarea
                className="min-h-24 w-full rounded-lg border border-border bg-white p-3 text-sm font-normal text-navy focus:border-primary focus:outline-none focus:ring-2 focus:ring-primary/20"
                maxLength={1000}
                onChange={(event) => setSettingsForm((value) => ({ ...value, collectionInstructions: event.target.value }))}
                value={settingsForm.collectionInstructions}
              />
            </label>
            <div className="flex flex-wrap gap-3">
              <Button disabled={busy} type="submit">{busy ? "Saving…" : "Save office settings"}</Button>
              <Button
                disabled={busy}
                onClick={() => setSettingsForm(officeSettings)}
                type="button"
                variant="secondary"
              >
                Reset
              </Button>
            </div>
          </form>
        </section>
      )}

      <Dialog
        footer={
          <>
            <Button disabled={busy} onClick={() => setSelectedFound(null)} variant="secondary">Close</Button>
            {selectedFound && foundDetails && selectedFound.custodyStatus === "pending_handover"
              && selectedFound.status !== "returned" && (
                <Button
                  disabled={busy}
                  onClick={() => {
                    setReceiptTarget(selectedFound);
                    setReceiptForm({ storageLocation: "", internalNotes: "" });
                    setSelectedFound(null);
                  }}
                >
                  Confirm Item Received
                </Button>
              )}
            {selectedFound && foundDetails?.winnerUid
              && selectedFound.custodyStatus === "reserved"
              && selectedFound.status !== "returned" && (
                <Button
                  disabled={busy}
                  onClick={() => {
                    const winningClaim = allFoundClaims.find((claim) =>
                      claim.claimantUid === foundDetails.winnerUid && claim.status === "approved");
                    if (!winningClaim) {
                      toast("The winning claim record could not be loaded.", "error");
                      return;
                    }
                    void beginReturn(selectedFound, winningClaim);
                  }}
                  variant="secondary"
                >
                  Confirm Item Returned
                </Button>
              )}
          </>
        }
        onClose={() => setSelectedFound(null)}
        open={selectedFound !== null}
        title={foundTitle}
      >
        {foundDetailsLoading ? <LoadingSkeleton rows={3} />
          : foundDetailsError ? <ErrorState description={foundDetailsError} title="Could not load item details" />
            : selectedFound && foundDetails ? (
              <div className="space-y-3 text-sm leading-6">
                <p><strong>Reference:</strong> {selectedFound.reference ?? "Legacy record"}</p>
                <p><strong>Category:</strong> {categoryNames.get(selectedFound.itemCategory) ?? selectedFound.itemCategory}</p>
                <p><strong>Location:</strong> {getLocationLabel(locationLookup.get(selectedFound.locationId), selectedFound.locationId)}</p>
                <p><strong>Found:</strong> {formatTime(selectedFound.foundAt)}</p>
                <p><strong>Public description:</strong> {selectedFound.description}</p>
                <p><strong>Status:</strong> {formatStatus(selectedFound.status)}</p>
                <p><strong>Custody:</strong> {selectedFound.custodyStatus === "reserved"
                  ? "Reserved for the approved claimant"
                  : selectedFound.custodyStatus === "returned" ? "Returned"
                    : selectedFound.custodyStatus === "received"
                      ? "Received by Admin" : "Awaiting Handover"}</p>
                <p><strong>Reporter:</strong> {foundDetails.reporter?.name ?? selectedFound.reporterId}{foundDetails.reporter?.email ? ` · ${foundDetails.reporter.email}` : ""}</p>
                {foundDetails.custody && (
                  <>
                    <p><strong>Storage:</strong> {foundDetails.custody.storageLocation || "—"}</p>
                    <p><strong>Internal notes:</strong> {foundDetails.custody.internalNotes || "—"}</p>
                    {foundDetails.custody.returnedAt && <p><strong>Returned:</strong> {formatTime(foundDetails.custody.returnedAt)}</p>}
                    {foundDetails.custody.returnNotes && <p><strong>Return notes:</strong> {foundDetails.custody.returnNotes}</p>}
                  </>
                )}
                {foundDetails.winnerUid && <p><strong>Verified claimant:</strong> {foundDetails.winnerUid}</p>}
                <div>
                  <strong>Custody history</strong>
                  {foundDetails.history.length === 0 ? <p className="text-secondary">No history recorded.</p> : (
                    <ul className="mt-1 list-inside list-disc text-secondary">
                      {foundDetails.history.map((event) => (
                        <li key={`${event.action}_${event.createdAt}`}>
                          {eventLabel(event)} · {formatTime(event.createdAt)} · {event.actorUid}
                        </li>
                      ))}
                    </ul>
                  )}
                </div>
              </div>
            ) : null}
      </Dialog>

      <Dialog
        footer={
          <>
            <Button disabled={busy} onClick={() => setSelectedClaim(null)} variant="secondary">Close</Button>
            {selectedClaimCanDecide && selectedClaim && (
              <>
                {(selectedClaim.status === "pending" || selectedClaim.status === "more_evidence") && (
                  <Button
                    disabled={busy}
                    onClick={() => {
                      setEvidenceTarget(selectedClaim);
                      setEvidenceRequest("");
                      setSelectedClaim(null);
                    }}
                    size="small"
                    variant="secondary"
                  >
                    Request Evidence
                  </Button>
                )}
                <Button
                  disabled={busy}
                  onClick={() => {
                    setRejectTarget(selectedClaim);
                    setRejectionReason("");
                    setSelectedClaim(null);
                  }}
                  size="small"
                  variant="danger"
                >
                  Reject
                </Button>
                {selectedClaim.status === "pending" || selectedClaim.status === "more_evidence" ? (
                  <Button
                    disabled={busy || selectedClaimFound?.custodyStatus !== "received"}
                    onClick={() => {
                      setApproveTarget(selectedClaim);
                      setSelectedClaim(null);
                    }}
                    size="small"
                    title={selectedClaimFound?.custodyStatus !== "received" ? "Confirm receipt before verifying ownership." : undefined}
                  >
                    Verify Ownership
                  </Button>
                ) : null}
              </>
            )}
            {selectedClaimIsWinner && selectedClaimFound?.custodyStatus === "reserved"
              && selectedClaimFound.status !== "returned" && selectedClaim && (
                <Button
                  disabled={busy}
                  onClick={() => void beginReturn(selectedClaimFound, selectedClaim)}
                  size="small"
                >
                  Confirm Item Returned
                </Button>
              )}
          </>
        }
        onClose={() => setSelectedClaim(null)}
        open={selectedClaim !== null}
        title="Ownership claim review"
      >
        {claimDetailsLoading ? <LoadingSkeleton rows={4} />
          : claimDetailsError ? <ErrorState description={claimDetailsError} title="Could not load claim details" />
            : selectedClaim && claimDetails ? (
              <div className="space-y-3 text-sm leading-6">
                <p><strong>Found item:</strong> {selectedClaimFound?.name ?? selectedClaim.foundItemId} · {selectedClaimFound?.reference ?? selectedClaim.foundItemId}</p>
                <p><strong>Category and location:</strong> {selectedClaimFound ? `${categoryNames.get(selectedClaimFound.itemCategory) ?? selectedClaimFound.itemCategory} · ${getLocationLabel(locationLookup.get(selectedClaimFound.locationId), selectedClaimFound.locationId)}` : "Unavailable"}</p>
                <p><strong>Claimant:</strong> {claimDetails.claimant?.name ?? selectedClaim.claimantUid}{claimDetails.claimant?.email ? ` · ${claimDetails.claimant.email}` : ""}</p>
                <p><strong>Status:</strong> {formatStatus(selectedClaim.status)} · submitted {formatTime(selectedClaim.createdAt)}</p>
                <p className="break-words"><strong>Private evidence:</strong> {selectedClaim.evidence}</p>
                {selectedClaim.additionalEvidence && <p className="break-words"><strong>Additional evidence:</strong> {selectedClaim.additionalEvidence}</p>}
                <div className="grid gap-3 sm:grid-cols-2">
                  <figure>
                    <figcaption className="mb-1 font-semibold">Lost report photo</figcaption>
                    {claimDetails.lostPhotoData ? (
                      <img
                        alt="Lost report item"
                        className="max-h-48 w-full rounded-lg border border-border bg-slate-50 object-contain"
                        src={`data:image/jpeg;base64,${claimDetails.lostPhotoData}`}
                      />
                    ) : <p className="text-secondary">No photo was saved.</p>}
                  </figure>
                  <figure>
                    <figcaption className="mb-1 font-semibold">Found item photo</figcaption>
                    {claimDetails.foundPhotoData ? (
                      <img
                        alt="Found item"
                        className="max-h-48 w-full rounded-lg border border-border bg-slate-50 object-contain"
                        src={`data:image/jpeg;base64,${claimDetails.foundPhotoData}`}
                      />
                    ) : <p className="text-secondary">No photo was saved.</p>}
                  </figure>
                </div>
                {claimDetails.photoError && (
                  <p className="text-error" role="status">{claimDetails.photoError}</p>
                )}
                {selectedClaim.adminRequest && <p className="break-words"><strong>Last evidence request:</strong> {selectedClaim.adminRequest}</p>}
                <div>
                  <strong>Verification request history</strong>
                  {claimDetails.verificationRequests.length === 0 ? (
                    <p className="text-secondary">No saved request history.</p>
                  ) : (
                    <ol className="mt-1 list-decimal space-y-2 pl-5 text-secondary">
                      {claimDetails.verificationRequests.map((request) => (
                        <li key={request.requestId}>
                          <p className="break-words">
                            {formatTime(request.createdAt)} · {formatStatus(request.status)}
                          </p>
                          <p className="break-words"><strong>Request:</strong> {request.message}</p>
                          {request.response && (
                            <p className="break-words"><strong>Response:</strong> {request.response}</p>
                          )}
                        </li>
                      ))}
                    </ol>
                  )}
                </div>
                {selectedClaim.rejectionReason && <p className="break-words"><strong>Rejection reason:</strong> {selectedClaim.rejectionReason}</p>}
                <p><strong>Custody:</strong> {selectedClaimFound?.custodyStatus === "reserved"
                  ? "Reserved for the approved claimant"
                  : selectedClaimFound?.custodyStatus === "returned" ? "Returned"
                    : selectedClaimFound?.custodyStatus === "received"
                      ? "Received by Admin" : "Awaiting Handover"}</p>
                {claimDetails.custody?.storageLocation && <p><strong>Storage:</strong> {claimDetails.custody.storageLocation}</p>}
                {claimDetails.linkedLostItem && (
                  <p><strong>Linked Lost report:</strong> {claimDetails.linkedLostItem.name} · {claimDetails.linkedLostItem.reference ?? claimDetails.linkedLostItem.itemId} · {formatStatus(claimDetails.linkedLostItem.status)}</p>
                )}
                {claimDetails.match && <p><strong>Match:</strong> {formatMatchStatus(claimDetails.match.status)} · {claimDetails.match.matchId}</p>}
                <div>
                  <strong>Other claims</strong>
                  {claimDetails.otherClaims.length === 0 ? <p className="text-secondary">None</p> : (
                    <ul className="mt-1 list-inside list-disc text-secondary">
                      {claimDetails.otherClaims.map((claim) => (
                        <li key={claim.claimantUid}>{claim.claimantUid} · {formatStatus(claim.status)}</li>
                      ))}
                    </ul>
                  )}
                </div>
                <div>
                  <strong>Custody history</strong>
                  {claimDetails.history.length === 0 ? <p className="text-secondary">No history recorded.</p> : (
                    <ul className="mt-1 list-inside list-disc text-secondary">
                      {claimDetails.history.map((event) => (
                        <li key={`${event.action}_${event.createdAt}`}>
                          {eventLabel(event)} · {formatTime(event.createdAt)} · {event.actorUid}
                        </li>
                      ))}
                    </ul>
                  )}
                </div>
                {selectedClaimFound?.custodyStatus !== "received" && selectedClaimCanDecide && (
                  <p className="rounded-lg border border-amber-200 bg-amber-50 p-3 text-amber-900">
                    Confirm physical receipt before verifying ownership.
                  </p>
                )}
                {claimDetails.winnerUid && <p><strong>Winner:</strong> {claimDetails.winnerUid}</p>}
              </div>
            ) : null}
      </Dialog>

      <Dialog
        footer={
          <>
            <Button disabled={busy} onClick={() => setSelectedMatch(null)} variant="secondary">Close</Button>
            {selectedMatch?.status === "possible" && (
              <Button disabled={busy} onClick={() => void updateMatch("under_review")} variant="secondary">Start Review</Button>
            )}
            {selectedMatch?.status === "under_review" && (
              <Button disabled={busy} onClick={() => void updateMatch("verified")}>Verify Match</Button>
            )}
            {selectedMatch && ["possible", "under_review", "verified"].includes(selectedMatch.status) && (
              <Button disabled={busy} onClick={() => void updateMatch("rejected")} variant="danger">Reject Match</Button>
            )}
          </>
        }
        onClose={() => setSelectedMatch(null)}
        open={selectedMatch !== null}
        title="Match review"
      >
        {selectedMatch && (
          <div className="space-y-2 text-sm leading-6">
            <p><strong>Lost report:</strong> {lostLookup.get(selectedMatch.lostItemId)?.reference ?? "Reference unavailable"} · {lostLookup.get(selectedMatch.lostItemId)?.name ?? "Report unavailable"}</p>
            <p><strong>Found item:</strong> {foundLookup.get(selectedMatch.foundItemId)?.reference ?? "Reference unavailable"} · {foundLookup.get(selectedMatch.foundItemId)?.name ?? "Item unavailable"}</p>
            <p><strong>Status:</strong> {formatMatchStatus(selectedMatch.status)}</p>
            <p><strong>Score:</strong> {selectedMatch.score === undefined ? "Unavailable for this legacy match" : `${selectedMatch.score}/100`}</p>
            {selectedMatch.reasons && (
              <ul className="list-inside list-disc text-secondary">
                {Object.values(selectedMatch.reasons).map((reason) => <li key={reason}>{reason}</li>)}
              </ul>
            )}
            <p><strong>Created:</strong> {formatTime(selectedMatch.createdAt)}</p>
            <p className="text-secondary">A match is a possible lead, not proof of ownership. Physical verification requires a separate claim decision.</p>
            {selectedMatch.status === "verified" && selectedMatchClaims.length === 0 && (
              <p className="rounded-lg border border-amber-200 bg-amber-50 p-3 text-amber-900">
                Waiting for the student to submit an ownership claim.
              </p>
            )}
          </div>
        )}
      </Dialog>

      <Dialog
        footer={<>
          <Button disabled={busy} onClick={() => setReceiptTarget(null)} variant="secondary">Cancel</Button>
          <Button disabled={busy} form="receipt-form" type="submit">{busy ? "Saving…" : "Confirm receipt"}</Button>
        </>}
        onClose={() => setReceiptTarget(null)}
        open={receiptTarget !== null}
        title="Confirm Item Received"
      >
        <form className="grid gap-4" id="receipt-form" onSubmit={(event) => void saveReceipt(event)}>
          <p className="text-sm leading-6 text-secondary">Confirm that the physical item is now in campus custody.</p>
          <TextField
            label="Storage location"
            maxLength={200}
            onChange={(event) => setReceiptForm((value) => ({ ...value, storageLocation: event.target.value }))}
            required
            value={receiptForm.storageLocation}
          />
          <label className="block space-y-2 text-sm font-medium text-navy">
            Internal notes (optional)
            <textarea
              className="min-h-24 w-full rounded-lg border border-border bg-white p-3 text-sm font-normal text-navy focus:border-primary focus:outline-none focus:ring-2 focus:ring-primary/20"
              maxLength={1000}
              onChange={(event) => setReceiptForm((value) => ({ ...value, internalNotes: event.target.value }))}
              value={receiptForm.internalNotes}
            />
          </label>
        </form>
      </Dialog>

      <Dialog
        footer={<>
          <Button disabled={busy} onClick={() => setEvidenceTarget(null)} variant="secondary">Cancel</Button>
          <Button disabled={busy} form="evidence-request-form" type="submit">{busy ? "Sending…" : "Request evidence"}</Button>
        </>}
        onClose={() => setEvidenceTarget(null)}
        open={evidenceTarget !== null}
        title="Request More Evidence"
      >
        <form className="grid gap-4" id="evidence-request-form" onSubmit={(event) => void submitEvidenceRequest(event)}>
          <label className="block space-y-2 text-sm font-medium text-navy">
            What additional evidence is needed?
            <textarea
              className="min-h-28 w-full rounded-lg border border-border bg-white p-3 text-sm font-normal text-navy focus:border-primary focus:outline-none focus:ring-2 focus:ring-primary/20"
              maxLength={1000}
              minLength={5}
              onChange={(event) => setEvidenceRequest(event.target.value)}
              required
              value={evidenceRequest}
            />
          </label>
        </form>
      </Dialog>

      <Dialog
        footer={<>
          <Button disabled={busy} onClick={() => setRejectTarget(null)} variant="secondary">Cancel</Button>
          <Button disabled={busy} form="reject-claim-form" type="submit" variant="danger">{busy ? "Saving…" : "Reject claim"}</Button>
        </>}
        onClose={() => setRejectTarget(null)}
        open={rejectTarget !== null}
        title="Reject Claim"
      >
        <form className="grid gap-4" id="reject-claim-form" onSubmit={(event) => void submitRejection(event)}>
          <label className="block space-y-2 text-sm font-medium text-navy">
            Rejection reason
            <textarea
              className="min-h-28 w-full rounded-lg border border-border bg-white p-3 text-sm font-normal text-navy focus:border-primary focus:outline-none focus:ring-2 focus:ring-primary/20"
              maxLength={500}
              minLength={5}
              onChange={(event) => setRejectionReason(event.target.value)}
              required
              value={rejectionReason}
            />
          </label>
        </form>
      </Dialog>

      <Dialog
        footer={<>
          <Button disabled={busy} onClick={() => setCandidateToConfirm(null)} variant="secondary">Cancel</Button>
          <Button disabled={busy} onClick={() => void confirmCandidate()}>{busy ? "Saving…" : "Confirm possible match"}</Button>
        </>}
        onClose={() => setCandidateToConfirm(null)}
        open={candidateToConfirm !== null}
        title="Confirm Possible Match"
      >
        {candidateToConfirm && (
          <div className="space-y-3 text-sm leading-6">
            <p><strong>Lost:</strong> {candidateToConfirm.lostItem.name}</p>
            <p><strong>Found:</strong> {candidateToConfirm.foundItem.name}</p>
            <p><strong>Weighted score:</strong> {candidateToConfirm.score}/100</p>
            <ul className="list-inside list-disc text-secondary">
              {Object.values(candidateToConfirm.reasons).map((reason) => <li key={reason}>{reason}</li>)}
            </ul>
            <p className="rounded-lg border border-amber-200 bg-amber-50 p-3 text-amber-900">A possible match is not proof of ownership.</p>
          </div>
        )}
      </Dialog>

      <Dialog
        footer={<>
          <Button disabled={busy} onClick={() => setApproveTarget(null)} variant="secondary">Cancel</Button>
          <Button disabled={busy} onClick={() => void submitApproval()}>{busy ? "Saving…" : "Verify ownership"}</Button>
        </>}
        onClose={() => setApproveTarget(null)}
        open={approveTarget !== null}
        title="Verify Ownership"
      >
        <p className="text-sm leading-6 text-secondary">
          Confirm physical receipt and verify the claimant’s ownership evidence. Approval reserves one winner but does not mean the item has been returned.
        </p>
      </Dialog>

      <Dialog
        footer={<>
          <Button disabled={busy} onClick={() => setReturnTarget(null)} variant="secondary">Cancel</Button>
          <Button disabled={busy} form="return-item-form" type="submit">{busy ? "Saving…" : "Confirm item returned"}</Button>
        </>}
        onClose={() => setReturnTarget(null)}
        open={returnTarget !== null}
        title="Confirm Item Returned"
      >
        <form className="grid gap-4" id="return-item-form" onSubmit={(event) => void submitReturn(event)}>
          <p className="text-sm leading-6 text-secondary">
            Confirm the verified item was handed to {returnTarget?.claimant?.name ?? "the verified student"}
            {" · Roll number: "}{returnTarget?.claimant?.rollNumber || "Unavailable"}.
            {" "}This resolves only the linked report and match, when present.
          </p>
          {officeSettings.collectionInstructions && (
            <p className="rounded-lg border border-blue-200 bg-blue-50 p-3 text-sm text-blue-900">
              Collection instructions: {officeSettings.collectionInstructions}
            </p>
          )}
          <label className="block space-y-2 text-sm font-medium text-navy">
            Return notes (optional)
            <textarea
              className="min-h-24 w-full rounded-lg border border-border bg-white p-3 text-sm font-normal text-navy focus:border-primary focus:outline-none focus:ring-2 focus:ring-primary/20"
              maxLength={500}
              onChange={(event) => setReturnNotes(event.target.value)}
              value={returnNotes}
            />
          </label>
        </form>
      </Dialog>
    </>
  );
}
