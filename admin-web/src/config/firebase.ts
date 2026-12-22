import { initializeApp, type FirebaseOptions } from "@firebase/app";
import { connectAuthEmulator, getAuth } from "@firebase/auth";
import { connectDatabaseEmulator, getDatabase } from "@firebase/database";

function requiredConfig(name: string, value: string | undefined): string {
  const normalized = value?.trim();
  if (!normalized) {
    throw new Error(`Missing ${name}. Set it in admin-web/.env.local.`);
  }
  return normalized;
}

const firebaseConfig: FirebaseOptions = {
  apiKey: requiredConfig("VITE_FIREBASE_API_KEY", import.meta.env.VITE_FIREBASE_API_KEY),
  authDomain: requiredConfig(
    "VITE_FIREBASE_AUTH_DOMAIN",
    import.meta.env.VITE_FIREBASE_AUTH_DOMAIN,
  ),
  projectId: requiredConfig("VITE_FIREBASE_PROJECT_ID", import.meta.env.VITE_FIREBASE_PROJECT_ID),
  messagingSenderId: requiredConfig(
    "VITE_FIREBASE_MESSAGING_SENDER_ID",
    import.meta.env.VITE_FIREBASE_MESSAGING_SENDER_ID,
  ),
  appId: requiredConfig("VITE_FIREBASE_APP_ID", import.meta.env.VITE_FIREBASE_APP_ID),
};

export const app = initializeApp(firebaseConfig);
export const auth = getAuth(app);
export const database = getDatabase(
  app,
  requiredConfig("VITE_FIREBASE_DATABASE_URL", import.meta.env.VITE_FIREBASE_DATABASE_URL),
);

if (import.meta.env.DEV && import.meta.env.VITE_USE_FIREBASE_EMULATORS === "true") {
  connectAuthEmulator(auth, "http://127.0.0.1:9099", { disableWarnings: true });
  connectDatabaseEmulator(database, "127.0.0.1", 9000);
}
