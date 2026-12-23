import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const rootDir = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "..", "..");
let passed = 0;
let failed = 0;

function check(name, fn) {
  try {
    fn();
    console.log(`PASS: ${name}`);
    passed += 1;
  } catch (error) {
    console.error(`FAIL: ${name}\n  -> ${error.message}`);
    failed += 1;
  }
}

function readJson(relativePath) {
  return JSON.parse(fs.readFileSync(path.join(rootDir, relativePath), "utf8"));
}

function collectFiles(directory) {
  return fs.readdirSync(directory, { withFileTypes: true }).flatMap((entry) => {
    const fullPath = path.join(directory, entry.name);
    if (entry.isDirectory()) return collectFiles(fullPath);
    return [fullPath];
  });
}

function hasBalancedParens(expression) {
  let depth = 0;
  let inSingle = false;
  let inRegex = false;
  for (let index = 0; index < expression.length; index += 1) {
    const character = expression[index];
    const previous = index > 0 ? expression[index - 1] : "";
    if (inSingle) {
      if (character === "'" && previous !== "\\") inSingle = false;
      continue;
    }
    if (inRegex) {
      if (character === "/" && previous !== "\\") inRegex = false;
      continue;
    }
    if (character === "'") inSingle = true;
    else if (character === "/" && ["(", "!", " ", ","].includes(previous)) inRegex = true;
    else if (character === "(") depth += 1;
    else if (character === ")") {
      depth -= 1;
      if (depth < 0) return false;
    }
  }
  return depth === 0 && !inSingle && !inRegex;
}

function collectRuleExpressions(node, currentPath = "") {
  const results = [];
  for (const [key, value] of Object.entries(node)) {
    const nextPath = currentPath ? `${currentPath}.${key}` : key;
    if ([".read", ".write", ".validate"].includes(key) && typeof value === "string") {
      results.push({ path: nextPath, expression: value });
    } else if (value && typeof value === "object" && !Array.isArray(value)) {
      results.push(...collectRuleExpressions(value, nextPath));
    }
  }
  return results;
}

const firebaseConfig = readJson("firebase.json");
const dbRules = readJson("firebase/database.rules.json");
const seedData = readJson("firebase/seed/emulator-seed.json");
const constants = readJson("shared/schema-constants.json");
const firebasePackage = readJson("firebase/package.json");
const webPackage = readJson("admin-web/package.json");

check("Hosting serves the actual Vite production directory", () => {
  assert.equal(firebaseConfig.hosting.public, "admin-web/dist");
  assert.ok(firebaseConfig.hosting.rewrites.some((rule) => rule.destination === "/index.html"));
});

check("Firebase config contains only the approved Auth, RTDB, and Hosting emulators", () => {
  assert.equal("storage" in firebaseConfig, false);
  assert.equal("firestore" in firebaseConfig, false);
  assert.equal(firebaseConfig.database.rules, "firebase/database.rules.json");
  assert.ok(firebaseConfig.emulators.auth?.port);
  assert.ok(firebaseConfig.emulators.database?.port);
  assert.ok(firebaseConfig.emulators.hosting?.port);
  assert.equal("storage" in firebaseConfig.emulators, false);
  assert.equal("firestore" in firebaseConfig.emulators, false);
  assert.equal(fs.existsSync(path.join(rootDir, "firebase/storage.rules")), false);
});

check("No Firebase Storage, Firestore, or Analytics SDK dependencies are installed", () => {
  const firebaseDependencies = Object.keys({
    ...firebasePackage.dependencies,
    ...firebasePackage.devDependencies,
  });
  assert.equal(firebaseDependencies.length, 0, "Firebase test package must use the emulator REST API without bundled SDKs");

  const webDependencies = Object.keys({ ...webPackage.dependencies, ...webPackage.devDependencies });
  assert.equal(webDependencies.includes("firebase"), false, "Bundled Firebase SDK can include unneeded products");
  for (const dependency of [...firebaseDependencies, ...webDependencies]) {
    assert.equal(/storage|firestore|analytics/i.test(dependency), false, `Forbidden dependency: ${dependency}`);
  }

  const webLock = readJson("admin-web/package-lock.json");
  const firebaseLock = readJson("firebase/package-lock.json");
  for (const packageName of [...Object.keys(webLock.packages), ...Object.keys(firebaseLock.packages)]) {
    assert.equal(/@firebase\/(storage|firestore|analytics)|node_modules\/firebase$/.test(packageName), false, `Forbidden locked package: ${packageName}`);
  }
});

