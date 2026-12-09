Unicode True
!include "MUI2.nsh"
Name "Equalizer"
OutFile "/home/hatch/workspace/your_files/aplikasi-equalizer/Equalizer-Setup.exe"
InstallDir "$LOCALAPPDATA\Programs\Equalizer"
InstallDirRegKey HKCU "Software\Equalizer" "InstallDir"
RequestExecutionLevel user
SetCompressor /SOLID lzma
VIProductVersion "3.6.0.0"
VIAddVersionKey "ProductName" "Equalizer"
VIAddVersionKey "FileDescription" "Equalizer Setup"
VIAddVersionKey "FileVersion" "3.6.0"
VIAddVersionKey "ProductVersion" "3.6.0"
!define MUI_ABORTWARNING
!insertmacro MUI_PAGE_WELCOME
!insertmacro MUI_PAGE_DIRECTORY
!insertmacro MUI_PAGE_INSTFILES
!define MUI_FINISHPAGE_RUN "$INSTDIR\Equalizer.exe"
!insertmacro MUI_PAGE_FINISH
!insertmacro MUI_UNPAGE_CONFIRM
!insertmacro MUI_UNPAGE_INSTFILES
!insertmacro MUI_LANGUAGE "English"
Section "Equalizer" SecMain
  SetOutPath "$INSTDIR"
  File /r "/home/hatch/workspace/equalizer-pc/dist/Equalizer-win32-x64\*.*"
  CreateDirectory "$SMPROGRAMS\Equalizer"
  CreateShortcut "$SMPROGRAMS\Equalizer\Equalizer.lnk" "$INSTDIR\Equalizer.exe"
  CreateShortcut "$DESKTOP\Equalizer.lnk" "$INSTDIR\Equalizer.exe"
  WriteUninstaller "$INSTDIR\Uninstall.exe"
  WriteRegStr HKCU "Software\Equalizer" "InstallDir" "$INSTDIR"
  WriteRegStr HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\Equalizer" "DisplayName" "Equalizer 3.6.0"
  WriteRegStr HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\Equalizer" "DisplayVersion" "3.6.0"
  WriteRegStr HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\Equalizer" "Publisher" "rajul"
  WriteRegStr HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\Equalizer" "InstallLocation" "$INSTDIR"
  WriteRegStr HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\Equalizer" "DisplayIcon" "$INSTDIR\Equalizer.exe"
  WriteRegStr HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\Equalizer" "UninstallString" '"$INSTDIR\Uninstall.exe"'
  WriteRegDWORD HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\Equalizer" "NoModify" 1
  WriteRegDWORD HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\Equalizer" "NoRepair" 1
SectionEnd
Section "Uninstall"
  Delete "$DESKTOP\Equalizer.lnk"
  RMDir /r "$SMPROGRAMS\Equalizer"
  RMDir /r "$INSTDIR"
  DeleteRegKey HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\Equalizer"
  DeleteRegKey HKCU "Software\Equalizer"
SectionEnd
