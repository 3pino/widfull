<script lang="ts">
  import BatteryMedium from '@lucide/svelte/icons/battery-medium';
  import { createHaptics } from '@3pino/app-kit-web/core/haptics';
  import Button from '@3pino/ui-kit-web/Button.svelte';
  import { SWIPE_LOCK_PX } from '@3pino/ui-kit-web/gesture';
  import { LONG_PRESS_MS } from '@3pino/ui-kit-web/sortable';
  import {
    areaRect,
    canRemoveLine,
    cellSize,
    fitsScreen,
    isFree,
    movedArea,
    resizedArea,
    type Area,
    type Axis,
    type Corner,
    type LayoutChange,
    type Size,
  } from '../lib/grid';
  import { holdRepeat } from '../lib/holdRepeat';
  import type { LockItem, LockLayout, UdfpsCutout } from '../lib/types';
  import Stepper from './Stepper.svelte';

  let {
    layout,
    screen,
    cutout,
    onchange,
    onedit,
    onadd,
  }: {
    layout: LockLayout;
    /** The phone's screen in dp, which the preview is a small picture of. */
    screen: Size;
    cutout: UdfpsCutout;
    onchange: (change: LayoutChange) => void;
    onedit: (item: LockItem) => void;
    onadd: (col: number, row: number) => void;
  } = $props();

  type LengthKey = 'gap' | 'cornerRadius' | 'paddingSide' | 'paddingTop' | 'paddingBottom';
  const LENGTHS: { key: LengthKey; label: string; step: number }[] = [
    { key: 'gap', label: '間隔', step: 2 },
    { key: 'cornerRadius', label: '角の丸み', step: 2 },
    { key: 'paddingSide', label: '左右の余白', step: 4 },
    { key: 'paddingTop', label: '上の余白', step: 4 },
    { key: 'paddingBottom', label: '下の余白', step: 4 },
  ];
  const CORNERS: Corner[] = ['tl', 'tr', 'bl', 'br'];
  /** The column of buttons beside the preview, with the space before it (px) */
  const SIDE_PX = 56;
  const MAX_WIDTH_PX = 340;

  const haptics = createHaptics({ isEnabled: () => true });

  let stageWidth = $state(0);
  const width = $derived(Math.max(0, Math.min(MAX_WIDTH_PX, stageWidth - SIDE_PX)));
  /** Pixels of the preview per dp of the screen */
  const scale = $derived(width / screen.width);
  const cells = $derived(
    Array.from({ length: layout.columns * layout.rows }, (_, i) => ({
      col: i % layout.columns,
      row: Math.floor(i / layout.columns),
    })),
  );

  /** The item with the four corners */
  let selected = $state<string | null>(null);
  let drag = $state<{ id: string; move: boolean; to: Area; free: boolean; dx: number; dy: number } | null>(null);
  const framed = $derived(layout.items.find((item) => item.id === selected));

  type Gesture = {
    pointerId: number;
    x: number;
    y: number;
    id: string;
    from: Area;
    corner?: Corner;
    /** Set once the finger drags the item or a corner, rather than tapping or scrolling */
    active: boolean;
    moved: boolean;
    timer?: ReturnType<typeof setTimeout>;
  };
  let gesture: Gesture | null = null;
  /** The click which follows a long press, a drag or a tap that took the corners away does nothing */
  let swallowClick = false;
  let frame = $state<HTMLElement>();

  function box(area: Area): string {
    const r = areaRect(layout, screen, area);
    return `left:${r.x * scale}px;top:${r.y * scale}px;width:${r.width * scale}px;height:${r.height * scale}px`;
  }

  function cornerAt(area: Area, corner: Corner): string {
    const r = areaRect(layout, screen, area);
    const x = corner.endsWith('l') ? r.x : r.x + r.width;
    const y = corner.startsWith('t') ? r.y : r.y + r.height;
    return `left:${x * scale}px;top:${y * scale}px`;
  }

  function end() {
    clearTimeout(gesture?.timer);
    gesture = null;
    drag = null;
  }

  function down(e: PointerEvent) {
    if (e.button !== 0 || !e.isPrimary) return;
    end();
    swallowClick = false;
    const target = e.target as Element;
    const corner = target.closest<HTMLElement>('[data-corner]')?.dataset.corner as Corner | undefined;
    const id = corner ? selected : (target.closest<HTMLElement>('[data-item]')?.dataset.item ?? null);
    if (selected !== null && id !== selected) {
      selected = null;
      swallowClick = true;
    }
    const item = layout.items.find((x) => x.id === id);
    if (!item) return;
    const from = { col: item.col, row: item.row, colSpan: item.colSpan, rowSpan: item.rowSpan };
    const next: Gesture = { pointerId: e.pointerId, x: e.clientX, y: e.clientY, id: item.id, from, corner, active: false, moved: false };
    gesture = next;
    if (corner) {
      e.preventDefault();
      next.active = true;
      swallowClick = true;
    } else if (item.id !== selected) {
      next.timer = setTimeout(() => {
        selected = next.id;
        next.active = true;
        swallowClick = true;
        haptics.vibrate(15);
      }, LONG_PRESS_MS);
    }
  }

  function move(e: PointerEvent) {
    if (!gesture || e.pointerId !== gesture.pointerId) return;
    const dx = e.clientX - gesture.x;
    const dy = e.clientY - gesture.y;
    const far = Math.max(Math.abs(dx), Math.abs(dy)) >= SWIPE_LOCK_PX;
    if (!gesture.active) {
      if (!far) return;
      // Before the long press is over, only the item with the corners is dragged: elsewhere the page scrolls
      if (gesture.id !== selected) return end();
      clearTimeout(gesture.timer);
      gesture.active = true;
      swallowClick = true;
    }
    if (!gesture.moved && !far) return;
    gesture.moved = true;
    const cell = cellSize(layout, screen);
    const columns = Math.round(dx / ((cell.width + layout.gap) * scale));
    const rows = Math.round(dy / ((cell.height + layout.gap) * scale));
    const to = gesture.corner
      ? resizedArea(layout, gesture.from, gesture.corner, columns, rows)
      : movedArea(layout, gesture.from, columns, rows);
    drag = { id: gesture.id, move: !gesture.corner, to, free: isFree(layout.items, to, gesture.id), dx, dy };
  }

  function up(e: PointerEvent) {
    if (!gesture || e.pointerId !== gesture.pointerId) return;
    const { from } = gesture;
    const done = drag;
    end();
    if (!done?.free) return;
    const { col, row, colSpan, rowSpan } = done.to;
    if (col !== from.col || row !== from.row || colSpan !== from.colSpan || rowSpan !== from.rowSpan) {
      onchange({ areas: { [done.id]: done.to } });
    }
  }

  function cancel(e: PointerEvent) {
    if (gesture && e.pointerId === gesture.pointerId) end();
  }

  // The page must not scroll under a drag. The long press starts one during a touch which could still scroll, and
  // Svelte's ontouchmove is passive, so the listener is added here
  function noScrollWhileDragging(node: HTMLElement) {
    const stop = (e: TouchEvent) => {
      if (gesture && (gesture.active || gesture.id === selected)) e.preventDefault();
    };
    node.addEventListener('touchmove', stop, { passive: false });
    return () => node.removeEventListener('touchmove', stop);
  }

  function tapItem(item: LockItem) {
    if (swallowClick) return;
    selected = null;
    onedit(item);
  }

  function setLength(key: LengthKey, value: number): boolean {
    if (!Number.isFinite(value)) return false;
    const next = Math.max(0, Math.round(value));
    if (next === layout[key]) return false;
    // Only a larger value is refused: one from a phone with a larger screen can still be brought down
    if (next > layout[key] && !fitsScreen({ ...layout, [key]: next }, screen)) return false;
    onchange({ grid: { [key]: next } });
    return true;
  }

  function canStep(axis: Axis, step: number): boolean {
    return step < 0 ? canRemoveLine(layout, axis) : fitsScreen({ ...layout, [axis]: layout[axis] + step }, screen);
  }

  function stepLines(axis: Axis, step: number): boolean {
    if (!canStep(axis, step)) return false;
    selected = null;
    onchange({ grid: { [axis]: layout[axis] + step } });
    return true;
  }
