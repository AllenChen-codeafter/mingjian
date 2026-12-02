export interface LyricLine {
  time: number;
  text: string;
}

const TIMESTAMP_PATTERN = /\[(\d{2}):(\d{2})(?:\.(\d{2,3}))?\]/g;

/**
 * 解析 LRC 文本，时间统一转换为秒，并按时间升序排列。
 */
export function parseLrc(text: string): LyricLine[] {
  const lines: LyricLine[] = [];

  for (const rawLine of text.split(/\r\n?|\n/)) {
    if (rawLine.trim() === "") {
      continue;
    }

    const matches = [...rawLine.matchAll(TIMESTAMP_PATTERN)];
    if (matches.length === 0) {
      continue;
    }

    const lyricText = rawLine.replace(TIMESTAMP_PATTERN, "").trim();

    for (const match of matches) {
      const minutes = Number(match[1]);
      const seconds = Number(match[2]);
      if (seconds >= 60) {
        continue;
      }

      const fraction = match[3] ?? "";
      const fractionInSeconds =
        fraction.length === 2
          ? Number(fraction) / 100
          : fraction.length === 3
            ? Number(fraction) / 1000
            : 0;

      lines.push({
        time: minutes * 60 + seconds + fractionInSeconds,
        text: lyricText,
      });
    }
  }

  return lines.sort((a, b) => a.time - b.time);
}

/**
 * 返回当前时间应显示的最后一句歌词索引。
 */
export function findActiveLyricIndex(
  lines: LyricLine[],
  currentTime: number,
): number {
  if (
    !Array.isArray(lines) ||
    lines.length === 0 ||
    !Number.isFinite(currentTime) ||
    currentTime < 0
  ) {
    return -1;
  }

  let activeIndex = -1;

  for (let index = 0; index < lines.length; index += 1) {
    const line = lines[index];
    if (!line || !Number.isFinite(line.time)) {
      return -1;
    }

    if (line.time > currentTime) {
      break;
    }

    activeIndex = index;
  }

  return activeIndex;
}
