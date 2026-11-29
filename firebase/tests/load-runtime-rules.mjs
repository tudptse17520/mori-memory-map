// Loads rules only into the already-running local demo emulator. Never clears data or contacts production.
import { createRequire } from 'node:module';
import { readFileSync } from 'node:fs';
const require = createRequire(process.env.MORI_TEST_PACKAGE || new URL('./package.json', import.meta.url));
const { initializeTestEnvironment } = require('@firebase/rules-unit-testing');
const env = await initializeTestEnvironment({ projectId: 'demo-mori',
  firestore: { host: '127.0.0.1', port: 8080, rules: readFileSync(new URL('../firestore.rules', import.meta.url), 'utf8') } });
await env.cleanup();
console.log('demo-mori localhost rules loaded; data preserved');
