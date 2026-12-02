import "./style.css";
import {
  formatTime,
  getNextIndex,
  getPreviousIndex,
  getShuffleIndex,
} from "./player.js";
import type { PlaybackMode } from "./player.js";
import { findActiveLyricIndex, parseLrc } from "./lyrics.js";
import type { LyricLine } from "./lyrics.js";
import { readAudioMetadata } from "./metadata.js";
import { decodeDsdFile, isDsdFile } from "./dsd.js";
import {
  clearAllStorage,
  deleteStoredTrack,
  loadDsdCache,
  loadStoredTracks,
  requestPersistentStorage,
  saveDsdCache,
  saveStoredTrack,
  saveStoredTracks,
} from "./storage.js";
import type { StoredTrack, StoredTrackKind } from "./storage.js";
import {
  createRadioStation,
  parseRadioStations,
  serializeRadioStations,
} from "./radio.js";
import type { RadioStation } from "./radio.js";
import { searchRadioStations } from "./radio-search.js";
import { createFileFingerprint } from "./fingerprint.js";

interface Track {
  id: string;
  name: string;
  title: string;
  artist: string;
  album: string;
  kind: StoredTrackKind;
  blob: Blob;
  sourceBlob: Blob;
  sourceIsDsd: boolean;
  fingerprint: string;
  coverBlob: Blob | null;
  coverUrl: string | null;
  lyricsText: string;
}

interface AlbumGroup {
  name: string;
  artist: string;
  indexes: number[];
  coverUrl: string | null;
}

const AUDIO_EXTENSION = /\.(mp3|wav|ogg|oga|m4a|aac|flac|opus|webm|dsf|dff)$/i;
const UNKNOWN_ARTIST = "未知艺术家";
const UNKNOWN_ALBUM = "未命名专辑";

const audio = getElement<HTMLAudioElement>("audio-player");
const fileInput = getElement<HTMLInputElement>("audio-files");
const playButton = getElement<HTMLButtonElement>("play-button");
const previousButton = getElement<HTMLButtonElement>("previous-button");
const nextButton = getElement<HTMLButtonElement>("next-button");
const playIcon = getElement<SVGElement>("play-icon");
const pauseIcon = getElement<SVGElement>("pause-icon");
const seekBar = getElement<HTMLInputElement>("seek-bar");
const currentTimeLabel = getElement<HTMLSpanElement>("current-time");
const durationLabel = getElement<HTMLSpanElement>("duration");
const trackTitle = getElement<HTMLHeadingElement>("track-title");
const trackSubtitle = getElement<HTMLParagraphElement>("track-subtitle");
const coverContainer = getElement<HTMLDivElement>("cover-art");
const trackCover = getElement<HTMLImageElement>("track-cover");
const coverFallback = getElement<SVGElement>("cover-fallback");
const trackCount = getElement<HTMLSpanElement>("track-count");
const playlistHint = getElement<HTMLParagraphElement>("playlist-hint");
const playlist = getElement<HTMLOListElement>("playlist");
const emptyState = getElement<HTMLDivElement>("empty-state");
const errorMessage = getElement<HTMLParagraphElement>("error-message");
const albumCount = getElement<HTMLSpanElement>("album-count");
const albumGrid = getElement<HTMLDivElement>("album-grid");
const albumEmpty = getElement<HTMLDivElement>("album-empty");
const playlistTab = getElement<HTMLButtonElement>("playlist-tab");
const albumTab = getElement<HTMLButtonElement>("album-tab");
const playlistView = getElement<HTMLElement>("playlist-view");
const albumView = getElement<HTMLElement>("album-view");
const storageStatus = getElement<HTMLParagraphElement>("storage-status");
const clearLibraryButton = getElement<HTMLButtonElement>("clear-library-button");
const decodeStatus = getElement<HTMLDivElement>("decode-status");
const decodeLabel = getElement<HTMLSpanElement>("decode-label");
const decodePercent = getElement<HTMLSpanElement>("decode-percent");
const decodeProgress = getElement<HTMLProgressElement>("decode-progress");
const radioForm = getElement<HTMLFormElement>("radio-form");
const radioName = getElement<HTMLInputElement>("radio-name");
const radioUrl = getElement<HTMLInputElement>("radio-url");
const radioCount = getElement<HTMLSpanElement>("radio-count");
const radioEmpty = getElement<HTMLDivElement>("radio-empty");
const radioList = getElement<HTMLUListElement>("radio-list");
const radioPanel = getElement<HTMLDetailsElement>("radio-panel");
const radioSearch = getElement<HTMLInputElement>("radio-search");
const radioSearchStatus = getElement<HTMLParagraphElement>("radio-search-status");
const radioSearchList = getElement<HTMLUListElement>("radio-search-list");
const radioSearchTab = getElement<HTMLButtonElement>("radio-search-tab");
const radioSavedTab = getElement<HTMLButtonElement>("radio-saved-tab");
const radioTabCount = getElement<HTMLSpanElement>("radio-tab-count");
const radioSearchView = getElement<HTMLElement>("radio-search-view");
const radioSavedView = getElement<HTMLElement>("radio-saved-view");
const radioSavedStatus = getElement<HTMLParagraphElement>("radio-saved-status");
const radioResultLabel = getElement<HTMLParagraphElement>("radio-result-label");
const radioGoSearch = getElement<HTMLButtonElement>("radio-go-search");
const radioManual = getElement<HTMLDetailsElement>("radio-manual");
const lyricsPanel = getElement<HTMLDetailsElement>("lyrics-panel");
const lyricsFile = getElement<HTMLInputElement>("lyrics-file");
const lyricsStatus = getElement<HTMLSpanElement>("lyrics-status");
const lyricsBox = getElement<HTMLDivElement>("lyrics-box");
const lyricsPlaceholder = getElement<HTMLParagraphElement>("lyrics-placeholder");
const lyricsList = getElement<HTMLOListElement>("lyrics-lines");
const modeButtons: Record<PlaybackMode, HTMLButtonElement> = {
  loop: getElement<HTMLButtonElement>("loop-button"),
  "repeat-one": getElement<HTMLButtonElement>("repeat-one-button"),
  shuffle: getElement<HTMLButtonElement>("shuffle-button"),
};

const modeLabels: Record<PlaybackMode, string> = {
  loop: "列表循环",
  "repeat-one": "单曲循环",
  shuffle: "随机播放",
};
const modeOrder: PlaybackMode[] = ["loop", "repeat-one", "shuffle"];

