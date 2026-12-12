const { describe, it, before, after, beforeEach } = require('node:test');
const fs = require('node:fs');
const {
  initializeTestEnvironment,
  assertSucceeds,
  assertFails,
} = require('@firebase/rules-unit-testing');
const {
  doc,
  getDoc,
  getDocs,
  setDoc,
  updateDoc,
  deleteDoc,
  collection,
  serverTimestamp,
  Timestamp,
} = require('firebase/firestore');

const PROJECT_ID = 'gen-lang-client-0160193955';
const DATABASE_ID = 'ai-studio-android-kimoedit-c6f9777b-c66a-4ffa-8f8a-171c86c69064';

let testEnv;

function dbFor(uid) {
  const ctx = uid
    ? testEnv.authenticatedContext(uid)
    : testEnv.unauthenticatedContext();
  return ctx.firestore(DATABASE_ID);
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
  await testEnv.cleanup();
});

describe('Kimo Cloud Sync Firestore Security Rules', () => {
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
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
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
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });

  const validNote = (uid) => ({
    userId: uid,
    title: 'Hook Idea #1',
    body: 'Open with a 2-second punch-in right on the beat drop.',
    tag: 'Reels',
    pinned: true,
    colorHex: 0xfff59e0b,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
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
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });

  it('denies all unauthenticated reads and writes across all collections', async () => {
    const anonDb = dbFor(null);
    await assertFails(getDocs(collection(anonDb, 'users/alice/customTemplates')));
    await assertFails(setDoc(doc(anonDb, 'users/alice/customTemplates/t1'), validTemplate('alice')));
    await assertFails(getDocs(collection(anonDb, 'users/alice/brandKits')));
    await assertFails(setDoc(doc(anonDb, 'users/alice/creatorNotes/n1'), validNote('alice')));
    await assertFails(setDoc(doc(anonDb, 'users/alice/projectSummaries/p1'), validProject('alice')));
  });

  it('allows owner CRUD and list on customTemplates, and blocks cross-user access', async () => {
    const aliceDb = dbFor('alice');
    const bobDb = dbFor('bob');
    const ref = doc(aliceDb, 'users/alice/customTemplates/tpl_1');

    await assertSucceeds(setDoc(ref, validTemplate('alice')));
    await assertSucceeds(getDoc(ref));
    await assertSucceeds(getDocs(collection(aliceDb, 'users/alice/customTemplates')));

    // Partial update preserving immutable fields succeeds
    await assertSucceeds(
      updateDoc(ref, {
        name: 'Neon Cyber Cutout v2',
        glowEnabled: false,
        updatedAt: serverTimestamp(),
      })
    );

    // Cross-user read, list, update, delete must fail
    const bobRef = doc(bobDb, 'users/alice/customTemplates/tpl_1');
    await assertFails(getDoc(bobRef));
    await assertFails(getDocs(collection(bobDb, 'users/alice/customTemplates')));
    await assertFails(updateDoc(bobRef, { name: 'Hacked', updatedAt: serverTimestamp() }));
    await assertFails(deleteDoc(bobRef));

    // Owner delete succeeds
    await assertSucceeds(deleteDoc(ref));
  });

  it('rejects ghost fields, invalid aspect ratios, future timestamps, and immutable field tampering', async () => {
    const aliceDb = dbFor('alice');
    const ref = doc(aliceDb, 'users/alice/customTemplates/tpl_2');

    // Ghost field rejected
    await assertFails(setDoc(ref, { ...validTemplate('alice'), extraAdminFlag: true }));

    // Invalid aspect ratio enum rejected
    await assertFails(setDoc(ref, { ...validTemplate('alice'), aspectRatio: 'ULTRAWIDE_21_9' }));

    // Future timestamp rejected
    const futureTs = Timestamp.fromMillis(Date.now() + 3600_000);
    await assertFails(setDoc(ref, { ...validTemplate('alice'), createdAt: futureTs }));

    // Create valid doc, then attempt immutable createdAt or userId overwrite
    await assertSucceeds(setDoc(ref, validTemplate('alice')));
    await assertFails(
      updateDoc(ref, {
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      })
    );
    await assertFails(
      updateDoc(ref, {
        userId: 'bob',
        updatedAt: serverTimestamp(),
      })
    );
  });

  it('enforces owner-only CRUD and validation for brandKits, creatorNotes, and projectSummaries', async () => {
    const aliceDb = dbFor('alice');
    const bobDb = dbFor('bob');

    // Brand Kit
    const kitRef = doc(aliceDb, 'users/alice/brandKits/default_kit');
    await assertSucceeds(setDoc(kitRef, validBrandKit('alice')));
    await assertSucceeds(updateDoc(kitRef, { brandName: 'Kimo Pro', watermarkOpacity: 0.5, updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(kitRef, { watermarkOpacity: 1.5, updatedAt: serverTimestamp() }));
    await assertFails(getDoc(doc(bobDb, 'users/alice/brandKits/default_kit')));

    // Creator Notes
    const noteRef = doc(aliceDb, 'users/alice/creatorNotes/note_1');
    await assertSucceeds(setDoc(noteRef, validNote('alice')));
    await assertSucceeds(getDocs(collection(aliceDb, 'users/alice/creatorNotes')));
    await assertSucceeds(updateDoc(noteRef, { pinned: false, updatedAt: serverTimestamp() }));
    await assertFails(deleteDoc(doc(bobDb, 'users/alice/creatorNotes/note_1')));
    await assertSucceeds(deleteDoc(noteRef));

    // Project Summaries
    const projRef = doc(aliceDb, 'users/alice/projectSummaries/proj_1');
    await assertSucceeds(setDoc(projRef, validProject('alice')));
    await assertSucceeds(getDocs(collection(aliceDb, 'users/alice/projectSummaries')));
    await assertSucceeds(updateDoc(projRef, { clipCount: 9, updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(projRef, { durationMs: -5, updatedAt: serverTimestamp() }));
    await assertFails(getDocs(collection(bobDb, 'users/alice/projectSummaries')));
  });
});
