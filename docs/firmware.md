# Firmware (Arduino IDE)

O sketch fica em [`firmware/goti/goti.ino`](../firmware/goti/goti.ino).

## Requisitos

- Arduino IDE 2.x
- Pacote de placas **esp32 by Espressif Systems**, versão **3.x** (Gerenciador de Placas). O CI compila com a 3.2.0. Na 4.0.0 o `BLEDevice.h` não está no pacote e o sketch não compila.
- Bibliotecas **Adafruit GFX Library** e **Adafruit SSD1306** (Gerenciador de Bibliotecas). A Adafruit BusIO vem como dependência.
- No pacote 3.x, o suporte a Bluetooth BLE já vem junto.

## Gravando

1. Abra `firmware/goti/goti.ino`.
2. Em **Ferramentas > Placa**, escolha **ESP32C3 Dev Module**.
3. Em **Ferramentas > USB CDC On Boot**, escolha **Enabled**.
4. Selecione a porta e envie o sketch.
5. Se a porta não aparecer, segure o botão **BOOT**, conecte o USB e solte.
6. Depois do envio, aperte o botão **RST** da placa.

## Configuração

As constantes ficam no início do arquivo:

| Constante | Padrão | Função |
| --- | --- | --- |
| `OLED_ADDR` | `0x3C` | Endereço I2C do display |
| `SDA_PIN` | `8` | Pino SDA |
| `SCL_PIN` | `9` | Pino SCL |
| `SCREEN_WIDTH` / `SCREEN_HEIGHT` | `128` / `64` | Resolução do display |

O nome BLE anunciado pela placa é `C3-Musica`. Ele é o mesmo usado pelo app e pelo script do PC, então só o altere nos três lugares ao mesmo tempo. Veja [protocolo BLE](protocol.md).

## Comportamento

- **Com música:** tela com título (rolagem), artista, barra de progresso, ícone de play/pause e barras de onda.
- **Sem música:** rosto com dois olhos. Com o app conectado, o humor vem do celular. Sem o app, a ESP32 troca de emoção sozinha.
- **Pergunta para a IA:** mostra "Pensando..." e depois a resposta com rolagem.
