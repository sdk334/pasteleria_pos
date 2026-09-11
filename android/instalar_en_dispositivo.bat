@echo off
setlocal EnableDelayedExpansion
chcp 65001 >nul
title Rosticeria POS - Compilar e Instalar APK en Dispositivo

echo ======================================================================
echo          ROSTICERIA POS - INSTALADOR EN DISPOSITIVO ANDROID
echo ======================================================================
echo.

REM 1. Ubicar la carpeta del proyecto Android y normalizar rutas
set "SCRIPT_DIR=%~dp0"
if "%SCRIPT_DIR:~-1%"=="\" set "SCRIPT_DIR=%SCRIPT_DIR:~0,-1%"

if exist "%SCRIPT_DIR%\android\build.gradle.kts" (
    set "ANDROID_DIR=%SCRIPT_DIR%\android"
) else if exist "%SCRIPT_DIR%\build.gradle.kts" (
    set "ANDROID_DIR=%SCRIPT_DIR%"
) else (
    echo [ERROR] No se encontro la carpeta del proyecto Android.
    echo Asegurate de ejecutar este script dentro del proyecto Rosticeria POS.
    echo.
    pause
    exit /b 1
)

REM 2. Ubicar Java (Android Studio JBR)
if exist "C:\Program Files\Android\Android Studio\jbr" (
    set "JAVA_HOME=C:\Program Files\Android\Android Studio\jbr"
    set "PATH=C:\Program Files\Android\Android Studio\jbr\bin;!PATH!"
)

REM 3. Ubicar Android SDK y ADB
set "ADB_EXE="

if defined ANDROID_HOME (
    if exist "%ANDROID_HOME%\platform-tools\adb.exe" (
        set "ADB_EXE=%ANDROID_HOME%\platform-tools\adb.exe"
    )
)
if not defined ADB_EXE if defined ANDROID_SDK_ROOT (
    if exist "%ANDROID_SDK_ROOT%\platform-tools\adb.exe" (
        set "ADB_EXE=%ANDROID_SDK_ROOT%\platform-tools\adb.exe"
        set "ANDROID_HOME=%ANDROID_SDK_ROOT%"
    )
)
if not defined ADB_EXE (
    if exist "%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe" (
        set "ADB_EXE=%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe"
        set "ANDROID_HOME=%LOCALAPPDATA%\Android\Sdk"
    ) else if exist "C:\Users\%USERNAME%\AppData\Local\Android\Sdk\platform-tools\adb.exe" (
        set "ADB_EXE=C:\Users\%USERNAME%\AppData\Local\Android\Sdk\platform-tools\adb.exe"
        set "ANDROID_HOME=C:\Users\%USERNAME%\AppData\Local\Android\Sdk"
    ) else if exist "C:\Users\sdk\AppData\Local\Android\Sdk\platform-tools\adb.exe" (
        set "ADB_EXE=C:\Users\sdk\AppData\Local\Android\Sdk\platform-tools\adb.exe"
        set "ANDROID_HOME=C:\Users\sdk\AppData\Local\Android\Sdk"
    ) else (
        where adb >nul 2>&1
        if !ERRORLEVEL! EQU 0 (
            set "ADB_EXE=adb"
        )
    )
)

if not defined ADB_EXE (
    echo [ERROR] No se encontro adb.exe en el Android SDK ni en el PATH del sistema.
    echo Ruta buscada: %LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe
    echo.
    pause
    exit /b 1
)

if defined ANDROID_HOME (
    set "PATH=%ANDROID_HOME%\platform-tools;!PATH!"
)

REM 4. Ubicar Gradle
set "GRADLE_BAT="
if exist "C:\Users\sdk\.gradle\wrapper\dists\gradle-9.4.1-bin\arn2x92ynaizyzdaamcbpbhtj\gradle-9.4.1\bin\gradle.bat" (
    set "GRADLE_BAT=C:\Users\sdk\.gradle\wrapper\dists\gradle-9.4.1-bin\arn2x92ynaizyzdaamcbpbhtj\gradle-9.4.1\bin\gradle.bat"
) else if exist "!ANDROID_DIR!\compilar.bat" (
    set "GRADLE_BAT=!ANDROID_DIR!\compilar.bat"
) else if exist "!ANDROID_DIR!\gradlew.bat" (
    set "GRADLE_BAT=!ANDROID_DIR!\gradlew.bat"
)

