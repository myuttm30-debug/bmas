"use strict";

const { contextBridge, ipcRenderer } = require("electron");

contextBridge.exposeInMainWorld("bmasDesktop", {
  getInfo: () => ipcRenderer.invoke("desktop:get-info"),
  printPage: () => ipcRenderer.invoke("desktop:print-page"),
  saveExport: (payload) => ipcRenderer.invoke("desktop:save-export", payload),
  openExternal: (url) => ipcRenderer.invoke("desktop:open-external", url),
  getOAuthConfig: () => ipcRenderer.invoke("desktop:get-oauth-config"),
  saveOAuthConfig: (payload) => ipcRenderer.invoke("desktop:save-oauth-config", payload),
  googleSignIn: () => ipcRenderer.invoke("desktop:google-sign-in"),
  cancelGoogleSignIn: () => ipcRenderer.invoke("desktop:google-sign-in-cancel")
});
