import assert from "node:assert/strict";
import test from "node:test";

import {
  findActiveLyricIndex,
  parseLrc,
  type LyricLine,
} from "../src/lyrics.js";

test("LRC 两位和三位小数均正确换算为秒", () => {
  assert.deepEqual(
    parseLrc("[00:01.02]两位小数\n[01:02.345]三位小数"),
    [
      { time: 1.02, text: "两位小数" },
      { time: 62.345, text: "三位小数" },
    ],
  );
});

test("LRC 支持多时间标签、排序并忽略空行和非时间内容", () => {
  const source = [
    "[00:12.50]后一句",
    "",
    "[ti:标题]",
    "[ar:歌手]",
    "没有时间标签",
    "[00:02.00][00:01.000] 同一句 ",
    "[00:03.25]下一句",
  ].join("\r\n");

  assert.deepEqual(parseLrc(source), [
    { time: 1, text: "同一句" },
    { time: 2, text: "同一句" },
    { time: 3.25, text: "下一句" },
    { time: 12.5, text: "后一句" },
  ]);
});

test("LRC 忽略空文本、无效秒数和不支持的小数精度", () => {
  assert.deepEqual(parseLrc(""), []);
  assert.deepEqual(
    parseLrc("[00:60.00]无效秒数\n[00:01.2]无效精度"),
    [],
  );
});

test("当前歌词取最后一句不晚于播放时间的歌词", () => {
  const lines: LyricLine[] = [
    { time: 1, text: "第一句" },
    { time: 3.5, text: "第二句" },
    { time: 10, text: "第三句" },
  ];

  assert.equal(findActiveLyricIndex(lines, 0.99), -1);
  assert.equal(findActiveLyricIndex(lines, 1), 0);
  assert.equal(findActiveLyricIndex(lines, 3), 0);
  assert.equal(findActiveLyricIndex(lines, 3.5), 1);
  assert.equal(findActiveLyricIndex(lines, 10), 2);
  assert.equal(findActiveLyricIndex(lines, 99), 2);
});

test("当前歌词防御空数组、无效时间和无效歌词时间", () => {
  const lines: LyricLine[] = [{ time: 1, text: "第一句" }];

  assert.equal(findActiveLyricIndex([], 1), -1);
  assert.equal(findActiveLyricIndex(lines, -1), -1);
  assert.equal(findActiveLyricIndex(lines, Number.NaN), -1);
  assert.equal(
    findActiveLyricIndex(lines, Number.POSITIVE_INFINITY),
    -1,
  );
  assert.equal(
    findActiveLyricIndex(lines, Number.NEGATIVE_INFINITY),
    -1,
  );
  assert.equal(
    findActiveLyricIndex([{ time: Number.NaN, text: "无效" }], 1),
    -1,
  );
});
