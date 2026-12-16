# Hardware e ligação

## Lista de materiais

| Item | Observação |
| --- | --- |
| ESP32-C3 Super Mini | Placa principal, com BLE |
| Display OLED SSD1306 128x64 | Interface I2C, 4 pinos (VCC, GND, SDA, SCL) |
| Cabo USB-C | Para gravar o firmware e alimentar a placa |
| Fios jumper | 4 fios |

## Ligação

| OLED | ESP32-C3 Super Mini |
| --- | --- |
| VCC | 3V3 |
| GND | GND |
| SDA | GPIO 8 |
| SCL | GPIO 9 |

O endereço I2C do display no firmware é `0x3C` (`OLED_ADDR`). Alguns módulos usam `0x3D`.

## Trocando os pinos ou o endereço

No topo de [`firmware/goti/goti.ino`](../firmware/goti/goti.ino):

```cpp
#define OLED_ADDR 0x3C
#define SDA_PIN 8
#define SCL_PIN 9
```

Se na sua montagem o display só funcionou nos GPIO 5 (SDA) e 6 (SCL), altere `SDA_PIN` e `SCL_PIN` e grave de novo.

Se o display não acender, confira primeiro o endereço (`0x3C` ou `0x3D`) e a ordem dos fios. Veja também [solução de problemas](troubleshooting.md).
