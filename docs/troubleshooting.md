# Solução de problemas

## Display

**O OLED não acende.** Confira a ligação (VCC em 3V3, GND, SDA, SCL) e o endereço I2C (`0x3C` ou `0x3D`). Se funcionou nos GPIO 5 e 6, altere `SDA_PIN` e `SCL_PIN` no firmware. Veja [hardware](hardware.md).

**A porta USB não aparece ao gravar.** Segure o botão **BOOT**, conecte o USB e solte. Em **Ferramentas**, deixe **USB CDC On Boot** como **Enabled**. Depois do envio, aperte **RST**.

## Conexão BLE

**O app não conecta.** A ESP32 aceita uma conexão por vez. Feche o script do PC (ou o app, se estiver usando o PC) e aperte **RST** na placa.

**O app para de enviar depois de um tempo.** O celular pode estar encerrando o app em segundo plano. Desative a otimização de bateria para o Goti.

## App Android

**`Theme.Goti` não encontrado.** O nome do projeto no Android Studio é diferente. Abra `app > res > values > themes.xml`, veja o nome do tema e use o mesmo em `android:theme` no manifesto.

**Erro de Kotlin "incompatible version of Kotlin ... 2.4.0".** Falta o bloco `buildscript` descrito em [android](android.md#3-dependência-da-ia-local-e-versão-do-kotlin).

**O Gradle reclama do `minSdk`.** Suba o `minSdk` até o valor que ele indicar.

**"Análise de áudio: Erro".** O Android pode bloquear a análise do áudio do sistema em alguns celulares. As barras continuam com a animação normal e o resto funciona.

**A IA não responde.** Confirme que escolheu o arquivo `gemma3-1b-it-int4.litertlm`. A primeira resposta demora mais porque o modelo precisa carregar. Deixe o app aberto.

## Script do Windows

Rode o script direto no terminal, não pelo botão de executar do VS Code. Se o Bluetooth não for encontrado, confirme que o adaptador do PC suporta BLE e que ele está ligado.
