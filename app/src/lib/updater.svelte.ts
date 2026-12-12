import { isTauri } from '@3pino/app-kit-web/core/platform';
import { createGithubUpdateBackend, releasesUrl, Updater } from '@3pino/app-kit-web/updater';

export const REPO = '3pino/fullwid';
export const RELEASES_URL = releasesUrl(REPO);

export const updater = new Updater(createGithubUpdateBackend({ repo: REPO }), isTauri());
