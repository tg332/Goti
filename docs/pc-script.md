# Script do Windows

Opcional. O script [`pc/goti_pc.py`](../pc/goti_pc.py) lê a mídia que está tocando no Windows e captura o áudio dos alto-falantes para gerar as barras de onda, enviando tudo para a ESP32 por BLE com o mesmo protocolo do app.

> A ESP32 aceita **uma conexão BLE por vez**. Com o PC conectado, o celular não conecta, e vice-versa.
>
> O script **não** fala com a IA nem com a rede neural. Isso só funciona pelo app do celular.

## Requisitos

- Windows 10 ou 11 com Bluetooth LE
- Python 3.9 ou mais novo (marque *Add Python to PATH* na instalação)

## Uso

No CMD ou PowerShell, dentro da pasta `pc`:

```bat
pip install -r requirements.txt
python goti_pc.py
```

Rode direto no terminal, não pelo botão de executar do VS Code. Quando aparecer *Conectado*, toque uma música no PC.

## Dependências

`bleak`, `numpy`, `PyAudioWPatch` e os pacotes `winrt-*` (Foundation, Collections, Media.Control e Storage.Streams). Veja [`pc/requirements.txt`](../pc/requirements.txt).

## Como funciona

- **Mídia:** `Windows.Media.Control` (WinRT) fornece estado, posição, duração, título e artista.
- **Barras de onda:** captura WASAPI loopback, FFT de 4096 amostras e 25 barras do grave ao agudo, enviadas 20 vezes por segundo.
- **Reenvio de posição:** se a posição real diferir da esperada por mais de 2 s (por exemplo, o usuário avançou a música), o script reenvia.
