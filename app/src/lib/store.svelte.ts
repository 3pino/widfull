import { native } from './native';
import { ui } from './ui.svelte';
import {
  createDefaultConfig,
  withSensor,
  type InstalledApp,
  type WidfullConfig,
  type WidfullStatus,
} from './types';

class Store {
  status = $state<WidfullStatus | null>(null);
  config = $state<WidfullConfig>(createDefaultConfig());
  apps = $state<InstalledApp[]>([]);
  loading = $state(false);
  saving = $state(false);
  loaded = $state(false);
  /** The copy of the settings in the shared storage could not be read the last time (said once) */
  private sharedUnreadable = false;
  /** The screen that registers the sensor is open */
  private picking = false;

  async loadAll() {
    this.loading = true;
    try {
      const [status, config] = await Promise.all([native.status(), this.readConfig()]);
      this.status = status;
      this.config = config;
      this.loaded = true;
    } finally {
      this.loading = false;
    }
    void this.prefillSensor().catch(() => {});
  }

  async refreshStatus() {
    this.status = await native.status();
  }

  /** Takes in what changed outside the screen (the copy in the shared storage). */
  async refreshConfig() {
    if (this.saving) return;
    const config = await this.readConfig();
    if (this.saving) return;
    this.config = config;
    this.loaded = true;
    void this.prefillSensor().catch(() => {});
  }

  /** Registers the sensor without asking, when it is not registered yet and can be told. */
  private async prefillSensor() {
    if (this.picking || this.config.udfpsCutout.sensor) return;
    const spot = await native.sensorSpot();
    if (!spot || this.picking) return;
    await this.saveConfig((config) => (config.udfpsCutout.sensor ? config : withSensor(config, spot)));
  }

  /** Registers the sensor by a tap on the screen. False when cancelled. */
  async pickSensor(): Promise<boolean> {
    this.picking = true;
    try {
      const spot = await native.pickSensorSpot(this.config.udfpsCutout.sensor);
      return spot !== null && (await this.saveConfig((config) => withSensor(config, spot)));
    } finally {
      this.picking = false;
    }
  }

  private async readConfig(): Promise<WidfullConfig> {
    const { config, sharedUnreadable } = await native.getConfig();
    if (sharedUnreadable && !this.sharedUnreadable) ui.toast('設定ファイルを読み込めません', 'error');
    this.sharedUnreadable = sharedUnreadable;
    return config;
  }

  async loadApps() {
    if (this.apps.length > 0) return this.apps;
    this.apps = await native.installedApps();
    return this.apps;
  }

  /** Applies `change` to the saved settings. False when the user cancels. */
  async saveConfig(change: (config: WidfullConfig) => WidfullConfig): Promise<boolean> {
    this.saving = true;
    try {
      // Read again before saving: the settings may have changed outside the screen (the copy in the shared
      // storage), and after a failed load the screen still shows the defaults.
      if (!(await this.reload())) return false;
      this.config = await native.setConfig(change(this.config));
      this.loaded = true;
      return true;
    } finally {
      this.saving = false;
    }
  }

  private async reload(): Promise<boolean> {
    try {
      this.config = await this.readConfig();
      this.loaded = true;
      return true;
    } catch (e) {
      if ((e as { code?: string }).code !== 'broken_settings') throw e;
      // What was loaded is on the screen: saved over the broken file, which is kept beside it
      if (this.loaded) return true;
      return ui.confirm({
        title: '設定が壊れています',
        body: '保存すると初期の配置になります。',
        okLabel: '保存',
        danger: true,
      });
    }
  }
}

export const store = new Store();