check("Android and web initialize only Firebase Authentication and Realtime Database", () => {
  const androidBuild = fs.readFileSync(path.join(rootDir, "android-app/app/build.gradle"), "utf8");
  const androidServices = fs.readFileSync(path.join(rootDir, "android-app/app/src/main/java/com/unifix/services/FirebaseServices.java"), "utf8");
  const webConfig = fs.readFileSync(path.join(rootDir, "admin-web/src/config/firebase.ts"), "utf8");
  assert.match(androidBuild, /firebase-auth/);
  assert.match(androidBuild, /firebase-database/);
  assert.doesNotMatch(androidBuild, /firebase-storage|firestore/i);
  assert.doesNotMatch(androidServices, /FirebaseStorage|firebase\.storage|firestore/i);
  assert.match(webConfig, /@firebase\/auth/);
  assert.match(webConfig, /@firebase\/database/);
  assert.doesNotMatch(webConfig, /@firebase\/storage|firebase\/storage|firestore|analytics/i);
});

check("Android photos use local pickers without Storage SDKs or broad media permissions", () => {
  const sourceFiles = collectFiles(path.join(rootDir, "android-app/app/src/main"));
  const sourceText = sourceFiles.map((file) => fs.readFileSync(file, "utf8")).join("\n");
  assert.match(sourceText, /PhotoAttachmentController/);
  assert.match(sourceText, /TakePicture/);
  assert.doesNotMatch(sourceText, /firebase-storage|firebase\/storage|FirebaseStorage/i);
  assert.doesNotMatch(sourceText, /android\.permission\.(CAMERA|READ_EXTERNAL_STORAGE|READ_MEDIA_IMAGES)/);
});

check("RTDB root denies access by default and includes all required schema paths", () => {
  assert.equal(dbRules.rules[".read"], false);
  assert.equal(dbRules.rules[".write"], false);
  assert.ok(constants.nodes.length >= 19);
  for (const node of constants.nodes) assert.ok(node in dbRules.rules, `Missing required path ${node}`);
  for (const node of constants.privateNodes) assert.ok(node in dbRules.rules, `Missing private path ${node}`);
});

check("RTDB rule expressions have balanced delimiters and avoid unsupported operators", () => {
  const expressions = collectRuleExpressions(dbRules.rules);
  assert.ok(expressions.length > 50);
  for (const { path: rulePath, expression } of expressions) {
    assert.equal(hasBalancedParens(expression), true, `Unbalanced rule expression at ${rulePath}`);
    assert.equal(expression.includes(" ? "), false, `Unsupported ternary at ${rulePath}`);
    assert.equal(expression.includes("newRoot"), false, `Unsupported newRoot at ${rulePath}`);
  }
});

check("Complaint Java and TypeScript models match the approved exact fields", () => {
  const java = fs.readFileSync(path.join(rootDir, "android-app/app/src/main/java/com/unifix/models/Complaint.java"), "utf8");
  const ts = fs.readFileSync(path.join(rootDir, "admin-web/src/types/complaint.ts"), "utf8");
  const javaFields = [...java.matchAll(/private\s+[\w<>]+\s+(\w+);/g)].map((match) => match[1]);
  const tsBody = ts.match(/export interface Complaint \{([\s\S]*?)\n\}/)?.[1];
  assert.ok(tsBody, "Complaint TypeScript interface missing");
  const tsFields = [...tsBody.matchAll(/^\s*(\w+)\??:/gm)].map((match) => match[1]);
  assert.deepEqual(javaFields, constants.complaintFields);
  assert.deepEqual(tsFields, constants.complaintFields);
  assert.deepEqual(constants.complaintPriorities, ["low", "medium", "high"]);
  assert.equal(constants.complaintPriorities.includes("critical"), false);
});

