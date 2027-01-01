import type { LockItem, LockLayout, SurfaceLayout } from './types';

/** The cells an item takes. */
export type Area = Pick<LockItem, 'col' | 'row' | 'colSpan' | 'rowSpan'>;
export type Corner = 'tl' | 'tr' | 'bl' | 'br';
export type Axis = 'columns' | 'rows';
export type Size = { width: number; height: number };
export type Rect = Size & { x: number; y: number };

/** An edit of the layout: new values of its own fields, and new places of items by id. */
export type LayoutChange = {
  grid?: Partial<Omit<LockLayout, 'items'>>;
  areas?: Record<string, Area>;
};

/** One cell on a screen of this size (dp). */
export function cellSize(layout: LockLayout, screen: Size): Size {
  return {
    width: (screen.width - 2 * layout.paddingSide - (layout.columns - 1) * layout.gap) / layout.columns,
    height: (screen.height - layout.paddingTop - layout.paddingBottom - (layout.rows - 1) * layout.gap) / layout.rows,
  };
}

export function areaRect(layout: LockLayout, screen: Size, area: Area): Rect {
  const cell = cellSize(layout, screen);
  return {
    x: layout.paddingSide + area.col * (cell.width + layout.gap),
    y: layout.paddingTop + area.row * (cell.height + layout.gap),
    width: area.colSpan * cell.width + (area.colSpan - 1) * layout.gap,
    height: area.rowSpan * cell.height + (area.rowSpan - 1) * layout.gap,
  };
}

/** Whether every cell still has a size on the screen. */
export function fitsScreen(layout: LockLayout, screen: Size): boolean {
  const cell = cellSize(layout, screen);
  return cell.width >= 1 && cell.height >= 1;
}

export function overlaps(a: Area, b: Area): boolean {
  return a.col < b.col + b.colSpan && b.col < a.col + a.colSpan && a.row < b.row + b.rowSpan && b.row < a.row + a.rowSpan;
}

/** Whether no item but `ignoreId` is in the area. */
export function isFree(items: LockItem[], area: Area, ignoreId?: string): boolean {
  return !items.some((item) => item.id !== ignoreId && overlaps(item, area));
}

export function firstFreeCell(layout: SurfaceLayout): { col: number; row: number } | null {
  for (let row = 0; row < layout.rows; row++) {
    for (let col = 0; col < layout.columns; col++) {
      if (isFree(layout.items, { col, row, colSpan: 1, rowSpan: 1 })) return { col, row };
    }
  }
  return null;
}

/** Whether the last column or row can be taken away: another one is left, and no item reaches into it. */
export function canRemoveLine(layout: SurfaceLayout, axis: Axis): boolean {
  const left = layout[axis] - 1;
  const end = (item: LockItem) => (axis === 'columns' ? item.col + item.colSpan : item.row + item.rowSpan);
  return left >= 1 && layout.items.every((item) => end(item) <= left);
}

const clamp = (n: number, min: number, max: number) => Math.max(min, Math.min(max, n));

/** The area moved by a number of cells, kept inside the grid. */
export function movedArea(layout: SurfaceLayout, from: Area, columns: number, rows: number): Area {
  return {
    col: clamp(from.col + columns, 0, layout.columns - from.colSpan),
    row: clamp(from.row + rows, 0, layout.rows - from.rowSpan),
    colSpan: from.colSpan,
    rowSpan: from.rowSpan,
  };
}

/** The area with one corner dragged by a number of cells. The opposite corner stays. */
export function resizedArea(layout: SurfaceLayout, from: Area, corner: Corner, columns: number, rows: number): Area {
  const area: Area = { col: from.col, row: from.row, colSpan: from.colSpan, rowSpan: from.rowSpan };
  if (corner.endsWith('l')) {
    const end = from.col + from.colSpan;
    area.col = clamp(from.col + columns, 0, end - 1);
    area.colSpan = end - area.col;
  } else {
    area.colSpan = clamp(from.colSpan + columns, 1, layout.columns - from.col);
  }
  if (corner.startsWith('t')) {
    const end = from.row + from.rowSpan;
    area.row = clamp(from.row + rows, 0, end - 1);
    area.rowSpan = end - area.row;
  } else {
    area.rowSpan = clamp(from.rowSpan + rows, 1, layout.rows - from.row);
  }
  return area;
}

export function applyChange(layout: LockLayout, change: LayoutChange): LockLayout {
  const areas = change.areas ?? {};
  return {
    ...layout,
    ...change.grid,
    items: layout.items.map((item) => (areas[item.id] ? { ...item, ...areas[item.id] } : item)),
  };
}

export function mergeChange(first: LayoutChange | null, next: LayoutChange): LayoutChange {
  return { grid: { ...first?.grid, ...next.grid }, areas: { ...first?.areas, ...next.areas } };
}
