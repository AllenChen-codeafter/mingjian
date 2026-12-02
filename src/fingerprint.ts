const SAMPLE_SIZE = 64 * 1024;

function readBlob(blob: Blob): Promise<ArrayBuffer> {
  if (typeof FileReader === "undefined") {
    return blob.arrayBuffer();
  }
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(reader.result as ArrayBuffer);
    reader.onerror = () => reject(reader.error ?? new Error("无法读取文件指纹"));
    reader.onabort = () => reject(new Error("文件指纹读取已取消"));
    reader.readAsArrayBuffer(blob);
  });
}

function fallbackDigest(bytes: Uint8Array): string {
  let first = 2166136261;
  let second = 2246822519;
  for (const byte of bytes) {
    first = Math.imul(first ^ byte, 16777619);
    second = Math.imul(second ^ byte, 3266489917);
  }
  return `${(first >>> 0).toString(16).padStart(8, "0")}${(second >>> 0).toString(16).padStart(8, "0")}${bytes.length.toString(16)}`;
}

/** 名称、大小、修改时间与三个小样本组成缓存身份，无需读取整首音乐。 */
export async function createFileFingerprint(file: File): Promise<string> {
  const metadata = new TextEncoder().encode(
    `${file.name}\0${file.size}\0${file.lastModified}`,
  );
  const positions = Array.from(new Set([
    0,
    Math.max(0, Math.floor(file.size / 2) - SAMPLE_SIZE / 2),
    Math.max(0, file.size - SAMPLE_SIZE),
  ]));
  const parts: Uint8Array[] = [metadata];
  let length = metadata.byteLength;

  for (const position of positions) {
    const bytes = new Uint8Array(await readBlob(
      file.slice(position, Math.min(file.size, position + SAMPLE_SIZE)),
    ));
    parts.push(bytes);
    length += bytes.byteLength;
  }

  const bytes = new Uint8Array(length);
  let offset = 0;
  for (const part of parts) {
    bytes.set(part, offset);
    offset += part.byteLength;
  }

  if (globalThis.crypto?.subtle) {
    const digest = await crypto.subtle.digest("SHA-256", bytes);
    const hex = Array.from(new Uint8Array(digest), (byte) =>
      byte.toString(16).padStart(2, "0")).join("");
    return `v1-${hex}`;
  }
  return `v1-fallback-${fallbackDigest(bytes)}`;
}
