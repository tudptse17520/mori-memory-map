// Reuse a pinned existing test installation when MORI_TEST_PACKAGE points at its package.json.
// No network or package installation. This also runs earlier ESM suites without modifying their source.
import { createRequire } from 'node:module';
import { pathToFileURL } from 'node:url';
export async function resolve(specifier, context, nextResolve) {
  if (process.env.MORI_TEST_PACKAGE && ['@firebase/rules-unit-testing', 'firebase/firestore'].includes(specifier)) {
    const require = createRequire(process.env.MORI_TEST_PACKAGE);
    return { url: pathToFileURL(require.resolve(specifier)).href, shortCircuit: true };
  }
  return nextResolve(specifier, context);
}
