# App Android

O código-fonte do app Goti fica em [`android/app/src/main`](../android/app/src/main). O repositório contém os arquivos do app, não um projeto Gradle completo: você cria um projeto no Android Studio e copia os arquivos para ele.

## Instalar o APK pronto

Baixe o `Goti.apk` na página de [Releases](https://github.com/tg332/Goti/releases) e instale no celular (permita a instalação de apps de fontes desconhecidas quando o Android pedir). Requer Android 8.0 (API 26) ou mais novo.

## Compilar a partir do código

### 1. Criar o projeto

No Android Studio, escolha **New Project > Empty Views Activity**. Não use *Empty Activity*, que é Compose.

| Campo | Valor |
| --- | --- |
| Name | `Goti` |
| Package name | `com.example.musicable` (precisa ser exatamente este) |
| Language | Kotlin |
| Minimum SDK | API 26 ou mais |

Espere o Gradle sincronizar.

### 2. Copiar os arquivos

- `android/app/src/main/AndroidManifest.xml` substitui o `AndroidManifest.xml` do projeto.
- Os arquivos `.kt` de `android/app/src/main/java/com/example/musicable/` vão para a pasta de mesmo nome no projeto. O `MainActivity.kt` substitui o que o assistente criou.

Arquivos Kotlin: `MainActivity`, `MediaService`, `BleClient`, `EspectroAudio`, `IaLocal`, `Consciencia`, `CerebroPet`, `CerebroControle` e `OlhosView`.

### 3. Dependência da IA local e versão do Kotlin

No `build.gradle.kts` do módulo **app**, dentro de `dependencies { ... }`:

```kotlin
implementation("com.google.ai.edge.litertlm:litertlm-android:latest.release")
```

No `build.gradle.kts` do **projeto**, no topo do arquivo, antes do bloco `plugins { }`:

```kotlin
buildscript {
    repositories {
        google()
        mavenCentral()
    }
    dependencies {
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.4.0")
    }
}
```

Isso é necessário porque a biblioteca da IA usa Kotlin 2.4.0, mais novo que o do AGP 9. Clique em **Sync Now**. Se o Gradle reclamar do `minSdk`, suba o valor até o que ele indicar.

### 4. Compilar e instalar

**Build > Clean Project** e depois **Build > Assemble Project**. Ative a Depuração USB no celular, escolha o aparelho (não o emulador) e clique em Run.

## Primeiro uso

1. Toque em **Liberar acesso as notificacoes** e ative o **Goti** na lista.
2. Toque em **Permitir Bluetooth e audio** e aceite as permissões.
3. Toque em **Procurar a ESP32 agora**. O status deve mostrar *Conectado*.

Toque uma música: a tela da ESP32 muda para a tela de música.

Para o app continuar enviando dados em segundo plano, desative a otimização de bateria para ele. Alguns celulares encerram apps em segundo plano.

### Permissões

| Permissão | Motivo |
| --- | --- |
| Bluetooth (`BLUETOOTH_SCAN`, `BLUETOOTH_CONNECT`) | Encontrar e falar com a ESP32 |
| Localização (só até Android 11) | Exigida pelo Android para escanear BLE nessas versões |
| Gravar áudio (`RECORD_AUDIO`) | Calcular o espectro do áudio que o celular toca. Nada é gravado nem enviado |
| Acesso às notificações | Ler a mídia que está tocando (título, artista, posição) |

## IA local

A IA roda no próprio celular, sem internet, usando o LiteRT-LM.

1. No Hugging Face, na página `litert-community/Gemma3-1B-IT`, baixe o arquivo **`gemma3-1b-it-int4.litertlm`** (cerca de 584 MB). O modelo é protegido: entre na sua conta e aceite a licença do Gemma.
   - Não use arquivos com `sm8750`, `mt69xx`, `Tensor_G5` etc. no nome (são para chips de IA específicos) nem os `.task`.
2. No app, toque em **Escolher o modelo da IA (.litertlm)** e selecione o arquivo. A cópia demora e usa cerca de 600 MB a mais de espaço.
3. Digite a pergunta e toque em **Perguntar a IA**. A ESP32 mostra "Pensando..." e depois a resposta.

A primeira resposta demora mais, porque o modelo precisa carregar. Deixe o app aberto.

## Humor dos olhos

No cartão **Humor dos olhos**, toque em um dos modos:

| Modo | Como decide a emoção |
| --- | --- |
| **Rede neural** (padrão) | O `CerebroPet` decide o tempo todo. Não precisa de modelo de IA |
| **IA local** | O Gemma escolhe a cada 30 s e depois de cada pergunta. Gasta mais bateria. Dá para aumentar `INTERVALO_MS` em `Consciencia.kt` |
| **Desligado** | A ESP32 volta a trocar de emoção sozinha |

Na rede neural, música animada leva a brincalhão, música calma a apaixonado, noite ou bateria baixa a sonolento, várias cutucadas a bravo, carinho a apaixonado ou feliz, e muito tempo sozinho a curioso e depois triste. Os botões **Fazer carinho** e **Cutucar** estimulam o cérebro. O carinho funciona como recompensa: ele aprende a gostar do que estava acontecendo, por exemplo a música tocando. O que ele aprendeu fica salvo no celular.

No topo do app, uma prévia animada mostra a mesma emoção que está na ESP32. Sem o app conectado, os olhos trocam sozinhos.

## Problemas comuns

Veja a [solução de problemas](troubleshooting.md).
