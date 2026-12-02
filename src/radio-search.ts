import {
  createRadioStation,
  type RadioStation,
} from "./radio.js";

const SEARCH_ENDPOINT =
  "https://de1.api.radio-browser.info/json/stations/search";
const DEFAULT_LIMIT = 20;
const MIN_LIMIT = 1;
const MAX_LIMIT = 50;
const SUPPORTED_CODECS = new Set(["MP3", "AAC", "AAC+", "OGG", "OPUS"]);

function normalizeLimit(limit: number): number {
  const integerLimit = Math.trunc(limit);
  if (Number.isNaN(integerLimit)) {
    return DEFAULT_LIMIT;
  }

  return Math.min(MAX_LIMIT, Math.max(MIN_LIMIT, integerLimit));
}

/**
 * 优先使用解析后的直链；直链缺失或无效时回退到原始地址。
 */
function findHttpsUrl(...values: unknown[]): string | null {
  for (const value of values) {
    if (typeof value !== "string" || value.trim() === "") {
      continue;
    }

    try {
      if (new URL(value).protocol === "https:") {
        return value;
      }
    } catch {
      // 尝试下一个候选地址。
    }
  }

  return null;
}

/**
 * 搜索网络电台，并只返回可校验的 HTTPS 音频直链。
 */
export async function searchRadioStations(
  query: string,
  signal: AbortSignal,
  limit = DEFAULT_LIMIT,
): Promise<RadioStation[]> {
  const normalizedLimit = normalizeLimit(limit);
  const params = new URLSearchParams({
    is_https: "true",
    hidebroken: "true",
    order: "votes",
    reverse: "true",
    limit: String(normalizedLimit),
  });

  const normalizedQuery = query.trim();
  if (normalizedQuery === "") {
    params.set("countrycode", "CN");
  } else {
    params.set("name", normalizedQuery);
  }

  const response = await fetch(`${SEARCH_ENDPOINT}?${params.toString()}`, {
    signal,
  });
  if (!response.ok) {
    throw new Error(`网络电台搜索失败（HTTP ${response.status}）`);
  }

  const payload: unknown = await response.json();
  if (!Array.isArray(payload)) {
    return [];
  }

  const stations: RadioStation[] = [];
  const seenUrls = new Set<string>();

  for (const item of payload) {
    if (typeof item !== "object" || item === null || Array.isArray(item)) {
      continue;
    }

    const candidate = item as Record<string, unknown>;
    if (candidate.hls === 1) {
      continue;
    }
    if (
      typeof candidate.codec !== "string" ||
      !SUPPORTED_CODECS.has(candidate.codec.trim().toUpperCase())
    ) {
      continue;
    }
    if (
      typeof candidate.stationuuid !== "string" ||
      typeof candidate.name !== "string"
    ) {
      continue;
    }

    const streamUrl = findHttpsUrl(candidate.url_resolved, candidate.url);
    if (streamUrl === null) {
      continue;
    }

    try {
      const station = createRadioStation(
        candidate.name,
        streamUrl,
        candidate.stationuuid,
      );
      if (seenUrls.has(station.url)) {
        continue;
      }

      seenUrls.add(station.url);
      stations.push(station);
      if (stations.length === normalizedLimit) {
        break;
      }
    } catch {
      // 单个无效电台不影响其他搜索结果。
    }
  }

  return stations;
}
