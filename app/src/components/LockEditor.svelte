<script lang="ts">
  import Plus from '@lucide/svelte/icons/plus';
  import RotateCcw from '@lucide/svelte/icons/rotate-ccw';
  import Button from '@3pino/ui-kit-web/Button.svelte';
  import Section from '@3pino/ui-kit-web/Section.svelte';
  import SettingRow from '@3pino/ui-kit-web/SettingRow.svelte';
  import Slider from '@3pino/ui-kit-web/Slider.svelte';
  import Toggle from '@3pino/ui-kit-web/Toggle.svelte';
  import { applyChange, firstFreeCell, mergeChange, type Area, type LayoutChange } from '../lib/grid';
  import { native } from '../lib/native';
  import { store } from '../lib/store.svelte';
  import { createDefaultConfig, type LockItem, type WidfullConfig } from '../lib/types';
  import { errorText, ui } from '../lib/ui.svelte';
  import GridEditor from './GridEditor.svelte';
  import ItemModal from './ItemModal.svelte';
  import Page from '@3pino/ui-kit-web/Page.svelte';

  /** The item in the editing dialog (null: a new one), and the cells it takes */
  let editing = $state<{ item: LockItem | null; area: Area } | null>(null);

  /** What the screen shows already and is still being saved */
  let pending = $state.raw<LayoutChange | null>(null);
  let saving = false;

  const lock = $derived(pending ? applyChange(store.config.lockscreen, pending) : store.config.lockscreen);
  const free = $derived(firstFreeCell(lock));
  // The lock screen is drawn on the whole screen, which this is in its portrait orientation
  const screen = {
    width: Math.min(window.screen.width, window.screen.height),
    height: Math.max(window.screen.width, window.screen.height),
  };

  async function changeLayout(change: LayoutChange) {
    pending = mergeChange(pending, change);
    // One save at a time: a held button changes the layout faster than it is saved
    if (saving) return;
    saving = true;
    while (pending) {
      const sending: LayoutChange = pending;
      const saved = await updateConfig((config) => ({ ...config, lockscreen: applyChange(config.lockscreen, sending) }));
      if (!saved || pending === sending) pending = null;
    }
    saving = false;
  }

  async function updateConfig(change: (config: WidfullConfig) => WidfullConfig) {
    try {
      return await store.saveConfig(change);
    } catch (e) {
      ui.toast(errorText(e), 'error');
      return false;
    }
  }

  async function saveItem(item: LockItem) {
    const saved = await updateConfig((config) => {
      const current = config.lockscreen.items;
      const items = current.some((x) => x.id === item.id)
        ? current.map((x) => (x.id === item.id ? item : x))
        : [...current, item];
      return { ...config, lockscreen: { ...config.lockscreen, items } };
    });
    editing = null;
    if (saved) ui.toast('配置を保存しました');
  }

  async function deleteItem(item: LockItem) {
    if (item.kind === 'app_widget' && item.appWidgetId) {
      await native.removeAppWidget(item.appWidgetId).catch(() => {});
    }
    const saved = await updateConfig((config) => ({
      ...config,
      lockscreen: {
        ...config.lockscreen,
        items: config.lockscreen.items.filter((x) => x.id !== item.id),
      },
    }));
    editing = null;
    if (saved) ui.toast('アイテムを削除しました');
  }

  async function pickSensor() {
    try {
      if (await store.pickSensor()) ui.toast('指紋センサーの位置を保存しました');
    } catch (e) {
      ui.toast(errorText(e), 'error');
    }
  }

  async function resetDefaults() {
    const ok = await ui.confirm({
      title: '既定のレイアウトに戻しますか？',
      body: '現在の配置とカスタマイズが初期状態に戻ります。',
      okLabel: '戻す',
      danger: true,
    });
    if (!ok) return;
    // The sensor's position is the device's, not part of the layout
    const saved = await updateConfig((config) => ({
      ...createDefaultConfig(),
      enabled: config.enabled,
      udfpsCutout: config.udfpsCutout,
    }));
    if (saved) ui.toast('既定のレイアウトに戻しました');
  }

  function addAtCell(col: number, row: number) {
    editing = { item: null, area: { col, row, colSpan: 1, rowSpan: 1 } };
  }
