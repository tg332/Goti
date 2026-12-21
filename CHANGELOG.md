# Changelog

Todas as mudanças relevantes deste projeto são registradas aqui.
O formato segue o [Keep a Changelog](https://keepachangelog.com/pt-BR/1.1.0/) e o projeto usa [Versionamento Semântico](https://semver.org/lang/pt-BR/).

## [Não lançado]

### Alterado

- App: a rede neural (`CerebroPet`) passa a ser a única responsável pelo humor dos olhos. Foram removidos o seletor de modos (rede neural, IA local e desligado) e a classe `Consciencia`.
- App: o botão **Fazer carinho** virou **Dar um cookie**.
- A IA local continua disponível, agora apenas para responder perguntas.

### Corrigido

- Firmware: a `struct Expressao` foi movida para o topo do sketch, o que corrige o erro de compilação causado pelos protótipos automáticos da Arduino.

## [1.0.0] - 2026-12-15

### Adicionado

- Firmware da ESP32-C3 Super Mini com tela de música (título com rolagem, artista, barra de progresso, play/pause e 25 barras de onda) e olhos animados com 10 emoções.
- Servidor BLE com protocolo próprio para música, barras de onda e IA/emoção.
- App Android **Goti** em Kotlin: leitura da mídia por Notification Listener, espectro de áudio, reconexão BLE automática e prévia dos olhos.
- Humor dos olhos em três modos: rede neural pulsada (`CerebroPet`), IA local (Gemma 3 1B via LiteRT-LM) e desligado.
- Perguntas para a IA local com a resposta exibida no OLED.
- Script para Windows que envia a mídia do PC e as barras de onda (WASAPI loopback) pelo mesmo protocolo.
- Documentação em `docs/`, README em português e inglês, modelos de issue e PR e CI.

[Não lançado]: https://github.com/tg332/Goti/compare/v1.0.0...HEAD
[1.0.0]: https://github.com/tg332/Goti/releases/tag/v1.0.0
