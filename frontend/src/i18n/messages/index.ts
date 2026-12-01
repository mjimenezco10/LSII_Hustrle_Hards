import { account } from './account';
import { analytics } from './analytics';
import { auth } from './auth';
import { categories } from './categories';
import { comments } from './comments';
import { common } from './common';
import { library } from './library';
import { nav } from './nav';
import { profile } from './profile';
import { settings } from './settings';
import { upload } from './upload';
import { video } from './video';
import { videos } from './videos';

/**
 * Every text of the UI, grouped by area. A key is `<group>.<name>`, e.g. `nav.login`. To add an area, create its
 * file with defineMessages() and list it here.
 */
export const MESSAGES = {
  account,
  analytics,
  auth,
  categories,
  comments,
  common,
  library,
  nav,
  profile,
  settings,
  upload,
  video,
  videos,
};

type Groups = typeof MESSAGES;

/** Key of any message, as `group.key` (e.g. `video.share`); checked by TypeScript. */
export type MessageKey = {
  [G in keyof Groups]: `${G & string}.${keyof Groups[G]['en'] & string}`;
}[keyof Groups];
