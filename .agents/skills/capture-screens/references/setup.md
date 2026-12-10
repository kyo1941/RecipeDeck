# 撮るための環境を作る

2026-12-10 時点の Mac mini の構成。
版を変えたときは、ここも直す。

## 共通

- `ffmpeg`：動画を縮める・コマを並べるのに使う。`brew install ffmpeg`

## Android

- JDK：OpenJDK 21
- Android CLI：1.1.17123800。`~/Library/Android/sdk/cmdline-tools/latest/bin/android` にある
- AVD：`Pixel_9_Pro`
  - 端末の定義：`pixel_9_pro`
  - システムイメージ：`system-images;android-36;google_apis_playstore;arm64-v8a`（API 36、Google Play あり、arm64）
  - RAM 2048MB、データ領域 6GB
  - 作り方：

    ```sh
    sdkmanager "system-images;android-36;google_apis_playstore;arm64-v8a"
    avdmanager create avd -n Pixel_9_Pro -k "system-images;android-36;google_apis_playstore;arm64-v8a" -d pixel_9_pro
    ```

- API 36 では描画がソフトウェア（SwiftShader）になり、動きが重い。操作の後は画面が変わるのを待ってから次を押す

## iOS

- Xcode 27.1
- シミュレータ：iPhone 18 Pro、iOS 27.0
  - キーボードは英語だけにしてある。AXe で打つときは `--layout us` を付ける（付けないと入力を拒まれた）
- AXe：2.2.0。`brew install cameroncooke/axe/axe`