:BUSCAR_DISPOSITIVOS
echo Buscando dispositivos Android conectados por ADB...
echo.

REM Asegurar que el servidor ADB este activo
"!ADB_EXE!" start-server >nul 2>&1

set DEV_COUNT=0
set UNAUTH_COUNT=0
set OFFLINE_COUNT=0
set "DEV_FILE=%TEMP%\adb_dev_list_%RANDOM%.txt"
"!ADB_EXE!" devices -l > "%DEV_FILE%" 2>&1

for /f "usebackq tokens=1,2,*" %%A in ("%DEV_FILE%") do (
    if "%%B"=="device" (
        set /a DEV_COUNT+=1
        set "DEV_SERIAL_!DEV_COUNT!=%%A"
        set "DEV_MODEL_!DEV_COUNT!=Dispositivo Android"
        
        for %%W in (%%C) do (
            set "TOKEN=%%W"
            if "!TOKEN:~0,6!"=="model:" (
                set "DEV_MODEL_!DEV_COUNT!=!TOKEN:~6!"
            )
        )
    ) else if "%%B"=="unauthorized" (
        set /a UNAUTH_COUNT+=1
        set "UNAUTH_SERIAL_!UNAUTH_COUNT!=%%A"
    ) else if "%%B"=="offline" (
        set /a OFFLINE_COUNT+=1
        set "OFFLINE_SERIAL_!OFFLINE_COUNT!=%%A"
    )
)
if exist "%DEV_FILE%" del /q "%DEV_FILE%" >nul 2>&1

if !DEV_COUNT! GTR 0 goto DISPOSITIVOS_ENCONTRADOS

:SIN_DISPOSITIVOS
echo ======================================================================
echo [AVISO] No se detecto ningun dispositivo Android listo para instalar.
echo ======================================================================
echo.

if !UNAUTH_COUNT! GTR 0 (
    echo ======================================================================
    echo [ALERTA] Se detecto un dispositivo pero NO ESTA AUTORIZADO:
    for /l %%I in (1,1,!UNAUTH_COUNT!) do (
        echo   - Serial: !UNAUTH_SERIAL_%%I! (unauthorized)
    )
    echo.
    echo Pasos obligatorios en tu tablet/telefono:
    echo   1. Desbloquea la pantalla de tu dispositivo.
    echo   2. Veras una ventana que dice: "Permitir depuracion por USB?".
    echo   3. Marca la casilla "Permitir siempre desde esta computadora".
    echo   4. Pulsa "Aceptar" o "Permitir".
    echo ======================================================================
    echo.
)

if !OFFLINE_COUNT! GTR 0 (
    echo [ALERTA] Dispositivo en estado OFFLINE. Desconecta y reconecta el USB.
    echo.
)

echo Pasos generales para conectar la tablet o telefono:
echo   1. Conecta el dispositivo a la PC mediante cable USB de datos.
echo   2. En la tablet entra a: Ajustes -^> Opciones de desarrollador.
echo   3. Activa: 'Depuracion por USB'.
echo   4. En la tablet autoriza la conexion de la computadora.
echo.
echo Opciones:
echo   [R] Reintentar busqueda de dispositivos
echo   [C] Conectar por red WiFi ADB (ej. 192.168.1.50:5555)
echo   [K] Reiniciar servidor ADB (Kill y Start)
echo   [S] Salir
echo.
set /p "OPC_SIN_DEV=Elige una opcion (R/C/K/S) [R]: "
if "!OPC_SIN_DEV!"=="" set "OPC_SIN_DEV=R"
if /i "!OPC_SIN_DEV!"=="R" (
    cls
    goto BUSCAR_DISPOSITIVOS
)
if /i "!OPC_SIN_DEV!"=="C" (
    echo.
    set /p "IP_PORT=Ingresa IP:PUERTO del dispositivo (ej. 192.168.1.100:5555): "
    "!ADB_EXE!" connect !IP_PORT!
    echo.
    goto BUSCAR_DISPOSITIVOS
)
if /i "!OPC_SIN_DEV!"=="K" (
    echo.
    echo Reiniciando servidor ADB...
    "!ADB_EXE!" kill-server >nul 2>&1
    "!ADB_EXE!" start-server >nul 2>&1
    echo Listo. Servidor reiniciado.
    timeout /t 2 >nul
    cls
    goto BUSCAR_DISPOSITIVOS
)
exit /b 0