let tracks: Track[] = [];
let currentIndex = -1;
let activeObjectUrl: string | null = null;
let playbackVersion = 0;
let libraryVersion = 0;
let isSeeking = false;
let playbackMode: PlaybackMode = "loop";
let lyricLines: LyricLine[] = [];
let lyricButtons: HTMLButtonElement[] = [];
let activeLyricIndex = -1;
let lyricsVersion = 0;
let activeDsdController: AbortController | null = null;
let isDsdDecoding = false;
let radioStations: RadioStation[] = [];
let activeRadioStation: RadioStation | null = null;
let radioPlaybackSource: "none" | "saved" | "search" = "none";
let radioView: "search" | "saved" = "search";
let radioPanelHasOpened = false;
let radioSearchResults: RadioStation[] = [];
let activeRadioSearchController: AbortController | null = null;
let radioSearchVersion = 0;
let radioSearchTimer: number | null = null;
let persistenceQueue: Promise<void> = Promise.resolve();
let storageStatusVersion = 0;
let importQueue: Promise<void> = Promise.resolve();
const RADIO_STORAGE_KEY = "shengjian-radio-stations";

function getElement<T extends Element>(id: string): T {
  const element = document.getElementById(id);
  if (!element) {
    throw new Error(`找不到界面元素：${id}`);
  }
  return element as unknown as T;
}


function isAudioFile(file: File): boolean {
  return file.type.startsWith("audio/") || AUDIO_EXTENSION.test(file.name);
}

function displayName(fileName: string): string {
  return fileName.replace(/\.[^.]+$/, "") || fileName;
}

function currentTrack(): Track | null {
  return currentIndex >= 0 ? tracks[currentIndex] ?? null : null;
}

function currentRadio(): RadioStation | null {
  return activeRadioStation;
}

function radioPlaybackStations(): RadioStation[] {
  return radioPlaybackSource === "search" ? radioSearchResults : radioStations;
}

function activeRadioListIndex(): number {
  const station = currentRadio();
  return station
    ? radioPlaybackStations().findIndex((item) => item.url === station.url)
    : -1;
}

function clearRadioSelection(): void {
  activeRadioStation = null;
  radioPlaybackSource = "none";
}

function currentPlaybackName(): string {
  return currentRadio()?.name ?? currentTrack()?.title ?? "当前音频";
}

function createTrackId(prefix = "track"): string {
  return `${prefix}-${Date.now().toString(36)}-${Math.random().toString(36).slice(2, 10)}`;
}

function createCoverBlob(picture: { data: Uint8Array; format: string }): Blob {
  const bytes = new Uint8Array(picture.data);
  return new Blob([bytes.buffer], { type: picture.format });
}

function toStoredTrack(track: Track, order: number): StoredTrack {
  return {
    id: track.id,
    name: track.name,
    title: track.title,
    artist: track.artist,
    album: track.album,
    kind: track.sourceIsDsd ? "dsd" : track.kind,
    blob: track.sourceBlob,
    coverBlob: track.coverBlob,
    lyricsText: track.lyricsText,
    fingerprint: track.fingerprint,
    order,
  };
}

function queuePersistence(
  operation: () => Promise<void>,
  workingMessage: string,
  successMessage: string,
): void {
  const statusVersion = ++storageStatusVersion;
  storageStatus.textContent = workingMessage;
  const run = persistenceQueue.then(operation);
  persistenceQueue = run.catch(() => undefined);
  void run.then(() => {
    if (statusVersion === storageStatusVersion) {
      storageStatus.textContent = successMessage;
    }
  }).catch((error: unknown) => {
    if (statusVersion !== storageStatusVersion) return;
    const reason = error instanceof Error ? error.message : "本机存储不可用";
    storageStatus.textContent = `保存失败：${reason}`;
  });
}

function persistNewTracks(newTracks: Track[], cacheHits = 0, skippedMessage = ""): void {
  if (newTracks.length === 0) return;
  const records = newTracks.map((track) =>
    toStoredTrack(track, tracks.indexOf(track)));
  queuePersistence(
    () => saveStoredTracks(records),
    "正在把新增音乐保存到本机…",
    `已追加 ${records.length} 首，共 ${tracks.length} 首${cacheHits > 0 ? `，${cacheHits} 首命中 DSD 缓存` : ""}${skippedMessage}`,
  );
}

function persistTrack(track: Track, decodedCache = false): void {
  const index = tracks.indexOf(track);
  if (index < 0) return;
  const record = toStoredTrack(track, index);
  const cache = decodedCache && track.kind === "dsd-wav"
    ? {
        key: track.fingerprint,
        name: track.name,
        blob: track.blob,
        updatedAt: Date.now(),
      }
    : null;
  queuePersistence(
    async () => {
      if (cache) {
        await saveDsdCache(cache);
      }
      if (tracks.some((item) => item.id === record.id)) {
        await saveStoredTrack(record);
      }
    },
    decodedCache ? "正在独立保存 DSD 解码缓存…" : "正在保存歌曲信息…",
    decodedCache ? "DSD 缓存已保存，删除后重新加入也可复用" : "歌曲信息已保存",
  );
}

function updateDecodeProgress(percent: number, label = "DSD 分段解码"): void {
  const safePercent = Math.max(0, Math.min(100, Math.round(percent)));
  decodeStatus.hidden = false;
  decodeLabel.textContent = label;
  decodePercent.textContent = `${safePercent}%`;
  decodeProgress.value = safePercent;
}

function hideDecodeProgress(): void {
  decodeStatus.hidden = true;
  decodeProgress.value = 0;
  decodePercent.textContent = "0%";
}

async function restoreLibrary(): Promise<void> {
  const version = libraryVersion;
  const statusVersion = ++storageStatusVersion;
  try {
    const records = await loadStoredTracks();
    if (version !== libraryVersion) return;

    const restoredTracks: Track[] = [];
    for (const record of records) {
      let fingerprint = record.fingerprint;
      if (!fingerprint) {
        fingerprint = record.blob instanceof File
          ? await createFileFingerprint(record.blob)
          : record.id;
      }
      let kind = record.kind;
      let blob = record.blob;
      if (record.kind === "dsd") {
        const cache = await loadDsdCache(fingerprint).catch(() => null);
        if (cache) {
          kind = "dsd-wav";
          blob = cache.blob;
        }
      }
      restoredTracks.push({
        id: record.id,
        name: record.name,
        title: record.title,
        artist: record.artist,
        album: record.album,
        kind,
        blob,
        sourceBlob: record.blob,
        sourceIsDsd: record.kind === "dsd",
        fingerprint,
        coverBlob: record.coverBlob,
        coverUrl: record.coverBlob ? URL.createObjectURL(record.coverBlob) : null,
        lyricsText: record.lyricsText,
      });
    }
    if (version !== libraryVersion) return;

    releaseTrackCovers();
    tracks = restoredTracks;
    currentIndex = -1;
    if (!currentRadio() && tracks.length > 0) {
      loadTrack(0, false);
    } else {
      renderPlaylist();
      renderAlbums();
    }
    if (statusVersion === storageStatusVersion) {
      storageStatus.textContent = tracks.length
        ? `已从本机恢复 ${tracks.length} 首`
        : "选择音乐后会自动保存，下次打开自动恢复";
    }
  } catch (error: unknown) {
    if (version !== libraryVersion) return;
    const reason = error instanceof Error ? error.message : "无法读取本机音乐库";
    storageStatus.textContent = `恢复失败：${reason}`;
  }
}

