"use strict";

const { app, BrowserWindow, ipcMain, dialog, shell, Menu } = require("electron");
const http = require("node:http");
const fs = require("node:fs");
const path = require("node:path");
const {
  createGoogleDesktopOAuthController,
  resolveOAuthConfig,
  saveStoredOAuthConfig
} = require("./googleOAuth.cjs");

const oauthController = createGoogleDesktopOAuthController();

function getOAuthConfigPath() {
  return path.join(app.getPath("userData"), "oauth-config.json");
}

function getOAuthDefaultsPath() {
  return path.join(__dirname, "oauth-defaults.json");
}

function restoreAndFocusMainWindow() {
  if (!mainWindow || mainWindow.isDestroyed()) return;
  if (mainWindow.isMinimized()) {
    mainWindow.restore();
  }
  if (!mainWindow.isVisible()) {
    mainWindow.show();
  }
  mainWindow.focus();
  // Ensure the window rises above the browser on Windows 10/11 briefly without staying pinned.
  if (process.platform === "win32") {
    mainWindow.setAlwaysOnTop(true);
    mainWindow.setAlwaysOnTop(false);
  }
}

const MIME_TYPES = {
  ".html": "text/html; charset=utf-8",
  ".js": "application/javascript; charset=utf-8",
  ".css": "text/css; charset=utf-8",
  ".json": "application/json; charset=utf-8",
  ".png": "image/png",
  ".jpg": "image/jpeg",
  ".jpeg": "image/jpeg",
  ".webp": "image/webp",
  ".svg": "image/svg+xml",
  ".ico": "image/x-icon",
  ".woff2": "font/woff2"
};

let mainWindow = null;
let localServer = null;
let localPort = 0;

function startDistServer(distDir) {
  return new Promise((resolve, reject) => {
    const server = http.createServer((req, res) => {
      const reqPath = (req.url || "/").split("?")[0];
      const safeRel = path.normalize(decodeURIComponent(reqPath)).replace(/^(\.\.[/\\])+/, "");
      let target = path.join(distDir, safeRel === "/" || safeRel === "\\" ? "index.html" : safeRel);
      if (!target.startsWith(distDir) || !fs.existsSync(target) || fs.statSync(target).isDirectory()) {
        target = path.join(distDir, "index.html");
      }
      const ext = path.extname(target).toLowerCase();
      res.writeHead(200, { "Content-Type": MIME_TYPES[ext] || "application/octet-stream" });
      fs.createReadStream(target).pipe(res);
    });
    server.on("error", reject);
    // Serve on localhost so Firebase Auth popup & IndexedDB persistence operate under a valid origin.
    server.listen(0, "127.0.0.1", () => {
      const address = server.address();
      resolve({ server, port: address.port });
    });
  });
}

async function createMainWindow() {
  const iconPath = path.join(__dirname, "..", "build", "icon.png");
  const isDev = Boolean(process.env.VITE_DEV_SERVER_URL);

  let startUrl = process.env.VITE_DEV_SERVER_URL || "";
  if (!isDev) {
    const distDir = path.join(__dirname, "..", "dist");
    const started = await startDistServer(distDir);
    localServer = started.server;
    localPort = started.port;
    startUrl = `http://localhost:${localPort}`;
  }

  mainWindow = new BrowserWindow({
    width: 1366,
    height: 860,
    minWidth: 1024,
    minHeight: 700,
    title: "বন্ধু মহল আস্থা ক্ষুদ্র ব্যবসায়ী সমিতি — PC Desktop",
    icon: fs.existsSync(iconPath) ? iconPath : undefined,
    backgroundColor: "#f3f7f5",
    show: false,
    webPreferences: {
      preload: path.join(__dirname, "preload.cjs"),
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: true
    }
  });

  // Never allow Google OAuth inside an embedded Electron WebView; always open external URLs in the system default browser.
  mainWindow.webContents.setWindowOpenHandler(({ url }) => {
    if (url.startsWith("https://") || url.startsWith("http://")) {
      shell.openExternal(url);
    }
    return { action: "deny" };
  });

  const menuTemplate = [
    {
      label: "File",
      submenu: [
        { label: "Print / Save PDF", accelerator: "CmdOrCtrl+P", click: () => mainWindow && mainWindow.webContents.print({ printBackground: true }) },
        { type: "separator" },
        { role: "quit" }
      ]
    },
    {
      label: "View",
      submenu: [
        { role: "reload" },
        { role: "forceReload" },
        { type: "separator" },
        { role: "resetZoom" },
        { role: "zoomIn" },
        { role: "zoomOut" },
        { type: "separator" },
        { role: "togglefullscreen" }
      ]
    },
    {
      label: "Window",
      submenu: [{ role: "minimize" }, { role: "close" }]
    }
  ];
  Menu.setApplicationMenu(Menu.buildFromTemplate(menuTemplate));

  mainWindow.once("ready-to-show", () => {
    if (mainWindow) {
      mainWindow.maximize();
      mainWindow.show();
    }
  });

  await mainWindow.loadURL(startUrl);
}

