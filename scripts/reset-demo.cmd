@echo off
REM SPDX-License-Identifier: AGPL-3.0-or-later
REM AI-generated educational example. Not production software.
setlocal
if not "%~1"=="--confirm" goto usage
if not "%~2"=="" goto usage
set "KS_DEMO_ROOT=%~dp0.."
set "KS_DATA_ROOT=%KS_DEMO_ROOT%"
if not exist "%KS_DEMO_ROOT%\lib" set "KS_DEMO_ROOT=%KS_DEMO_ROOT%\erp-app\target\distribution"
if exist "%KS_DEMO_ROOT%\..\..\..\erp-app\pom.xml" set "KS_DATA_ROOT=%KS_DEMO_ROOT%\..\..\.."
if not exist "%KS_DEMO_ROOT%\lib" (
  echo Distribution not found; run mvnw.cmd clean verify first.
  exit /b 1
)
powershell -NoProfile -Command "$d = Join-Path $env:KS_DATA_ROOT 'data'; if (!(Test-Path -LiteralPath $d)) { exit 0 }; if ((Get-Item -LiteralPath $d -Force).Attributes -band [IO.FileAttributes]::ReparsePoint) { throw 'Refusing reparse-point data directory' }; foreach ($n in @('kitchensink.mv.db','kitchensink.trace.db')) { $p=Join-Path $d $n; if (Test-Path -LiteralPath $p) { if ((Get-Item -LiteralPath $p -Force).Attributes -band [IO.FileAttributes]::ReparsePoint) { throw 'Refusing reparse-point database file' } } }; foreach ($n in @('kitchensink.mv.db','kitchensink.trace.db')) { $p=Join-Path $d $n; if (Test-Path -LiteralPath $p) { Remove-Item -LiteralPath $p -ErrorAction Stop } }"
exit /b %ERRORLEVEL%
:usage
echo Usage: %~nx0 --confirm
exit /b 2
