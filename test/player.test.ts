import assert from "node:assert/strict";
import test from "node:test";

import {
  formatTime,
  getNextIndex,
  getPreviousIndex,
  getShuffleIndex,
} from "../src/player.js";

test("上一首和下一首在列表边界循环", () => {
  assert.equal(getNextIndex(0, 3), 1);
  assert.equal(getNextIndex(2, 3), 0);
  assert.equal(getPreviousIndex(0, 3), 2);
  assert.equal(getPreviousIndex(2, 3), 1);
  assert.equal(getNextIndex(0, 1), 0);
  assert.equal(getPreviousIndex(0, 1), 0);
});

test("空列表和无效索引返回 -1", () => {
  assert.equal(getNextIndex(0, 0), -1);
  assert.equal(getPreviousIndex(0, 0), -1);
  assert.equal(getNextIndex(-1, 3), -1);
  assert.equal(getPreviousIndex(3, 3), -1);
});

test("时间格式化支持分钟、小时和无效值", () => {
  assert.equal(formatTime(0), "00:00");
  assert.equal(formatTime(65.9), "01:05");
  assert.equal(formatTime(600), "10:00");
  assert.equal(formatTime(3661), "1:01:01");
  assert.equal(formatTime(Number.NaN), "00:00");
  assert.equal(formatTime(Number.POSITIVE_INFINITY), "00:00");
  assert.equal(formatTime(-1), "00:00");
});

test("洗牌限制随机边界并避免重复当前曲目", () => {
  assert.equal(getShuffleIndex(1, 4, () => 0), 0);
  assert.equal(getShuffleIndex(0, 3, () => 0), 1);
  assert.equal(
    getShuffleIndex(2, 3, () => 1 - Number.EPSILON),
    0,
  );
  assert.equal(getShuffleIndex(2, 3, () => 1), 0);
  assert.equal(getShuffleIndex(0, 4, () => 1.5), 3);
  assert.equal(getShuffleIndex(1, 4, () => -0.5), 0);
  assert.equal(getShuffleIndex(2, 4, () => 0.5), 3);
  assert.equal(getShuffleIndex(1, 3, () => Number.NaN), 0);
  assert.equal(
    getShuffleIndex(1, 3, () => Number.POSITIVE_INFINITY),
    0,
  );
});

test("洗牌处理空列表、无效索引和单曲列表", () => {
  const random = () => 0;

  assert.equal(getShuffleIndex(0, 0, random), -1);
  assert.equal(getShuffleIndex(0, -1, random), -1);
  assert.equal(getShuffleIndex(-1, 3, random), -1);
  assert.equal(getShuffleIndex(3, 3, random), -1);
  assert.equal(getShuffleIndex(0.5, 3, random), -1);
  assert.equal(getShuffleIndex(0, 2.5, random), -1);
  assert.equal(getShuffleIndex(Number.NaN, 3, random), -1);
  assert.equal(getShuffleIndex(0, Number.NaN, random), -1);

  assert.equal(
    getShuffleIndex(0, 1, () => {
      throw new Error("单曲列表不应消费随机数");
    }),
    0,
  );
});
