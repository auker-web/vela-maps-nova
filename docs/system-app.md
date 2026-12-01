# Installing Vela Nova as a system app

Vela Nova runs as a normal app or as an app built into the system image (for example a phone
where it is preinstalled in `/system/app`). This page covers the system image case.

## Which APK

Use the APK for the phone's chip. For the Kyocera E4830 and other keypad phones that run 32-bit
ARM apps, that is the `armeabi-v7a` APK. One `armeabi-v7a` APK covers both Kyocera models Nova
targets:

| Model | Name | Chip | Android | Apps run as |
|---|---|---|---|---|
| E4830 | DuraXE Epic (AT&T) | Qualcomm QM215 (Snapdragon 215), 64-bit Cortex-A53 cores | 10 | 32-bit ARM |
| E4811 | DuraXV Extreme+ (Verizon) | MediaTek Helio A22 (MT6761), 64-bit Cortex-A53 cores | 10 | 32-bit ARM |

Both chips can run 64-bit code, but both phones boot a 32-bit ARM kernel: in Kyocera's published
kernel source the E4830 board config (`kc_defconfig`) and the E4811 board files
(`mt6761-FLARE*`) exist only under `arch/arm`, not `arch/arm64`. A 32-bit kernel runs only 32-bit
apps, so `arm64-v8a` libraries are dead weight there and an `arm64-v8a`-only APK would not
install. To confirm on a phone: `adb shell getprop ro.product.cpu.abilist` should print
`armeabi-v7a,armeabi` with nothing 64-bit. Since 0.5.2958-nova.4 it carries the voice runtime
(`libonnxruntime.so` and `libsherpa-onnx-jni.so`) for 32-bit ARM. Earlier Nova builds left it out,
so a downloaded Vela voice could not play in a 32-bit process. Navigation then stayed silent,
because the app still chose the downloaded voice.

## Where to put it

```
/system/app/VelaNova/VelaNova.apk      (mode 0644, owner root)
```

`/system/app` is enough. Vela asks for no privileged permission, so it does not need
`/system/priv-app` and needs no `privapp-permissions` XML.

The native libraries stay inside the APK (stored uncompressed and page aligned, and the
manifest sets `extractNativeLibs="false"`), and Android loads them from there. There is no need
to copy them to `/system/app/VelaNova/lib/`. If your build process extracts them anyway, extract
all of them for the chip, including `libonnxruntime.so` and `libsherpa-onnx-jni.so`. A partial
`lib/` folder is the most likely way to lose the voice again.

## Checking it

After a reboot:

```
adb shell dumpsys package app.vela.nova | grep -E "codePath|primaryCpuAbi|flags="
```

`flags` should include `SYSTEM`. After choosing and downloading a voice, start a route and look
for these lines:

```
adb logcat -s PiperSynth
PiperSynth: loaded <voice> in ... ms
PiperSynth: spoke ...s audio ...
```

If the runtime is missing for the process's chip, the log says `no sherpa-onnx runtime for ...`
and Vela speaks through the phone's text-to-speech engine instead of staying silent.

## Optional: location permission by default

A system app still asks for location on first use. To grant it ahead of time, a system
integrator can add a default-permissions file, for example
`/system/etc/default-permissions/default-permissions-app.vela.nova.xml`:

```xml
<?xml version="1.0" encoding="utf-8"?>
<exceptions>
    <exception package="app.vela.nova">
        <permission name="android.permission.ACCESS_FINE_LOCATION" fixed="false"/>
        <permission name="android.permission.ACCESS_COARSE_LOCATION" fixed="false"/>
    </exception>
</exceptions>
```

This is not needed for the app or the voice to work.
