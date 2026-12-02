import assert from "node:assert/strict";
import test, { type TestContext } from "node:test";

import { searchRadioStations } from "../src/radio-search.js";

const originalFetch = globalThis.fetch;

interface RecordedCall {
  url: URL;
  init: RequestInit | undefined;
}

function restoreFetch(): void {
  globalThis.fetch = originalFetch;
}

function useFetch(t: TestContext, implementation: typeof fetch): void {
  globalThis.fetch = implementation;
  t.after(restoreFetch);
}

function jsonResponse(payload: unknown, status = 200): Response {
  return new Response(JSON.stringify(payload), {
    status,
    headers: { "content-type": "application/json" },
  });
}

function recordJsonFetch(
  t: TestContext,
  payload: unknown,
  status = 200,
): RecordedCall[] {
  const calls: RecordedCall[] = [];
  useFetch(t, async (input, init) => {
    assert.equal(typeof input, "string");
    calls.push({ url: new URL(input as string), init });
    return jsonResponse(payload, status);
  });
  return calls;
}

test.after(restoreFetch);

test(
  "空查询加载中文热门电台并传递默认参数和 signal",
  { concurrency: false },
  async (t) => {
    const calls = recordJsonFetch(t, []);
    const controller = new AbortController();

    const result = await searchRadioStations(" \t\n ", controller.signal);

    assert.deepEqual(result, []);
    assert.equal(calls.length, 1);
    const { url, init } = calls[0];
    assert.equal(
      `${url.origin}${url.pathname}`,
      "https://de1.api.radio-browser.info/json/stations/search",
    );
    assert.deepEqual(Object.fromEntries(url.searchParams), {
      is_https: "true",
      hidebroken: "true",
      order: "votes",
      reverse: "true",
      limit: "20",
      countrycode: "CN",
    });
    assert.equal(url.searchParams.has("name"), false);
    assert.equal(init?.signal, controller.signal);
  },
);

test(
  "名称查询先 trim 再正确编码且不附加国家参数",
  { concurrency: false },
  async (t) => {
    const calls = recordJsonFetch(t, []);
    const expectedName = "Jazz & 中文/夜?";

    await searchRadioStations(
      `  ${expectedName}  `,
      new AbortController().signal,
      7,
    );

    assert.equal(calls.length, 1);
    const { url } = calls[0];
    assert.equal(url.searchParams.get("name"), expectedName);
    assert.equal(url.searchParams.get("countrycode"), null);
    assert.equal(url.searchParams.get("limit"), "7");
    const encodedName = new URLSearchParams({ name: expectedName }).toString();
    assert.ok(url.search.slice(1).split("&").includes(encodedName));
  },
);

test(
  "非数组 JSON 响应返回空数组",
  { concurrency: false },
  async (t) => {
    for (const payload of [null, { stations: [] }, "text", 42]) {
      const calls = recordJsonFetch(t, payload);
      const result = await searchRadioStations(
        "测试",
        new AbortController().signal,
      );
      assert.deepEqual(result, []);
      assert.equal(calls.length, 1);
    }
  },
);

