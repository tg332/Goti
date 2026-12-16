# Política de segurança

## Versões com suporte

Apenas a versão mais recente (branch `main` e último release) recebe correções.

## Como reportar uma vulnerabilidade

Não abra uma issue pública. Use o relato privado do GitHub: na aba **Security** do repositório, escolha **Report a vulnerability**.

Inclua uma descrição do problema, os passos para reproduzir e o impacto que você imagina. Você receberá uma resposta assim que possível.

## Escopo

O Goti não usa servidores nem contas e a IA roda no próprio celular. Os pontos mais sensíveis são:

- **BLE sem autenticação:** qualquer dispositivo próximo pode se conectar à ESP32 enquanto ela estiver livre e enviar texto para o display.
- **Acesso às notificações:** o app usa um `NotificationListenerService` apenas para ler a mídia tocando. O código está neste repositório para auditoria.
- **Modelo de IA:** o arquivo `.litertlm` vem de terceiros. Baixe-o somente da fonte oficial.
