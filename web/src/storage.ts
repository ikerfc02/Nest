import { initializeApp } from 'firebase/app';
import {
  createUserWithEmailAndPassword,
  getAuth,
  GoogleAuthProvider,
  onAuthStateChanged,
  signInWithEmailAndPassword,
  signInWithPopup,
  signOut,
  type Auth,
  type User,
} from 'firebase/auth';
import {
  arrayRemove,
  arrayUnion,
  doc,
  getDoc,
  getFirestore,
  onSnapshot,
  setDoc,
  updateDoc,
  type Firestore,
} from 'firebase/firestore';
import { createEmptyData, normalizeNestData } from './domain';
import type { NestData } from './types';

const LOCAL_KEY = 'nest_web_data_v1';
const CODE_CHARS = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';

const firebaseConfig = {
  apiKey: import.meta.env.VITE_FIREBASE_API_KEY,
  authDomain: import.meta.env.VITE_FIREBASE_AUTH_DOMAIN,
  projectId: import.meta.env.VITE_FIREBASE_PROJECT_ID,
  appId: import.meta.env.VITE_FIREBASE_APP_ID,
};

/** True when `.env` contains Firebase Web App credentials. */
export const isFirebaseConfigured = Boolean(
  firebaseConfig.apiKey && firebaseConfig.projectId && firebaseConfig.appId,
);

let auth: Auth | null = null;
let db: Firestore | null = null;

if (isFirebaseConfigured) {
  const app = initializeApp(firebaseConfig);
  auth = getAuth(app);
  db = getFirestore(app);
}

export function loadLocalData(): NestData {
  try {
    const raw = localStorage.getItem(LOCAL_KEY);
    if (!raw) return createEmptyData();
    return normalizeNestData(JSON.parse(raw));
  } catch {
    return createEmptyData();
  }
}

export function saveLocalData(data: NestData): void {
  localStorage.setItem(LOCAL_KEY, JSON.stringify(data));
}

export function subscribeAuth(cb: (user: User | null) => void): () => void {
  if (!auth) {
    cb(null);
    return () => {};
  }
  return onAuthStateChanged(auth, cb);
}

/** Subscribes to the user's `householdId` (null if personal workspace). */
export function subscribeUserHousehold(uid: string, onHousehold: (householdId: string | null) => void): () => void {
  if (!db) {
    onHousehold(null);
    return () => {};
  }
  return onSnapshot(doc(db, 'users', uid), (snap) => {
    const hid = snap.exists() ? (snap.data().householdId as string | null | undefined) ?? null : null;
    onHousehold(hid);
  });
}

function stateDocRef(uid: string, householdId: string | null) {
  if (!db) throw new Error('Firestore not configured');
  return householdId
    ? doc(db, 'households', householdId, 'nest', 'state')
    : doc(db, 'users', uid, 'nest', 'state');
}

export function subscribeWorkspaceData(
  uid: string,
  householdId: string | null,
  onData: (data: NestData) => void,
): () => void {
  if (!db) return () => {};
  const ref = stateDocRef(uid, householdId);
  return onSnapshot(ref, (snap) => {
    if (snap.exists()) {
      try {
        onData(normalizeNestData(snap.data()));
      } catch {
        onData(createEmptyData());
      }
    } else if (!householdId) {
      const initial = loadLocalData();
      void setDoc(ref, initial);
      onData(initial);
    }
  });
}

export async function saveWorkspaceData(uid: string, householdId: string | null, data: NestData): Promise<void> {
  if (!db) return;
  const ref = stateDocRef(uid, householdId);
  await setDoc(ref, { ...data, exportedAt: new Date().toISOString() });
}

function generateInviteCode(): string {
  let code = '';
  for (let i = 0; i < 6; i++) {
    code += CODE_CHARS[Math.floor(Math.random() * CODE_CHARS.length)];
  }
  return code;
}

/** Creates a shared household seeded with [currentData] and links [uid] to it. */
export async function createSharedHousehold(uid: string, currentData: NestData): Promise<string> {
  if (!db) throw new Error('Firestore not configured');
  const code = generateInviteCode();
  await setDoc(doc(db, 'households', code), {
    members: [uid],
    createdBy: uid,
    createdAt: new Date().toISOString(),
  });
  await setDoc(doc(db, 'households', code, 'nest', 'state'), {
    ...currentData,
    exportedAt: new Date().toISOString(),
  });
  await setDoc(doc(db, 'users', uid), { householdId: code }, { merge: true });
  return code;
}

/** Joins an existing shared household by its 6-character [rawCode]. */
export async function joinSharedHousehold(uid: string, rawCode: string): Promise<string> {
  if (!db) throw new Error('Firestore not configured');
  const code = rawCode.trim().toUpperCase();
  if (!code) throw new Error('EMPTY');
  const hRef = doc(db, 'households', code);
  const snap = await getDoc(hRef);
  if (!snap.exists()) throw new Error('NOT_FOUND');
  await updateDoc(hRef, { members: arrayUnion(uid) });
  await setDoc(doc(db, 'users', uid), { householdId: code }, { merge: true });
  return code;
}

/** Leaves the current shared household and returns to the user's personal workspace. */
export async function leaveSharedHousehold(uid: string, householdId: string): Promise<void> {
  if (!db) return;
  await updateDoc(doc(db, 'households', householdId), { members: arrayRemove(uid) }).catch(() => {});
  await setDoc(doc(db, 'users', uid), { householdId: null }, { merge: true });
}

export async function loginWithGoogle(): Promise<void> {
  if (!auth) return;
  await signInWithPopup(auth, new GoogleAuthProvider());
}

export async function loginWithEmail(email: string, password: string): Promise<void> {
  if (!auth) return;
  await signInWithEmailAndPassword(auth, email, password);
}

export async function registerWithEmail(email: string, password: string): Promise<void> {
  if (!auth) return;
  await createUserWithEmailAndPassword(auth, email, password);
}

export async function logout(): Promise<void> {
  if (!auth) return;
  await signOut(auth);
}