test(
  "过滤 HLS、不支持编码和坏项并按标准化 HTTPS URL 去重",
  { concurrency: false },
  async (t) => {
    const payload = [
      null,
      [],
      "broken",
      42,
      {
        stationuuid: "hls",
        name: "HLS 电台",
        url_resolved: "https://example.com/hls",
        codec: "MP3",
        hls: 1,
      },
      {
        stationuuid: "wma",
        name: "不支持编码",
        url_resolved: "https://example.com/wma",
        codec: "WMA",
      },
      {
        stationuuid: "flac",
        name: "另一种不支持编码",
        url_resolved: "https://example.com/flac",
        codec: "FLAC",
      },
      {
        stationuuid: "missing-codec",
        name: "缺少编码",
        url_resolved: "https://example.com/missing-codec",
      },
      {
        stationuuid: "http",
        name: "非 HTTPS",
        url_resolved: "http://example.com/http",
        url: "http://example.com/http",
        codec: "MP3",
      },
      {
        stationuuid: "bad-url",
        name: "无效地址",
        url_resolved: "not a url",
        url: "also not a url",
        codec: "MP3",
      },
      {
        stationuuid: "ftp",
        name: "无效协议",
        url_resolved: "ftp://example.com/live",
        codec: "MP3",
      },
      {
        stationuuid: " ",
        name: "空 ID",
        url_resolved: "https://example.com/blank-id",
        codec: "MP3",
      },
      {
        stationuuid: "blank-name",
        name: " ",
        url_resolved: "https://example.com/blank-name",
        codec: "MP3",
      },
      {
        stationuuid: 123,
        name: "数字 ID",
        url_resolved: "https://example.com/number-id",
        codec: "MP3",
      },
      {
        stationuuid: " first ",
        name: "  第一台  ",
        url_resolved: " HTTPS://Example.COM:443/live?id=1 ",
        url: "https://fallback.example.com/not-used",
        codec: "mp3",
        hls: 0,
      },
      {
        stationuuid: "duplicate",
        name: "重复地址",
        url_resolved: "https://example.com/live?id=1",
        codec: "AAC",
      },
      {
        stationuuid: "fallback",
        name: "回退地址",
        url_resolved: "",
        url: "https://Example.COM:443/fallback",
        codec: "aAc+",
      },
      {
        stationuuid: "ogg",
        name: "OGG 电台",
        url_resolved: "https://example.com/ogg",
        codec: "oGg",
      },
      {
        stationuuid: "opus",
        name: "OPUS 电台",
        url_resolved: "https://example.com/opus",
        codec: "OPUS",
      },
      {
        stationuuid: "aac",
        name: "AAC 电台",
        url_resolved: "https://example.com/aac",
        codec: "AaC",
      },
    ];
    const calls = recordJsonFetch(t, payload);

    const result = await searchRadioStations(
      "测试",
      new AbortController().signal,
    );

    assert.deepEqual(result, [
      {
        id: "first",
        name: "第一台",
        url: "https://example.com/live?id=1",
      },
      {
        id: "fallback",
        name: "回退地址",
        url: "https://example.com/fallback",
      },
      {
        id: "ogg",
        name: "OGG 电台",
        url: "https://example.com/ogg",
      },
      {
        id: "opus",
        name: "OPUS 电台",
        url: "https://example.com/opus",
      },
      {
        id: "aac",
        name: "AAC 电台",
        url: "https://example.com/aac",
      },
    ]);
    assert.equal(calls.length, 1);
  },
);

test(
  "HTTP 错误抛出包含状态码的中文 Error",
  { concurrency: false },
  async (t) => {
    const calls = recordJsonFetch(t, { error: "unavailable" }, 503);

    await assert.rejects(
      searchRadioStations("测试", new AbortController().signal),
      (error: unknown) => {
        assert.ok(error instanceof Error);
        assert.equal(error.message, "网络电台搜索失败（HTTP 503）");
        return true;
      },
    );
    assert.equal(calls.length, 1);
  },
);

test(
  "fetch 的 AbortError 原样向上传播",
  { concurrency: false },
  async (t) => {
    const abortError = new DOMException("用户中止", "AbortError");
    useFetch(t, async () => {
      throw abortError;
    });

    await assert.rejects(
      searchRadioStations("测试", new AbortController().signal),
      (error: unknown) => {
        assert.equal(error, abortError);
        return true;
      },
    );
  },
);

const limitCases = [
  { input: 0, expected: 1, description: "低于下限时钳制为 1" },
  { input: 1, expected: 1, description: "保留下限 1" },
  { input: 2.9, expected: 2, description: "小数截断为整数" },
  { input: 50, expected: 50, description: "保留上限 50" },
  { input: 51, expected: 50, description: "高于上限时钳制为 50" },
] as const;

for (const { input, expected, description } of limitCases) {
  test(
    `limit ${description}`,
    { concurrency: false },
    async (t) => {
      const payload = Array.from({ length: 55 }, (_, index) => ({
        stationuuid: `station-${index}`,
        name: `电台 ${index}`,
        url_resolved: `https://example.com/live/${index}`,
        codec: "MP3",
        hls: 0,
      }));
      const calls = recordJsonFetch(t, payload);

      const result = await searchRadioStations(
        "",
        new AbortController().signal,
        input,
      );

      assert.equal(calls.length, 1);
      assert.equal(
        calls[0].url.searchParams.get("limit"),
        String(expected),
      );
      assert.equal(result.length, expected);
      assert.equal(result[0].id, "station-0");
      assert.equal(
        result[result.length - 1].id,
        `station-${expected - 1}`,
      );
    },
  );
}