:DISPOSITIVOS_ENCONTRADOS
echo ======================================================================
echo Dispositivos Android detectados (!DEV_COUNT!):
echo ======================================================================
for /l %%I in (1,1,!DEV_COUNT!) do (
    echo   [%%I] Serial: !DEV_SERIAL_%%I!  ^|  Modelo: !DEV_MODEL_%%I!
)
echo ======================================================================
echo.

if !DEV_COUNT! EQU 1 (
    echo Dispositivo unico detectado. Seleccionando automaticamente [1]...
    set "SEL_IDX=1"
) else (
    set /p "SEL_IDX=Ingresa el numero del dispositivo deseado (1 a !DEV_COUNT!): "
)

if not defined DEV_SERIAL_%SEL_IDX% (
    echo.
    echo [ERROR] Opcion invalida seleccionada.
    echo.
    goto BUSCAR_DISPOSITIVOS
)

set "TARGET_SERIAL=!DEV_SERIAL_%SEL_IDX%!"
set "TARGET_MODEL=!DEV_MODEL_%SEL_IDX%!"

echo.
echo ======================================================================
echo  DISPOSITIVO DESTINO: !TARGET_SERIAL! (!TARGET_MODEL!)
echo ======================================================================
echo.

REM 5. Compilar APK con Gradle
echo ======================================================================
echo [FASE 1/2] COMPILANDO APK DE ROSTICERIA POS...
echo ======================================================================
echo Proyecto: "!ANDROID_DIR!"
echo.

cd /d "!ANDROID_DIR!"

if exist "compilar.bat" (
    call compilar.bat assembleDebug
) else if defined GRADLE_BAT (
    call "!GRADLE_BAT!" assembleDebug
) else (
    call gradlew.bat assembleDebug
)

set BUILD_STATUS=%ERRORLEVEL%

if %BUILD_STATUS% NEQ 0 (
    echo.
    echo ======================================================================
    echo [ERROR] La compilacion de Gradle fallo con codigo: %BUILD_STATUS%
    echo ======================================================================
    echo.
    pause
    exit /b %BUILD_STATUS%
)

set "APK_FILE=!ANDROID_DIR!\app\build\outputs\apk\debug\app-debug.apk"
if not exist "!APK_FILE!" (
    echo.
    echo [ERROR] No se encontro el APK generado en:
    echo "!APK_FILE!"
    echo.
    pause
    exit /b 1
)

echo.
echo [EXITO] APK compilado correctamente:
echo "!APK_FILE!"
echo.

REM 6. Instalar APK en el dispositivo seleccionado
echo ======================================================================
echo [FASE 2/2] INSTALANDO EN !TARGET_SERIAL! (!TARGET_MODEL!)...
echo ======================================================================
echo.

"!ADB_EXE!" -s !TARGET_SERIAL! install -r -d "!APK_FILE!"

if %ERRORLEVEL% NEQ 0 (
    echo.
    echo [AVISO] La instalacion rapida fallo. Reintentando instalacion limpia...
    "!ADB_EXE!" -s !TARGET_SERIAL! uninstall com.rosticeria.pos >nul 2>&1
    "!ADB_EXE!" -s !TARGET_SERIAL! install -r "!APK_FILE!"
)

if %ERRORLEVEL% NEQ 0 (
    echo.
    echo ======================================================================
    echo [ERROR] No se pudo instalar el APK en el dispositivo !TARGET_SERIAL!.
    echo ======================================================================
    echo.
    pause
    exit /b 1
)

echo.
echo ======================================================================
echo  APLICACION INSTALADA EXITOSAMENTE EN !TARGET_MODEL! (!TARGET_SERIAL!)
echo ======================================================================
echo.

REM 7. Preguntar si desea abrir la aplicacion
set /p "LANZAR=Deseas abrir Rosticeria POS en el dispositivo ahora? (S/N) [S]: "
if "!LANZAR!"=="" set "LANZAR=S"
if /i "!LANZAR!"=="S" (
    echo.
    echo Iniciando com.rosticeria.pos/.MainActivity...
    "!ADB_EXE!" -s !TARGET_SERIAL! shell am start -n com.rosticeria.pos/.MainActivity
    echo.
    echo [OK] Rosticeria POS iniciada en la pantalla de la tablet!
)

echo.
echo ======================================================================
echo Proceso finalizado exitosamente.
echo ======================================================================
echo.
pause
exit /b 0