ipcMain.handle("desktop:get-info", () => ({
  platform: process.platform,
  arch: process.arch,
  appVersion: app.getVersion(),
  isPackaged: app.isPackaged
}));

ipcMain.handle("desktop:print-page", async () => {
  if (!mainWindow) return { ok: false };
  mainWindow.webContents.print({ printBackground: true });
  return { ok: true };
});

ipcMain.handle("desktop:save-export", async (_event, payload) => {
  if (!mainWindow || !payload || typeof payload.content !== "string") {
    return { ok: false, canceled: true };
  }
  const { filePath, canceled } = await dialog.showSaveDialog(mainWindow, {
    defaultPath: payload.defaultFileName || "bmas-report.csv",
    filters: payload.filters || [{ name: "CSV Files", extensions: ["csv"] }]
  });
  if (canceled || !filePath) {
    return { ok: false, canceled: true };
  }
  fs.writeFileSync(filePath, "\uFEFF" + payload.content, "utf8");
  return { ok: true, filePath };
});

ipcMain.handle("desktop:open-external", async (_event, url) => {
  if (typeof url === "string" && (url.startsWith("https://") || url.startsWith("http://"))) {
    await shell.openExternal(url);
    return { ok: true };
  }
  return { ok: false };
});

ipcMain.handle("desktop:get-oauth-config", () => {
  const cfg = resolveOAuthConfig({
    configPath: getOAuthConfigPath(),
    defaultsPath: getOAuthDefaultsPath()
  });
  return {
    configured: cfg.configured,
    clientId: cfg.clientId,
    hasClientSecret: cfg.hasClientSecret,
    source: cfg.source
  };
});

ipcMain.handle("desktop:save-oauth-config", (_event, payload) => {
  try {
    const configPath = getOAuthConfigPath();
    const incomingSecret = typeof payload?.clientSecret === "string" ? payload.clientSecret.trim() : "";
    const existing = resolveOAuthConfig({ configPath, env: {} });
    const nextSecret = incomingSecret || existing.clientSecret || "";
    const saved = saveStoredOAuthConfig(configPath, {
      clientId: payload?.clientId ?? "",
      clientSecret: nextSecret
    });
    return { ok: true, ...saved };
  } catch (err) {
    return {
      ok: false,
      error: err instanceof Error ? err.message : "OAuth কনফিগারেশন সংরক্ষণ করা যায়নি।"
    };
  }
});

ipcMain.handle("desktop:google-sign-in", async () => {
  const cfg = resolveOAuthConfig({
    configPath: getOAuthConfigPath(),
    defaultsPath: getOAuthDefaultsPath()
  });
  try {
    const tokens = await oauthController.startSignIn({
      clientId: cfg.clientId,
      clientSecret: cfg.clientSecret,
      openExternal: (authUrl) => shell.openExternal(authUrl),
      onCompleteFocus: () => restoreAndFocusMainWindow()
    });
    return { ok: true, idToken: tokens.idToken, accessToken: tokens.accessToken };
  } catch (err) {
    return {
      ok: false,
      code: err && typeof err === "object" && "code" in err ? String(err.code) : "OAUTH_FAILED",
      error: err instanceof Error ? err.message : "Google সাইন-ইন ব্যর্থ হয়েছে।"
    };
  }
});

ipcMain.handle("desktop:google-sign-in-cancel", () => {
  return { ok: oauthController.cancelActiveFlow("CANCELLED") };
});

app.whenReady().then(async () => {
  await createMainWindow();
  app.on("activate", async () => {
    if (BrowserWindow.getAllWindows().length === 0) {
      await createMainWindow();
    }
  });
});

app.on("window-all-closed", () => {
  oauthController.cancelActiveFlow("CANCELLED");
  if (localServer) {
    localServer.close();
    localServer = null;
  }
  if (process.platform !== "darwin") {
    app.quit();
  }
});
