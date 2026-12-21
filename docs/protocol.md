# Protocolo BLE

A ESP32-C3 é um servidor GATT. O app Android e o script do Windows são clientes e usam exatamente o mesmo protocolo. Os UUIDs são definidos em `firmware/goti/goti.ino`, `android/.../BleClient.kt` e `pc/goti_pc.py`, e precisam ser iguais nos três.

| Item | Valor |
| --- | --- |
| Nome anunciado | `C3-Musica` |
| Serviço | `7a3b0001-5c2e-4d9a-9b1f-0e2d6c4a8f10` |
| Texto da música | `7a3b0002-5c2e-4d9a-9b1f-0e2d6c4a8f10` |
| Barras de onda | `7a3b0003-5c2e-4d9a-9b1f-0e2d6c4a8f10` |
| IA e emoção | `7a3b0004-5c2e-4d9a-9b1f-0e2d6c4a8f10` |

Apenas **uma conexão por vez** é aceita.

## Texto da música (`7a3b0002`)

Texto UTF-8:

```
estado|posicaoMs|duracaoMs|titulo|artista
```

`estado` é `1` (tocando) ou `0` (parado). A ESP32 conta o tempo sozinha entre uma mensagem e outra a partir de `posicaoMs`. Uma `duracaoMs` igual a `0` significa duração desconhecida.

## Barras de onda (`7a3b0003`)

25 bytes, um por barra, do grave ao agudo. Cada byte vale `1 + altura`, com altura de 0 a 249 (portanto 1 a 250), e `0` significa nenhuma barra. Enviado cerca de 20 vezes por segundo.

## IA e emoção (`7a3b0004`)

Primeiro byte de cada mensagem:

| Início | Significado |
| --- | --- |
| `P` | A IA está pensando |
| `S` + texto | Início da resposta (a resposta chega em partes que cabem no MTU) |
| `A` + texto | Continuação da resposta |
| `E` | Fim da resposta |
| `M` + dígito (`0` a `9`) | Define a emoção dos olhos |
| `MX` | Modo sozinho: a ESP32 volta a trocar de emoção por conta própria. O app Goti não envia mais esta mensagem, mas o firmware continua aceitando |

### Emoções

| Código | Emoção |
| --- | --- |
| 0 | neutro |
| 1 | feliz |
| 2 | triste |
| 3 | bravo |
| 4 | surpreso |
| 5 | sonolento |
| 6 | curioso |
| 7 | brincalhão |
| 8 | tonto |
| 9 | apaixonado |

A ordem é a mesma do firmware, do `CerebroPet` e do `OlhosView`.
