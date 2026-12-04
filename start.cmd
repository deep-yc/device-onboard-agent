@echo off
chcp 65001 >nul
setlocal enabledelayedexpansion
title 设备接入调试 Agent - 一键启动
cd /d "%~dp0"

if /i "%~2"=="/q" set "QUIET=1"

where java >nul 2>nul
if errorlevel 1 goto nojava

if not exist out goto needbuild

if not "%~1"=="" (
  set "choice=%~1"
  goto dispatch
)

:menu
cls
echo ============================================================
echo    设备接入调试 Agent  ^|  盲探式点表生成
echo    Java 21  ^|  纯 JDK  ^|  零第三方依赖
echo ============================================================
echo.
echo    [1] 跑完整评测   6 台设备 + 暴力枚举对照   ^<-- 推荐
echo    [2] 只跑模拟器   生成点表 JSON / SQL
echo    [3] 接入真机     输入设备 IP 和端口
echo    [4] 重新编译
echo    [5] 打开网页界面   浏览器里点设备、看评测
echo    [0] 退出
echo.
set "choice="
set /p "choice=请输入编号后回车 [1]: "
if "!choice!"=="" set "choice=1"

:dispatch
if "%choice%"=="1" goto doeval
if "%choice%"=="2" goto dosim
if "%choice%"=="3" goto doprobe
if "%choice%"=="4" goto dorebuild
if "%choice%"=="5" goto doweb
if "%choice%"=="0" goto bye
echo 无效的编号：%choice%
if defined QUIET exit /b 2
ping -n 3 127.0.0.1 >nul
goto menu

:doeval
cls
call run.cmd eval
echo.
echo ------------------------------------------------------------
echo   评测结果已写入 out\eval.md
echo   点表文件在 out\*.points.json / *.points.sql
echo ------------------------------------------------------------
if defined QUIET exit /b 0
pause
goto menu

:dosim
cls
call run.cmd sim
echo.
if defined QUIET exit /b 0
pause
goto menu

:doprobe
cls
echo 接入真实 Modbus TCP 设备（只读探测，不会写入任何寄存器）
echo.
set "ip="
set /p "ip=设备 IP（回车取消）: "
if "!ip!"=="" goto bye
set "port="
set /p "port=端口 [502]: "
if "!port!"=="" set "port=502"
echo.
java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -cp out io.github.deepyc.onboard.Main probe !ip! !port!
echo.
if defined QUIET exit /b 0
pause
goto menu

:doweb
cls
echo 正在启动网页界面，端口 8080（首次约需 6 秒）...
echo 浏览器会在服务真正就绪后自动打开；本窗口按 Ctrl+C 停止服务。
echo.
start "" powershell -NoProfile -WindowStyle Hidden -Command "for($i=0;$i -lt 60;$i++){ try { $c=New-Object Net.Sockets.TcpClient('127.0.0.1',8080); $c.Close(); Start-Process 'http://127.0.0.1:8080/'; exit } catch { Start-Sleep -Milliseconds 500 } }"
java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -cp out io.github.deepyc.onboard.Main web 8080
if errorlevel 1 echo [错误] 服务异常退出，请把上面的报错发出来
echo.
if defined QUIET exit /b 0
pause
goto menu
:dorebuildcls
call build.cmd
echo.
if defined QUIET exit /b 0
pause
goto menu

:needbuild
echo 未发现 out\ 目录，先编译一次...
echo.
call build.cmd
if errorlevel 1 goto buildfail
if defined QUIET exit /b 0
ping -n 2 127.0.0.1 >nul
if not "%~1"=="" (
  set "choice=%~1"
  goto dispatch
)
goto menu

:buildfail
echo.
echo [错误] 编译失败，请检查 JDK 是否为 21 及以上
pause
exit /b 1

:nojava
echo [错误] 没有找到 java 命令
echo        请安装 JDK 21+ 并把 bin 目录加入 PATH
pause
exit /b 1

:bye
exit /b 0