# Guia de contribuição

Obrigado por querer ajudar com o Goti. Este guia explica como relatar problemas e enviar mudanças.

## Dúvidas e ideias

Use as **Discussions** do repositório. Abra uma **issue** apenas para bugs ou para propostas já bem definidas.

## Relatando um bug

Use o modelo de issue e informe:

- qual parte é afetada (firmware, app Android ou script do PC)
- o modelo do celular e a versão do Android
- o modelo da placa e a versão do pacote `esp32` da Arduino IDE
- o que você esperava e o que aconteceu, com os passos para reproduzir
- o log da Arduino IDE (porta serial) ou do Logcat, quando houver

## Enviando mudanças

1. Faça um fork e crie um branch a partir de `main` (`fix/nome-curto` ou `feat/nome-curto`).
2. Mantenha a mudança focada: um assunto por Pull Request.
3. Teste no hardware quando mexer no firmware ou no protocolo BLE.
4. Atualize a documentação em `docs/` e o `CHANGELOG.md` (seção *Não lançado*).
5. Abra o Pull Request e preencha o modelo.

### Estilo

- **Firmware (C++/Arduino):** mantenha o estilo do arquivo atual e evite alocação dinâmica em laços de desenho.
- **Android (Kotlin):** mantenha o pacote `com.example.musicable`. O `CerebroPet` deve continuar em Kotlin puro, sem dependências do Android.
- **Python:** siga a PEP 8.
- **Mensagens de commit:** curtas, no imperativo, por exemplo `Corrige rolagem do título longo`.

### Protocolo BLE

Mudanças no protocolo precisam ser feitas ao mesmo tempo no firmware, no app e no script do PC, e descritas em [`docs/protocol.md`](docs/protocol.md).

## Código de conduta

Ao participar, você concorda em seguir o [Código de Conduta](CODE_OF_CONDUCT.md).
