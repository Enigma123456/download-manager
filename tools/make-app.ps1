# Необов'язково: збирає папку з DownloadManager.exe, яка містить власну Java.
# Користувачу не потрібно нічого встановлювати: достатньо запустити DownloadManager.exe.
#
# Запуск з кореня проєкту (після mvn clean package):
#   powershell -ExecutionPolicy Bypass -File tools\make-app.ps1
#
# Скрипт використовує jpackage з JDK. Якщо jpackage не в PATH, вкажіть шлях:
#   $env:JAVA_HOME = "C:\Users\<ім'я>\.jdks\ms-25.0.4.1"

$ErrorActionPreference = "Stop"

$jar = "target\DownloadManager-app.jar"
if (-not (Test-Path $jar)) {
    throw "Не знайдено $jar. Спочатку виконайте: mvn clean package"
}

$jpackage = "jpackage"
if ($env:JAVA_HOME) {
    $candidate = Join-Path $env:JAVA_HOME "bin\jpackage.exe"
    if (Test-Path $candidate) { $jpackage = $candidate }
}

$input = "build\app-input"
Remove-Item $input -Recurse -Force -ErrorAction SilentlyContinue
Remove-Item "dist" -Recurse -Force -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Path $input | Out-Null
Copy-Item $jar $input

& $jpackage --type app-image `
    --name DownloadManager `
    --input $input `
    --main-jar DownloadManager-app.jar `
    --main-class com.example.Main `
    --dest dist `
    --add-modules java.desktop,java.sql,java.logging,java.naming,jdk.httpserver,jdk.unsupported

Write-Host "Готово: dist\DownloadManager\DownloadManager.exe"
