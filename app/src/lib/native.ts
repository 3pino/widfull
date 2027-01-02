import { invoke } from '@tauri-apps/api/core';
import { isAndroid as detectAndroid } from '@3pino/app-kit-web/core/platform';
import {
  createDefaultConfig,
  normalizeConfig,
  type ActionId,
  type AppShortcut,
  type InstalledApp,
  type SensorSpot,
  type WidfullConfig,
  type WidfullStatus,
} from './types';

export const isAndroid = detectAndroid();

const LOCAL_CONFIG_KEY = 'widfull:preview-config';

const DESKTOP_MOCK_APPS: InstalledApp[] = [
  { label: 'カメラ', packageName: 'com.google.android.GoogleCamera', activityName: '' },
  { label: 'メモ', packageName: 'com.google.android.keep', activityName: '' },
  { label: '設定', packageName: 'com.android.settings', activityName: '' },
];

const DESKTOP_MOCK_SHORTCUTS: AppShortcut[] = [
  { packageName: 'com.android.chrome', id: 'new-tab', label: '新しいタブ', appLabel: 'Chrome' },
  { packageName: 'com.google.android.deskclock', id: 'timer', label: 'タイマーを作成', appLabel: '時計' },
];

function readDesktopConfig(): WidfullConfig {
  try {
    const raw = localStorage.getItem(LOCAL_CONFIG_KEY);
    if (!raw) return createDefaultConfig();
    return normalizeConfig(JSON.parse(raw) as Partial<WidfullConfig>);
  } catch {
    return createDefaultConfig();
  }
}

function writeDesktopConfig(cfg: WidfullConfig) {
  try {
    localStorage.setItem(LOCAL_CONFIG_KEY, JSON.stringify(cfg));
  } catch {
    // Ignore storage quota errors in preview mode.
  }
}

export interface BoundWidgetResult {
  cancelled: boolean;
  appWidgetId?: number;
  provider?: string;
}

export interface ShizukuExecResult {
  ok: boolean;
  exitCode: number;
  output: string;
}

export const native = {
  async status(): Promise<WidfullStatus> {
    if (!isAndroid) {
      return {
        accessibilityEnabled: false,
        shizukuState: 'unsupported',
        shizukuInstalled: false,
        pinohubInstalled: false,
        lockscreenActive: false,
        sdkInt: 36,
        deviceModel: 'Desktop Preview',
        androidRelease: '16',
      };
    }
    return invoke<WidfullStatus>('plugin:widfull|status');
  },

  async getConfig(): Promise<{ config: WidfullConfig; sharedUnreadable: boolean }> {
    if (!isAndroid) return { config: readDesktopConfig(), sharedUnreadable: false };
    const res = await invoke<{ json: string; sharedUnreadable?: boolean }>('plugin:widfull|get_config');
    return { config: normalizeConfig(JSON.parse(res.json) as Partial<WidfullConfig>), sharedUnreadable: res.sharedUnreadable ?? false };
  },

  async setConfig(config: WidfullConfig): Promise<WidfullConfig> {
    const normalized = normalizeConfig(config);
    if (!isAndroid) {
      writeDesktopConfig(normalized);
      return normalized;
    }
    const res = await invoke<{ json: string }>('plugin:widfull|set_config', { json: JSON.stringify(normalized) });
    return normalizeConfig(JSON.parse(res.json) as Partial<WidfullConfig>);
  },

  async sensorSpot(): Promise<SensorSpot | null> {
    if (!isAndroid) return null;
    const res = await invoke<{ spot?: SensorSpot }>('plugin:widfull|sensor_spot');
    return res.spot ?? null;
  },

  /** Null when cancelled. */
  async pickSensorSpot(current?: SensorSpot): Promise<SensorSpot | null> {
    if (!isAndroid) return null;
    const res = await invoke<{ spot?: SensorSpot }>('plugin:widfull|pick_sensor_spot', { ...current });
    return res.spot ?? null;
  },

  async installedApps(): Promise<InstalledApp[]> {
    if (!isAndroid) return DESKTOP_MOCK_APPS;
    const res = await invoke<{ apps: InstalledApp[] }>('plugin:widfull|installed_apps');
    return res.apps;
  },

  /** The shortcuts of all apps. Rejects with Shizuku's state as `code` when it cannot be used. */
  async shortcuts(): Promise<AppShortcut[]> {
    if (!isAndroid) return DESKTOP_MOCK_SHORTCUTS;
    const res = await invoke<{ shortcuts: AppShortcut[] }>('plugin:widfull|shortcuts');
    return res.shortcuts;
  },

  async bindAppWidget(): Promise<BoundWidgetResult> {
    if (!isAndroid) {
      return {
        cancelled: false,
        appWidgetId: Math.floor(Math.random() * 9000) + 1000,
        provider: 'Preview Widget',
      };
    }
    return invoke<BoundWidgetResult>('plugin:widfull|bind_app_widget');
  },

  async removeAppWidget(appWidgetId: number): Promise<void> {
    if (!isAndroid) return;
    await invoke('plugin:widfull|remove_app_widget', { appWidgetId });
  },

  async testLockscreenPreview(): Promise<void> {
    if (!isAndroid) return;
    await invoke('plugin:widfull|test_lockscreen_preview');
  },

  async runAction(actionId: ActionId, shellCommand = ''): Promise<ShizukuExecResult> {
    if (!isAndroid) {
      return { ok: true, exitCode: 0, output: `preview:${actionId}` };
    }
    return invoke<ShizukuExecResult>('plugin:widfull|run_action', { actionId, shellCommand });
  },
};