function releaseTrackCovers(): void {
  for (const track of tracks) {
    if (track.coverUrl) {
      URL.revokeObjectURL(track.coverUrl);
      track.coverUrl = null;
    }
  }
}

function updateTrackCover(track: Track | null): void {
  const coverUrl = track?.coverUrl ?? null;
  if (coverUrl) {
    trackCover.src = coverUrl;
    trackCover.hidden = false;
    coverFallback.toggleAttribute("hidden", true);
    coverContainer.classList.add("has-image");
    return;
  }

  trackCover.removeAttribute("src");
  trackCover.hidden = true;
  coverFallback.toggleAttribute("hidden", false);
  coverContainer.classList.remove("has-image");
}

function showError(message: string): void {
  errorMessage.textContent = message;
  errorMessage.hidden = false;
}

function clearError(): void {
  errorMessage.textContent = "";
  errorMessage.hidden = true;
}

function getDuration(): number {
  return Number.isFinite(audio.duration) && audio.duration > 0 ? audio.duration : 0;
}

function updateSeekDescription(currentTime = audio.currentTime): void {
  const safeCurrentTime = Number.isFinite(currentTime) ? currentTime : 0;
  seekBar.setAttribute(
    "aria-valuetext",
    `${formatTime(safeCurrentTime)}，共 ${formatTime(getDuration())}`,
  );
}

function resetProgress(): void {
  isSeeking = false;
  seekBar.value = "0";
  seekBar.max = "0";
  seekBar.disabled = true;
  seekBar.style.setProperty("--progress", "0%");
  currentTimeLabel.textContent = "00:00";
  durationLabel.textContent = "00:00";
  updateSeekDescription(0);
}

function updateControls(): void {
  const isRadio = currentRadio() !== null;
  const hasSource = (currentIndex >= 0 || isRadio) && audio.hasAttribute("src");
  const canSkip = isRadio ? radioPlaybackStations().length > 0 : tracks.length > 0;
  const isPlaying = !audio.paused && !audio.ended;

  previousButton.disabled = !canSkip;
  nextButton.disabled = !canSkip;
  playButton.disabled = !hasSource;
  seekBar.disabled = isRadio || !hasSource || getDuration() === 0;

  const actionLabel = isPlaying ? "暂停" : "播放";
  playButton.setAttribute("aria-label", actionLabel);
  playButton.title = actionLabel;
  playIcon.toggleAttribute("hidden", isPlaying);
  pauseIcon.toggleAttribute("hidden", !isPlaying);
}

function updateTimeline(): void {
  if (currentRadio()) {
    seekBar.value = "0";
    seekBar.style.setProperty("--progress", "0%");
    currentTimeLabel.textContent = "LIVE";
    durationLabel.textContent = "直播";
    seekBar.setAttribute("aria-valuetext", "网络电台直播");
    return;
  }

  const currentTime = Number.isFinite(audio.currentTime) ? audio.currentTime : 0;
  const duration = getDuration();
  const progress = duration > 0 ? Math.min(100, (currentTime / duration) * 100) : 0;

  if (!isSeeking) {
    seekBar.value = String(currentTime);
  }
  seekBar.style.setProperty("--progress", `${Math.max(0, progress)}%`);
  currentTimeLabel.textContent = formatTime(currentTime);
  updateSeekDescription(currentTime);
  updateLyrics(currentTime);
}

function updateDuration(): void {
  seekBar.max = String(getDuration());
  durationLabel.textContent = formatTime(getDuration());
  updateControls();
  updateTimeline();
}

function releaseAudio(): void {
  playbackVersion += 1;
  activeDsdController?.abort();
  activeDsdController = null;
  isDsdDecoding = false;
  hideDecodeProgress();
  audio.pause();
  audio.removeAttribute("src");
  audio.load();

  if (activeObjectUrl !== null) {
    URL.revokeObjectURL(activeObjectUrl);
    activeObjectUrl = null;
  }

  resetProgress();
  updateControls();
}

function updateCurrentTrackText(): void {
  const station = currentRadio();
  if (station) {
    trackTitle.textContent = station.name;
    trackSubtitle.textContent = "网络电台 · 直播播放需要联网";
    return;
  }

  const track = currentTrack();
  if (!track) {
    trackTitle.textContent = "还没有音乐";
    trackSubtitle.textContent = "从本地选择几首喜欢的歌吧";
    return;
  }

  const position = `第 ${currentIndex + 1} 首，共 ${tracks.length} 首`;
  const dsdStatus = isDsdDecoding ? " · DSD 解码中…" : "";
  trackTitle.textContent = track.title;
  trackSubtitle.textContent = track.artist === UNKNOWN_ARTIST
    ? `${position}${dsdStatus}`
    : `${track.artist} · ${position}${dsdStatus}`;
}

function setLibraryView(view: "playlist" | "albums"): void {
  const showingPlaylist = view === "playlist";
  playlistView.hidden = !showingPlaylist;
  albumView.hidden = showingPlaylist;
  playlistTab.classList.toggle("is-active", showingPlaylist);
  albumTab.classList.toggle("is-active", !showingPlaylist);
  playlistTab.setAttribute("aria-selected", String(showingPlaylist));
  albumTab.setAttribute("aria-selected", String(!showingPlaylist));
  playlistTab.tabIndex = showingPlaylist ? 0 : -1;
  albumTab.tabIndex = showingPlaylist ? -1 : 0;
}

function deleteTrack(index: number): boolean {
  const track = tracks[index];
  if (!track) return false;
  const cacheMessage = track.sourceIsDsd || track.kind === "dsd-wav"
    ? "DSD 解码缓存会保留。"
    : "";
  if (!window.confirm(`确定从播放列表删除“${track.title}”吗？手机原文件不会删除。${cacheMessage}`)) {
    return false;
  }

  const wasCurrent = index === currentIndex;
  const wasPlaying = wasCurrent && !audio.paused;
  if (wasCurrent) {
    releaseAudio();
    clearLyrics();
  }
  if (track.coverUrl) {
    URL.revokeObjectURL(track.coverUrl);
    track.coverUrl = null;
  }
  tracks.splice(index, 1);
  if (currentIndex > index) {
    currentIndex -= 1;
  }

  if (wasCurrent) {
    currentIndex = -1;
    if (tracks.length > 0 && !currentRadio()) {
      loadTrack(Math.min(index, tracks.length - 1), wasPlaying);
    } else {
      lyricsPanel.open = false;
      updateCurrentTrackText();
      updateTrackCover(null);
      resetProgress();
      updateControls();
    }
  }
  renderPlaylist();
  renderAlbums();
  queuePersistence(
    () => deleteStoredTrack(track.id),
    "正在删除歌曲记录…",
    `已删除“${track.title}”${track.sourceIsDsd || track.kind === "dsd-wav" ? "，DSD 缓存仍保留" : ""}`,
  );
  return true;
}

