@echo off
REM Installs the small Android toolchain the APK build needs: the SDK licences, one platform and
REM one build-tools. Nothing else — no emulator, no NDK, no Gradle plug-in.
setlocal
set SDK=%LOCALAPPDATA%\Android\Sdk
set MGR=%SDK%\cmdline-tools\latest\bin\sdkmanager.bat
if not exist "%MGR%" (
  echo sdkmanager not found at %MGR%
  exit /b 1
)
set YES=%TEMP%\sdk-yes.txt
(for /l %%i in (1,1,80) do echo y) > "%YES%"
echo --- accepting the SDK licences
call "%MGR%" --sdk_root="%SDK%" --licenses < "%YES%"
echo --- installing platforms;android-35 and build-tools;35.0.0
call "%MGR%" --sdk_root="%SDK%" "platforms;android-35" "build-tools;35.0.0" < nul
if errorlevel 1 exit /b 1
echo --- installed:
call "%MGR%" --sdk_root="%SDK%" --list_installed < nul
