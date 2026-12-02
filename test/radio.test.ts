import assert from "node:assert/strict";
import test from "node:test";

import {
  createRadioStation,
  normalizeRadioUrl,
  parseRadioStations,
  serializeRadioStations,
  type RadioStation,
} from "../src/radio.js";

test("标准化合法的 HTTP 和 HTTPS 电台 URL", () => {
  assert.equal(normalizeRadioUrl("http://example.com"), "http://example.com/");
  assert.equal(
    normalizeRadioUrl(" HTTPS://Example.COM:443/live?id=1 "),
    "https://example.com/live?id=1",
  );
});

test("拒绝空值、无效 URL 和非 HTTP(S) 协议", () => {
  for (const value of ["", " ", "\n\t"]) {
    assert.throws(() => normalizeRadioUrl(value), Error);
  }

  for (const value of [
    "not a url",
    "//example.com/live",
    "ftp://example.com/live",
    "file:///tmp/radio.m3u",
    "javascript:alert(1)",
    "data:text/plain,radio",
    "ws://example.com/live",
  ]) {
    assert.throws(() => normalizeRadioUrl(value), Error);
  }
});

test("创建电台时 trim 名称和 ID 并标准化 URL", () => {
  assert.deepEqual(
    createRadioStation("  城市之声  ", "http://example.com:80", " city-1 "),
    {
      id: "city-1",
      name: "城市之声",
      url: "http://example.com/",
    },
  );
});

test("创建电台时拒绝空名称、空 ID 和无效 URL", () => {
  for (const name of ["", "   "]) {
    assert.throws(
      () => createRadioStation(name, "https://example.com", "valid-id"),
      Error,
    );
  }

  for (const id of ["", "\t\n"]) {
    assert.throws(
      () => createRadioStation("有效名称", "https://example.com", id),
      Error,
    );
  }

  assert.throws(
    () => createRadioStation("有效名称", "ftp://example.com", "valid-id"),
    Error,
  );
});

test("解析 null、坏 JSON 和非数组 JSON 时返回空数组", () => {
  for (const json of [null, "", "{broken", "null", "{}", "42", '"text"']) {
    assert.deepEqual(parseRadioStations(json), []);
  }
});

test("解析时跳过无效项并保留合法项", () => {
  const json = JSON.stringify([
    null,
    [],
    "station",
    42,
    { id: "blank-id", name: " ", url: "https://example.com" },
    { id: "missing-name", url: "https://example.com" },
    { id: 1, name: "数字 ID", url: "https://example.com" },
    { id: "bad-url", name: "文件协议", url: "file:///tmp/radio" },
    { id: " valid-1 ", name: " 第一台 ", url: "HTTP://Example.COM:80" },
    { id: "valid-2", name: "第二台", url: "https://example.com/two" },
  ]);

  assert.deepEqual(parseRadioStations(json), [
    { id: "valid-1", name: "第一台", url: "http://example.com/" },
    { id: "valid-2", name: "第二台", url: "https://example.com/two" },
  ]);
});

test("解析最多保留 50 个合法电台，无效项不占名额", () => {
  const validStations = Array.from({ length: 55 }, (_, index) => ({
    id: `station-${index}`,
    name: `电台 ${index}`,
    url: `https://example.com/${index}`,
  }));
  const json = JSON.stringify([
    { id: "invalid", name: "无效", url: "ftp://example.com" },
    ...validStations,
  ]);

  const parsed = parseRadioStations(json);
  assert.equal(parsed.length, 50);
  assert.equal(parsed[0].id, "station-0");
  assert.equal(parsed[49].id, "station-49");
  assert.equal(parsed[49].url, "https://example.com/49");
});

test("序列化时过滤无效项并标准化合法项", () => {
  const stations: unknown[] = [
    createRadioStation("第一台", "http://example.com", "one"),
    null,
    { id: "bad", name: "无效协议", url: "javascript:alert(1)" },
    { id: "", name: "空 ID", url: "https://example.com" },
    { id: " two ", name: " 第二台 ", url: "https://example.com/two" },
  ];

  const serialized = serializeRadioStations(stations as RadioStation[]);
  assert.deepEqual(JSON.parse(serialized), [
    { id: "one", name: "第一台", url: "http://example.com/" },
    { id: "two", name: "第二台", url: "https://example.com/two" },
  ]);
  assert.equal(serializeRadioStations([]), "[]");
});

test("序列化最多保留 50 个合法电台且不修改输入", () => {
  const stations = Array.from({ length: 55 }, (_, index) => ({
    id: `station-${index}`,
    name: `电台 ${index}`,
    url: `https://example.com/${index}`,
  }));
  const inputWithInvalidItem = [
    { id: "invalid", name: "无效", url: "file:///tmp/radio" },
    ...stations,
  ];

  const serialized = serializeRadioStations(inputWithInvalidItem);
  const parsed = JSON.parse(serialized) as RadioStation[];
  assert.equal(parsed.length, 50);
  assert.equal(parsed[0].id, "station-0");
  assert.equal(parsed[49].id, "station-49");
  assert.equal(inputWithInvalidItem.length, 56);
  assert.equal(stations.length, 55);
  assert.deepEqual(parseRadioStations(serialized), parsed);
});
