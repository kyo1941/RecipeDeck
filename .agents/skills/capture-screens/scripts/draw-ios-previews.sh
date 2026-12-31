#!/bin/bash
# 使い方: draw-ios-previews.sh <出力先> <Preview の fqn>...
set -euo pipefail

die() { echo "STOP: $*" >&2; exit 1; }

[ $# -ge 2 ] || die "使い方: draw-ios-previews.sh <出力先> <Preview の fqn>..."
mkdir -p "$1"
OUT=$(cd "$1" && pwd)
shift

ROOT=$(git rev-parse --show-toplevel)
cd "$ROOT"
SRC=shared/ui/src/commonMain/kotlin
TEST=shared/ui/src/iosTest/kotlin/com/example/recipedeck/ui/DrawIosPreviewsTest.kt
OPENED=()
[ ! -e "$TEST" ] || die "$TEST が残っている。前の実行が途中で止まっていないかを確かめて消す"

restore() {
  local opened
  # 描く間に同じファイルが編集されても消さないように、控えを書き戻さず、外した private だけを戻す
  for opened in ${OPENED[@]+"${OPENED[@]}"}; do
    sed -i '' -E "s/^internal fun ${opened##*:}\(\)/private fun ${opened##*:}()/" "${opened%:*}"
  done
  rm -f "$TEST"
}
trap restore EXIT
trap 'exit 130' INT TERM

calls=""
drawn=" "
for fqn in "$@"; do
  name=${fqn##*.}
  file_class=${fqn%.*}
  package=${file_class%.*}
  file="$SRC/$(echo "$package" | tr . /)/$(basename "${file_class##*.}" Kt).kt"
  [ -f "$file" ] || die "$fqn のファイルがない（${file}）"
  grep -qE "^(private |internal )?fun $name\(\)" "$file" || die "$file に、引数のない Preview の $name がない"

  [[ "$drawn" != *" $name "* ]] || die "$name が2つある。画像の名前が重なるので、分けて描く"
  drawn+="$name "

  # private の Preview は、ほかのファイルのテストから呼べない
  if grep -q "^private fun $name()" "$file"; then
    OPENED+=("$file:$name")
    sed -i '' -E "s/^private fun $name\(\)/internal fun $name()/" "$file"
  fi
  calls+="        draw(\"$name\") { $package.$name() }"$'\n'
done

cat > "$TEST" <<KOTLIN
@file:OptIn(ExperimentalTestApi::class, ExperimentalForeignApi::class, InternalComposeUiApi::class)
@file:Suppress("DEPRECATION")

package com.example.recipedeck.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.LocalSystemTheme
import androidx.compose.ui.SystemTheme
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import org.jetbrains.skia.Image
import platform.posix.fclose
import platform.posix.fopen
import platform.posix.fwrite
import kotlin.test.Test

class DrawIosPreviewsTest {
    @Test
    fun drawAll() {
$calls    }

    private fun draw(name: String, preview: @Composable () -> Unit) {
        for (theme in listOf(SystemTheme.Light, SystemTheme.Dark)) {
            runSkikoComposeUiTest(size = Size(WIDTH * SCALE, HEIGHT * SCALE), density = Density(SCALE)) {
                mainClock.autoAdvance = false
                setContent { CompositionLocalProvider(LocalSystemTheme provides theme, content = preview) }
                mainClock.advanceTimeBy(1_000)
                write("$OUT/\$name-\${theme.name.lowercase()}.png", Image.makeFromBitmap(captureToImage().asSkiaBitmap()))
            }
        }
    }

    private fun write(path: String, image: Image) {
        val bytes = checkNotNull(image.encodeToData()).bytes
        val file = checkNotNull(fopen(path, "wb")) { "書けない: \$path" }
        bytes.usePinned { fwrite(it.addressOf(0), 1u, bytes.size.toULong(), file) }
        fclose(file)
    }

    private companion object {
        const val WIDTH = 402f
        const val HEIGHT = 874f
        const val SCALE = 2f
    }
}
KOTLIN

./gradlew --console=plain -q :shared:ui:iosSimulatorArm64Test --rerun --tests 'com.example.recipedeck.ui.DrawIosPreviewsTest'
for fqn in "$@"; do
  for theme in light dark; do
    [ -s "$OUT/${fqn##*.}-$theme.png" ] || die "${fqn##*.}-$theme.png が描かれていない"
    echo "$OUT/${fqn##*.}-$theme.png"
  done
done
