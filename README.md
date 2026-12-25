English | [简体中文](README_zh_CN.md)

# AsteriskMETA

Android Mihomo/Meow GUI client.

## Google Play

AsteriskMETA is now available for testing on Google Play (Mihomo only). [Join the test group](https://groups.google.com/g/asterisk4magisk) first, then [sign up on Google Play](https://play.google.com/apps/testing/org.asterisk.zcc.ameta).

## Telegram Channel

[Asterisk4Magisk](https://t.me/Asterisk4Magisk)

## Proxy Cores

- Each APK bundles one proxy core; release APKs with the `-meow` suffix bundle Meow.
- Both builds share the package name; installing one over the other switches the proxy core.

## Run Modes

### VPN Service

- Works without root permission.
- Uses Android `VpnService`.

### TPROXY(ROOT)

- Runs the proxy core executable directly with libsu.
- Uses iptables and policy routing for transparent proxy traffic.

### TUN(ROOT)

- Mihomo build only.
- Runs the proxy core executable directly with libsu.
- Uses `auto-route` and `auto-redirect` in the Mihomo TUN inbound to manage routing.

### TUN2SOCKS(ROOT)

- Runs the proxy core executable directly with libsu.
- Uses `hev-socks5-tunnel` to create a TUN device and send traffic to the proxy core SOCKS5 inbound.

### BPF2SOCKS(ROOT)

- Runs the proxy core executable directly with libsu.
- Uses `bpf2socks` to capture traffic and send it to the proxy core SOCKS5 inbound.
- Availability depends on eBPF support in the device kernel.

### asteriskd

- Watches local IPv4/IPv6 addresses and tethering interfaces, then refreshes the relevant iptables rules or BPF maps.
- Cleans up networking rules owned by the active ROOT mode when the service stops.

## Enhancement Module

[AsteriskEnhance](https://github.com/Asterisk4Magisk/AsteriskEnhance) is an optional module that routes system DNS according to the application list and isolates resolver caches. It requires ROOT and Zygisk Next and supports TPROXY, TUN2SOCKS, and BPF2SOCKS. Enable **Application list enhancement** in settings and follow the installation prompts; reboot after installation or updates.

## Resource Files

- Resource files are stored in the app-private `files/clash` directory.
- Custom resources can be added or replaced locally and updated from configured URLs.

## Broadcast Control

Enable **Broadcast Control** in settings, then send an explicit broadcast to the receiver below. Actions use the `org.asterisk.zcc.ameta.action.` prefix.

| Operation | Action suffix |
| --- | --- |
| Start proxy | `PROXY_START` |
| Stop proxy | `PROXY_STOP` |
| Toggle proxy | `PROXY_TOGGLE` |
| Update all URL subscriptions | `SUBSCRIPTION_UPDATE` |
| Cancel broadcast subscription update | `SUBSCRIPTION_UPDATE_CANCEL` |
| Update all resources | `RESOURCE_UPDATE` |
| Cancel resource updates | `RESOURCE_UPDATE_CANCEL` |

```sh
adb shell am broadcast -n org.asterisk.zcc.ameta/features.automation.BroadcastControlReceiver -a org.asterisk.zcc.ameta.action.SUBSCRIPTION_UPDATE
```

Subscription updates skip local entries; cancellation preserves completed results and scheduled update settings. Resources use the current Resource Management configuration; resource cancellation also clears its shared queue. Repeated update commands of the same kind are merged while running.

Updates run in the background without starting the proxy. Broadcast delivery does not mean the update has finished; check the `BroadcastControl` app logs for results.

## Development

Initialize submodules before building:

```bash
git submodule update --init --recursive
```

Open the project root in Android Studio, or build it with Gradle wrapper:

```powershell
.\gradlew.bat assembleDebug
```

On macOS or Linux:

```bash
./gradlew assembleDebug
```

The build downloads the pinned AndroidLibClashLite AAR, builds the native submodules, and produces ABI split APKs plus a universal APK.

Debug builds carry the application id `org.asterisk.zcc.ameta.debug` and a DEV-badged launcher icon (`app/src/debug/res`), so a debug build installs alongside a release build.

Use `-Pcore=meow` for the Meow build, default is `-Pcore=mihomo`.

The Android NDK version is pinned by `ProjectConfig.NDK_VERSION` in [`buildSrc/src/main/kotlin/BuildConfig.kt`](buildSrc/src/main/kotlin/BuildConfig.kt). Install that version through SDK Manager.

## License

[GPL-3.0](LICENSE)

## Credits

- [@MetaCubeX/mihomo](https://github.com/MetaCubeX/mihomo)
- [@meow-rs/meow-rs](https://github.com/meow-rs/meow-rs)
- [@MetaCubeX/ClashMetaForAndroid](https://github.com/MetaCubeX/ClashMetaForAndroid)
- [@Asterisk4Magisk/AndroidLibClashLite](https://github.com/Asterisk4Magisk/AndroidLibClashLite)
- [@heiher/hev-socks5-tunnel](https://github.com/heiher/hev-socks5-tunnel)
- [@topjohnwu/libsu](https://github.com/topjohnwu/libsu)
- [@android/material3](https://developer.android.com/develop/ui/compose/designsystems/material3)
- [@MetaCubeX/meta-rules-dat](https://github.com/MetaCubeX/meta-rules-dat)
- [@mayaxcn/china-ip-list](https://github.com/mayaxcn/china-ip-list)
- [@xchacha20-poly1305/husi](https://github.com/xchacha20-poly1305/husi)
