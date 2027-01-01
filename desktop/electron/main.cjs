"use strict";

const { app, BrowserWindow, ipcMain, dialog, shell, Menu } = require("electron");
const http = require("node:http");
const fs = require("node:fs");
const path = require("node:path");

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

  // Allow Firebase Auth Google Sign-In popup windows while opening general external links in Windows default browser.
  mainWindow.webContents.setWindowOpenHandler(({ url }) => {
    if (
      url.startsWith("https://accounts.google.com/") ||
      url.startsWith("https://gen-lang-client-0960187539.firebaseapp.com/") ||
      url.startsWith("http://localhost:")
    ) {
      return {
        action: "allow",
        overrideBrowserWindowOptions: {
          width: 520,
          height: 680,
          autoHideMenuBar: true,
          webPreferences: {
            contextIsolation: true,
            nodeIntegration: false,
            sandbox: true
          }
        }
      };
    }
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

app.whenReady().then(async () => {
  await createMainWindow();
  app.on("activate", async () => {
    if (BrowserWindow.getAllWindows().length === 0) {
      await createMainWindow();
    }
  });
});

app.on("window-all-closed", () => {
  if (localServer) {
    localServer.close();
    localServer = null;
  }
  if (process.platform !== "darwin") {
    app.quit();
  }
});
