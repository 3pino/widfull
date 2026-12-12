<script lang="ts">
  import Play from '@lucide/svelte/icons/play';
  import RefreshCw from '@lucide/svelte/icons/refresh-cw';
  import ShieldCheck from '@lucide/svelte/icons/shield-check';
  import Terminal from '@lucide/svelte/icons/terminal';
  import Button from '@3pino/ui-kit-web/Button.svelte';
  import Section from '@3pino/ui-kit-web/Section.svelte';
  import SettingRow from '@3pino/ui-kit-web/SettingRow.svelte';
  import TextInput from '@3pino/ui-kit-web/TextInput.svelte';
  import { native } from '../lib/native';
  import { store } from '../lib/store.svelte';
  import { ui } from '../lib/ui.svelte';
  import Page from './Page.svelte';

  let customCmd = $state('settings get system screen_brightness');
  let lastOutput = $state('');

  const stateLabel = $derived.by(() => {
    switch (store.status?.shizukuState) {
      case 'ready':
        return '利用可能';
      case 'no_permission':
        return '許可待ち';
      case 'not_running':
        return 'Shizuku 停止中';
      case 'not_installed':
        return '未インストール';
      case 'denied':
        return '拒否済み（Shizuku アプリで許可）';
      case 'too_old':
        return 'Shizuku の版が古い';
      default:
        return '非対応 / プレビュー';
    }
  });

  async function requestShizuku() {
    try {
      await native.shizukuRequest();
      await store.refreshStatus();
    } catch (e) {
      ui.toast(String(e), 'error');
    }
  }

  async function grantPermissions() {
    try {
      const res = await native.shizukuGrantPermissions();
      lastOutput = res.output || (res.ok ? '成功' : '失敗');
      ui.toast(res.ok ? '権限付与コマンドを実行しました' : '失敗しました', res.ok ? 'info' : 'error');
      await store.refreshStatus();
    } catch (e) {
      ui.toast(String(e), 'error');
    }
  }

  async function runCustom() {
    try {
      const res = await native.runAction('shizuku_cmd', customCmd);
      lastOutput = res.output || `exit=${res.exitCode}`;
      if (!res.ok) ui.toast(`終了コード ${res.exitCode}`, 'error');
    } catch (e) {
      ui.toast(String(e), 'error');
    }
  }
</script>

<Page title="Shizuku と特権操作" header={false}>
  <Section title="Shizuku の状態">
    <SettingRow name="現在の状態" description={stateLabel} icon={Terminal}>
      {#snippet control()}
        <div class="row">
          <Button icon={RefreshCw} label="再確認" onclick={() => void store.refreshStatus()} />
          {#if store.status?.shizukuState === 'no_permission'}
            <Button variant="primary" onclick={requestShizuku}>許可を求める</Button>
          {:else if store.status?.shizukuState === 'ready'}
            <span class="pill pill-ok">準備完了</span>
          {:else}
            <span class="pill pill-warn">{stateLabel}</span>
          {/if}
        </div>
      {/snippet}
    </SettingRow>

    <SettingRow
      name="権限の自動付与"
      description="WRITE_SECURE_SETTINGS / DUMP 等を Shizuku 経由で fullwid に付与します"
      icon={ShieldCheck}
    >
      {#snippet control()}
        <Button
          variant="primary"
          disabled={store.status?.shizukuState !== 'ready'}
          onclick={grantPermissions}
        >
          実行
        </Button>
      {/snippet}
    </SettingRow>
  </Section>

  <Section title="コマンド実行テスト">
    <div class="card">
      <div class="row">
        <div class="grow">
          <TextInput bind:value={customCmd} placeholder="shell コマンド" />
        </div>
        <Button variant="primary" icon={Play} onclick={runCustom}>実行</Button>
      </div>
      {#if lastOutput}
        <pre class="small selectable">{lastOutput}</pre>
      {/if}
    </div>
  </Section>
</Page>
