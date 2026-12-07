# ============================================================================
# Створює готову програму для Windows: папку з DownloadManager.exe.
# Користувачу не потрібно встановлювати Java: вона вже вкладена в програму.
# Це необов'язковий крок. Без нього програма так само запускається з .jar файлу.
#
# Порядок дій:
#   1. У вкладці Maven в IntelliJ виконайте "clean", потім "package"
#      (з'явиться файл target\DownloadManager-app.jar).
#   2. У терміналі IntelliJ, з кореня проєкту, виконайте:
#        powershell -ExecutionPolicy Bypass -File tools\make-app.ps1
#   3. Результат: папка dist\DownloadManager з файлом DownloadManager.exe.
#
# Скрипт сам шукає JDK з утилітою jpackage: спочатку за змінною JAVA_HOME,
# потім у папці %USERPROFILE%\.jdks (туди IntelliJ ставить JDK).
# Якщо jpackage не знайдено, вкажіть шлях до JDK вручну, наприклад:
#   $env:JAVA_HOME = "C:\Users\space\.jdks\ms-25.0.4.1"
#
# Запуск через .jar залишається доступним, скрипт його не замінює:
#   java -jar target\DownloadManager-app.jar
# Копія jar-файлу також кладеться в папку dist поруч із програмою.
#
# ВАЖЛИВО: цей файл має бути збережений у кодуванні UTF-8 з BOM, інакше
# Windows PowerShell зіпсує українські літери й скрипт не запуститься.
# ============================================================================

$ErrorActionPreference = "Stop"

# Переходимо в корінь проєкту (папка над tools), щоб відносні шляхи працювали,
# з якої б папки не запустили скрипт.
Set-Location (Split-Path -Parent $PSScriptRoot)

# --- 1. Перевіряємо, що jar-файл уже зібраний ---------------------------------
$jar = "target\DownloadManager-app.jar"
if (-not (Test-Path $jar)) {
    throw "Not found: $jar. Run 'clean' and then 'package' in the Maven tab first."
}

# --- 2. Шукаємо jpackage (утиліта з JDK, яка створює .exe) ---------------------
$jpackage = $null

# 2а. За змінною JAVA_HOME
if ($env:JAVA_HOME) {
    $candidate = Join-Path $env:JAVA_HOME "bin\jpackage.exe"
    if (Test-Path $candidate) { $jpackage = $candidate }
}

# 2б. У папці .jdks (звідти IntelliJ бере завантажені JDK), береться найновіший
if (-not $jpackage) {
    $jdksDir = Join-Path $env:USERPROFILE ".jdks"
    if (Test-Path $jdksDir) {
        $found = Get-ChildItem $jdksDir -Directory |
            Sort-Object Name -Descending |
            ForEach-Object { Join-Path $_.FullName "bin\jpackage.exe" } |
            Where-Object { Test-Path $_ } |
            Select-Object -First 1
        if ($found) { $jpackage = $found }
    }
}

# 2в. Якщо jpackage вже доступний у PATH
if (-not $jpackage) {
    $inPath = Get-Command jpackage -ErrorAction SilentlyContinue
    if ($inPath) { $jpackage = $inPath.Source }
}

if (-not $jpackage) {
    throw "jpackage not found. Set the JDK path first, for example: `$env:JAVA_HOME = 'C:\Users\space\.jdks\ms-25.0.4.1'. The .jar file still works without it: java -jar $jar"
}
Write-Host "Using jpackage: $jpackage"

# --- 3. Готуємо тимчасову папку зі збіркою -------------------------------------
# (змінну не можна називати $input: це службова змінна PowerShell)
$inputDir = "build\app-input"
Remove-Item $inputDir -Recurse -Force -ErrorAction SilentlyContinue
Remove-Item "dist" -Recurse -Force -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Path $inputDir | Out-Null
Copy-Item $jar $inputDir

# --- 4. Створюємо програму з .exe та вбудованою Java ---------------------------
# --add-modules перелічує частини Java, потрібні програмі (вікна, база даних,
# логи, HTTP-сервер для інтеграції з браузером).
& $jpackage --type app-image `
    --name DownloadManager `
    --input $inputDir `
    --main-jar DownloadManager-app.jar `
    --main-class com.example.Main `
    --dest dist `
    --add-modules java.desktop,java.sql,java.logging,java.naming,jdk.httpserver,jdk.unsupported

if ($LASTEXITCODE -ne 0) {
    throw "jpackage failed with exit code $LASTEXITCODE."
}

# --- 5. Кладемо поруч копію .jar (запасний варіант для тих, у кого є Java) -----
Copy-Item $jar "dist\"

Write-Host ""
Write-Host "Done."
Write-Host "  Program: dist\DownloadManager\DownloadManager.exe"
Write-Host "  Jar:     dist\DownloadManager-app.jar"
