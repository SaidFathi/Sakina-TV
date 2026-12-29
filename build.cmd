@echo off
setlocal
pushd "%~dp0"
call launcher\gradlew.bat -p launcher testReleaseUnitTest assembleRelease --console=plain
if errorlevel 1 goto failed
call launcher\gradlew.bat -p pin-lock testReleaseUnitTest assembleRelease --console=plain
if errorlevel 1 goto failed
popd
exit /b 0
:failed
popd
exit /b 1
