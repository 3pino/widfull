export type SurfaceId = 'lockscreen' | 'shade' | 'launcher';

export type LockItemKind =
  | 'clock'
  | 'notifications'
  | 'camera'
  | 'action'
  | 'app'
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
  /** The user's choice only where `fixedUnlock` is null; `normalizeItem` sets it for the others. */
  unlockRequired: boolean;
  /** Package name for `app` items. */
  packageName?: string;
  /** Optional activity class name for `app` items. */
  activityName?: string;
  actionId?: ActionId;
  /** Custom shell command executed through Shizuku when `actionId === 'shizuku_cmd'`. */
  shellCommand?: string;
  appWidgetId?: number;
  /** The widget's label, not the provider's component name. */
  widgetProvider?: string;
  clockFormat?: '24h' | '12h';
  maxNotifications?: number;
}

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

export interface WidfullConfig {
  version: number;
  enabled: boolean;
  overlayMode: OverlayMode;
  backgroundDim: number;
  showStatusBar: boolean;
  dismissOnAction: boolean;
  dismissOnVolumeKey: boolean;
  dismissOnPowerCycle: boolean;
  udfpsCutout: UdfpsCutout;
  lockscreen: SurfaceLayout;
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
  camera: 'カメラ（解除なし）',
  action: 'アクション / トグル',
  app: 'アプリ（要解除）',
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

export function defaultUnlockRequired(kind: LockItemKind): boolean {
  return kind === 'app';
}

/**
 * What a tap on the item does about the lock when there is nothing to choose, or null where the user chooses.
 * Apps and the fingerprint icon always unlock. A widget takes its own taps, and closing the overlay
 * is done before the lock is asked about. `ConfigStore.parse` has the same rule.
 */
export function fixedUnlock(kind: LockItemKind, actionId?: ActionId): boolean | null {
  if (kind === 'camera' || (kind === 'action' && actionId !== 'dismiss_overlay')) return null;
  return kind === 'app' || kind === 'fingerprint';
}

export function createDefaultConfig(): WidfullConfig {
  return {
    version: 1,
    enabled: false,
    overlayMode: 'accessibility',
    backgroundDim: 100,
    showStatusBar: true,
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
      items: [
        {
          id: 'clock-1',
          kind: 'clock',
          label: '時計',
          col: 0,
          row: 0,
          colSpan: 4,
          rowSpan: 2,
          unlockRequired: false,
          clockFormat: '24h',
        },
        {
          id: 'notifs-1',
          kind: 'notifications',
          label: '通知',
          col: 0,
          row: 2,
          colSpan: 4,
          rowSpan: 3,
          unlockRequired: false,
          maxNotifications: 4,
        },
        {
          id: 'dismiss-1',
          kind: 'dismiss',
          label: '閉じる',
          col: 1,
          row: 5,
          colSpan: 2,
          rowSpan: 1,
          unlockRequired: false,
        },
        {
          id: 'fingerprint-1',
          kind: 'fingerprint',
          label: '指紋',
          col: 1,
          row: 6,
          colSpan: 2,
          rowSpan: 1,
          unlockRequired: true,
        },
        {
          id: 'action-flashlight',
          kind: 'action',
          label: 'ライト',
          col: 0,
          row: 7,
          colSpan: 1,
          rowSpan: 1,
          unlockRequired: false,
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
          unlockRequired: false,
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

/** Clamps grid coordinates and spans so every item stays inside the surface bounds. */
export function normalizeItem(item: LockItem, columns: number, rows: number): LockItem {
  const cols = clampInt(columns, 2, 8);
  const totalRows = clampInt(rows, 4, 14);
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
    unlockRequired: fixedUnlock(item.kind, item.actionId) ?? item.unlockRequired,
    label: item.label.trim() || KIND_LABELS[item.kind],
  };
}

export function normalizeConfig(raw: Partial<WidfullConfig> | null | undefined): WidfullConfig {
  const base = createDefaultConfig();
  if (!raw) return base;
  const lockRaw = raw.lockscreen ?? base.lockscreen;
  const columns = clampInt(lockRaw.columns ?? base.lockscreen.columns, 2, 8);
  const rows = clampInt(lockRaw.rows ?? base.lockscreen.rows, 4, 14);
  const items = Array.isArray(lockRaw.items)
    ? lockRaw.items.map((it) => normalizeItem(it, columns, rows))
    : base.lockscreen.items;

  return {
    version: 1,
    enabled: Boolean(raw.enabled),
    overlayMode: raw.overlayMode === 'activity' ? 'activity' : 'accessibility',
    backgroundDim: clampInt(raw.backgroundDim ?? base.backgroundDim, 0, 100),
    showStatusBar: raw.showStatusBar ?? base.showStatusBar,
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
    lockscreen: { columns, rows, items },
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
