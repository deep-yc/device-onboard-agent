@echo off
setlocal
chcp 65001 >nul
if not exist out (
  echo Not built. Run build.cmd first.
  exit /b 1
)
if "%~1"=="" goto usedefault
java "-Dfile.encoding=UTF-8" "-Dstdout.encoding=UTF-8" -cp out io.github.deepyc.onboard.Main %*
goto end
:usedefault
java "-Dfile.encoding=UTF-8" "-Dstdout.encoding=UTF-8" -cp out io.github.deepyc.onboard.Main sim
:end