import { describe, expect, it } from 'vitest';
import {
  createDefaultConfig,
  defaultUnlockRequired,
  normalizeConfig,
  normalizeItem,
  withSensor,
  type ActionId,
  type LockItem,
  type LockItemKind,
} from './types';

describe('lockscreen layout normalization', () => {
  it('defaults app items to unlockRequired=true and others to false', () => {
    expect(defaultUnlockRequired('app')).toBe(true);
    expect(defaultUnlockRequired('camera')).toBe(false);
    expect(defaultUnlockRequired('action')).toBe(false);
    expect(defaultUnlockRequired('app_widget')).toBe(false);
    expect(defaultUnlockRequired('clock')).toBe(false);
    expect(defaultUnlockRequired('dismiss')).toBe(false);
  });

  it('asks for unlock where the kind leaves no choice, whatever was saved', () => {
    const normalized = (kind: LockItemKind, unlockRequired: boolean, actionId?: ActionId) =>
      normalizeItem(
        { id: 'x', kind, label: 'x', col: 0, row: 0, colSpan: 1, rowSpan: 1, unlockRequired, actionId },
        4,
        8,
      ).unlockRequired;
    expect(normalized('app', false)).toBe(true);
    expect(normalized('fingerprint', false)).toBe(true);
    expect(normalized('app_widget', true)).toBe(false);
    expect(normalized('action', true, 'dismiss_overlay')).toBe(false);
    expect(normalized('action', true, 'flashlight')).toBe(true);
    expect(normalized('camera', false)).toBe(false);
  });

  it('clamps item coordinates and spans inside the grid', () => {
    const raw: LockItem = {
      id: 'x',
      kind: 'app',
      label: '  ',
      col: 10,
      row: 20,
      colSpan: 6,
      rowSpan: 2,
      unlockRequired: true,
      packageName: 'com.example.app',
    };
    const norm = normalizeItem(raw, 4, 8);
    expect(norm.colSpan).toBe(4);
    expect(norm.col).toBe(0);
    expect(norm.row).toBe(6);
    expect(norm.label).toBe('アプリ（要解除）');
  });

  it('keeps a registered sensor spot and drops a broken one', () => {
    const sensor = { x: 0.5, y: 0.8312, radius: 0.0907 };
    const saved = normalizeConfig(withSensor(createDefaultConfig(), sensor));
    expect(saved.udfpsCutout.sensor).toEqual(sensor);

    const broken = normalizeConfig(withSensor(createDefaultConfig(), { x: 1.4, y: 0.5, radius: 0.1 }));
    expect(broken.udfpsCutout.sensor).toBeUndefined();
  });

  it('defaults to 100% backdrop dim and auto-dismiss triggers', () => {
    const def = createDefaultConfig();
    expect(def.backgroundDim).toBe(100);
    expect(def.dismissOnAction).toBe(true);
    expect(def.dismissOnVolumeKey).toBe(true);
    expect(def.dismissOnPowerCycle).toBe(true);
    expect(def.lockscreen.items.some((x) => x.kind === 'dismiss')).toBe(true);

    const norm = normalizeConfig({
      enabled: true,
      backgroundDim: 140,
      udfpsCutout: { enabled: true, xPct: 50, yPct: 120, radiusDp: 10 },
      lockscreen: {
        columns: 4,
        rows: 8,
        items: def.lockscreen.items,
      },
    });
    expect(norm.enabled).toBe(true);
    expect(norm.backgroundDim).toBe(100);
    expect(norm.udfpsCutout.yPct).toBe(95);
    expect(norm.udfpsCutout.radiusDp).toBe(20);
    expect(norm.lockscreen.items.length).toBe(def.lockscreen.items.length);
  });
});
