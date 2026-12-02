import { parseBlob } from "music-metadata-browser";

export interface AudioMetadata {
  title?: string;
  artist?: string;
  album?: string;
  picture?: {
    data: Uint8Array;
    format: string;
  };
}

function clean(value: string | undefined): string | undefined {
  const result = value?.trim();
  return result ? result : undefined;
}

export async function readAudioMetadata(file: Blob): Promise<AudioMetadata> {
  const metadata = await parseBlob(file);
  const { common } = metadata;
  const picture = common.picture?.[0];

  return {
    title: clean(common.title),
    artist: clean(common.artist ?? common.albumartist ?? common.artists?.[0]),
    album: clean(common.album),
    picture: picture
      ? { data: picture.data, format: picture.format || "image/jpeg" }
      : undefined,
  };
}
