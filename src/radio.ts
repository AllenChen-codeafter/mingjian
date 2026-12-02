export interface RadioStation {
  id: string;
  name: string;
  url: string;
}

const MAX_RADIO_STATIONS = 50;

/**
 * 将电台地址解析为绝对 HTTP(S) URL。
 */
export function normalizeRadioUrl(value: string): string {
  if (typeof value !== "string" || value.trim() === "") {
    throw new Error("电台 URL 不能为空");
  }

  let parsed: URL;
  try {
    parsed = new URL(value);
  } catch {
    throw new Error("电台 URL 无效");
  }

  if (parsed.protocol !== "http:" && parsed.protocol !== "https:") {
    throw new Error("电台 URL 仅支持 HTTP 或 HTTPS 协议");
  }

  return parsed.href;
}

/**
 * 创建经过校验的电台，名称和 ID 去除首尾空白。
 */
export function createRadioStation(
  name: string,
  url: string,
  id: string,
): RadioStation {
  if (typeof name !== "string" || name.trim() === "") {
    throw new Error("电台名称不能为空");
  }
  if (typeof id !== "string" || id.trim() === "") {
    throw new Error("电台 ID 不能为空");
  }

  return {
    id: id.trim(),
    name: name.trim(),
    url: normalizeRadioUrl(url),
  };
}

function toRadioStation(value: unknown): RadioStation | null {
  if (typeof value !== "object" || value === null || Array.isArray(value)) {
    return null;
  }

  try {
    const candidate = value as Record<string, unknown>;
    if (
      typeof candidate.id !== "string" ||
      typeof candidate.name !== "string" ||
      typeof candidate.url !== "string"
    ) {
      return null;
    }

    return createRadioStation(candidate.name, candidate.url, candidate.id);
  } catch {
    return null;
  }
}

/**
 * 防御性解析 localStorage 中的电台列表，无效项不会中断解析。
 */
export function parseRadioStations(json: string | null): RadioStation[] {
  if (json === null) {
    return [];
  }

  let parsed: unknown;
  try {
    parsed = JSON.parse(json);
  } catch {
    return [];
  }

  if (!Array.isArray(parsed)) {
    return [];
  }

  const stations: RadioStation[] = [];
  for (const item of parsed) {
    const station = toRadioStation(item);
    if (station !== null) {
      stations.push(station);
      if (stations.length === MAX_RADIO_STATIONS) {
        break;
      }
    }
  }

  return stations;
}

/**
 * 仅序列化有效电台，最多保留前 50 个有效项。
 */
export function serializeRadioStations(stations: RadioStation[]): string {
  if (!Array.isArray(stations)) {
    return "[]";
  }

  const validStations: RadioStation[] = [];
  for (const item of stations) {
    const station = toRadioStation(item);
    if (station !== null) {
      validStations.push(station);
      if (validStations.length === MAX_RADIO_STATIONS) {
        break;
      }
    }
  }

  return JSON.stringify(validStations);
}
