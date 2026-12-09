const { app, BrowserWindow, session, shell, desktopCapturer, ipcMain } = require('electron');
const path = require('path');

app.setName('Equalizer');

// Izinkan audio diputar tanpa klik pertama (demo synth / file)
app.commandLine.appendSwitch('autoplay-policy', 'no-user-gesture-required');

function createWindow() {
  const win = new BrowserWindow({
    width: 1200,
    height: 850,
    minWidth: 900,
    minHeight: 600,
    resizable: true,
    autoHideMenuBar: true,
    title: 'Equalizer',
    backgroundColor: '#0f1115',
    webPreferences: {
      nodeIntegration: false,
      contextIsolation: true,
      sandbox: true,
      preload: path.join(__dirname, 'preload.js'),
    },
  });

  win.removeMenu();
  win.loadFile(path.join(__dirname, 'index.html'));

  // Link eksternal (kalau ada) dibuka di browser, bukan di jendela aplikasi
  win.webContents.setWindowOpenHandler(({ url }) => {
    if (/^https?:\/\//.test(url)) shell.openExternal(url);
    return { action: 'deny' };
  });
}

app.whenReady().then(() => {
  // Izinkan mikrofon (sumber suara live) dan izin media lain yang diminta halaman.
  // File picker untuk unggah audio memakai perilaku bawaan Electron/Chromium.
  session.defaultSession.setPermissionRequestHandler((webContents, permission, callback) => {
    const allowed = ['media', 'audioCapture', 'microphone'];
    callback(allowed.includes(permission));
  });
  session.defaultSession.setPermissionCheckHandler((webContents, permission) => {
    return ['media', 'audioCapture', 'microphone'].includes(permission);
  });

  // Suara Sistem (loopback): source-id layar utama untuk getUserMedia desktop.
  ipcMain.handle('eq:desktop-source-id', async () => {
    const sources = await desktopCapturer.getSources({ types: ['screen'] });
    return sources.length ? sources[0].id : null;
  });
  // Bila halaman memakai getDisplayMedia: beri layar utama + audio loopback
  // tanpa dialog pemilih (Electron >= 31, loopback audio di Windows).
  try {
    session.defaultSession.setDisplayMediaRequestHandler((request, callback) => {
      desktopCapturer.getSources({ types: ['screen'] }).then((sources) => {
        if (sources.length) callback({ video: sources[0], audio: 'loopback' });
        else callback({});
      }).catch(() => callback({}));
    });
  } catch (e) { /* handler tidak tersedia di versi ini */ }

  createWindow();

  app.on('activate', () => {
    if (BrowserWindow.getAllWindows().length === 0) createWindow();
  });
});

app.on('window-all-closed', () => {
  if (process.platform !== 'darwin') app.quit();
});
