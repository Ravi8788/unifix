import assert from "node:assert/strict";
import test from "node:test";
import {
  getProfilePhotoDimensions,
  MAX_PROFILE_PHOTO_DIMENSION,
} from "./profilePhotoImage.ts";

test("profile photos are scaled to the maximum dimension without changing aspect ratio", () => {
  assert.deepEqual(getProfilePhotoDimensions(2048, 1024), { width: 512, height: 256 });
  assert.deepEqual(getProfilePhotoDimensions(1000, 3000), { width: 171, height: 512 });
});

test("small images are not enlarged", () => {
  assert.deepEqual(getProfilePhotoDimensions(96, 72), { width: 96, height: 72 });
});

test("scaled image dimensions never exceed the configured maximum", () => {
  const size = getProfilePhotoDimensions(4096, 2160);
  assert.ok(Math.max(size.width, size.height) <= MAX_PROFILE_PHOTO_DIMENSION);
});

test("invalid image dimensions are rejected", () => {
  assert.throws(() => getProfilePhotoDimensions(0, 100), /invalid dimensions/i);
  assert.throws(() => getProfilePhotoDimensions(Number.POSITIVE_INFINITY, 100), /invalid dimensions/i);
});
