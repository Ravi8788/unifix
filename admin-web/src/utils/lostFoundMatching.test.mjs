import assert from "node:assert/strict";
import test from "node:test";
import {
  meetsLostFoundMatchThreshold,
  scoreLostFoundPair,
} from "./lostFoundMatching.ts";

const dayMs = 24 * 60 * 60 * 1000;

function item(name, description, locationId, eventTime, itemCategory = "electronics") {
  return {
    name,
    nameNormalized: name.toLowerCase(),
    description,
    locationId,
    itemCategory,
    ...eventTime,
  };
}

test("normalizes synonyms and accents with stable reason fields", () => {
  const lost = item(
    "Mobile Phone",
    "A blue cellphone with a cracked corner.",
    "loc_a",
    { lostAt: 1_000 },
  );
  const found = item(
    "Smartphone",
    "A blue phone with a cracked corner.",
    "loc_a",
    { foundAt: 1_000 + dayMs },
  );
  lost.nameNormalized = "mobile phone";
  found.nameNormalized = "smartphone";

  const result = scoreLostFoundPair(lost, found);

  assert.equal(result?.score, 99);
  assert.deepEqual(Object.keys(result?.reasons ?? {}).sort(), [
    "category", "description", "location", "name", "time",
  ]);
});

test("omits unavailable description weight and accepts normalized token synonyms", () => {
  const lost = item("Bóttle", "", "loc_a", { lostAt: 1_000 });
  const found = item("Bottle", "", "loc_b", { foundAt: 1_000 });
  lost.description = undefined;
  found.description = undefined;

  const result = scoreLostFoundPair(lost, found);

  assert.equal(result?.score, 81);
  assert.equal("description" in (result?.reasons ?? {}), false);
});

test("rejects unrelated terms and dates outside the inclusive 14-day window", () => {
  const lost = item("Wallet", "Black leather wallet", "loc_a", { lostAt: 1_000 });
  const unrelated = item("Umbrella", "Green rain umbrella", "loc_a", { foundAt: 1_000 });
  const late = item(
    "Wallet",
    "Black leather wallet",
    "loc_a",
    { foundAt: 1_000 + 14 * dayMs + 1 },
  );

  assert.equal(scoreLostFoundPair(lost, unrelated), null);
  assert.equal(scoreLostFoundPair(lost, late), null);
});

test("applies the configured threshold inclusively and validates its range", () => {
  const lost = item("Blue wallet", "Leather wallet", "loc_a", { lostAt: 5_000 });
  const found = item("Blue wallet", "Leather wallet", "loc_a", { foundAt: 5_000 });
  const result = scoreLostFoundPair(lost, found);

  assert.equal(meetsLostFoundMatchThreshold(result, result.score), true);
  assert.equal(meetsLostFoundMatchThreshold(result, result.score + 1), false);
  assert.equal(meetsLostFoundMatchThreshold(result, 9), false);
});
