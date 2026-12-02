import assert from "node:assert/strict";
import test from "node:test";

import {
  createWavHeader,
  encodePcm24Chunk,
  encodeWavPcm24,
} from "../src/wav.js";

test("24-bit WAV 写入正确的 RIFF 头和立体声参数", () => {
  const result = encodeWavPcm24([
    new Float32Array([0, 0.5]),
    new Float32Array([0, -0.5]),
  ], 88200);
  const view = new DataView(result);
  const text = (offset: number, length: number): string => {
    const bytes = new Uint8Array(result, offset, length);
    return String.fromCharCode(...bytes);
  };

  assert.equal(text(0, 4), "RIFF");
  assert.equal(text(8, 4), "WAVE");
  assert.equal(view.getUint16(22, true), 2);
  assert.equal(view.getUint32(24, true), 88200);
  assert.equal(view.getUint16(34, true), 24);
  assert.equal(view.getUint32(40, true), 12);
  assert.equal(result.byteLength, 56);
});

test("24-bit WAV 对超出范围的 DSD 峰值整体降增益", () => {
  const result = encodeWavPcm24([
    new Float32Array([2, 0.5, Number.NaN]),
  ], 44100);
  const view = new DataView(result);
  const sample = (index: number): number => {
    const offset = 44 + index * 3;
    const value = view.getUint8(offset)
      | (view.getUint8(offset + 1) << 8)
      | (view.getUint8(offset + 2) << 16);
    return value & 0x800000 ? value - 0x1000000 : value;
  };

  assert.ok(sample(0) <= Math.round(0.997 * 8388607) + 1);
  assert.equal(sample(1), Math.round(sample(0) / 4));
  assert.equal(sample(2), 0);
});

test("分段 PCM 与完整 WAV 编码结果一致", () => {
  const first = [new Float32Array([0, 0.5])];
  const second = [new Float32Array([-0.5, 0.25])];
  const header = new Uint8Array(createWavHeader(1, 44100, 4));
  const firstChunk = new Uint8Array(encodePcm24Chunk(first));
  const secondChunk = new Uint8Array(encodePcm24Chunk(second));
  const streamed = new Uint8Array(
    header.byteLength + firstChunk.byteLength + secondChunk.byteLength,
  );
  streamed.set(header, 0);
  streamed.set(firstChunk, header.byteLength);
  streamed.set(secondChunk, header.byteLength + firstChunk.byteLength);

  const complete = new Uint8Array(encodeWavPcm24([
    new Float32Array([0, 0.5, -0.5, 0.25]),
  ], 44100));
  assert.deepEqual(streamed, complete);
});

test("WAV 编码拒绝空声道和不一致的声道长度", () => {
  assert.throws(() => encodeWavPcm24([], 44100), /Invalid PCM/);
  assert.throws(() => encodeWavPcm24([
    new Float32Array(1),
    new Float32Array(2),
  ], 44100), /Invalid PCM/);
});
