/// <reference types="vite/client" />

interface ImportMetaEnv {
  readonly VITE_FIREBASE_API_KEY?: string;
  readonly VITE_FIREBASE_APP_ID?: string;
  readonly VITE_AUTH_BACKEND_URL?: string;
}

interface ImportMeta {
  readonly env: ImportMetaEnv;
}

interface DesktopOAuthConfigResult {
  configured: boolean;
  clientId: string;
  hasClientSecret: boolean;
  source: string;
}

interface DesktopGoogleSignInResult {
  ok: boolean;
  idToken?: string;
  accessToken?: string;
  code?: string;
  error?: string;
}

interface BmasDesktopBridge {
  getInfo: () => Promise<{ platform: string; arch: string; appVersion: string; isPackaged: boolean }>;
  printPage: () => Promise<{ ok: boolean }>;
  saveExport: (payload: {
    defaultFileName: string;
    content: string;
    filters?: Array<{ name: string; extensions: string[] }>;
  }) => Promise<{ ok: boolean; filePath?: string; canceled?: boolean }>;
  openExternal: (url: string) => Promise<{ ok: boolean }>;
  getOAuthConfig: () => Promise<DesktopOAuthConfigResult>;
  saveOAuthConfig: (payload: {
    clientId: string;
    clientSecret?: string;
  }) => Promise<{ ok: boolean; configured?: boolean; clientId?: string; hasClientSecret?: boolean; error?: string }>;
  googleSignIn: () => Promise<DesktopGoogleSignInResult>;
  cancelGoogleSignIn: () => Promise<{ ok: boolean }>;
}

interface Window {
  bmasDesktop?: BmasDesktopBridge;
}
