export type StoredTrackKind = "original" | "dsd" | "dsd-wav";

export interface StoredTrack {
  id: string;
  name: string;
  title: string;
  artist: string;
  album: string;
  kind: StoredTrackKind;
  blob: Blob;
  coverBlob: Blob | null;
  lyricsText: string;
  fingerprint: string;
  order: number;
}

export interface DsdCacheEntry {
  key: string;
  name: string;
  blob: Blob;
  updatedAt: number;
}

const DATABASE_NAME = "shengjian-local-library";
const DATABASE_VERSION = 2;
const TRACK_STORE = "tracks";
const DSD_CACHE_STORE = "dsd-cache";

function openDatabase(): Promise<IDBDatabase> {
  return new Promise((resolve, reject) => {
    const request = indexedDB.open(DATABASE_NAME, DATABASE_VERSION);
    request.onupgradeneeded = () => {
      const database = request.result;
      if (!database.objectStoreNames.contains(TRACK_STORE)) {
        database.createObjectStore(TRACK_STORE, { keyPath: "id" });
      }
      if (!database.objectStoreNames.contains(DSD_CACHE_STORE)) {
        database.createObjectStore(DSD_CACHE_STORE, { keyPath: "key" });
      }
    };
    request.onsuccess = () => resolve(request.result);
    request.onerror = () => reject(request.error ?? new Error("无法打开本机音乐库"));
    request.onblocked = () => reject(new Error("本机音乐库被其他页面占用"));
  });
}

export async function loadStoredTracks(): Promise<StoredTrack[]> {
  const database = await openDatabase();
  return new Promise((resolve, reject) => {
    const transaction = database.transaction(TRACK_STORE, "readonly");
    const request = transaction.objectStore(TRACK_STORE).getAll();
    request.onsuccess = () => {
      const records = request.result as StoredTrack[];
      records.sort((a, b) => a.order - b.order);
      resolve(records);
    };
    request.onerror = () => reject(request.error ?? new Error("无法读取本机音乐库"));
    transaction.oncomplete = () => database.close();
    transaction.onerror = () => {
      database.close();
      reject(transaction.error ?? new Error("无法读取本机音乐库"));
    };
  });
}

export async function replaceStoredTracks(records: StoredTrack[]): Promise<void> {
  const database = await openDatabase();
  return new Promise((resolve, reject) => {
    const transaction = database.transaction(TRACK_STORE, "readwrite");
    const store = transaction.objectStore(TRACK_STORE);
    const clear = store.clear();
    clear.onsuccess = () => {
      for (const record of records) {
        store.put(record);
      }
    };
    transaction.oncomplete = () => {
      database.close();
      resolve();
    };
    transaction.onerror = () => {
      database.close();
      reject(transaction.error ?? new Error("无法保存本机音乐库"));
    };
    transaction.onabort = () => {
      database.close();
      reject(transaction.error ?? new Error("本机音乐库保存已取消"));
    };
  });
}

export async function saveStoredTracks(records: StoredTrack[]): Promise<void> {
  const database = await openDatabase();
  return new Promise((resolve, reject) => {
    const transaction = database.transaction(TRACK_STORE, "readwrite");
    const store = transaction.objectStore(TRACK_STORE);
    for (const record of records) {
      store.put(record);
    }
    transaction.oncomplete = () => {
      database.close();
      resolve();
    };
    transaction.onerror = () => {
      database.close();
      reject(transaction.error ?? new Error("无法追加保存歌曲"));
    };
    transaction.onabort = () => {
      database.close();
      reject(transaction.error ?? new Error("追加保存歌曲已取消"));
    };
  });
}

export async function deleteStoredTrack(id: string): Promise<void> {
  const database = await openDatabase();
  return new Promise((resolve, reject) => {
    const transaction = database.transaction(TRACK_STORE, "readwrite");
    transaction.objectStore(TRACK_STORE).delete(id);
    transaction.oncomplete = () => {
      database.close();
      resolve();
    };
    transaction.onerror = () => {
      database.close();
      reject(transaction.error ?? new Error("无法删除歌曲记录"));
    };
  });
}

export async function saveStoredTrack(record: StoredTrack): Promise<void> {
  const database = await openDatabase();
  return new Promise((resolve, reject) => {
    const transaction = database.transaction(TRACK_STORE, "readwrite");
    transaction.objectStore(TRACK_STORE).put(record);
    transaction.oncomplete = () => {
      database.close();
      resolve();
    };
    transaction.onerror = () => {
      database.close();
      reject(transaction.error ?? new Error("无法保存歌曲缓存"));
    };
    transaction.onabort = () => {
      database.close();
      reject(transaction.error ?? new Error("歌曲缓存保存已取消"));
    };
  });
}

export async function loadDsdCache(key: string): Promise<DsdCacheEntry | null> {
  const database = await openDatabase();
  return new Promise((resolve, reject) => {
    const transaction = database.transaction(DSD_CACHE_STORE, "readonly");
    const request = transaction.objectStore(DSD_CACHE_STORE).get(key);
    request.onsuccess = () => {
      resolve((request.result as DsdCacheEntry | undefined) ?? null);
    };
    request.onerror = () => reject(request.error ?? new Error("无法读取 DSD 缓存"));
    transaction.oncomplete = () => database.close();
    transaction.onerror = () => {
      database.close();
      reject(transaction.error ?? new Error("无法读取 DSD 缓存"));
    };
  });
}

export async function saveDsdCache(entry: DsdCacheEntry): Promise<void> {
  const database = await openDatabase();
  return new Promise((resolve, reject) => {
    const transaction = database.transaction(DSD_CACHE_STORE, "readwrite");
    transaction.objectStore(DSD_CACHE_STORE).put(entry);
    transaction.oncomplete = () => {
      database.close();
      resolve();
    };
    transaction.onerror = () => {
      database.close();
      reject(transaction.error ?? new Error("无法保存 DSD 缓存"));
    };
    transaction.onabort = () => {
      database.close();
      reject(transaction.error ?? new Error("DSD 缓存保存已取消"));
    };
  });
}

export async function clearStoredTracks(): Promise<void> {
  await replaceStoredTracks([]);
}

export async function clearAllStorage(): Promise<void> {
  const database = await openDatabase();
  return new Promise((resolve, reject) => {
    const transaction = database.transaction([TRACK_STORE, DSD_CACHE_STORE], "readwrite");
    transaction.objectStore(TRACK_STORE).clear();
    transaction.objectStore(DSD_CACHE_STORE).clear();
    transaction.oncomplete = () => {
      database.close();
      resolve();
    };
    transaction.onerror = () => {
      database.close();
      reject(transaction.error ?? new Error("无法清空本机缓存"));
    };
  });
}

export async function requestPersistentStorage(): Promise<boolean> {
  try {
    if (!navigator.storage?.persist) {
      return false;
    }
    return await navigator.storage.persist();
  } catch {
    return false;
  }
}