function renderPlaylist(): void {
  const fragment = document.createDocumentFragment();

  tracks.forEach((track, index) => {
    const item = document.createElement("li");
    const content = document.createElement("div");
    const button = document.createElement("button");
    const number = document.createElement("span");
    const copy = document.createElement("span");
    const name = document.createElement("span");
    const meta = document.createElement("span");
    const action = document.createElement("span");
    const isCurrent = index === currentIndex;

    item.className = "playlist-item swipe-item";
    content.className = "swipe-content";
    button.className = "track-button";
    button.type = "button";
    button.setAttribute("aria-label", `播放 ${track.title}`);
    if (isCurrent) {
      button.classList.add("is-current");
      button.setAttribute("aria-current", "true");
    }

    number.className = "track-number";
    number.textContent = String(index + 1).padStart(2, "0");
    number.setAttribute("aria-hidden", "true");

    copy.className = "track-copy";
    name.className = "track-name";
    name.textContent = track.title;
    meta.className = "track-meta";
    meta.textContent = track.artist === UNKNOWN_ARTIST
      ? track.album
      : `${track.artist} · ${track.album}`;
    copy.append(name, meta);

    action.className = "track-action";
    action.textContent = isCurrent ? "♪" : "▶";
    action.setAttribute("aria-hidden", "true");

    button.append(number, copy, action);
    button.addEventListener("click", () => {
      if (index === currentIndex && audio.hasAttribute("src")) {
        void playAudio();
        return;
      }
      loadTrack(index, true);
    });

    const remove = document.createElement("button");
    remove.className = "swipe-delete";
    remove.type = "button";
    remove.textContent = "删除";
    remove.title = "从播放列表删除";
    remove.setAttribute("aria-label", `删除 ${track.title}，保留解码缓存`);
    remove.addEventListener("click", () => {
      if (!deleteTrack(index)) item.scrollTo({ left: 0, behavior: "smooth" });
    });

    content.append(button);
    item.append(content, remove);
    fragment.append(item);
  });

  playlist.textContent = "";
  playlist.appendChild(fragment);
  playlist.hidden = tracks.length === 0;
  emptyState.hidden = tracks.length > 0;
  trackCount.textContent = String(tracks.length);
  playlistHint.textContent = tracks.length
    ? `轻触播放，左滑删除 · ${modeLabels[playbackMode]}`
    : "等待添加音乐";
}

function renderAlbums(): void {
  const groups = new Map<string, AlbumGroup>();

  tracks.forEach((track, index) => {
    const key = `${track.album}\u0000${track.artist}`;
    const group = groups.get(key);
    if (group) {
      group.indexes.push(index);
      if (group.coverUrl === null) {
        group.coverUrl = track.coverUrl;
      }
    } else {
      groups.set(key, {
        name: track.album,
        artist: track.artist,
        indexes: [index],
        coverUrl: track.coverUrl,
      });
    }
  });

  const fragment = document.createDocumentFragment();
  for (const group of groups.values()) {
    const button = document.createElement("button");
    const cover = document.createElement("span");
    const title = document.createElement("span");
    const meta = document.createElement("span");

    button.className = "album-card";
    button.type = "button";
    button.setAttribute("aria-label", `播放专辑 ${group.name}，${group.indexes.length} 首`);
    if (group.indexes.includes(currentIndex)) {
      button.classList.add("is-current");
      button.setAttribute("aria-current", "true");
    }

    cover.className = "album-cover";
    cover.setAttribute("aria-hidden", "true");
    if (group.coverUrl) {
      const image = document.createElement("img");
      image.className = "album-cover-image";
      image.src = group.coverUrl;
      image.alt = "";
      cover.append(image);
    } else {
      cover.textContent = Array.from(group.name)[0]?.toUpperCase() ?? "♪";
    }
    title.className = "album-title";
    title.textContent = group.name;
    meta.className = "album-meta";
    meta.textContent = `${group.artist} · ${group.indexes.length} 首`;

    button.append(cover, title, meta);
    button.addEventListener("click", () => {
      const firstIndex = group.indexes[0];
      if (firstIndex !== undefined) {
        loadTrack(firstIndex, true);
      }
    });
    fragment.append(button);
  }

  albumGrid.textContent = "";
  albumGrid.appendChild(fragment);
  albumGrid.hidden = groups.size === 0;
  albumEmpty.hidden = groups.size > 0;
  albumCount.textContent = String(groups.size);
}

function updateModeButtons(): void {
  for (const mode of modeOrder) {
    const isActive = playbackMode === mode;
    modeButtons[mode].classList.toggle("is-active", isActive);
    modeButtons[mode].setAttribute("aria-pressed", String(isActive));
  }
}

function setPlaybackMode(mode: PlaybackMode): void {
  playbackMode = mode;
  updateModeButtons();
  playlistHint.textContent = tracks.length
    ? `轻触播放，左滑删除 · ${modeLabels[playbackMode]}`
    : `${modeLabels[playbackMode]}已开启`;
}

function clearLyrics(): void {
  lyricsVersion += 1;
  lyricLines = [];
  activeLyricIndex = -1;
  lyricsFile.value = "";
  renderLyrics();
}

function restoreLyrics(track: Track): void {
  clearLyrics();
  if (track.lyricsText) {
    lyricLines = parseLrc(track.lyricsText);
    activeLyricIndex = -1;
    renderLyrics();
  }
  lyricsPanel.open = lyricLines.length > 0;
}

function renderLyrics(): void {
  const fragment = document.createDocumentFragment();
  lyricButtons = lyricLines.map((line, index) => {
    const item = document.createElement("li");
    const button = document.createElement("button");
    button.className = "lyric-line";
    button.type = "button";
    button.textContent = line.text;
    button.setAttribute("aria-label", `跳转到 ${formatTime(line.time)}：${line.text}`);
    button.addEventListener("click", () => {
      if (audio.hasAttribute("src")) {
        audio.currentTime = line.time;
        updateTimeline();
      }
    });
    item.append(button);
    fragment.append(item);
    return button;
  });

  lyricsList.textContent = "";
  lyricsList.appendChild(fragment);
  lyricsList.hidden = lyricLines.length === 0;
  lyricsPlaceholder.textContent = "选择歌曲后，可导入对应的 .lrc 歌词文件";
  lyricsPlaceholder.hidden = lyricLines.length > 0;
  lyricsStatus.textContent = lyricLines.length > 0 ? `${lyricLines.length} 句` : "未导入";
}

function updateLyrics(currentTime: number): void {
  const nextIndex = findActiveLyricIndex(lyricLines, currentTime);
  if (nextIndex === activeLyricIndex) {
    return;
  }

  const previousButton = activeLyricIndex >= 0 ? lyricButtons[activeLyricIndex] : undefined;
  previousButton?.classList.remove("is-active");
  previousButton?.removeAttribute("aria-current");
  activeLyricIndex = nextIndex;

  const nextButton = nextIndex >= 0 ? lyricButtons[nextIndex] : undefined;
  nextButton?.classList.add("is-active");
  nextButton?.setAttribute("aria-current", "true");
  if (nextButton && lyricsPanel.open) {
    const target = nextButton.offsetTop - lyricsBox.clientHeight / 2 + nextButton.clientHeight / 2;
    lyricsBox.scrollTop = Math.max(0, target);
  }
}

