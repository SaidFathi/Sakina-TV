@echo off
setlocal EnableExtensions DisableDelayedExpansion
set "SAKINA_DIR=%~dp0"
set "SAKINA_TARGET=%~1"
set "SAKINA_LOCK=%~2"
if /i "%~1"=="verify" goto verify
if not defined SAKINA_TARGET set /p "SAKINA_TARGET=TV IPv4 address or IPv4:port: "
powershell.exe -NoProfile -Command "$s=$env:SAKINA_TARGET; if($s -notmatch '^(\d{1,3}(?:\.\d{1,3}){3})(?::([1-9]\d{0,4}))?$'){exit 1}; try { if([int]$Matches[2] -gt 65535 -or ([IPAddress]$Matches[1]).ToString() -ne $Matches[1]){exit 1} } catch {exit 1}"
if errorlevel 1 (
 echo Invalid address. Use the TV IPv4 or IPv4:port.
 exit /b 1
)
if "%SAKINA_TARGET::=%"=="%SAKINA_TARGET%" set "SAKINA_TARGET=%SAKINA_TARGET%:5555"
:verify
powershell.exe -NoProfile -Command "$ErrorActionPreference='Stop'; function HashFile($n){$h=[Security.Cryptography.SHA256]::Create(); $f=[IO.File]::OpenRead([IO.Path]::Combine($env:SAKINA_DIR,$n)); try { [BitConverter]::ToString($h.ComputeHash($f)).Replace('-','') } finally { $f.Dispose(); $h.Dispose() }}; if((HashFile 'sakina-launcher.apk') -ne '9a23b95012c30446cb73b5a1503cd101520632138b76e7d31d2b553e1974cf9b'){exit 1}; if($env:SAKINA_LOCK -eq 'lock' -and (HashFile 'sakina-pin-lock.apk') -ne '105412a63405fbaea12bcd43d9466e1e7841edafb226521930ef95df2bc0feb0'){exit 1}"
if errorlevel 1 (
 echo Verification failed. Extract the complete official release ZIP.
 exit /b 1
)
echo APK hashes verified.
if /i "%~1"=="verify" exit /b 0
set "ADB=%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe"
if not exist "%ADB%" (
 set "ADB="
 for %%I in (adb.exe) do set "ADB=%%~$PATH:I"
)
if not defined ADB (
 echo Add Android SDK Platform Tools to PATH.
 exit /b 1
)
"%ADB%" connect "%SAKINA_TARGET%"
echo Accept the debugging request on your own TV if prompted.
powershell.exe -NoProfile -Command "for($i=0;$i -lt 45;$i++){if((& $env:ADB devices) -match ('^'+[regex]::Escape($env:SAKINA_TARGET)+'\s+device\s*$')){exit 0}; [Threading.Thread]::Sleep(1000)}; exit 1"
if errorlevel 1 (
 echo No authorized TV found. Check the connection port and pairing.
 exit /b 1
)
"%ADB%" -s "%SAKINA_TARGET%" install -r "%SAKINA_DIR%sakina-launcher.apk" || exit /b 1
if /i "%~2"=="lock" (
 "%ADB%" -s "%SAKINA_TARGET%" install -r "%SAKINA_DIR%sakina-pin-lock.apk" || exit /b 1
)
"%ADB%" -s "%SAKINA_TARGET%" shell am start -W -n io.github.saidfathi.sakina/com.gathin.tvhome.MainActivity || exit /b 1
echo Installed. Your default Home and access permissions are unchanged.
exit /b 0
