const { describe, it, before, after, beforeEach } = require('node:test');
const fs = require('node:fs');
const {
  initializeTestEnvironment,
  assertSucceeds,
  assertFails,
} = require('@firebase/rules-unit-testing');

const PROJECT_ID = process.env.GCP_PROJECT || 'gen-lang-client-0160193955';

let testEnv;

function dbFor(uid) {
  const ctx = uid
    ? testEnv.authenticatedContext(uid)
    : testEnv.unauthenticatedContext();
  return ctx.firestore();
}

before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      host: '127.0.0.1',
      port: 8085,
      rules: fs.readFileSync('firestore.rules', 'utf8'),
    },
  });
});

beforeEach(async () => {
  await testEnv.clearFirestore();
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

describe('Kimo Cloud Sync Firestore Security Rules', () => {
  const recentDate = () => new Date(Date.now() - 1000);

  const validTemplate = (uid) => ({
    userId: uid,
    name: 'Neon Cyber Cutout',
    category: 'Editorial',
    headline: 'NIGHT RUN',
    kicker: 'DIRECTOR CUT',
    fontId: 'bebas',
    revealAnimation: 'SLIDE_UP',
    gradientStyleId: 'cyber_cyan',
    primaryColorHex: 0xffffffff,
    accentColorHex: 0xff00e5ff,
    glowEnabled: true,
    subtitleTemplateId: 'bold_pop',
    motionPresetId: 'KEN_BURNS',
    aspectRatio: 'PORTRAIT_9_16',
    createdAt: recentDate(),
    updatedAt: recentDate(),
  });

  const validBrandKit = (uid) => ({
    userId: uid,
    brandName: 'Kimo Studio',
    tagline: '@kimocreator',
    fontKey: 'syne',
    primaryColorHex: 0xffffffff,
    accentColorHex: 0xff3b82f6,
    watermarkPosition: 'TOP_RIGHT',
    watermarkOpacity: 0.72,
    createdAt: recentDate(),
    updatedAt: recentDate(),
  });

  const validNote = (uid) => ({
    userId: uid,
    title: 'Hook Idea #1',
    body: 'Open with a 2-second punch-in right on the beat drop.',
    tag: 'Reels',
    pinned: true,
    colorHex: 0xfff59e0b,
    createdAt: recentDate(),
    updatedAt: recentDate(),
  });

  const validProject = (uid) => ({
    userId: uid,
    name: 'Tokyo Night Reel',
    aspectRatio: 'PORTRAIT_9_16',
    durationMs: 24500,
    clipCount: 6,
    subtitleCount: 14,
    coverHeadline: 'TOKYO 3AM',
    depthHeadline: 'TOKYO 3AM',
    depthFontId: 'bebas',
    createdAt: recentDate(),
    updatedAt: recentDate(),
  });

  const validProjectBackup = (uid) => ({
    userId: uid,
    name: 'Tokyo Night Reel',
    aspectRatio: 'PORTRAIT_9_16',
    durationMs: 24500,
    clipCount: 6,
    projectJson: '{"id":"proj_1","name":"Tokyo Night Reel"}',
    createdAt: recentDate(),
    updatedAt: recentDate(),
  });

  it('denies all unauthenticated reads and writes across all collections', async () => {
    const anonDb = dbFor(null);
    await assertFails(anonDb.collection('users/alice/customTemplates').get());
    await assertFails(anonDb.doc('users/alice/customTemplates/t1').set(validTemplate('alice')));
    await assertFails(anonDb.collection('users/alice/brandKits').get());
    await assertFails(anonDb.doc('users/alice/creatorNotes/n1').set(validNote('alice')));
    await assertFails(anonDb.doc('users/alice/projectSummaries/p1').set(validProject('alice')));
    await assertFails(anonDb.doc('users/alice/projectBackups/p1').set(validProjectBackup('alice')));
  });

  it('allows owner CRUD and list on customTemplates, and blocks cross-user access', async () => {
    const aliceDb = dbFor('alice');
    const bobDb = dbFor('bob');
    const ref = aliceDb.doc('users/alice/customTemplates/tpl_1');

    await assertSucceeds(ref.set(validTemplate('alice')));
    await assertSucceeds(ref.get());
    await assertSucceeds(aliceDb.collection('users/alice/customTemplates').get());

    await assertSucceeds(
      ref.update({
        name: 'Neon Cyber Cutout v2',
        glowEnabled: false,
        updatedAt: recentDate(),
      })
    );

    const bobRef = bobDb.doc('users/alice/customTemplates/tpl_1');
    await assertFails(bobRef.get());
    await assertFails(bobDb.collection('users/alice/customTemplates').get());
    await assertFails(bobRef.update({ name: 'Hacked', updatedAt: recentDate() }));
    await assertFails(bobRef.delete());

    await assertSucceeds(ref.delete());
  });

  it('rejects ghost fields, invalid aspect ratios, future timestamps, and immutable field tampering', async () => {
    const aliceDb = dbFor('alice');
    const ref = aliceDb.doc('users/alice/customTemplates/tpl_2');

    await assertFails(ref.set({ ...validTemplate('alice'), extraAdminFlag: true }));
    await assertFails(ref.set({ ...validTemplate('alice'), aspectRatio: 'ULTRAWIDE_21_9' }));

    const futureDate = new Date(Date.now() + 3600_000);
    await assertFails(ref.set({ ...validTemplate('alice'), createdAt: futureDate }));

    await assertSucceeds(ref.set(validTemplate('alice')));
    await assertFails(
      ref.update({
        createdAt: recentDate(),
        updatedAt: recentDate(),
      })
    );
    await assertFails(
      ref.update({
        userId: 'bob',
        updatedAt: recentDate(),
      })
    );
  });

  it('enforces owner-only CRUD and validation for brandKits, creatorNotes, projectSummaries, and projectBackups', async () => {
    const aliceDb = dbFor('alice');
    const bobDb = dbFor('bob');

    // Brand Kit
    const kitRef = aliceDb.doc('users/alice/brandKits/default_kit');
    await assertSucceeds(kitRef.set(validBrandKit('alice')));
    await assertSucceeds(kitRef.update({ brandName: 'Kimo Pro', watermarkOpacity: 0.5, updatedAt: recentDate() }));
    await assertFails(kitRef.update({ watermarkOpacity: 1.5, updatedAt: recentDate() }));
    await assertFails(bobDb.doc('users/alice/brandKits/default_kit').get());

    // Creator Notes
    const noteRef = aliceDb.doc('users/alice/creatorNotes/note_1');
    await assertSucceeds(noteRef.set(validNote('alice')));
    await assertSucceeds(aliceDb.collection('users/alice/creatorNotes').get());
    await assertSucceeds(noteRef.update({ pinned: false, updatedAt: recentDate() }));
    await assertFails(bobDb.doc('users/alice/creatorNotes/note_1').delete());
    await assertSucceeds(noteRef.delete());

    // Project Summaries
    const projRef = aliceDb.doc('users/alice/projectSummaries/proj_1');
    await assertSucceeds(projRef.set(validProject('alice')));
    await assertSucceeds(aliceDb.collection('users/alice/projectSummaries').get());
    await assertSucceeds(projRef.update({ clipCount: 9, updatedAt: recentDate() }));
    await assertFails(projRef.update({ durationMs: -5, updatedAt: recentDate() }));
    await assertFails(bobDb.collection('users/alice/projectSummaries').get());

    // Project Full Backups
    const backupRef = aliceDb.doc('users/alice/projectBackups/proj_1');
    await assertSucceeds(backupRef.set(validProjectBackup('alice')));
    await assertSucceeds(aliceDb.collection('users/alice/projectBackups').get());
    await assertSucceeds(
      backupRef.update({
        clipCount: 8,
        projectJson: '{"id":"proj_1","name":"Tokyo Night Reel v2"}',
        updatedAt: recentDate(),
      })
    );
    await assertFails(backupRef.update({ createdAt: recentDate(), updatedAt: recentDate() }));
    await assertFails(
      aliceDb.doc('users/alice/projectBackups/proj_huge').set({
        ...validProjectBackup('alice'),
        projectJson: 'x'.repeat(750001),
      })
    );
    await assertFails(bobDb.doc('users/alice/projectBackups/proj_1').get());
    await assertFails(bobDb.doc('users/alice/projectBackups/proj_1').delete());
    await assertSucceeds(backupRef.delete());
  });
});
