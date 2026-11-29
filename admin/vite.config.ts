import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

// Dev: the console on Vite, the API on the admin server (npm start in another terminal).
// `--mode hosted` (npm run build:hosted): the page for Firebase Hosting, with no laptop server; its Firebase web config
// comes from .env.hosted.local (written by firebase/cli/publish-admin.mjs, never committed).
// The emulator namespace: demo-mori, or the one a phone test run shares with the app (MORI_EMULATOR_PROJECT); either way
// only the local emulators are reached.
const emulatorProject = process.env.MORI_EMULATOR_PROJECT || 'demo-mori'

export default defineConfig(({ mode }) => ({
  plugins: [react()],
  // `--mode emulator`: the hosted page wired to the local Firebase Emulator Suite (project demo-mori) with a test
  // account, for checking the live pages without touching real data. Never deployed.
  define: {
    'import.meta.env.VITE_HOSTED': JSON.stringify(mode === 'hosted' || mode === 'emulator' ? '1' : ''),
    'import.meta.env.VITE_EMULATOR': JSON.stringify(mode === 'emulator' ? '1' : ''),
    ...(mode === 'emulator' ? { 'import.meta.env.VITE_FIREBASE_CONFIG': JSON.stringify(JSON.stringify({ apiKey: 'demo-key', authDomain: 'demo-mori.firebaseapp.com', projectId: emulatorProject, appId: 'demo-app' })) } : {}),
  },
  server: { host: true, port: 5173, proxy: { '/api': 'http://localhost:5180' } },
  build: { outDir: 'dist', emptyOutDir: true, chunkSizeWarningLimit: 1200 },
}))