function readTextFile(file: File): Promise<string> {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(String(reader.result ?? ""));
    reader.onerror = () => reject(reader.error ?? new Error("无法读取歌词文件"));
    reader.readAsText(file);
  });
}

async function playAudio(): Promise<void> {
  if ((currentIndex < 0 && !currentRadio()) || !audio.hasAttribute("src")) {
    return;
  }

  const requestVersion = ++playbackVersion;
  clearError();

  try {
    await audio.play();
  } catch (error: unknown) {
    if (requestVersion !== playbackVersion) {
      return;
    }

    updateControls();
    if (error instanceof Error && error.name === "AbortError") {
      return;
    }
    if (error instanceof Error && error.name === "NotAllowedError") {
      showError("系统暂时阻止了播放，请再轻触一次播放按钮。");
      return;
    }

    showError(`无法播放“${currentPlaybackName()}”，请检查网络或尝试其他音频。`);
  }
}

async function prepareDsdTrack(track: Track, shouldPlay: boolean): Promise<void> {
  const requestVersion = ++playbackVersion;
  const controller = new AbortController();
  const sourceBlob = track.sourceBlob;
  activeDsdController = controller;
  isDsdDecoding = true;
  updateDecodeProgress(0);
  updateCurrentTrackText();
  updateControls();

  try {
    const wavBlob = await decodeDsdFile(sourceBlob, controller.signal, (percent) => {
      if (requestVersion === playbackVersion) {
        updateDecodeProgress(percent);
      }
    });
    if (requestVersion !== playbackVersion || currentTrack() !== track) {
      return;
    }

    track.blob = wavBlob;
    track.kind = "dsd-wav";
    activeObjectUrl = URL.createObjectURL(track.blob);
    audio.src = activeObjectUrl;
    audio.load();
    activeDsdController = null;
    isDsdDecoding = false;
    updateDecodeProgress(100, "DSD 解码完成");
    window.setTimeout(() => {
      if (currentTrack() === track && track.kind === "dsd-wav" && !isDsdDecoding) {
        hideDecodeProgress();
      }
    }, 1200);
    updateCurrentTrackText();
    updateControls();
    persistTrack(track, true);
    if (shouldPlay) {
      void playAudio();
    }
  } catch (error: unknown) {
    if (requestVersion !== playbackVersion || controller.signal.aborted) {
      return;
    }

    activeDsdController = null;
    isDsdDecoding = false;
    hideDecodeProgress();
    updateCurrentTrackText();
    updateControls();
    if (error instanceof Error && /DST/i.test(error.message)) {
      showError("暂不支持 DST 压缩的 DFF，请转换为未压缩 DFF 或 DSF 后重试。");
      return;
    }
    const reason = error instanceof Error && error.message.trim()
      ? error.message.trim()
      : "未知解码错误";
    showError(`无法解码“${track.title}”：${reason}`);
  }
}

function loadTrack(index: number, shouldPlay: boolean): void {
  if (index < 0 || index >= tracks.length) {
    return;
  }

  releaseAudio();
  clearError();
  clearRadioSelection();
  currentIndex = index;
  const track = tracks[currentIndex];
  restoreLyrics(track);

  updateCurrentTrackText();
  updateTrackCover(track);
  renderPlaylist();
  renderAlbums();
  renderRadioStations();
  renderRadioSearchResults();

  if (track.kind === "dsd") {
    void prepareDsdTrack(track, shouldPlay);
    return;
  }

  try {
    activeObjectUrl = URL.createObjectURL(track.blob);
    audio.src = activeObjectUrl;
    audio.load();
  } catch {
    if (activeObjectUrl !== null) {
      URL.revokeObjectURL(activeObjectUrl);
      activeObjectUrl = null;
    }
    audio.removeAttribute("src");
    showError("无法读取这个音频，请重新选择文件。");
  }

  updateControls();
  if (shouldPlay && activeObjectUrl !== null) {
    void playAudio();
  }
}

function skipTo(index: number): void {
  if (index < 0) {
    return;
  }

  const shouldContinue = !audio.paused;
  loadTrack(index, shouldContinue);
}

function getFollowingIndex(): number {
  return playbackMode === "shuffle"
    ? getShuffleIndex(currentIndex, tracks.length)
    : getNextIndex(currentIndex, tracks.length);
}

function getPreviousTrackIndex(): number {
  return playbackMode === "shuffle"
    ? getShuffleIndex(currentIndex, tracks.length)
    : getPreviousIndex(currentIndex, tracks.length);
}

async function enrichTracks(selectedTracks: Track[]): Promise<void> {
  for (const track of selectedTracks) {
    if (!tracks.includes(track)) continue;
    try {
      const metadata = await readAudioMetadata(track.sourceBlob);
      if (!tracks.includes(track)) continue;

      track.title = metadata.title ?? track.title;
      track.artist = metadata.artist ?? track.artist;
      track.album = metadata.album ?? track.album;
      if (metadata.picture && track.coverUrl === null) {
        track.coverBlob = createCoverBlob(metadata.picture);
        track.coverUrl = URL.createObjectURL(track.coverBlob);
      }
      if (currentTrack() === track) {
        updateTrackCover(track);
      }
      updateCurrentTrackText();
      renderPlaylist();
      renderAlbums();
      persistTrack(track);
    } catch {
      // 无法解析的文件继续使用文件名和“未命名专辑”。
    }
  }
}

function readSavedRadioStations(): RadioStation[] {
  try {
    return parseRadioStations(localStorage.getItem(RADIO_STORAGE_KEY));
  } catch {
    return [];
  }
}

function showRadioError(message: string): void {
  const status = radioView === "search" ? radioSearchStatus : radioSavedStatus;
  status.hidden = false;
  status.classList.add("is-error");
  status.textContent = message;
}

function saveRadioStations(): void {
  try {
    localStorage.setItem(RADIO_STORAGE_KEY, serializeRadioStations(radioStations));
  } catch {
    showRadioError("电台列表无法保存，请检查本机存储空间。");
  }
}

function stationMeta(station: RadioStation): string {
  try {
    const url = new URL(station.url);
    return `${url.protocol === "https:" ? "HTTPS" : "HTTP"} · ${url.hostname}`;
  } catch {
    return "网络电台";
  }
}

function setRadioView(view: "search" | "saved", loadSearch = false): void {
  radioView = view;
  const searching = view === "search";
  if (searching) radioSavedStatus.hidden = true;
  radioSearchView.hidden = !searching;
  radioSavedView.hidden = searching;
  radioSearchTab.classList.toggle("is-active", searching);
  radioSavedTab.classList.toggle("is-active", !searching);
  radioSearchTab.setAttribute("aria-selected", String(searching));
  radioSavedTab.setAttribute("aria-selected", String(!searching));
  radioSearchTab.tabIndex = searching ? 0 : -1;
  radioSavedTab.tabIndex = searching ? -1 : 0;

  if (
    loadSearch &&
    searching &&
    radioSearchResults.length === 0 &&
    activeRadioSearchController === null
  ) {
    void performRadioSearch(radioSearch.value);
  }
}

