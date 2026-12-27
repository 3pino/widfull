import { describe, expect, it } from 'vitest';
import { neededPermissions } from './permissions';
import { createDefaultConfig, type LockItem, type WidfullConfig } from './types';

const ids = (config: WidfullConfig, sdk = 35) => neededPermissions(config, sdk).map((p) => p.id.split(':')[0]);

const withItems = (items: Partial<LockItem>[]): WidfullConfig => {
  const config = { ...createDefaultConfig(), enabled: true };
  config.lockscreen = { ...config.lockscreen, items: items as LockItem[] };
  return config;
};

describe('neededPermissions', () => {
  it('asks only for the settings copy while the lock screen is off', () => {
    expect(ids(createDefaultConfig())).toEqual(['all_files']);
    expect(ids(createDefaultConfig(), 29)).toEqual([]);
  });

  it('follows what is placed on the lock screen', () => {
    expect(ids(withItems([]))).toEqual(['accessibility', 'overlay', 'battery', 'all_files']);
    expect(ids(withItems([{ kind: 'notifications' }, { kind: 'camera' }]))).toEqual([
      'accessibility',
      'overlay',
      'notification_listener',
      'battery',
      'permission',
      'all_files',
    ]);
  });

  it.each([
    ['dnd', 'notification_policy'],
    ['ringer', 'notification_policy'],
    ['wifi', 'shizuku'],
    ['shizuku_cmd', 'shizuku'],
    ['flashlight', 'permission'],
  ] as const)('adds what the action %s needs', (actionId, needed) => {
    expect(ids(withItems([{ kind: 'action', actionId }]))).toContain(needed);
  });
});
