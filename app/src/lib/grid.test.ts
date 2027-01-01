import { describe, expect, it } from 'vitest';
import {
  applyChange,
  areaRect,
  canRemoveLine,
  firstFreeCell,
  fitsScreen,
  isFree,
  mergeChange,
  movedArea,
  resizedArea,
} from './grid';
import { createDefaultConfig, normalizeConfig, type LockItem } from './types';

const screen = { width: 412, height: 915 };
const defaults = () => createDefaultConfig().lockscreen;
const item = (id: string, col: number, row: number, colSpan = 1, rowSpan = 1): LockItem => ({
  id,
  kind: 'app',
  label: id,
  col,
  row,
  colSpan,
  rowSpan,
});

describe('grid geometry', () => {
  it('places the default layout 20dp in from the sides, 52dp from the top and 40dp from the bottom', () => {
    const layout = defaults();
    const all = areaRect(layout, screen, { col: 0, row: 0, colSpan: 4, rowSpan: 8 });
    expect(all).toEqual({ x: 20, y: 52, width: 372, height: 823 });
  });

  it('leaves nothing between the cells and around the grid when all lengths are 0', () => {
    const layout = { ...defaults(), gap: 0, paddingSide: 0, paddingTop: 0, paddingBottom: 0 };
    const first = areaRect(layout, screen, { col: 0, row: 0, colSpan: 1, rowSpan: 1 });
    const next = areaRect(layout, screen, { col: 1, row: 1, colSpan: 1, rowSpan: 1 });
    expect(first.x).toBe(0);
    expect(next.x).toBe(first.width);
    expect(next.y).toBe(first.height);
  });

  it('stops only where a cell would have no size', () => {
    expect(fitsScreen({ ...defaults(), columns: 40 }, screen)).toBe(true);
    expect(fitsScreen({ ...defaults(), columns: 60 }, screen)).toBe(false);
    expect(fitsScreen({ ...defaults(), columns: 60, gap: 0 }, screen)).toBe(true);
  });
});

describe('editing the grid', () => {
  it('takes away a column or row only when no item reaches into it', () => {
    const layout = { ...defaults(), items: [item('a', 0, 0, 2, 2), item('b', 2, 6)] };
    expect(canRemoveLine(layout, 'columns')).toBe(true);
    expect(canRemoveLine(layout, 'rows')).toBe(true);
    expect(canRemoveLine({ ...layout, columns: 3 }, 'columns')).toBe(false);
    expect(canRemoveLine({ ...layout, rows: 7 }, 'rows')).toBe(false);
    expect(canRemoveLine({ ...layout, columns: 1, items: [] }, 'columns')).toBe(false);
  });

  it('finds the free places', () => {
    const items = [item('a', 0, 0, 4, 2), item('b', 0, 2)];
    expect(isFree(items, { col: 1, row: 2, colSpan: 3, rowSpan: 1 })).toBe(true);
    expect(isFree(items, { col: 0, row: 1, colSpan: 1, rowSpan: 1 })).toBe(false);
    expect(isFree(items, { col: 0, row: 2, colSpan: 2, rowSpan: 1 }, 'b')).toBe(true);
    expect(firstFreeCell({ ...defaults(), items })).toEqual({ col: 1, row: 2 });
    expect(firstFreeCell({ columns: 4, rows: 2, items: [items[0]] })).toBeNull();
  });

  it('keeps a moved item inside the grid', () => {
    const from = item('a', 1, 1, 2, 2);
    expect(movedArea(defaults(), from, 9, -9)).toEqual({ col: 2, row: 0, colSpan: 2, rowSpan: 2 });
  });

  it('drags a corner while the opposite one stays, down to one cell', () => {
    const from = { col: 1, row: 1, colSpan: 2, rowSpan: 2 };
    expect(resizedArea(defaults(), from, 'tl', -9, -9)).toEqual({ col: 0, row: 0, colSpan: 3, rowSpan: 3 });
    expect(resizedArea(defaults(), from, 'tl', 9, 9)).toEqual({ col: 2, row: 2, colSpan: 1, rowSpan: 1 });
    expect(resizedArea(defaults(), from, 'br', 9, 9)).toEqual({ col: 1, row: 1, colSpan: 3, rowSpan: 7 });
    expect(resizedArea(defaults(), from, 'br', -9, -9)).toEqual({ col: 1, row: 1, colSpan: 1, rowSpan: 1 });
    expect(resizedArea(defaults(), from, 'tr', 1, -1)).toEqual({ col: 1, row: 0, colSpan: 3, rowSpan: 3 });
    expect(resizedArea(defaults(), from, 'bl', -1, 1)).toEqual({ col: 0, row: 1, colSpan: 3, rowSpan: 3 });
  });

  it('applies changes which have not been saved yet in order', () => {
    const layout = { ...defaults(), items: [item('a', 0, 0), item('b', 1, 0)] };
    const first = mergeChange(null, { grid: { gap: 2, columns: 5 } });
    const both = mergeChange(first, { grid: { gap: 0 }, areas: { a: { col: 4, row: 0, colSpan: 1, rowSpan: 1 } } });
    const changed = applyChange(layout, both);
    expect([changed.gap, changed.columns]).toEqual([0, 5]);
    expect(changed.items.map((i) => i.col)).toEqual([4, 1]);
    expect(changed.items[0].label).toBe('a');
  });
});

describe('saved layouts', () => {
  it('reads a layout without the lengths as the ones it was drawn with, and has no upper limits', () => {
    const old = normalizeConfig({ lockscreen: { columns: 4, rows: 8, items: [] } });
    expect(old.lockscreen).toMatchObject({ gap: 8, cornerRadius: 14, paddingSide: 20, paddingTop: 52, paddingBottom: 40 });

    const large = normalizeConfig({
      lockscreen: { ...defaults(), columns: 12, rows: 30, gap: 0, cornerRadius: 0, paddingTop: 300, items: [item('a', 11, 29)] },
    });
    expect(large.lockscreen).toMatchObject({ columns: 12, rows: 30, gap: 0, cornerRadius: 0, paddingTop: 300 });
    expect(large.lockscreen.items[0]).toMatchObject({ col: 11, row: 29 });
  });
});