function addRadioStation(candidate: RadioStation): number {
  const existingIndex = radioStations.findIndex((station) => station.url === candidate.url);
  if (existingIndex >= 0) return existingIndex;
  if (radioStations.length >= 50) {
    showRadioError("最多保存 50 个电台，请先删除不再使用的电台。");
    return -1;
  }

  const station = createRadioStation(
    candidate.name,
    candidate.url,
    candidate.id || createTrackId("radio"),
  );
  radioStations.push(station);
  saveRadioStations();
  renderRadioStations();
  renderRadioSearchResults();
  return radioStations.length - 1;
}

function renderRadioSearchResults(): void {
  const fragment = document.createDocumentFragment();
  radioSearchResults.forEach((station, index) => {
    const item = document.createElement("li");
    const play = document.createElement("button");
    const copy = document.createElement("span");
    const name = document.createElement("span");
    const meta = document.createElement("span");
    const add = document.createElement("button");
    const alreadyAdded = radioStations.some((item) => item.url === station.url);
    const isCurrent = radioPlaybackSource === "search" && currentRadio()?.url === station.url;

    item.className = "radio-search-item";
    play.className = "radio-result-main";
    play.type = "button";
    if (isCurrent) {
      play.classList.add("is-current");
      play.setAttribute("aria-current", "true");
    }
    play.setAttribute("aria-label", `试播电台 ${station.name}`);
    copy.className = "radio-result-copy";
    name.className = "radio-name";
    name.textContent = station.name;
    meta.className = "radio-url";
    meta.textContent = stationMeta(station);
    copy.append(name, meta);
    play.append(copy);
    play.addEventListener("click", () => {
      if (isCurrent && audio.hasAttribute("src")) {
        void playAudio();
      } else {
        loadRadio(index, true, "search");
      }
    });

    add.className = "radio-result-add";
    add.type = "button";
    add.textContent = alreadyAdded ? "✓" : "+";
    add.disabled = alreadyAdded;
    add.title = alreadyAdded ? "已保存到我的电台" : "保存到我的电台";
    add.setAttribute("aria-label", `${alreadyAdded ? "已保存" : "保存"}电台 ${station.name}`);
    add.addEventListener("click", () => addRadioStation(station));
    item.append(play, add);
    fragment.append(item);
  });
  radioSearchList.textContent = "";
  radioSearchList.appendChild(fragment);
  radioSearchList.hidden = radioSearchResults.length === 0;
}

async function performRadioSearch(query: string): Promise<void> {
  const requestVersion = ++radioSearchVersion;
  activeRadioSearchController?.abort();
  const controller = new AbortController();
  activeRadioSearchController = controller;
  radioSearch.setAttribute("aria-busy", "true");
  radioSearchStatus.hidden = false;
  radioSearchStatus.classList.remove("is-error");
  radioSearchStatus.textContent = query.trim()
    ? `正在搜索“${query.trim()}”…`
    : "正在加载热门中文电台…";

  try {
    const results = await searchRadioStations(query, controller.signal, 20);
    if (requestVersion !== radioSearchVersion) return;
    radioSearchResults = results;
    renderRadioSearchResults();
    radioResultLabel.hidden = results.length === 0;
    radioResultLabel.textContent = query.trim() ? "搜索结果" : "热门中文电台";
    radioSearchStatus.hidden = results.length > 0;
    radioSearchStatus.textContent = results.length
      ? ""
      : "没有找到可播放的直链电台，请换个名称";
  } catch (error: unknown) {
    if (
      requestVersion !== radioSearchVersion ||
      (error instanceof Error && error.name === "AbortError")
    ) {
      return;
    }
    radioSearchResults = [];
    renderRadioSearchResults();
    radioResultLabel.hidden = true;
    radioSearchStatus.hidden = false;
    const reason = error instanceof Error ? error.message : "网络连接失败";
    radioSearchStatus.classList.add("is-error");
    radioSearchStatus.textContent = `搜索失败：${reason}`;
  } finally {
    if (requestVersion === radioSearchVersion) {
      activeRadioSearchController = null;
      radioSearch.setAttribute("aria-busy", "false");
    }
  }
}

function renderRadioStations(): void {
  const fragment = document.createDocumentFragment();
  radioStations.forEach((station, index) => {
    const item = document.createElement("li");
    const content = document.createElement("div");
    const play = document.createElement("button");
    const copy = document.createElement("span");
    const name = document.createElement("span");
    const url = document.createElement("span");
    const remove = document.createElement("button");
    const isCurrent = radioPlaybackSource === "saved" && currentRadio()?.url === station.url;

    item.className = "radio-item swipe-item";
    content.className = "swipe-content";
    play.className = "radio-station";
    play.type = "button";
    if (isCurrent) {
      play.classList.add("is-current");
      play.setAttribute("aria-current", "true");
    }
    play.setAttribute("aria-label", `播放电台 ${station.name}`);
    copy.className = "radio-copy";
    name.className = "radio-name";
    name.textContent = station.name;
    url.className = "radio-url";
    url.textContent = stationMeta(station);
    copy.append(name, url);
    play.append(copy);
    play.addEventListener("click", () => {
      if (isCurrent && audio.hasAttribute("src")) {
        void playAudio();
      } else {
        loadRadio(index, true, "saved");
      }
    });

    remove.className = "swipe-delete";
    remove.type = "button";
    remove.textContent = "删除";
    remove.setAttribute("aria-label", `删除电台 ${station.name}`);
    remove.title = "删除电台";
    remove.addEventListener("click", () => {
      if (!window.confirm(`确定从“我的电台”删除“${station.name}”吗？`)) {
        item.scrollTo({ left: 0, behavior: "smooth" });
        return;
      }
      const wasCurrent = radioPlaybackSource === "saved" && currentRadio()?.url === station.url;
      radioStations.splice(index, 1);
      if (wasCurrent) {
        clearRadioSelection();
        if (tracks.length > 0) {
          loadTrack(0, false);
        } else {
          releaseAudio();
          currentIndex = -1;
          updateCurrentTrackText();
          updateTrackCover(null);
          resetProgress();
          updateControls();
        }
      }
      saveRadioStations();
      renderRadioStations();
      renderRadioSearchResults();
    });

    content.append(play);
    item.append(content, remove);
    fragment.append(item);
  });

  radioList.textContent = "";
  radioList.appendChild(fragment);
  radioList.hidden = radioStations.length === 0;
  radioEmpty.hidden = radioStations.length > 0;
  radioCount.textContent = `${radioStations.length} 个电台`;
  radioTabCount.textContent = String(radioStations.length);
}

