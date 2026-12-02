function writeAscii(view: DataView, offset: number, value: string): void {
  for (let index = 0; index < value.length; index += 1) {
    view.setUint8(offset + index, value.charCodeAt(index));
  }
}

function pcmShape(channelData: Float32Array[]): { channels: number; frames: number } {
  const channels = channelData.length;
  const frames = channelData[0]?.length ?? 0;
  if (
    channels === 0 ||
    channels > 6 ||
    channelData.some((data) => data.length !== frames)
  ) {
    throw new Error("Invalid PCM data");
  }
  return { channels, frames };
}

/** 创建可置于分段 PCM 数据前的 24-bit WAV 头。 */
export function createWavHeader(
  channels: number,
  sampleRate: number,
  frames: number,
): ArrayBuffer {
  const bytesPerSample = 3;
  const dataSize = frames * channels * bytesPerSample;
  if (
    !Number.isInteger(channels) ||
    channels < 1 ||
    channels > 6 ||
    !Number.isInteger(sampleRate) ||
    sampleRate <= 0 ||
    !Number.isInteger(frames) ||
    frames < 0 ||
    !Number.isSafeInteger(dataSize) ||
    dataSize > 0xffffffff - 37
  ) {
    throw new Error("Invalid WAV parameters");
  }

  const padding = dataSize % 2;
  const buffer = new ArrayBuffer(44);
  const view = new DataView(buffer);
  const blockAlign = channels * bytesPerSample;
  writeAscii(view, 0, "RIFF");
  view.setUint32(4, 36 + dataSize + padding, true);
  writeAscii(view, 8, "WAVE");
  writeAscii(view, 12, "fmt ");
  view.setUint32(16, 16, true);
  view.setUint16(20, 1, true);
  view.setUint16(22, channels, true);
  view.setUint32(24, sampleRate, true);
  view.setUint32(28, sampleRate * blockAlign, true);
  view.setUint16(32, blockAlign, true);
  view.setUint16(34, 24, true);
  writeAscii(view, 36, "data");
  view.setUint32(40, dataSize, true);
  return buffer;
}

/** 编码一个 PCM 分段，不添加 WAV 头，也不在各分段之间重新归一化。 */
export function encodePcm24Chunk(
  channelData: Float32Array[],
  gain = 1,
): ArrayBuffer {
  const { channels, frames } = pcmShape(channelData);
  if (!Number.isFinite(gain) || gain <= 0) {
    throw new Error("Invalid PCM gain");
  }

  const buffer = new ArrayBuffer(frames * channels * 3);
  const view = new DataView(buffer);
  let offset = 0;
  for (let frame = 0; frame < frames; frame += 1) {
    for (let channel = 0; channel < channels; channel += 1) {
      const source = channelData[channel][frame];
      const sample = Number.isFinite(source) ? source * gain : 0;
      const clamped = Math.max(-1, Math.min(1, sample));
      let value = Math.round(
        clamped < 0 ? clamped * 8388608 : clamped * 8388607,
      );
      if (value < 0) {
        value += 16777216;
      }
      view.setUint8(offset, value & 0xff);
      view.setUint8(offset + 1, (value >>> 8) & 0xff);
      view.setUint8(offset + 2, (value >>> 16) & 0xff);
      offset += 3;
    }
  }
  return buffer;
}

/** 将完整多声道 Float32 PCM 编码为带防爆音增益的 24-bit WAV。 */
export function encodeWavPcm24(
  channelData: Float32Array[],
  sampleRate: number,
): ArrayBuffer {
  const { channels, frames } = pcmShape(channelData);
  let peak = 0;
  for (const data of channelData) {
    for (const sample of data) {
      if (Number.isFinite(sample)) {
        peak = Math.max(peak, Math.abs(sample));
      }
    }
  }

  const gain = peak > 0.997 ? 0.997 / peak : 1;
  const header = new Uint8Array(createWavHeader(channels, sampleRate, frames));
  const pcm = new Uint8Array(encodePcm24Chunk(channelData, gain));
  const result = new Uint8Array(header.byteLength + pcm.byteLength + (pcm.byteLength % 2));
  result.set(header, 0);
  result.set(pcm, header.byteLength);
  return result.buffer;
}
