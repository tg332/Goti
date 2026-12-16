<div align="center">

# Goti

**A music display and an expressive little face for the ESP32-C3, driven by an Android app with on-device AI.**

[![CI](https://github.com/tg332/Goti/actions/workflows/ci.yml/badge.svg)](https://github.com/tg332/Goti/actions/workflows/ci.yml)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)
[![Platform: ESP32-C3](https://img.shields.io/badge/firmware-ESP32--C3-red.svg)](docs/firmware.md)
[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84.svg)](docs/android.md)
[![Release](https://img.shields.io/github/v/release/tg332/Goti?label=release)](https://github.com/tg332/Goti/releases)

[Português](README.md) · **English**

</div>

Goti connects an **ESP32-C3 Super Mini** to an **SSD1306 OLED** and shows the song that is currently playing (title, artist, progress bar and sound bars that follow the audio). When nothing is playing, the screen turns into a face with two round eyes that express emotions. The Android app picks the mood using its own **spiking neural network** or an **on-device LLM** (Gemma), and can also answer questions that scroll across the OLED.

Everything runs locally: no cloud, no account, no internet.

![Goti architecture](docs/images/architecture.svg)

## Features

- **Music screen:** scrolling title, artist, progress bar with a knob, play/pause icon and 25 audio bars driven by the real audio that stop when playback pauses.
- **Expressive eyes:** 10 emotions (neutral, happy, sad, angry, surprised, sleepy, curious, playful, dizzy, in love) shown when no player is active.
- **Three mood modes**, selected in the app:
  - **Neural network** (default): `CerebroPet` reacts to music, sound energy, novelty, time of day, low battery, pokes, petting and questions, and has boredom, loneliness, tiredness and frustration. It learns from petting and keeps its state on the phone.
  - **Local AI:** Gemma picks the mood every 30 s.
  - **Off:** the ESP32 changes emotions on its own.
- **Ask the AI:** type in the app, the answer is generated on the phone and shown on the OLED.
- **Kotlin Android app:** media reading through a Notification Listener, audio spectrum, automatic BLE reconnection and an animated eye preview on the phone screen.
- **Windows script (optional):** sends the PC's media info and audio bars (WASAPI capture) over the same BLE protocol.

## How it works

| Part | Folder | Technology |
| --- | --- | --- |
| Firmware | [`firmware/goti`](firmware/goti) | Arduino (ESP32), Adafruit GFX + SSD1306, BLE |
| Android app | [`android/`](android) | Kotlin, BLE GATT, LiteRT-LM (Gemma 3 1B) |
| PC script | [`pc/`](pc) | Python, bleak, WinRT, PyAudioWPatch |

The ESP32 is a BLE server and accepts **one connection at a time**: with the PC connected the phone cannot connect, and vice versa. The protocol is described in [docs/protocol.md](docs/protocol.md).

## Hardware

- ESP32-C3 Super Mini
- SSD1306 OLED, 128x64, I2C (address `0x3C`)
- 4 wires

| OLED | ESP32-C3 Super Mini |
| --- | --- |
| VCC | 3V3 |
| GND | GND |
| SDA | GPIO 8 |
| SCL | GPIO 9 |

If GPIO 5 and 6 worked on your build instead, change `SDA_PIN` and `SCL_PIN` in the firmware. See [docs/hardware.md](docs/hardware.md).

## Quick start

1. **Wire the hardware** as shown above.
2. **Flash the firmware** with the Arduino IDE: [docs/firmware.md](docs/firmware.md).
3. **Install the app:** download `Goti.apk` from the [Releases](https://github.com/tg332/Goti/releases) page or build it following [docs/android.md](docs/android.md).
4. **First run:** grant notification access to Goti, accept the Bluetooth and audio permissions and tap *Procurar a ESP32 agora* (search for the ESP32). When the status reads *Conectado*, play a song.
5. **Local AI (optional):** download `gemma3-1b-it-int4.litertlm` and pick it in the app. See [docs/android.md](docs/android.md#ia-local).

To use a Windows PC instead of the phone, follow [docs/pc-script.md](docs/pc-script.md).

> The app interface and the in-depth guides in `docs/` are written in Brazilian Portuguese.

## Repository layout

```
Goti/
├── android/              Android app source (Kotlin)
│   └── app/src/main/
├── firmware/goti/        ESP32-C3 Arduino sketch
├── pc/                   Python script for Windows
├── docs/                 Guides, BLE protocol and troubleshooting
├── .github/              CI workflows and issue/PR templates
├── CHANGELOG.md
├── CONTRIBUTING.md
├── SECURITY.md
└── LICENSE
```

## Support

For questions and ideas use the repository **Discussions**. Open an **issue** only for bugs, and include the phone model and Android version, the board model, the `esp32` core version and the Arduino IDE or Logcat output. See the [contributing guide](CONTRIBUTING.md).

## License

Released under the MIT license. See [LICENSE](LICENSE).

The Gemma model is not part of this repository and has its own license, which you accept when downloading it from Hugging Face.