function loadRadioStation(
  station: RadioStation,
  shouldPlay: boolean,
  source: "saved" | "search",
): void {
  releaseAudio();
  clearError();
  clearLyrics();
  lyricsPanel.open = false;
  currentIndex = -1;
  activeRadioStation = station;
  radioPlaybackSource = source;
  const stations = source === "search" ? radioSearchResults : radioStations;
  updateTrackCover(null);
  updateCurrentTrackText();
  renderPlaylist();
  renderAlbums();
  renderRadioStations();
  renderRadioSearchResults();

  try {
    audio.src = station.url;
    audio.load();
  } catch {
    showError("无法打开这个电台地址，请检查链接和网络。");
  }
  updateControls();
  updateTimeline();
  if (shouldPlay && audio.hasAttribute("src")) {
    void playAudio();
  }
}

function loadRadio(
  index: number,
  shouldPlay: boolean,
  source: "saved" | "search" = "saved",
): void {
  const stations = source === "search" ? radioSearchResults : radioStations;
  const station = stations[index];
  if (station) loadRadioStation(station, shouldPlay, source);
}

async function importAudioFiles(selectedFiles: File[]): Promise<void> {
  const version = libraryVersion;
  const audioFiles = selectedFiles.filter(isAudioFile);
  const ignoredCount = selectedFiles.length - audioFiles.length;
  if (audioFiles.length === 0) {
    showError("没有找到可添加的音频，请选择手机中的音乐文件。");
    return;
  }

  const statusVersion = ++storageStatusVersion;
  storageStatus.textContent = "正在识别新增音乐与 DSD 缓存…";
  const knownFingerprints = new Set(tracks.map((track) => track.fingerprint));
  const newTracks: Track[] = [];
  let duplicateCount = 0;
  let cacheHits = 0;

  for (const file of audioFiles) {
    const fingerprint = await createFileFingerprint(file);
    if (version !== libraryVersion) return;
    if (knownFingerprints.has(fingerprint)) {
      duplicateCount += 1;
      continue;
    }
    knownFingerprints.add(fingerprint);

    const sourceIsDsd = isDsdFile(file);
    const cache = sourceIsDsd
      ? await loadDsdCache(fingerprint).catch(() => null)
      : null;
    if (cache) cacheHits += 1;
    newTracks.push({
      id: createTrackId(),
      name: file.name,
      title: displayName(file.name),
      artist: UNKNOWN_ARTIST,
      album: UNKNOWN_ALBUM,
      kind: cache ? "dsd-wav" : sourceIsDsd ? "dsd" : "original",
      blob: cache?.blob ?? file,
      sourceBlob: file,
      sourceIsDsd,
      fingerprint,
      coverBlob: null,
      coverUrl: null,
      lyricsText: "",
    });
  }

  if (version !== libraryVersion) return;
  const skipped = [
    ignoredCount > 0 ? `${ignoredCount} 个非音频文件` : "",
    duplicateCount > 0 ? `${duplicateCount} 首重复歌曲` : "",
  ].filter(Boolean);
  const skippedMessage = skipped.length > 0 ? `；已跳过${skipped.join("、")}` : "";

  if (newTracks.length > 0) {
    const wasEmpty = tracks.length === 0;
    tracks = tracks.concat(newTracks);
    setLibraryView("playlist");
    if (wasEmpty && !currentRadio()) {
      loadTrack(0, false);
    } else {
      renderPlaylist();
      renderAlbums();
    }
    persistNewTracks(newTracks, cacheHits, skippedMessage);
    void enrichTracks(newTracks);
  } else if (statusVersion === storageStatusVersion) {
    storageStatus.textContent = `没有新增歌曲，播放列表共 ${tracks.length} 首${skippedMessage}`;
  }
  clearError();
}

fileInput.addEventListener("change", () => {
  const selectedFiles = Array.from(fileInput.files ?? []);
  fileInput.value = "";
  if (selectedFiles.length === 0) return;
  importQueue = importQueue.then(() => importAudioFiles(selectedFiles)).catch((error: unknown) => {
    const reason = error instanceof Error ? error.message : "无法导入音乐";
    showError(reason);
  });
});

playlistTab.addEventListener("click", () => setLibraryView("playlist"));
albumTab.addEventListener("click", () => setLibraryView("albums"));
for (const tab of [playlistTab, albumTab]) {
  tab.addEventListener("keydown", (event) => {
    if (event.key !== "ArrowLeft" && event.key !== "ArrowRight") return;
    event.preventDefault();
    const nextTab = tab === playlistTab ? albumTab : playlistTab;
    nextTab.click();
    nextTab.focus();
  });
}

radioSearchTab.addEventListener("click", () => setRadioView("search", true));
radioSavedTab.addEventListener("click", () => setRadioView("saved"));
radioGoSearch.addEventListener("click", () => setRadioView("search", true));
for (const tab of [radioSearchTab, radioSavedTab]) {
  tab.addEventListener("keydown", (event) => {
    if (event.key !== "ArrowLeft" && event.key !== "ArrowRight") return;
    event.preventDefault();
    const nextTab = tab === radioSearchTab ? radioSavedTab : radioSearchTab;
    nextTab.click();
    nextTab.focus();
  });
}
radioSearch.addEventListener("input", () => {
  if (radioSearchTimer !== null) {
    window.clearTimeout(radioSearchTimer);
  }
  radioSearchTimer = window.setTimeout(() => {
    radioSearchTimer = null;
    void performRadioSearch(radioSearch.value);
  }, 600);
});
radioSearch.addEventListener("keydown", (event) => {
  if (event.key !== "Enter") return;
  event.preventDefault();
  if (radioSearchTimer !== null) {
    window.clearTimeout(radioSearchTimer);
    radioSearchTimer = null;
  }
  void performRadioSearch(radioSearch.value);
});
radioPanel.addEventListener("toggle", () => {
  if (!radioPanel.open) return;
  if (!radioPanelHasOpened) {
    radioPanelHasOpened = true;
    setRadioView(radioStations.length > 0 ? "saved" : "search", true);
    return;
  }
  if (
    radioView === "search" &&
    radioSearchResults.length === 0 &&
    activeRadioSearchController === null
  ) {
    void performRadioSearch(radioSearch.value);
  }
});

radioForm.addEventListener("submit", (event) => {
  event.preventDefault();
  try {
    if (radioStations.length >= 50) {
      showRadioError("最多保存 50 个电台，请先删除不再使用的电台。");
      return;
    }
    const station = createRadioStation(
      radioName.value,
      radioUrl.value,
      createTrackId("radio"),
    );
    if (radioStations.some((item) => item.url === station.url)) {
      showRadioError("这个直播地址已经在电台列表中。");
      return;
    }
    radioStations.push(station);
    saveRadioStations();
    renderRadioStations();
    renderRadioSearchResults();
    radioForm.reset();
    radioManual.open = false;
    radioSavedStatus.hidden = true;
    clearError();
  } catch (error: unknown) {
    const reason = error instanceof Error ? error.message : "请输入有效的电台名称和直播地址";
    showRadioError(`无法添加电台：${reason}`);
  }
});

