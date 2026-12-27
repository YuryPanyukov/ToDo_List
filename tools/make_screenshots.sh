#!/usr/bin/env bash
# ============================================================
# make_screenshots.sh
# Скрипт для снятия трёх скриншотов (1080×2400) с эмулятора Medium_Phone:
#   1) start_screen  — стартовый экран (логотип + название)
#   2) main_menu     — календарь (основное меню)
#   3) create_task   — Bottom Sheet «Новое дело» (создание)
#
# Использует уже существующий AVD Medium_Phone (системный образ
# system-images/android-37.2/google_apis_playstore_ps16k/x86_64,
# разрешение 1080×2400, density 420).
# Эмулятор headless (без окна), без звука, без загрузочной анимации.
# Скриншоты сохраняются в ../screenshots (1080×2400 пикселей).
#
# Примечание: screencap -p записывает PNG в stdout, поэтому
#   "$ADB" shell "screencap -p > /storage/emulated/0/foo.png"
#   может не работать из-за перенаправления. Лучше:
#   "$ADB" shell screencap -p > "$LOCAL_TMP/foo.png"
#   а затем (опционально) pull с эмулятора — но проще сразу
#   сохранить на хосте.
# ============================================================
set -euo pipefail

SDK_DIR="${HOME}/AppData/Local/Android/Sdk"
EMU_DIR="${SDK_DIR}/emulator"
PLATFORM_TOOLS="${SDK_DIR}/platform-tools"
ADB="${PLATFORM_TOOLS}/adb.exe"
EMU="${EMU_DIR}/emulator.exe"

AVD_NAME="Medium_Phone"
SCREENSHOT_OUT="../screenshots"
SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
PYTHON_SCRIPT="${SCRIPT_DIR}/screenshot_helper.py"
mkdir -p "$SCREENSHOT_OUT"

# -------------------------------------------------------
# Функции
# -------------------------------------------------------

wait_for_emulator() {
    echo "[1] Ждём появления эмулятора в adb (до 240 сек)..."
    for i in $(seq 1 240); do
        if "$ADB" devices | grep -q "emulator"; then
            echo "[1] Эмулятор появился в adb."
            return 0
        fi
        sleep 1
    done
    echo "[ERR] Эмулятор не появился в adb за 240 сек."
    return 1
}

# Запуск эмулятора, если он не запущен
ensure_emulator_running() {
    if "$ADB" devices | grep -q "emulator"; then
        echo "[0] Эмулятор '$AVD_NAME' уже запущен (виден в adb)."
        return 0
    fi
    echo "[0] Запускаю эмулятор '$AVD_NAME' (headless, без окна, без звука, без загрузочной анимации)..."
    "$EMU" -avd "$AVD_NAME" \
        -no-boot-anim \
        -no-audio \
        -no-window \
        -memory 2048 \
        -gpu swiftshader_indirect \
        -verbose 2>&1 | tee emulator.log &
    EMU_PID=$!
    wait_for_emulator
    sleep 4  # дополнительно — чтобы система успела инициализироваться
    echo "[0] Эмулятор запущен (pid $EMU_PID, виден в adb)."
}

take_screenshot() {
    # Используем Python-скрипт, который вызывает adb shell screencap -p
    # и сохраняет результат в файл на хосте (обходит проблемы с bash-перенаправлением).
    # $1 — название файла без расширения (например, start_screen)
    # $2 — путь к выходной папке
    local name="$1"
    local outdir="$2"
    local outfile="${outdir}/${name}.png"
    python "$PYTHON_SCRIPT" "$outfile"
    if [ -f "$outfile" ]; then
        echo "[snap] Скриншот сохранён: $outfile (размер: $(stat -c%s "$outfile" 2>/dev/null || stat -f%z "$outfile") байт)"
    else
        echo "[ERR] Не удалось сохранить скриншот $outfile"
        return 1
    fi
}

tap_with_retries() {
    # $1 x, $2 y, [$3 attempts, default 3], [$4 delay сек, default 0.5]
    local x="$1"
    local y="$2"
    local attempts="${3:-3}"
    local delay="${4:-0.5}"
    for ((i=1; i<=attempts; i++)); do
        "$ADB" shell input tap "$x" "$y" 2>/dev/null || true
        sleep "$delay"
    done
}

# -------------------------------------------------------
# Основной сценарий
# -------------------------------------------------------

echo "[0] Список AVD:"
"$EMU" -list-avds
echo ""

if ! "$EMU" -list-avds | grep -q "$AVD_NAME"; then
    echo "[ERR] AVD '$AVD_NAME' не найден."
    exit 1
fi

ensure_emulator_running

# Устанавливаем приложение (если APK изменился)
echo "[2] Устанавливаю app-debug.apk (если нужно)..."
"$ADB" install -r app/build/outputs/apk/debug/app-debug.apk 2>/dev/null || true
sleep 1

echo "[2] Принудительно закрываю приложение перед первым скриншотом."
"$ADB" shell am force-stop code_SyS.todo_list || true
sleep 1

# --------------------------------------------------
# Скриншот 1: стартовый экран
# --------------------------------------------------
echo "[3a] Стартовый экран: запускаю MainActivity."
"$ADB" shell am start -n "code_SyS.todo_list/.MainActivity" -W
sleep 4   # splash 1600 мс + запас
echo "[3a] Делаю скриншот стартового экрана."
take_screenshot start_screen "$SCREENSHOT_OUT"

# --------------------------------------------------
# Скриншот 2: календарь (меню)
# --------------------------------------------------
echo "[3b] Календарь: закрываю активность, запускаю заново."
"$ADB" shell am force-stop code_SyS.todo_list
sleep 1.5

echo "[3b] Запускаю MainActivity (ожидаем онбординг)."
"$ADB" shell am start -n "code_SyS.todo_list/.MainActivity" -W
sleep 4

echo "[3b] Предполагаем, что онбординг загрузился. Нажимаем «Пропустить»."
# Онбординг: кнопка «Пропустить» — TextButton в правом верхнем углу.
# На разрешении 1080x2400 примерно x=900, y=140.
tap_with_retries 900 140 3 0.6

# Ждём закрытия онбординга и появления календаря.
sleep 2.5
sleep 1  # доп. время на Crossfade

echo "[3b] Делаю скриншот календаря (меню)."
take_screenshot main_menu "$SCREENSHOT_OUT"

# --------------------------------------------------
# Скриншот 3: Bottom Sheet «Новое дело» (создание)
# --------------------------------------------------
echo "[3c] Создание: закрываю активность, запускаю MainActivity."
"$ADB" shell am force-stop code_SyS.todo_list
sleep 1
"$ADB" shell am start -n "code_SyS.todo_list/.MainActivity" -W
sleep 4

# Онбординг может показаться снова (флаг ещё не установлен).
echo "[3c] Пропускаем онбординг."
tap_with_retries 900 140 3 0.6
sleep 2.5
sleep 1

# Фаб «Новое дело» — левый нижний угол (FabPosition.Start по спеке §6).
# На разрешении 1080x2400: примерно x=120, y=2100.
echo "[3c] Нажимаем FAB «Новое дело» (левый нижний угол)."
tap_with_retries 120 2100 3 0.4
sleep 1

echo "[3c] Делаю скриншот Bottom Sheet «Новое дело»."
take_screenshot create_task "$SCREENSHOT_OUT"

echo ""
echo "============================================"
echo "Скриншоты готовы в $SCREENSHOT_OUT:"
ls -la "$SCREENSHOT_OUT"
echo "============================================"

echo ""
echo "Эмулятор оставлен работающим. Чтобы остановить: adb emu kill или kill $EMU_PID."