check("Complaint history remains text-only and photo data uses a separate path", () => {
  const java = fs.readFileSync(path.join(rootDir, "android-app/app/src/main/java/com/unifix/models/ComplaintUpdate.java"), "utf8");
  const ts = fs.readFileSync(path.join(rootDir, "admin-web/src/types/complaint.ts"), "utf8");
  const javaFields = [...java.matchAll(/private\s+[\w<>]+\s+(\w+);/g)].map((match) => match[1]);
  const tsBody = ts.match(/export interface ComplaintUpdate \{([\s\S]*?)\n\}/)?.[1];
  assert.ok(tsBody, "ComplaintUpdate TypeScript interface missing");
  const tsFields = [...tsBody.matchAll(/^\s*(\w+)\??:/gm)].map((match) => match[1]);
  assert.deepEqual(javaFields, constants.complaintUpdateFields);
  assert.deepEqual(tsFields, constants.complaintUpdateFields);
  assert.ok(dbRules.rules.complaintUpdates.$complaintId.$updateId.notes);
  assert.equal("photoStoragePath" in dbRules.rules.complaintUpdates.$complaintId.$updateId, false);
  assert.ok(dbRules.rules.complaintCommits.$complaintId[".write"]);
  assert.ok(dbRules.rules.images);
  assert.equal(".read" in dbRules.rules.images, false);
  assert.equal(".read" in dbRules.rules.imageThumbs, false);
});

check("Profile photos are owner-only and stored separately from user records", () => {
  const profileImages = dbRules.rules.profileImages.$uid;
  assert.ok(profileImages[".read"].includes("auth.uid === $uid"));
  assert.ok(profileImages[".write"].includes("auth.uid === $uid"));
  assert.ok(profileImages[".write"].includes("isActive"));
  assert.ok(profileImages.data[".validate"].includes("280000"));
  assert.equal(profileImages.$other[".validate"], false);
  assert.equal("$other" in dbRules.rules.users.$uid, true);
});

check("Complaint rules enforce priorities and lifecycle without embedding image data", () => {
  const complaints = dbRules.rules.complaints.$complaintId;
  assert.ok(complaints.priority[".validate"].includes("'low'"));
  assert.ok(complaints.priority[".validate"].includes("'medium'"));
  assert.ok(complaints.priority[".validate"].includes("'high'"));
  assert.equal(complaints.priority[".validate"].includes("'critical'"), false);
  assert.equal(complaints.$other[".validate"], false);
  assert.ok(complaints[".write"].includes("assignedStaffId"));
  assert.ok(complaints[".write"].includes("resolutionNotes"));
  const rulesText = JSON.stringify(dbRules.rules);
  assert.equal(/photoStoragePath|resolutionPhoto|imagePath|photoContentType/.test(rulesText), false);
});

check("Lost & Found claim evidence is text-only and separately private", () => {
  assert.ok(dbRules.rules.claims);
  const privateFields = dbRules.rules.claims.$foundItemId.$claimantUid;
  assert.ok(privateFields.evidence);
  assert.equal(privateFields.$other[".validate"], false);
  const lostFoundRules = JSON.stringify({ lostItems: dbRules.rules.lostItems, foundItems: dbRules.rules.foundItems });
  assert.equal(/photoStoragePath|photoContentType|photoSizeBytes|imagePath/.test(lostFoundRules), false);
  assert.equal(JSON.stringify(seedData).includes("data:image/"), false);
});

check("Seed configuration excludes upload limits and retains the text matching threshold", () => {
  assert.equal(seedData.settings.appConfig.referencePrefix, constants.referenceCodePrefix);
  assert.equal(seedData.settings.appConfig.lostFoundMatchThreshold, constants.lostFoundMatchThreshold);
  assert.equal("maxUploadSizeBytes" in seedData.settings.appConfig, false);
  assert.equal("allowedImageTypes" in seedData.settings.appConfig, false);
});

check("Required project documentation exists and records the Spark-only decision", () => {
  for (const document of [
    "README.md",
    "docs/PROJECT_REQUIREMENTS.md",
    "docs/ARCHITECTURE.md",
    "docs/DATABASE_SCHEMA.md",
    "docs/DESIGN_SYSTEM.md",
    "docs/DEVELOPMENT_PROGRESS.md",
    "docs/TEST_REPORT.md",
    "docs/ENVIRONMENT_SETUP.md",
  ]) {
    assert.ok(fs.statSync(path.join(rootDir, document)).size > 200, `${document} is missing or empty`);
  }
  const requirements = fs.readFileSync(path.join(rootDir, "docs/PROJECT_REQUIREMENTS.md"), "utf8");
  assert.match(requirements, /Spark/i);
  assert.match(requirements, /future scope/i);
});

console.log(`\nSummary: ${passed} passed, ${failed} failed.`);
if (failed > 0) process.exit(1);
