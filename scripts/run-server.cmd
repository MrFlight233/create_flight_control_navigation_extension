@echo off
rem 起一个专用服务端做冒烟测试（需要 run/eula.txt 里 eula=true，以及 run/mods 里的运行时依赖）
cd /d "%~dp0.."
call gradlew.bat runServer --console=plain