</script>

<svelte:window
  onpointerdown={(e) => {
    if (frame && !frame.contains(e.target as Node)) selected = null;
  }}
  onpointermove={move}
  onpointerup={up}
  onpointercancel={cancel}
/>

{#snippet lineButton(axis: Axis, step: number, text: string, label: string)}
  <Button {label} disabled={!canStep(axis, step)} {@attach holdRepeat(() => stepLines(axis, step))}>{text}</Button>
{/snippet}

<div class="stepper-grid">
  {#each LENGTHS as length (length.key)}
    <Stepper label={length.label} value={layout[length.key]} step={length.step} onset={(v) => setLength(length.key, v)} />
  {/each}
</div>

<div class="grid-stage" bind:clientWidth={stageWidth}>
  <!-- The tiles and cells inside are buttons; this takes the drags over them -->
  <!-- svelte-ignore a11y_no_static_element_interactions -->
  <div
    class="lock-frame"
    style:width="{width}px"
    style:height="{screen.height * scale}px"
    bind:this={frame}
    onpointerdown={down}
    onkeydown={() => (swallowClick = false)}
    oncontextmenu={(e) => e.preventDefault()}
    {@attach noScrollWhileDragging}
  >
    <div class="lock-preview" style:font-size="{14 * scale}px">
      <div class="lock-status" style:height="{40 * scale}px" style:padding-inline="{20 * scale}px">
        <span>12:34</span>
        <BatteryMedium size={18 * scale} />
      </div>
      <div class="lock-home" style:bottom="{8 * scale}px" style:width="{120 * scale}px"></div>

      {#each cells as cell (`${cell.col}-${cell.row}`)}
        <button
          type="button"
          class="lock-cell-guide"
          style={box({ ...cell, colSpan: 1, rowSpan: 1 })}
          style:border-radius="{Math.min(layout.cornerRadius, 10) * scale}px"
          aria-label="セル {cell.col},{cell.row} に追加"
          onclick={() => !swallowClick && onadd(cell.col, cell.row)}
        ></button>
      {/each}

      {#if drag?.move}
        <div class="lock-drop" class:lock-drop-taken={!drag.free} style={box(drag.to)} style:border-radius="{layout.cornerRadius * scale}px"></div>
      {/if}

      {#each layout.items as item (item.id)}
        {@const dragged = drag?.id === item.id ? drag : null}
        <button
          type="button"
          class="lock-tile"
          class:lock-tile-plain={item.kind === 'clock' || item.kind === 'fingerprint'}
          class:lock-tile-selected={selected === item.id}
          class:lock-tile-moving={dragged?.move}
          class:lock-tile-taken={dragged && !dragged.free}
          data-item={item.id}
          style={box(dragged && !dragged.move ? dragged.to : item)}
          style:border-radius="{layout.cornerRadius * scale}px"
          style:transform={dragged?.move ? `translate(${dragged.dx}px, ${dragged.dy}px)` : undefined}
          onclick={() => tapItem(item)}
        >
          {#if item.kind === 'clock'}
            <span class="lock-tile-clock">12:34</span>
            <span class="lock-tile-date">12月11日 (金)</span>
          {:else if item.kind === 'notifications'}
            <strong>{item.label}</strong>
            <span class="lock-tile-sub">通知リスト（最大 {item.maxNotifications ?? 4} 件）</span>
          {:else if item.kind === 'dismiss'}
            <strong>{item.label}</strong>
            <span class="lock-tile-sub">通常表示</span>
          {:else}
            <strong>{item.label}</strong>
            {#if item.kind === 'app_widget' && !item.appWidgetId}
              <span class="lock-tile-sub">未選択</span>
            {/if}
          {/if}
        </button>
      {/each}

      {#if cutout.enabled}
        {@const { sensor, xPct, yPct, radiusDp } = cutout}
        <div
          class="udfps-ring"
          style:left="{sensor ? sensor.x * 100 : xPct}%"
          style:top="{sensor ? sensor.y * 100 : yPct}%"
          style:width={sensor ? `${sensor.radius * 200}%` : `${radiusDp * 2 * scale}px`}
        ></div>
      {/if}
    </div>

    {#if framed && !drag?.move}
      {#each CORNERS as corner (corner)}
        <span class="lock-corner lock-corner-{corner}" data-corner={corner} style={cornerAt(drag?.id === framed.id ? drag.to : framed, corner)}></span>
      {/each}
    {/if}
  </div>

  <div class="grid-lines grid-lines-side">
    {@render lineButton('columns', 1, '列＋', '列を増やす')}
    <span class="small muted">{layout.columns}</span>
    {@render lineButton('columns', -1, '列−', '列を減らす')}
  </div>
</div>

<div class="grid-lines grid-lines-bottom">
  {@render lineButton('rows', -1, '行−', '行を減らす')}
  <span class="small muted">{layout.rows}</span>
  {@render lineButton('rows', 1, '行＋', '行を増やす')}
</div>
