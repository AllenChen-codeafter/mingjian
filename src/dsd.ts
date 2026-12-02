const DSD_EXTENSION = /\.(dsf|dff)$/i;

export function isDsdFile(file: File): boolean {
  return DSD_EXTENSION.test(file.name);
}

function createAbortError(): DOMException {
  return new DOMException("DSD decoding cancelled", "AbortError");
}

export async function decodeDsdFile(
  file: Blob,
  signal: AbortSignal,
  onProgress: (percent: number) => void,
): Promise<Blob> {
  if (signal.aborted) {
    throw createAbortError();
  }

  return new Promise((resolve, reject) => {
    const worker = new Worker(new URL("./dsd.worker.ts", import.meta.url));
    let settled = false;

    const cleanup = (): void => {
      worker.terminate();
      signal.removeEventListener("abort", onAbort);
    };
    const fail = (error: Error): void => {
      if (settled) return;
      settled = true;
      cleanup();
      reject(error);
    };
    const onAbort = (): void => fail(createAbortError());

    signal.addEventListener("abort", onAbort, { once: true });
    worker.onmessage = (event: MessageEvent<{ wav?: Blob; error?: string; progress?: number }>): void => {
      if (typeof event.data.progress === "number") {
        onProgress(event.data.progress);
      }
      if (event.data.error) {
        fail(new Error(event.data.error));
        return;
      }
      if (!event.data.wav || settled) {
        return;
      }

      settled = true;
      cleanup();
      resolve(event.data.wav);
    };
    worker.onerror = (event): void => {
      fail(new Error(event.message || "DSD 解码器启动失败"));
    };
    // File 按引用传入 Worker，内部再分段读取，避免整文件复制到内存。
    worker.postMessage(file);
  });
}