</script>

<Page title="ロック画面" header={false}>
  <Section title="レイアウト">
    <div class="row">
      <p class="small muted grow">タップで編集・追加、長押しで移動</p>
      <Button icon={RotateCcw} onclick={resetDefaults}>初期化</Button>
      <Button variant="primary" icon={Plus} disabled={!free} onclick={() => free && addAtCell(free.col, free.row)}>追加</Button>
    </div>

    <GridEditor
      layout={lock}
      {screen}
      cutout={store.config.udfpsCutout}
      onchange={(change) => void changeLayout(change)}
      onedit={(item) => (editing = { item, area: item })}
      onadd={addAtCell}
    />
  </Section>

  <Section title="オーバーレイの動作">
    <SettingRow
      name="操作後にオーバーレイを閉じる"
      description="アプリ・カメラ・アクション・ウィジェットの操作後にロック画面オーバーレイを閉じます"
    >
      {#snippet control()}
        <Toggle
          label="操作後にオーバーレイを閉じる"
          checked={store.config.dismissOnAction}
          onchange={(dismissOnAction) =>
            void updateConfig((config) => ({ ...config, dismissOnAction }))}
        />
      {/snippet}
    </SettingRow>

    <SettingRow
      name="音量キーでオーバーレイを閉じる"
      description="ロック画面の表示中に音量ボタンを押すとオーバーレイを閉じます"
    >
      {#snippet control()}
        <Toggle
          label="音量キーでオーバーレイを閉じる"
          checked={store.config.dismissOnVolumeKey}
          onchange={(dismissOnVolumeKey) =>
            void updateConfig((config) => ({ ...config, dismissOnVolumeKey }))}
        />
      {/snippet}
    </SettingRow>

    <SettingRow
      name="電源の素早いオン/オフで非表示"
      description="画面点灯の直後に電源ボタンで消灯・再点灯したときはオーバーレイを隠します"
    >
      {#snippet control()}
        <Toggle
          label="電源の素早いオン/オフで非表示"
          checked={store.config.dismissOnPowerCycle}
          onchange={(dismissOnPowerCycle) =>
            void updateConfig((config) => ({ ...config, dismissOnPowerCycle }))}
        />
      {/snippet}
    </SettingRow>
  </Section>

  <Section title="表示とセンサー">
    <SettingRow name="背景の暗さ" description="100% で背後の純正ロック画面を完全に覆います">
      {#snippet control()}
        <Slider
          label="背景の暗さ"
          min={0}
          max={100}
          value={store.config.backgroundDim}
          format={(v) => `${v}%`}
          onchange={(backgroundDim) =>
            void updateConfig((config) => ({ ...config, backgroundDim }))}
        />
      {/snippet}
    </SettingRow>

    <SettingRow name="画面内指紋センサー">
      {#snippet control()}
        <Toggle
          label="画面内指紋センサー"
          checked={store.config.udfpsCutout.enabled}
          onchange={(enabled) =>
            void updateConfig((config) => ({
              ...config,
              udfpsCutout: { ...config.udfpsCutout, enabled },
            }))}
        />
      {/snippet}
    </SettingRow>

    {#if store.config.udfpsCutout.enabled}
      <SettingRow name="指紋センサーの位置">
        {#snippet control()}
          <Button onclick={() => void pickSensor()}>{store.config.udfpsCutout.sensor ? '調整' : '登録'}</Button>
        {/snippet}
      </SettingRow>
    {/if}
  </Section>
</Page>

{#if editing}
  <ItemModal
    initial={editing.item}
    area={editing.area}
    columns={lock.columns}
    rows={lock.rows}
    onclose={() => (editing = null)}
    onsave={(item) => void saveItem(item)}
    ondelete={(item) => void deleteItem(item)}
  />
{/if}
