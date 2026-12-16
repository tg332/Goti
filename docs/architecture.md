# Arquitetura

![Arquitetura do Goti](images/architecture.svg)

## Firmware

Um único sketch (`firmware/goti/goti.ino`) com três responsabilidades:

- **Servidor BLE (GATT):** recebe música, barras de onda e mensagens da IA. Veja o [protocolo](protocol.md).
- **Renderização:** desenha no SSD1306 com Adafruit GFX. Alterna entre a tela de música, a tela de resposta da IA e os olhos.
- **Estado:** a ESP32 conta o progresso da música sozinha entre uma mensagem e outra e, sem o app, troca de emoção por conta própria.

## App Android

Todos os arquivos usam o pacote `com.example.musicable`.

| Arquivo | Função |
| --- | --- |
| `MainActivity.kt` | Interface do app, montada em código, e fluxo de permissões |
| `MediaService.kt` | `NotificationListenerService` que lê a mídia tocando e envia por BLE |
| `BleClient.kt` | Cliente BLE: escaneamento, conexão, fila de escrita e reconexão automática |
| `EspectroAudio.kt` | Calcula 25 barras de onda com a classe `Visualizer` do Android |
| `IaLocal.kt` | Carrega e executa o modelo `.litertlm` no celular |
| `Consciencia.kt` | Pede à IA local que escolha o humor a cada 30 s |
| `CerebroPet.kt` | Rede neural pulsada (neurônios LIF), em Kotlin puro, sem dependências do Android |
| `CerebroControle.kt` | Liga o `CerebroPet` ao celular: hora, bateria e eventos (música, carinho, cutucada) |
| `OlhosView.kt` | Prévia animada dos olhos na tela do celular |

### O cérebro (`CerebroPet`)

Rede com três camadas:

1. **Sentidos:** 12 canais, cada um com 8 neurônios que disparam ao acaso conforme o valor do canal.
2. **Interneurônios:** 8 populações de 20 neurônios (alerta, curioso, alegre, calmo, sonolento, irritado, triste, brincalhão).
3. **Motores:** 10 populações de 14 neurônios, uma para cada emoção dos olhos.

Inclui habituação dos sentidos, homeostase (tédio, carência, cansaço, frustração) e aprendizado por recompensa: carinho reforça o que estava acontecendo antes, e cutucadas demais enfraquecem.

## Script do PC

`pc/goti_pc.py` implementa o mesmo protocolo em Python: `EspectroAudio` (captura WASAPI e FFT), leitura da mídia pelo WinRT e cliente BLE com `bleak`.
