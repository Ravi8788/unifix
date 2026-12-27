import {
  onAuthStateChanged,
  sendPasswordResetEmail,
  signInWithCustomToken as firebaseSignInWithCustomToken,
  signInWithEmailAndPassword,
  signOut as firebaseSignOut,
  type User as FirebaseUser,
} from "@firebase/auth";
import { FirebaseError } from "@firebase/app";
import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState, type ReactNode } from "react";
import { auth } from "../config/firebase";
import { authErrorMessage, isUnknownEmailError } from "../services/authErrors";
import { getUserProfileResult } from "../services/userService";
import type { User } from "../types/user";

type AuthStatus =
  | "loading"
  | "signedOut"
  | "authorized"
  | "missingProfile"
  | "inactive"
  | "unauthorized"
  | "denied"
  | "offline"
  | "error";

type AuthContextValue = {
  status: AuthStatus;
  profile: User | null;
  errorMessage: string | null;
  signIn: (email: string, password: string) => Promise<void>;
  signInWithCustomToken: (token: string) => Promise<void>;
  requestPasswordReset: (email: string) => Promise<void>;
  signOut: () => Promise<void>;
  retryProfile: () => Promise<void>;
};

const AuthContext = createContext<AuthContextValue | null>(null);

function mapDatabaseError(error: unknown): Error {
  if (typeof error === "object" && error !== null && "code" in error) {
    const code = String(error.code).toLowerCase();
    if (code.includes("permission-denied") || code.includes("permission_denied")) {
      return new Error("database/permission-denied");
    }
    if (code.includes("disconnected") || code.includes("network")) {
      return new Error("database/connection");
    }
  }
  if (error instanceof FirebaseError) {
    if (error.code.includes("permission-denied")) {
      return new Error("database/permission-denied");
    }
    if (error.code.includes("disconnected") || error.code.includes("network")) {
      return new Error("database/connection");
    }
  }
  if (error instanceof TypeError || error instanceof DOMException) {
    return new Error("database/connection");
  }
  return new Error("database/unavailable");
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const [status, setStatus] = useState<AuthStatus>("loading");
  const [profile, setProfile] = useState<User | null>(null);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);
  const unauthorizedSignOut = useRef(false);
  const currentRequest = useRef(0);

  const loadAdminProfile = useCallback(async (firebaseUser: FirebaseUser) => {
    const requestId = ++currentRequest.current;
    try {
      const profileResult = await getUserProfileResult(firebaseUser.uid);
      if (requestId !== currentRequest.current) return;
      if (!profileResult.exists) {
        unauthorizedSignOut.current = true;
        setProfile(null);
        setErrorMessage(`No profile exists at users/${firebaseUser.uid}.`);
        setStatus("missingProfile");
        await firebaseSignOut(auth);
        return;
      }
      if (profileResult.invalid) {
        unauthorizedSignOut.current = true;
        setProfile(null);
        setErrorMessage(`The profile at users/${firebaseUser.uid} has invalid or missing fields.`);
        setStatus("error");
        await firebaseSignOut(auth);
        return;
      }
      const userProfile = profileResult.profile;
      if (!userProfile.isActive) {
        unauthorizedSignOut.current = true;
        setProfile(null);
        setErrorMessage("This administrator account is inactive.");
        setStatus("inactive");
        await firebaseSignOut(auth);
        return;
      }
      if (userProfile.role !== "admin") {
        unauthorizedSignOut.current = true;
        setProfile(null);
        setErrorMessage(`The profile role is "${userProfile.role}". Only role=admin can access this panel.`);
        setStatus("unauthorized");
        await firebaseSignOut(auth);
        return;
      }
      unauthorizedSignOut.current = false;
      setProfile({
        ...userProfile,
        email: firebaseUser.email?.trim() || userProfile.email,
      });
      setErrorMessage(null);
      setStatus("authorized");
    } catch (error) {
      if (requestId !== currentRequest.current) return;
      const friendlyError = mapDatabaseError(error);
      if (friendlyError.message === "database/permission-denied") {
        unauthorizedSignOut.current = true;
        setErrorMessage(authErrorMessage(friendlyError));
        setStatus("denied");
        await firebaseSignOut(auth);
        return;
      }
      if (friendlyError.message === "database/connection"
        || friendlyError.message === "database/unavailable") {
        setProfile(null);
        setErrorMessage(authErrorMessage(friendlyError));
        setStatus("offline");
        return;
      }
      setProfile(null);
      setErrorMessage(authErrorMessage(friendlyError));
      setStatus("error");
    }
  }, []);

  useEffect(() => {
    let active = true;
    const unsubscribe = onAuthStateChanged(
      auth,
      (firebaseUser) => {
        if (!active) return;
        if (!firebaseUser) {
          setProfile(null);
          setErrorMessage(null);
          setStatus(unauthorizedSignOut.current ? "unauthorized" : "signedOut");
          unauthorizedSignOut.current = false;
          return;
        }
        setStatus("loading");
        void loadAdminProfile(firebaseUser);
      },
      () => {
        if (active) {
          setErrorMessage("We couldn't restore your session. Please sign in again.");
          setStatus("error");
        }
      },
    );
    return () => {
      active = false;
      currentRequest.current += 1;
      unsubscribe();
    };
  }, [loadAdminProfile]);

  const signIn = useCallback(async (email: string, password: string) => {
    unauthorizedSignOut.current = false;
    setErrorMessage(null);
    try {
      await signInWithEmailAndPassword(auth, email.trim(), password);
    } catch (error) {
      throw new Error(authErrorMessage(error), { cause: error });
    }
  }, []);

  const signInWithCustomToken = useCallback(async (token: string) => {
    unauthorizedSignOut.current = false;
    setErrorMessage(null);
    setProfile(null);
    setStatus("loading");
    try {
      await firebaseSignInWithCustomToken(auth, token);
    } catch (error) {
      if (!auth.currentUser) setStatus("signedOut");
      throw new Error(authErrorMessage(error), { cause: error });
    }
  }, []);

  const requestPasswordReset = useCallback(async (email: string) => {
    try {
      await sendPasswordResetEmail(auth, email.trim());
    } catch (error) {
      if (!isUnknownEmailError(error)) {
        throw new Error(authErrorMessage(error), { cause: error });
      }
    }
  }, []);

  const signOut = useCallback(async () => {
    unauthorizedSignOut.current = false;
    currentRequest.current += 1;
    setProfile(null);
    await firebaseSignOut(auth);
    setStatus("signedOut");
  }, []);

  const retryProfile = useCallback(async () => {
    const firebaseUser = auth.currentUser;
    if (!firebaseUser) {
      setStatus("signedOut");
      return;
    }
    setStatus("loading");
    setErrorMessage(null);
    await loadAdminProfile(firebaseUser);
  }, [loadAdminProfile]);

  const value = useMemo(
    () => ({
      status,
      profile,
      errorMessage,
      signIn,
      signInWithCustomToken,
      requestPasswordReset,
      signOut,
      retryProfile,
    }),
    [status, profile, errorMessage, signIn, signInWithCustomToken,
      requestPasswordReset, signOut, retryProfile],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  const value = useContext(AuthContext);
  if (!value) throw new Error("useAuth must be used within AuthProvider.");
  return value;
}