radioManual.addEventListener("toggle", () => {
  if (radioManual.open) radioSavedStatus.hidden = true;
});

clearLibraryButton.addEventListener("click", () => {
  const confirmed = window.confirm(
    "将清空播放列表，并删除 App 内保存的歌曲、歌词和 DSD 缓存；保留网络电台，不影响手机原文件。确定继续吗？",
  );
  if (!confirmed) return;

  libraryVersion += 1;
  if (!currentRadio()) {
    releaseAudio();
  }
  currentIndex = -1;
  releaseTrackCovers();
  tracks = [];
  clearLyrics();
  lyricsPanel.open = false;
  updateCurrentTrackText();
  updateTrackCover(null);
  renderPlaylist();
  renderAlbums();
  resetProgress();
  updateControls();
  updateTimeline();
  queuePersistence(
    () => clearAllStorage(),
    "正在清空本机音乐缓存…",
    "音乐缓存已清空，手机原文件未删除",
  );
});

lyricsFile.addEventListener("change", () => {
  void (async () => {
    const file = lyricsFile.files?.[0];
    if (!file) {
      return;
    }
    if (currentIndex < 0) {
      showError("请先选择歌曲，再导入对应的歌词文件。");
      lyricsFile.value = "";
      return;
    }

    const version = ++lyricsVersion;
    try {
      const text = await readTextFile(file);
      if (version !== lyricsVersion) {
        return;
      }

      lyricLines = parseLrc(text);
      activeLyricIndex = -1;
      renderLyrics();
      if (lyricLines.length === 0) {
        lyricsStatus.textContent = "无有效歌词";
        lyricsPlaceholder.textContent = "未识别到带时间轴的歌词，请选择有效的 .lrc 文件";
        showError("歌词文件中没有识别到有效的时间轴。");
        return;
      }

      const track = currentTrack();
      if (track) {
        track.lyricsText = text;
        persistTrack(track);
      }
      clearError();
      lyricsPanel.open = true;
      updateLyrics(Number.isFinite(audio.currentTime) ? audio.currentTime : 0);
    } catch {
      if (version === lyricsVersion) {
        showError("无法读取歌词文件，请重新选择。");
      }
    } finally {
      if (version === lyricsVersion) {
        lyricsFile.value = "";
      }
    }
  })();
});

playButton.addEventListener("click", () => {
  if (!audio.hasAttribute("src")) {
    if (currentIndex >= 0) {
      loadTrack(currentIndex, true);
    } else if (currentRadio()) {
      loadRadioStation(
        currentRadio()!,
        true,
        radioPlaybackSource === "search" ? "search" : "saved",
      );
    }
    return;
  }

  if (audio.paused) {
    void playAudio();
  } else {
    audio.pause();
  }
});

previousButton.addEventListener("click", () => {
  if (currentRadio()) {
    const stations = radioPlaybackStations();
    const current = activeRadioListIndex();
    const index = playbackMode === "shuffle"
      ? getShuffleIndex(current, stations.length)
      : getPreviousIndex(current, stations.length);
    loadRadio(index, !audio.paused, radioPlaybackSource === "search" ? "search" : "saved");
    return;
  }
  skipTo(getPreviousTrackIndex());
});

nextButton.addEventListener("click", () => {
  if (currentRadio()) {
    const stations = radioPlaybackStations();
    const current = activeRadioListIndex();
    const index = playbackMode === "shuffle"
      ? getShuffleIndex(current, stations.length)
      : getNextIndex(current, stations.length);
    loadRadio(index, !audio.paused, radioPlaybackSource === "search" ? "search" : "saved");
    return;
  }
  skipTo(getFollowingIndex());
});

for (const mode of modeOrder) {
  modeButtons[mode].addEventListener("click", () => setPlaybackMode(mode));
}

seekBar.addEventListener("pointerdown", () => {
  isSeeking = true;
});

seekBar.addEventListener("input", () => {
  if (!audio.hasAttribute("src")) {
    return;
  }

  isSeeking = true;
  const targetTime = Number(seekBar.value);
  const duration = getDuration();
  const progress = duration > 0 ? Math.min(100, (targetTime / duration) * 100) : 0;
  seekBar.style.setProperty("--progress", `${Math.max(0, progress)}%`);
  currentTimeLabel.textContent = formatTime(targetTime);
  updateSeekDescription(targetTime);
  audio.currentTime = targetTime;
  updateLyrics(targetTime);
});

seekBar.addEventListener("change", () => {
  isSeeking = false;
  updateTimeline();
});
seekBar.addEventListener("pointerup", () => {
  isSeeking = false;
  updateTimeline();
});
seekBar.addEventListener("pointercancel", () => {
  isSeeking = false;
  updateTimeline();
});
seekBar.addEventListener("blur", () => {
  isSeeking = false;
});

audio.addEventListener("play", () => {
  clearError();
  updateControls();
});
audio.addEventListener("pause", updateControls);
audio.addEventListener("timeupdate", updateTimeline);
audio.addEventListener("loadedmetadata", updateDuration);
audio.addEventListener("durationchange", updateDuration);
audio.addEventListener("ended", () => {
  if (currentRadio()) {
    const stations = radioPlaybackStations();
    const current = activeRadioListIndex();
    const index = playbackMode === "repeat-one"
      ? current
      : getNextIndex(current, stations.length);
    loadRadio(index, true, radioPlaybackSource === "search" ? "search" : "saved");
    return;
  }

  if (playbackMode === "repeat-one" && currentIndex >= 0) {
    audio.currentTime = 0;
    void playAudio();
    return;
  }

  const nextIndex = getFollowingIndex();
  if (nextIndex >= 0) {
    loadTrack(nextIndex, true);
  }
});
audio.addEventListener("error", () => {
  if (!audio.hasAttribute("src") || (currentIndex < 0 && !currentRadio())) {
    return;
  }
  showError(currentRadio()
    ? `电台“${currentPlaybackName()}”连接失败，请检查网络、直播地址或更换 HTTPS 链接。`
    : `无法读取或播放“${currentPlaybackName()}”，请尝试其他音频。`);
  updateControls();
});

window.addEventListener("beforeunload", () => {
  libraryVersion += 1;
  lyricsVersion += 1;
  activeDsdController?.abort();
  activeRadioSearchController?.abort();
  if (radioSearchTimer !== null) {
    window.clearTimeout(radioSearchTimer);
  }
  releaseTrackCovers();
  if (activeObjectUrl !== null) {
    URL.revokeObjectURL(activeObjectUrl);
    activeObjectUrl = null;
  }
});

radioStations = readSavedRadioStations();
renderPlaylist();
renderAlbums();
setLibraryView("playlist");
renderRadioStations();
setRadioView(radioStations.length > 0 ? "saved" : "search");
renderLyrics();
resetProgress();
updateControls();
updateModeButtons();
void requestPersistentStorage();
fileInput.disabled = true;
void restoreLibrary().finally(() => {
  fileInput.disabled = false;
});
