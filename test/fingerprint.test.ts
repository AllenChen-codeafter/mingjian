import assert from "node:assert/strict";
import test from "node:test";

import { createFileFingerprint } from "../src/fingerprint.js";

function audioFile(content: string, lastModified = 123456): File {
  return new File([content], "same.dff", {
    type: "audio/dff",
    lastModified,
  });
}

test("同一文件重复导入得到相同缓存指纹", async () => {
  const first = await createFileFingerprint(audioFile("DSD-content"));
  const second = await createFileFingerprint(audioFile("DSD-content"));
  assert.equal(first, second);
  assert.match(first, /^v1-/);
});

test("文件内容、名称或修改时间变化会得到不同指纹", async () => {
  const original = audioFile("DSD-content");
  const originalKey = await createFileFingerprint(original);
  assert.notEqual(
    await createFileFingerprint(audioFile("DSD-changed")),
    originalKey,
  );
  assert.notEqual(
    await createFileFingerprint(audioFile("DSD-content", 999999)),
    originalKey,
  );
  assert.notEqual(
    await createFileFingerprint(new File(["DSD-content"], "other.dff", {
      lastModified: 123456,
    })),
    originalKey,
  );
});

test("小文件和空文件也能生成稳定指纹", async () => {
  const emptyA = new File([], "empty.dsf", { lastModified: 1 });
  const emptyB = new File([], "empty.dsf", { lastModified: 1 });
  assert.equal(
    await createFileFingerprint(emptyA),
    await createFileFingerprint(emptyB),
  );
});
