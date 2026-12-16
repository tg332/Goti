<div align="center">

# Goti

**Uma tela de música e um rostinho expressivo para a ESP32-C3, controlados por um app Android com IA local.**

[![CI](https://github.com/tg332/Goti/actions/workflows/ci.yml/badge.svg)](https://github.com/tg332/Goti/actions/workflows/ci.yml)
[![Licença: MIT](https://img.shields.io/badge/licen%C3%A7a-MIT-blue.svg)](LICENSE)
[![Plataforma: ESP32-C3](https://img.shields.io/badge/firmware-ESP32--C3-red.svg)](docs/firmware.md)
[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84.svg)](docs/android.md)
[![Release](https://img.shields.io/github/v/release/tg332/Goti?label=release)](https://github.com/tg332/Goti/releases)

**Português** · [English](README.en.md)

</div>

O Goti liga uma **ESP32-C3 Super Mini** a um **display OLED SSD1306** e mostra a música que está tocando (nome, artista, barra de progresso e ondas que seguem o som). Quando não há música, a tela vira um rosto com dois olhos redondos que expressam emoções. O app Android decide o humor com uma **rede neural pulsada** própria ou com uma **IA local** (Gemma, rodando no próprio celular), e também responde perguntas que aparecem com rolagem no OLED.

Tudo roda localmente: sem nuvem, sem conta e sem internet.

![Arquitetura do Goti](docs/images/architecture.svg)

## Recursos

- **Tela de música:** título com rolagem, artista, barra de progresso com bolinha, ícone de play/pause e 25 barras de onda que seguem o áudio real e param quando a música pausa.
- **Olhos expressivos:** 10 emoções (neutro, feliz, triste, bravo, surpreso, sonolento, curioso, brincalhão, tonto e apaixonado), exibidas quando não há player ativo.
- **Humor em três modos**, escolhidos no app:
  - **Rede neural** (padrão): o `CerebroPet` reage à música, à energia do som, à novidade, ao horário, à bateria baixa, a cutucadas, a carinhos e a perguntas, e tem tédio, carência, cansaço e frustração. Aprende com carinho e guarda o estado no celular.
  - **IA local:** o Gemma decide o humor a cada 30 s.
  - **Desligado:** a ESP32 troca de emoção sozinha.
- **Perguntas para a IA:** digite no app, a resposta é gerada no celular e aparece no OLED.
- **App Android em Kotlin:** leitura da mídia por Notification Listener, espectro de áudio, reconexão BLE automática e prévia animada dos olhos na tela do celular.
- **Script para Windows (opcional):** envia a mídia do PC e as barras de onda (captura WASAPI) pelo mesmo protocolo BLE.

## Como funciona

| Parte | Pasta | Tecnologia |
| --- | --- | --- |
| Firmware | [`firmware/goti`](firmware/goti) | Arduino (ESP32), Adafruit GFX + SSD1306, BLE |
| App Android | [`android/`](android) | Kotlin, BLE GATT, LiteRT-LM (Gemma 3 1B) |
| Script do PC | [`pc/`](pc) | Python, bleak, WinRT, PyAudioWPatch |

A ESP32 é um servidor BLE e aceita **uma conexão por vez**: com o PC conectado o celular não conecta, e vice-versa. O protocolo está descrito em [docs/protocol.md](docs/protocol.md).

## Hardware

- ESP32-C3 Super Mini
- Display OLED SSD1306 128x64, I2C (endereço `0x3C`)
- 4 fios

| OLED | ESP32-C3 Super Mini |
| --- | --- |
| VCC | 3V3 |
| GND | GND |
| SDA | GPIO 8 |
| SCL | GPIO 9 |

Se na sua montagem funcionou o GPIO 5 e 6, troque `SDA_PIN` e `SCL_PIN` no firmware. Detalhes em [docs/hardware.md](docs/hardware.md).

## Início rápido

1. **Monte o hardware** conforme a tabela acima.
2. **Grave o firmware** com a Arduino IDE: [docs/firmware.md](docs/firmware.md).
3. **Instale o app:** baixe o `Goti.apk` na página de [Releases](https://github.com/tg332/Goti/releases) ou compile o projeto seguindo [docs/android.md](docs/android.md).
4. **Primeiro uso no app:** libere o acesso às notificações para o Goti, aceite as permissões de Bluetooth e áudio e toque em *Procurar a ESP32 agora*. Quando o status mostrar *Conectado*, toque uma música.
5. **IA local (opcional):** baixe o modelo `gemma3-1b-it-int4.litertlm` e selecione-o no app. Veja [docs/android.md](docs/android.md#ia-local).

Quem prefere usar o PC no lugar do celular encontra o passo a passo em [docs/pc-script.md](docs/pc-script.md).

## Estrutura do repositório

```
Goti/
├── android/              Código-fonte do app Android (Kotlin)
│   └── app/src/main/
├── firmware/goti/        Sketch Arduino da ESP32-C3
├── pc/                   Script Python para Windows
├── docs/                 Guias, protocolo BLE e solução de problemas
├── .github/              Workflows de CI e modelos de issue e PR
├── CHANGELOG.md
├── CONTRIBUTING.md
├── SECURITY.md
└── LICENSE
```

## Documentação

- [Hardware e ligação](docs/hardware.md)
- [Firmware](docs/firmware.md)
- [App Android](docs/android.md)
- [Script do Windows](docs/pc-script.md)
- [Protocolo BLE](docs/protocol.md)
- [Arquitetura](docs/architecture.md)
- [Solução de problemas](docs/troubleshooting.md)

## Suporte

Para dúvidas e ideias, use as **Discussions** do repositório. Abra uma **issue** apenas para bugs, informando o modelo do celular e a versão do Android, o modelo da placa, a versão do pacote `esp32` e o log da Arduino IDE ou do Logcat. Veja também o [guia de contribuição](CONTRIBUTING.md).

## Licença

Distribuído sob a licença MIT. Consulte o arquivo [LICENSE](LICENSE).

O modelo Gemma não faz parte deste repositório e tem licença própria, que você aceita ao baixá-lo no Hugging Face.
