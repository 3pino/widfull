export type SurfaceId = 'lockscreen' | 'shade' | 'launcher';

export type LockItemKind =
  | 'clock'
  | 'notifications'
  | 'music'
  | 'camera'
  | 'action'
  | 'app'
  | 'shortcut'
  | 'app_widget'
  | 'fingerprint'
  | 'dismiss';

export type ActionId =
  | 'flashlight'
  | 'wifi'
  | 'bluetooth'
  | 'dnd'
  | 'ringer'
  | 'volume_up'
  | 'volume_down'
  | 'media_prev'
  | 'media_play_pause'
  | 'media_next'
  | 'screenshot'
  | 'lock_now'
  | 'expand_shade'
  | 'dismiss_overlay'
  | 'shizuku_cmd';

export type OverlayMode = 'accessibility' | 'activity';

export interface LockItem {
  id: string;
  kind: LockItemKind;
  label: string;
  col: number;
  row: number;
  colSpan: number;
  rowSpan: number;
  /** Package name for `app` and `shortcut` items. */
  packageName?: string;
  /** Optional activity class name for `app` items. */
  activityName?: string;
  actionId?: ActionId;
  /** Custom shell command executed through Shizuku when `actionId === 'shizuku_cmd'`. */
  shellCommand?: string;
  appWidgetId?: number;
  /** The widget's label, not the provider's component name. */
  widgetProvider?: string;
  /** Which of the app's shortcuts, for `shortcut` items. */
  shortcutId?: string;
  /** Of `clock` items. Absent follows Android's setting. */
  hourCycle?: HourCycle;
  /** Where `music` items put the picture of what is playing. */
  artwork?: Artwork;
}

export type HourCycle = '12h' | '24h';

export type Artwork = 'small' | 'background' | 'none';

export const HOUR_CYCLES: { value: HourCycle | ''; label: string }[] = [
  { value: '', label: 'デバイスの設定' },
  { value: '12h', label: '12時間' },
  { value: '24h', label: '24時間' },
];

export const ARTWORKS: { value: Artwork; label: string }[] = [
  { value: 'small', label: '小さく' },
  { value: 'background', label: '背景' },
  { value: 'none', label: 'なし' },
];

/**
 * Where this device's fingerprint sensor under the screen is, as fractions of the whole panel in its natural
 * orientation (`radius`: of the width). Set by a tap on the screen or read from the device.
 */
export interface SensorSpot {
  x: number;
  y: number;
  radius: number;
}

export interface UdfpsCutout {
  enabled: boolean;
  /** `xPct`・`yPct`・`radiusDp` are what versions up to 0.0.5 saved, used until `sensor` is set */
  xPct: number;
  yPct: number;
  radiusDp: number;
  sensor?: SensorSpot;
}

export interface SurfaceLayout {
  columns: number;
  rows: number;
  items: LockItem[];
}

/** The lock screen's grid. The lengths are in dp: between items, their corners, and around the grid. */
export interface LockLayout extends SurfaceLayout {
  gap: number;
  cornerRadius: number;
  paddingSide: number;
  paddingTop: number;
  paddingBottom: number;
}

export interface WidfullConfig {
  version: number;
  enabled: boolean;
  overlayMode: OverlayMode;
  backgroundDim: number;
  dismissOnAction: boolean;
  dismissOnVolumeKey: boolean;
  dismissOnPowerCycle: boolean;
  udfpsCutout: UdfpsCutout;
  lockscreen: LockLayout;
  shade: SurfaceLayout;
  launcher: SurfaceLayout;
}

export type ShizukuState =
  | 'not_installed'
  | 'not_running'
  | 'too_old'
  | 'no_permission'
  | 'denied'
  | 'ready'
  | 'unsupported';

export interface WidfullStatus {
  accessibilityEnabled: boolean;
  shizukuState: ShizukuState;
  shizukuInstalled?: boolean;
  pinohubInstalled: boolean;
  lockscreenActive: boolean;
  sdkInt: number;
  deviceModel: string;
  androidRelease: string;
}

export interface InstalledApp {
  label: string;
  packageName: string;
  activityName: string;
  /** The launcher icon, as a base64 PNG. */
  icon?: string;
}

export interface AppShortcut {
  packageName: string;
  id: string;
  label: string;
  appLabel: string;
  /** As a base64 PNG. */
  icon?: string;
}

export interface ActionOption {
  id: ActionId;
  label: string;
  description: string;
  needsShizuku?: boolean;
}

