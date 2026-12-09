// Bridge PC: menyediakan source-id desktop untuk tangkapan loopback audio sistem.
// Halaman memanggil ElectronEQ.getSystemAudioSourceId() lalu getUserMedia
// chromeMediaSource:"desktop" — spektrum mengikuti musik aplikasi lain.
const { contextBridge, ipcRenderer } = require('electron');

contextBridge.exposeInMainWorld('ElectronEQ', {
  getSystemAudioSourceId: () => ipcRenderer.invoke('eq:desktop-source-id'),
  startSystemCapture: () => ipcRenderer.invoke('eq:desktop-source-id').then(() => true).catch(() => false),
  stopSystemCapture: () => true,
});
