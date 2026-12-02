import { decoder } from "@audio/decode-dsd";
import type { AudioData } from "@audio/decode-dsd";
import { createWavHeader, encodePcm24Chunk } from "./wav.js";

interface WorkerResponse {
  wav?: Blob;
  error?: string;
  frames?: number;
  sampleRate?: number;
  progress?: number;
}

const CHUNK_SIZE = 4 * 1024 * 1024;
const DSD_GAIN = 0.497;

const workerScope = self as unknown as {
  onmessage: ((event: MessageEvent<Blob>) => void) | null;
  postMessage: (message: WorkerResponse, transfer: Transferable[]) => void;
};

function ascii(bytes: Uint8Array, offset: number): string {
  return String.fromCharCode(...bytes.subarray(offset, offset + 4));
}

function chunkSize(view: DataView, offset: number): number {
  const high = view.getUint32(offset, false);
  const low = view.getUint32(offset + 4, false);
  return high * 4294967296 + low;
}

function readDsdRate(bytes: Uint8Array): number {
  const view = new DataView(bytes.buffer, bytes.byteOffset, bytes.byteLength);
  if (bytes.length >= 60 && ascii(bytes, 0) === "DSD ") {
    return view.getUint32(56, true);
  }
  if (bytes.length < 28 || ascii(bytes, 0) !== "FRM8") {
    return 0;
  }

  let offset = 16;
  while (offset + 12 <= bytes.length) {
    const id = ascii(bytes, offset);
    const size = chunkSize(view, offset + 4);
    const body = offset + 12;
    if (id === "PROP") {
      let property = body + 4;
      while (property + 12 <= body + size && property + 12 <= bytes.length) {
        const propertyId = ascii(bytes, property);
        const propertySize = chunkSize(view, property + 4);
        if (propertyId === "FS  " && propertySize >= 4) {
          return view.getUint32(property + 12, false);
        }
        property += 12 + propertySize + (propertySize % 2);
      }
    }
    offset = body + size + (size % 2);
  }
  return 0;
}

function readBlob(blob: Blob): Promise<ArrayBuffer> {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(reader.result as ArrayBuffer);
    reader.onerror = () => reject(reader.error ?? new Error("无法读取 DSD 分段"));
    reader.onabort = () => reject(new Error("DSD 分段读取已取消"));
    reader.readAsArrayBuffer(blob);
  });
}

async function decodeFile(file: Blob): Promise<void> {
  const firstBuffer = await readBlob(file.slice(0, CHUNK_SIZE));
  const dsdRate = readDsdRate(new Uint8Array(firstBuffer));
  const sampleRate = dsdRate > 0
    ? dsdRate <= 5644800
      ? 88200
      : dsdRate / 64
    : undefined;
  const engine = decoder(sampleRate ? { sampleRate } : undefined);
  const parts: BlobPart[] = [];
  let channels = 0;
  let outputRate = 0;
  let frames = 0;

  const append = (decoded: AudioData): void => {
    const count = decoded.channelData[0]?.length ?? 0;
    if (count === 0) {
      return;
    }
    if (channels === 0) {
      channels = decoded.channelData.length;
      outputRate = decoded.sampleRate;
    }
    if (
      channels !== decoded.channelData.length ||
      outputRate !== decoded.sampleRate
    ) {
      throw new Error("DSD 分段输出参数不一致");
    }

    parts.push(encodePcm24Chunk(decoded.channelData, DSD_GAIN));
    frames += count;
  };

  try {
    let offset = 0;
    while (offset < file.size) {
      const buffer = offset === 0
        ? firstBuffer
        : await readBlob(file.slice(offset, offset + CHUNK_SIZE));
      append(engine.decode(buffer));
      offset += CHUNK_SIZE;
      const progress = Math.min(95, Math.floor((Math.min(offset, file.size) / file.size) * 95));
      workerScope.postMessage({ progress }, []);
    }
    append(engine.flush());

    if (channels === 0 || outputRate <= 0 || frames === 0) {
      throw new Error("DSD 文件没有可播放的 PCM 数据");
    }

    const header = createWavHeader(channels, outputRate, frames);
    const padding = (frames * channels * 3) % 2;
    const wav = new Blob([header, ...parts, new Uint8Array(padding)], {
      type: "audio/wav",
    });
    workerScope.postMessage({ wav, frames, sampleRate: outputRate, progress: 100 }, []);
  } catch (error: unknown) {
    const message = error instanceof Error ? error.message : "DSD decode failed";
    workerScope.postMessage({ error: message }, []);
  } finally {
    engine.free();
  }
}

workerScope.onmessage = (event): void => {
  void decodeFile(event.data).catch((error: unknown) => {
    const message = error instanceof Error ? error.message : "DSD decode failed";
    workerScope.postMessage({ error: message }, []);
  });
};