export const ACTION_CATALOG: ActionOption[] = [
  { id: 'flashlight', label: 'ライト', description: 'フラッシュライトを切り替える' },
  { id: 'ringer', label: '着信モード', description: '通常 / バイブ / サイレントを切り替える' },
  { id: 'dnd', label: '通知オフ (DND)', description: 'サイレントモードを切り替える' },
  { id: 'volume_up', label: '音量 +', description: 'メディア音量を上げる' },
  { id: 'volume_down', label: '音量 -', description: 'メディア音量を下げる' },
  { id: 'media_prev', label: '前の曲', description: '前の曲に戻る' },
  { id: 'media_play_pause', label: '再生・一時停止', description: '再生と一時停止を切り替える' },
  { id: 'media_next', label: '次の曲', description: '次の曲に進む' },
  { id: 'wifi', label: 'Wi-Fi', description: 'Wi-Fi のオン/オフを切り替える', needsShizuku: true },
  { id: 'bluetooth', label: 'Bluetooth', description: 'Bluetooth を切り替える', needsShizuku: true },
  { id: 'screenshot', label: 'スクリーンショット', description: 'ユーザー補助経由でスクリーンショットを撮る' },
  { id: 'expand_shade', label: '通知パネルを開く', description: 'システム通知・クイック設定を開く' },
  { id: 'dismiss_overlay', label: 'オーバーレイを閉じる', description: '通常のロック画面へ戻る' },
  { id: 'lock_now', label: '画面をオフ', description: '画面を消灯してロックする' },
  { id: 'shizuku_cmd', label: 'Shizuku コマンド', description: '任意の shell コマンドを実行する', needsShizuku: true },
];

export const KIND_LABELS: Record<LockItemKind, string> = {
  clock: '時計・日付',
  notifications: '通知リスト',
  music: '音楽',
  camera: 'カメラ',
  action: 'アクション / トグル',
  app: 'アプリ',
  shortcut: 'ショートカット',
  app_widget: 'Android ウィジェット',
  fingerprint: '指紋アイコン',
  dismiss: 'オーバーレイを閉じる',
};

export const SHIZUKU_TEXT: Record<ShizukuState, string> = {
  not_installed: 'Shizuku がインストールされていません',
  not_running: 'Shizuku が停止しています',
  too_old: 'Shizuku のバージョンが古すぎます',
  no_permission: '権限が許可されていません',
  denied: 'Shizuku で拒否されています',
  ready: '接続済み',
  unsupported: 'Android 実機でのみ利用できます',
};

export const SHIZUKU_SOURCES: { name: string; url: string; note: string }[] = [
  { name: 'Shizuku', url: 'https://github.com/RikkaApps/Shizuku/releases', note: '本家' },
  { name: 'Shizuku-Next', url: 'https://github.com/rushiranpise/Shizuku-Next/releases', note: '' },
  { name: 'Shizuku+', url: 'https://github.com/thejaustin/ShizukuPlus/releases', note: 'Drop-In 版' },
  { name: 'Porter', url: 'https://github.com/d4rken-org/porter/releases', note: 'Compatibility もインストール' },
];

export function createDefaultConfig(): WidfullConfig {
  return {
    version: 1,
    enabled: false,
    overlayMode: 'accessibility',
    backgroundDim: 100,
    dismissOnAction: true,
    dismissOnVolumeKey: true,
    dismissOnPowerCycle: true,
    udfpsCutout: {
      enabled: true,
      xPct: 50,
      yPct: 80,
      radiusDp: 42,
    },
    lockscreen: {
      columns: 4,
      rows: 8,
      gap: 8,
      cornerRadius: 14,
      paddingSide: 20,
      paddingTop: 52,
      paddingBottom: 40,
      items: [
        {
          id: 'clock-1',
          kind: 'clock',
          label: '時計',
          col: 0,
          row: 0,
          colSpan: 4,
          rowSpan: 2,
        },
        {
          id: 'notifs-1',
          kind: 'notifications',
          label: '通知',
          col: 0,
          row: 2,
          colSpan: 4,
          rowSpan: 3,
        },
        {
          id: 'dismiss-1',
          kind: 'dismiss',
          label: '閉じる',
          col: 1,
          row: 5,
          colSpan: 2,
          rowSpan: 1,
        },
        {
          id: 'fingerprint-1',
          kind: 'fingerprint',
          label: '指紋',
          col: 1,
          row: 6,
          colSpan: 2,
          rowSpan: 1,
        },
        {
          id: 'action-flashlight',
          kind: 'action',
          label: 'ライト',
          col: 0,
          row: 7,
          colSpan: 1,
          rowSpan: 1,
          actionId: 'flashlight',
        },
        {
          id: 'camera-1',
          kind: 'camera',
          label: 'カメラ',
          col: 3,
          row: 7,
          colSpan: 1,
          rowSpan: 1,
        },
      ],
    },
    shade: {
      columns: 4,
      rows: 6,
      items: [],
    },
    launcher: {
      columns: 4,
      rows: 6,
      items: [],
    },
  };
}

