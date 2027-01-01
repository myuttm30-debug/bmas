"use strict";

const { contextBridge, ipcRenderer } = require("electron");

contextBridge.exposeInMainWorld("bmasDesktop", {
  getInfo: () => ipcRenderer.invoke("desktop:get-info"),
  printPage: () => ipcRenderer.invoke("desktop:print-page"),
  saveExport: (payload) => ipcRenderer.invoke("desktop:save-export", payload),
  openExternal: (url) => ipcRenderer.invoke("desktop:open-external", url)
});
