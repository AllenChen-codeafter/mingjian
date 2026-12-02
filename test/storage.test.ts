import assert from "node:assert/strict";
import test from "node:test";
import { IDBFactory } from "fake-indexeddb";

import {
  clearAllStorage,
  clearStoredTracks,
  deleteStoredTrack,
  loadDsdCache,
  loadStoredTracks,
  replaceStoredTracks,
  saveDsdCache,
  saveStoredTrack,
  saveStoredTracks,
} from "../src/storage.js";
import type { StoredTrack, StoredTrackKind } from "../src/storage.js";

function resetDatabase(): void {
  Object.defineProperty(globalThis, "indexedDB", {
    value: new IDBFactory(),
    configurable: true,
    writable: true,
  });
}

function record(order: number, kind: StoredTrackKind = "original"): StoredTrack {
  return {
    id: `track-${order}`,
    name: `track-${order}.dsf`,
    title: `歌曲 ${order}`,
    artist: "艺术家",
    album: "专辑",
    kind,
    blob: new Blob([`audio-${order}`], { type: "audio/dsf" }),
    coverBlob: new Blob([`cover-${order}`], { type: "image/jpeg" }),
    lyricsText: `[00:0${order}.00]歌词`,
    fingerprint: `fingerprint-${order}`,
    order,
  };
}

test("本机音乐库按原始顺序恢复音频、封面和歌词", async () => {
  resetDatabase();
  await replaceStoredTracks([record(1), record(0)]);

  const restored = await loadStoredTracks();
  assert.deepEqual(restored.map((item) => item.id), ["track-0", "track-1"]);
  assert.equal(await restored[0].blob.text(), "audio-0");
  assert.equal(await restored[0].coverBlob?.text(), "cover-0");
  assert.equal(restored[0].lyricsText, "[00:00.00]歌词");
});

test("DSD 解码结果替换原记录，恢复后直接得到 WAV 缓存", async () => {
  resetDatabase();
  const original = record(0, "dsd");
  await replaceStoredTracks([original]);
  await saveStoredTrack({
    ...original,
    kind: "dsd-wav",
    blob: new Blob(["decoded-wav"], { type: "audio/wav" }),
  });

  const restored = await loadStoredTracks();
  assert.equal(restored.length, 1);
  assert.equal(restored[0].kind, "dsd-wav");
  assert.equal(restored[0].blob.type, "audio/wav");
  assert.equal(await restored[0].blob.text(), "decoded-wav");
});

test("追加保存不会删除已有歌曲", async () => {
  resetDatabase();
  await replaceStoredTracks([record(0)]);
  await saveStoredTracks([record(1)]);
  assert.deepEqual(
    (await loadStoredTracks()).map((item) => item.id),
    ["track-0", "track-1"],
  );
});

test("删除歌曲记录仍保留可复用的 DSD 解码缓存", async () => {
  resetDatabase();
  const original = record(0, "dsd");
  await replaceStoredTracks([original]);
  await saveDsdCache({
    key: original.fingerprint,
    name: original.name,
    blob: new Blob(["cached-wav"], { type: "audio/wav" }),
    updatedAt: 123456,
  });
  await deleteStoredTrack(original.id);

  assert.deepEqual(await loadStoredTracks(), []);
  const cache = await loadDsdCache(original.fingerprint);
  assert.equal(cache?.blob.type, "audio/wav");
  assert.equal(await cache?.blob.text(), "cached-wav");
});

test("清空全部缓存同时删除歌曲和独立 DSD 缓存", async () => {
  resetDatabase();
  const original = record(0, "dsd");
  await replaceStoredTracks([original]);
  await saveDsdCache({
    key: original.fingerprint,
    name: original.name,
    blob: new Blob(["cached-wav"], { type: "audio/wav" }),
    updatedAt: 123456,
  });
  await clearAllStorage();

  assert.deepEqual(await loadStoredTracks(), []);
  assert.equal(await loadDsdCache(original.fingerprint), null);
});

test("清空缓存删除全部本机歌曲记录", async () => {
  resetDatabase();
  await replaceStoredTracks([record(0), record(1)]);
  await clearStoredTracks();
  assert.deepEqual(await loadStoredTracks(), []);
});