function clampInt(n: number, min: number, max: number): number {
  if (!Number.isFinite(n)) return min;
  return Math.max(min, Math.min(max, Math.round(n)));
}

/** For values which have no upper limit. */
const atLeast = (n: number, min: number) => clampInt(n, min, Number.MAX_SAFE_INTEGER);

/** Clamps grid coordinates and spans so every item stays inside the surface bounds. */
export function normalizeItem(item: LockItem, columns: number, rows: number): LockItem {
  const cols = atLeast(columns, 1);
  const totalRows = atLeast(rows, 1);
  const colSpan = clampInt(item.colSpan, 1, cols);
  const rowSpan = clampInt(item.rowSpan, 1, totalRows);
  const col = clampInt(item.col, 0, cols - colSpan);
  const row = clampInt(item.row, 0, totalRows - rowSpan);
  return {
    ...item,
    col,
    row,
    colSpan,
    rowSpan,
    label: item.label.trim() || KIND_LABELS[item.kind],
  };
}

/** Settings as saved, which an earlier version may have written without the grid's lengths. */
export type SavedConfig = Partial<Omit<WidfullConfig, 'lockscreen'>> & { lockscreen?: Partial<LockLayout> };

export function normalizeConfig(raw: SavedConfig | null | undefined): WidfullConfig {
  const base = createDefaultConfig();
  if (!raw) return base;
  const lockRaw = raw.lockscreen ?? base.lockscreen;
  const columns = atLeast(lockRaw.columns ?? base.lockscreen.columns, 1);
  const rows = atLeast(lockRaw.rows ?? base.lockscreen.rows, 1);
  const items = Array.isArray(lockRaw.items)
    ? lockRaw.items.map((it) => normalizeItem(it, columns, rows))
    : base.lockscreen.items;

  return {
    version: 1,
    enabled: Boolean(raw.enabled),
    overlayMode: raw.overlayMode === 'activity' ? 'activity' : 'accessibility',
    backgroundDim: clampInt(raw.backgroundDim ?? base.backgroundDim, 0, 100),
    dismissOnAction: raw.dismissOnAction ?? base.dismissOnAction,
    dismissOnVolumeKey: raw.dismissOnVolumeKey ?? base.dismissOnVolumeKey,
    dismissOnPowerCycle: raw.dismissOnPowerCycle ?? base.dismissOnPowerCycle,
    udfpsCutout: {
      enabled: raw.udfpsCutout?.enabled ?? base.udfpsCutout.enabled,
      xPct: clampInt(raw.udfpsCutout?.xPct ?? base.udfpsCutout.xPct, 5, 95),
      yPct: clampInt(raw.udfpsCutout?.yPct ?? base.udfpsCutout.yPct, 10, 95),
      radiusDp: clampInt(raw.udfpsCutout?.radiusDp ?? base.udfpsCutout.radiusDp, 20, 80),
      ...(isSpot(raw.udfpsCutout?.sensor) ? { sensor: raw.udfpsCutout.sensor } : {}),
    },
    lockscreen: {
      columns,
      rows,
      gap: atLeast(lockRaw.gap ?? base.lockscreen.gap, 0),
      cornerRadius: atLeast(lockRaw.cornerRadius ?? base.lockscreen.cornerRadius, 0),
      paddingSide: atLeast(lockRaw.paddingSide ?? base.lockscreen.paddingSide, 0),
      paddingTop: atLeast(lockRaw.paddingTop ?? base.lockscreen.paddingTop, 0),
      paddingBottom: atLeast(lockRaw.paddingBottom ?? base.lockscreen.paddingBottom, 0),
      items,
    },
    shade: raw.shade ?? base.shade,
    launcher: raw.launcher ?? base.launcher,
  };
}

function isSpot(spot: SensorSpot | undefined): spot is SensorSpot {
  if (!spot) return false;
  const inside = (n: number) => Number.isFinite(n) && n >= 0 && n <= 1;
  return inside(spot.x) && inside(spot.y) && Number.isFinite(spot.radius) && spot.radius > 0 && spot.radius <= 0.5;
}

export function withSensor(config: WidfullConfig, sensor: SensorSpot): WidfullConfig {
  return { ...config, udfpsCutout: { ...config.udfpsCutout, sensor } };
}

export function createItemId(prefix: string): string {
  return `${prefix}-${Date.now().toString(36)}-${Math.random().toString(36).slice(2, 6)}`;
}
