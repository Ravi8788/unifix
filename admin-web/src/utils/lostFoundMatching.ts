export const LOST_FOUND_MATCH_WINDOW_MS = 14 * 24 * 60 * 60 * 1000;
export const LOST_FOUND_MATCH_ENGINE_VERSION = "weighted-v1";

const WEIGHTS = {
  category: 25,
  name: 30,
  description: 20,
  location: 15,
  time: 10,
} as const;

export type MatchReasonKey = keyof typeof WEIGHTS;
export type MatchReasons = Partial<Record<MatchReasonKey, string>>;
export type MatchableLostItem = {
  itemCategory?: string;
  name?: string;
  nameNormalized?: string;
  description?: string;
  locationId?: string;
  lostAt?: number;
};
export type MatchableFoundItem = Omit<MatchableLostItem, "lostAt"> & { foundAt?: number };
export type LostFoundMatchScore = {
  score: number;
  reasons: MatchReasons;
};

function normalizedValue(value: string | undefined) {
  return value?.trim().toLowerCase() ?? "";
}

function canonicalToken(token: string) {
  switch (token) {
    case "cell":
    case "cellphone":
    case "mobile":
    case "smartphone":
      return "phone";
    case "backpack":
    case "rucksack":
      return "bag";
    case "purse":
      return "wallet";
    case "flask":
      return "bottle";
    case "earphones":
    case "headphones":
      return "earbuds";
    case "identity":
    case "idcard":
      return "id";
    case "colour":
      return "color";
    default:
      return token;
  }
}

function tokens(value: string | undefined) {
  return new Set(
    (value ?? "")
      .normalize("NFD")
      .replace(/\p{M}+/gu, "")
      .toLowerCase()
      .match(/[a-z0-9]+/g)
      ?.map(canonicalToken) ?? [],
  );
}

function jaccardPercent(left: Set<string>, right: Set<string>) {
  const union = new Set([...left, ...right]);
  if (union.size === 0) return 0;
  let intersection = 0;
  for (const token of left) {
    if (right.has(token)) intersection += 1;
  }
  return Math.round(intersection * 100 / union.size);
}

function weightedPoints(weight: number, similarity: number) {
  return Math.round(weight * similarity / 100);
}

function reason(description: string, points: number, maximum: number) {
  return `${description} (+${points}/${maximum})`;
}

export function scoreLostFoundPair(
  lost: MatchableLostItem,
  found: MatchableFoundItem,
): LostFoundMatchScore | null {
  const lostAt = lost.lostAt;
  const foundAt = found.foundAt;
  if (typeof lostAt !== "number" || !Number.isFinite(lostAt) || lostAt <= 0
    || typeof foundAt !== "number" || !Number.isFinite(foundAt) || foundAt < lostAt
    || foundAt - lostAt > LOST_FOUND_MATCH_WINDOW_MS) {
    return null;
  }

  let weightedTotal = 0;
  let availableWeight = 0;
  let hasSharedItemTerms = false;
  const reasons: MatchReasons = {};
  const lostCategory = normalizedValue(lost.itemCategory);
  const foundCategory = normalizedValue(found.itemCategory);
  if (lostCategory && foundCategory) {
    const points = lostCategory === foundCategory ? WEIGHTS.category : 0;
    weightedTotal += points;
    availableWeight += WEIGHTS.category;
    reasons.category = reason("Category", points, WEIGHTS.category);
  }

  const lostName = lost.nameNormalized?.trim() || lost.name;
  const foundName = found.nameNormalized?.trim() || found.name;
  const lostNameTokens = tokens(lostName);
  const foundNameTokens = tokens(foundName);
  if (lostNameTokens.size > 0 && foundNameTokens.size > 0) {
    const similarity = jaccardPercent(lostNameTokens, foundNameTokens);
    const points = weightedPoints(WEIGHTS.name, similarity);
    weightedTotal += points;
    availableWeight += WEIGHTS.name;
    hasSharedItemTerms ||= similarity > 0;
    reasons.name = reason(`Name similarity ${similarity}%`, points, WEIGHTS.name);
  }

  const lostDescriptionTokens = tokens(lost.description);
  const foundDescriptionTokens = tokens(found.description);
  if (lostDescriptionTokens.size > 0 && foundDescriptionTokens.size > 0) {
    const similarity = jaccardPercent(lostDescriptionTokens, foundDescriptionTokens);
    const points = weightedPoints(WEIGHTS.description, similarity);
    weightedTotal += points;
    availableWeight += WEIGHTS.description;
    hasSharedItemTerms ||= similarity > 0;
    reasons.description = reason(
      `Description similarity ${similarity}%`,
      points,
      WEIGHTS.description,
    );
  }

  const lostLocation = normalizedValue(lost.locationId);
  const foundLocation = normalizedValue(found.locationId);
  if (lostLocation && foundLocation) {
    const sameLocation = lostLocation === foundLocation;
    const points = sameLocation ? WEIGHTS.location : 0;
    weightedTotal += points;
    availableWeight += WEIGHTS.location;
    reasons.location = reason(
      sameLocation ? "Same location" : "Different location",
      points,
      WEIGHTS.location,
    );
  }

  const elapsed = foundAt - lostAt;
  const daysAfterLoss = Math.floor(elapsed / (24 * 60 * 60 * 1000));
  const timeSimilarity = Math.round(
    (LOST_FOUND_MATCH_WINDOW_MS - elapsed) * 100 / LOST_FOUND_MATCH_WINDOW_MS,
  );
  const timePoints = weightedPoints(WEIGHTS.time, timeSimilarity);
  weightedTotal += timePoints;
  availableWeight += WEIGHTS.time;
  reasons.time = reason(
    `Found ${daysAfterLoss} day(s) after loss`,
    timePoints,
    WEIGHTS.time,
  );

  if (availableWeight === 0 || !hasSharedItemTerms) return null;
  return {
    score: Math.round(weightedTotal * 100 / availableWeight),
    reasons,
  };
}

export function meetsLostFoundMatchThreshold(
  result: LostFoundMatchScore | null,
  threshold: number,
) {
  return result !== null && Number.isInteger(threshold)
    && threshold >= 10 && threshold <= 100 && result.score >= threshold;
}
