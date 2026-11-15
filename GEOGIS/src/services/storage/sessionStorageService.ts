import type { GisLayer } from '../../types/gis';

const DB_NAME = 'geogis_gisvn_db';
const DB_VERSION = 1;
const STORE_NAME = 'workspace';
const SESSION_KEY = 'current_session';

export interface PersistedSession {
  layers: GisLayer[];
  activeLayerId: string | null;
  updatedAt: number;
}

function openDb(): Promise<IDBDatabase> {
  return new Promise((resolve, reject) => {
    if (typeof window === 'undefined' || !window.indexedDB) {
      reject(new Error('IndexedDB is not supported'));
      return;
    }
    const req = window.indexedDB.open(DB_NAME, DB_VERSION);
    req.onupgradeneeded = () => {
      const db = req.result;
      if (!db.objectStoreNames.contains(STORE_NAME)) {
        db.createObjectStore(STORE_NAME);
      }
    };
    req.onsuccess = () => resolve(req.result);
    req.onerror = () => reject(req.error);
  });
}

export async function loadWorkspaceSession(): Promise<PersistedSession | null> {
  try {
    const db = await openDb();
    return await new Promise((resolve, reject) => {
      const tx = db.transaction(STORE_NAME, 'readonly');
      const store = tx.objectStore(STORE_NAME);
      const req = store.get(SESSION_KEY);
      req.onsuccess = () => {
        db.close();
        resolve((req.result as PersistedSession) || null);
      };
      req.onerror = () => {
        db.close();
        reject(req.error);
      };
    });
  } catch {
    return null;
  }
}

// Monotonic sequence guard so an earlier in-flight save never overwrites a newer save or clear
let sessionWriteSeq = 0;

function putSessionRecord(db: IDBDatabase, session: PersistedSession): Promise<void> {
  return new Promise<void>((resolve, reject) => {
    const tx = db.transaction(STORE_NAME, 'readwrite');
    const store = tx.objectStore(STORE_NAME);
    const req = store.put(session, SESSION_KEY);
    req.onsuccess = () => resolve();
    req.onerror = () => reject(req.error);
  });
}

export async function saveWorkspaceSession(session: PersistedSession): Promise<void> {
  const seq = ++sessionWriteSeq;
  let db: IDBDatabase | null = null;
  try {
    db = await openDb();
    if (seq !== sessionWriteSeq) {
      db.close();
      return;
    }
    try {
      await putSessionRecord(db, session);
    } catch {
      // Fallback: if inline MBTiles bytes exceed IndexedDB quota, strip raster bytes so vector layers still persist
      if (seq === sessionWriteSeq && session.layers.some((l) => l.raster?.sqliteBytes)) {
        const stripped: PersistedSession = {
          ...session,
          layers: session.layers.map((l) =>
            l.raster?.sqliteBytes
              ? {
                  ...l,
                  raster: {
                    ...l.raster,
                    persistedInSession: false,
                    sqliteBytes: undefined,
                  },
                }
              : l
          ),
        };
        await putSessionRecord(db, stripped);
      }
    }
    db.close();
  } catch {
    if (db) {
      try {
        db.close();
      } catch {
        // Ignore
      }
    }
    // Fail silently if storage quota exceeded or private mode blocks IDB
  }
}

function deleteSessionRecord(db: IDBDatabase): Promise<void> {
  return new Promise<void>((resolve, reject) => {
    const tx = db.transaction(STORE_NAME, 'readwrite');
    const store = tx.objectStore(STORE_NAME);
    const req = store.delete(SESSION_KEY);
    req.onsuccess = () => resolve();
    req.onerror = () => reject(req.error);
  });
}

export async function clearWorkspaceSession(): Promise<void> {
  const seq = ++sessionWriteSeq;
  let db: IDBDatabase | null = null;
  try {
    db = await openDb();
    if (seq !== sessionWriteSeq) {
      db.close();
      return;
    }
    await deleteSessionRecord(db);
    db.close();
  } catch {
    if (db) {
      try {
        db.close();
      } catch {
        // Ignore
      }
    }
  }
}
