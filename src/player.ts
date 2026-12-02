export type PlaybackMode = "loop" | "repeat-one" | "shuffle";

/**
 * 返回下一首的循环索引；空列表或无效参数返回 -1。
 */
export function getNextIndex(currentIndex: number, trackCount: number): number {
  if (!isValidIndex(currentIndex, trackCount)) {
    return -1;
  }

  return (currentIndex + 1) % trackCount;
}

/**
 * 返回上一首的循环索引；空列表或无效参数返回 -1。
 */
export function getPreviousIndex(
  currentIndex: number,
  trackCount: number,
): number {
  if (!isValidIndex(currentIndex, trackCount)) {
    return -1;
  }

  return (currentIndex - 1 + trackCount) % trackCount;
}

/**
 * 返回随机索引；不会重复当前曲目，无效参数返回 -1。
 */
export function getShuffleIndex(
  currentIndex: number,
  trackCount: number,
  random: () => number = Math.random,
): number {
  if (!isValidIndex(currentIndex, trackCount)) {
    return -1;
  }

  if (trackCount === 1) {
    return currentIndex;
  }

  const randomValue = random();
  const clampedRandom = Number.isFinite(randomValue)
    ? Math.min(Math.max(randomValue, 0), 1 - Number.EPSILON)
    : 0;
  let candidate = Math.floor(clampedRandom * trackCount);

  // 防止极大 trackCount 下的浮点乘法舍入产生越界索引。
  if (!Number.isInteger(candidate) || candidate < 0 || candidate >= trackCount) {
    candidate = 0;
  }

  return candidate === currentIndex
    ? (candidate + 1) % trackCount
    : candidate;
}

/**
 * 将秒数格式化为 mm:ss；满一小时后使用 h:mm:ss。
 */
export function formatTime(seconds: number): string {
  if (!Number.isFinite(seconds) || seconds <= 0) {
    return "00:00";
  }

  const totalSeconds = Math.floor(seconds);
  const hours = Math.floor(totalSeconds / 3600);
  const minutes = Math.floor((totalSeconds % 3600) / 60);
  const remainingSeconds = totalSeconds % 60;
  const paddedSeconds = String(remainingSeconds).padStart(2, "0");

  if (hours > 0) {
    return `${hours}:${String(minutes).padStart(2, "0")}:${paddedSeconds}`;
  }

  return `${String(minutes).padStart(2, "0")}:${paddedSeconds}`;
}

function isValidIndex(currentIndex: number, trackCount: number): boolean {
  return (
    Number.isInteger(currentIndex) &&
    Number.isInteger(trackCount) &&
    trackCount > 0 &&
    currentIndex >= 0 &&
    currentIndex < trackCount
  );
}
