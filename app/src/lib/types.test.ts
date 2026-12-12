import { describe, expect, it } from 'vitest';
import {
  createDefaultConfig,
  defaultUnlockRequired,
  normalizeConfig,
  normalizeItem,
  type LockItem,
} from './types';

describe('lockscreen layout normalization', () => {
  it('defaults app items to unlockRequired=true and camera/action to false', () => {
    expect(defaultUnlockRequired('app')).toBe(true);
    expect(defaultUnlockRequired('camera')).toBe(false);
    expect(defaultUnlockRequired('action')).toBe(false);
    expect(defaultUnlockRequired('app_widget')).toBe(false);
    expect(defaultUnlockRequired('clock')).toBe(false);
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

  it('normalizes partial configs cleanly and preserves valid lockscreen items', () => {
    const def = createDefaultConfig();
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
    expect(norm.backgroundDim).toBe(95);
    expect(norm.udfpsCutout.yPct).toBe(95);
    expect(norm.udfpsCutout.radiusDp).toBe(20);
    expect(norm.lockscreen.items.length).toBe(def.lockscreen.items.length);
  });
});
