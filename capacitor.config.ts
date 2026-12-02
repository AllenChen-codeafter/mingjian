import type { CapacitorConfig } from "@capacitor/cli";

const config: CapacitorConfig = {
  appId: "com.dsh.musicplayer",
  appName: "音乐播放器",
  webDir: "dist",
  android: {
    allowMixedContent: true,
  },
};

export default config;
