@echo off
REM SPDX-License-Identifier: AGPL-3.0-or-later
REM AI-generated educational example. Not production software.
setlocal
set "KS_DEMO_ROOT=%~dp0.."
set "KS_DATA_ROOT=%KS_DEMO_ROOT%"
if not exist "%KS_DEMO_ROOT%\lib" set "KS_DEMO_ROOT=%KS_DEMO_ROOT%\erp-app\target\distribution"
if exist "%KS_DEMO_ROOT%\..\..\..\erp-app\pom.xml" set "KS_DATA_ROOT=%KS_DEMO_ROOT%\..\..\.."
if not exist "%KS_DEMO_ROOT%\lib" (
  echo Distribution not found; run mvnw.cmd clean verify first.
  exit /b 1
)
for %%I in ("%KS_DEMO_ROOT%") do set "KS_DEMO_ROOT=%%~fI"
pushd "%KS_DATA_ROOT%"
if not exist data mkdir data
java --add-modules ALL-MODULE-PATH --module-path "%KS_DEMO_ROOT%\lib" --module org.kitchensink.erp.app/org.kitchensink.erp.app.KitchenSinkApplication %*
set "result=%ERRORLEVEL%"
popd
exit /b %result%
