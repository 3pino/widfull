export type SurfaceId = 'lockscreen' | 'shade' | 'launcher';

export type LockItemKind =
  | 'clock'
  | 'notifications'
  | 'camera'
  | 'action'
  | 'app'
  | 'app_widget'
  | 'fingerprint';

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
  /** True for Pattern B (unlock via KeyguardManager before opening); false for Pattern A. */
  unlockRequired: boolean;
  /** Package name for `app` items. */
  packageName?: string;
  /** Optional activity class name for `app` items. */
  activityName?: string;
  /** Built-in action identifier for `action` items. */
  actionId?: ActionId;
  /** Custom shell command executed through Shizuku when `actionId === 'shizuku_cmd'`. */
  shellCommand?: string;
  /** Bound Android AppWidget ID for `app_widget` items. */
  appWidgetId?: number;
  /** Optional provider label for `app_widget` items. */
  widgetProvider?: string;
  /** Clock format option (`24h` | `12h`). */
  clockFormat?: '24h' | '12h';
  /** Maximum notification count for `notifications` items. */
  maxNotifications?: number;
  /** Transparent card background on the lockscreen. */
  transparent?: boolean;
}

export interface UdfpsCutout {
  enabled: boolean;
  xPct: number;
  yPct: number;
  radiusDp: number;
}

export interface SurfaceLayout {
  columns: number;
  rows: number;
  items: LockItem[];
}

export interface FullwidConfig {
  version: number;
  enabled: boolean;
  overlayMode: OverlayMode;
  backgroundDim: number;
  showStatusBar: boolean;
  udfpsCutout: UdfpsCutout;
  lockscreen: SurfaceLayout;
  /** Reserved for Phase 2 (notification shade & quick settings). */
  shade: SurfaceLayout;
  /** Reserved for Phase 3 (home launcher). */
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

export interface FullwidStatus {
  accessibilityEnabled: boolean;
  overlayPermission: boolean;
  notificationAccess: boolean;
  cameraPermission: boolean;
  batteryUnrestricted: boolean;
  shizukuState: ShizukuState;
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
  { id: 'wifi', label: 'Wi-Fi', description: 'Wi-Fi のオン/オフを切り替える（Shizuku 推奨）', needsShizuku: true },
  { id: 'bluetooth', label: 'Bluetooth', description: 'Bluetooth を切り替える（Shizuku 推奨）', needsShizuku: true },
  { id: 'screenshot', label: 'スクリーンショット', description: 'ユーザー補助経由でスクリーンショットを撮る' },
  { id: 'expand_shade', label: '通知パネルを開く', description: 'システム通知・クイック設定を開く' },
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
};

export function defaultUnlockRequired(kind: LockItemKind): boolean {
  return kind === 'app';
}

export function createDefaultConfig(): FullwidConfig {
  return {
    version: 1,
    enabled: false,
    overlayMode: 'accessibility',
    backgroundDim: 55,
    showStatusBar: true,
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
          transparent: true,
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
          id: 'fingerprint-1',
          kind: 'fingerprint',
          label: '指紋',
          col: 1,
          row: 6,
          colSpan: 2,
          rowSpan: 1,
          unlockRequired: false,
          transparent: true,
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
    label: item.label.trim() || KIND_LABELS[item.kind],
  };
}

export function normalizeConfig(raw: Partial<FullwidConfig> | null | undefined): FullwidConfig {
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
    backgroundDim: clampInt(raw.backgroundDim ?? base.backgroundDim, 0, 95),
    showStatusBar: raw.showStatusBar ?? base.showStatusBar,
    udfpsCutout: {
      enabled: raw.udfpsCutout?.enabled ?? base.udfpsCutout.enabled,
      xPct: clampInt(raw.udfpsCutout?.xPct ?? base.udfpsCutout.xPct, 5, 95),
      yPct: clampInt(raw.udfpsCutout?.yPct ?? base.udfpsCutout.yPct, 10, 95),
      radiusDp: clampInt(raw.udfpsCutout?.radiusDp ?? base.udfpsCutout.radiusDp, 20, 80),
    },
    lockscreen: { columns, rows, items },
    shade: raw.shade ?? base.shade,
    launcher: raw.launcher ?? base.launcher,
  };
}

export function createItemId(prefix: string): string {
  return `${prefix}-${Date.now().toString(36)}-${Math.random().toString(36).slice(2, 6)}`;
}
