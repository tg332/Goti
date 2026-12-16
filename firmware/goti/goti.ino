#include <Wire.h>
#include <Adafruit_GFX.h>
#include <Adafruit_SSD1306.h>
#include <BLEDevice.h>
#include <BLEServer.h>
#include <BLEUtils.h>

#define SCREEN_WIDTH 128
#define SCREEN_HEIGHT 64
#define OLED_ADDR 0x3C

// ESP32-C3 Super Mini: SDA = GPIO8, SCL = GPIO9 (troque para 5 e 6 se foi o que funcionou na sua ligacao)
#define SDA_PIN 8
#define SCL_PIN 9

// Mesmos UUIDs do app Android
#define SERVICE_UUID "7a3b0001-5c2e-4d9a-9b1f-0e2d6c4a8f10"
#define CHAR_UUID    "7a3b0002-5c2e-4d9a-9b1f-0e2d6c4a8f10"
#define CHAR_BARRAS_UUID "7a3b0003-5c2e-4d9a-9b1f-0e2d6c4a8f10"
#define CHAR_IA_UUID "7a3b0004-5c2e-4d9a-9b1f-0e2d6c4a8f10"

Adafruit_SSD1306 display(SCREEN_WIDTH, SCREEN_HEIGHT, &Wire, -1);

volatile bool conectado = false;
volatile bool tocando = false;

// Nome da musica e do artista (texto UTF-8 recebido do celular)
char titulo[96] = "";
char artista[96] = "";

// Progresso da musica (a ESP32 conta o tempo sozinha entre uma mensagem e outra)
unsigned long posicaoBaseMs = 0;  // posicao recebida do celular/PC (ms)
unsigned long duracaoMs = 0;      // duracao da musica (ms); 0 = desconhecida
unsigned long instanteBase = 0;   // millis() de quando a posicao foi recebida
// Alturas das barras de onda enviadas pelo celular/PC (1..250, 0 = nenhuma)
#define NUM_BARRAS 25
volatile uint8_t barras[NUM_BARRAS];
volatile unsigned long ultimoBarras = 0;  // millis() do ultimo pacote de barras
portMUX_TYPE mux = portMUX_INITIALIZER_UNLOCKED;

// Resposta da IA recebida do app
#define IA_NENHUM 0
#define IA_PENSANDO 1
#define IA_RECEBENDO 2
#define IA_MOSTRANDO 3
#define IA_MAX_TEXTO 640
volatile uint8_t iaEstado = IA_NENHUM;
volatile int8_t emocaoRemota = -1;  // emocao escolhida pela IA do celular (-1 = nenhuma ainda)
char iaTexto[IA_MAX_TEXTO] = "";
size_t iaTamanho = 0;
unsigned long iaInicio = 0;  // millis() do inicio da fase atual

// Declarado aqui, antes de qualquer funcao, porque a Arduino IDE gera os prototipos das funcoes
// automaticamente e eles precisam conhecer este tipo.
// Expressao dos olhos. Os olhos mostram emocoes mudando de tamanho, de lugar e com as palpebras.
struct Expressao {
  float olharX, olharY;  // para onde os olhos olham (pixels)
  float escala;          // tamanho dos dois olhos (1.0 = normal)
  float esc[2];          // ajuste de tamanho de cada olho (0 = esquerdo, 1 = direito)
  float tampa[2];        // quanto da parte de cima esta coberta pela palpebra (0..1)
  float incl[2];         // inclinacao da palpebra: positivo = bravo, negativo = triste
  float feliz[2];        // 0..1: o olho vira um arco, como um sorriso
  float tremor;          // tremedeira em pixels
};

// ---------- BLE ----------
class CallbacksServidor : public BLEServerCallbacks {
  void onConnect(BLEServer *servidor) {
    conectado = true;
  }
  void onDisconnect(BLEServer *servidor) {
    conectado = false;
    tocando = false;
    portENTER_CRITICAL(&mux);
    titulo[0] = '\0';
    artista[0] = '\0';
    posicaoBaseMs = 0;
    duracaoMs = 0;
    iaEstado = IA_NENHUM;
    emocaoRemota = -1;
    portEXIT_CRITICAL(&mux);
    BLEDevice::startAdvertising();
  }
};

// Formato recebido: "estado|posicaoMs|duracaoMs|titulo|artista" (estado: 1 = tocando, 0 = parado)
class CallbacksCaracteristica : public BLECharacteristicCallbacks {
  void onWrite(BLECharacteristic *caracteristica) {
    auto valor = caracteristica->getValue();
    const char *texto = valor.c_str();
    if (texto == nullptr || texto[0] == '\0') return;

    bool estaTocando = (texto[0] == '1');
    unsigned long novaPosicao = 0;
    unsigned long novaDuracao = 0;
    char novoTitulo[96] = "";
    char novoArtista[96] = "";

    const char *p1 = strchr(texto, '|');
    if (p1 != nullptr) {
      novaPosicao = strtoul(p1 + 1, nullptr, 10);
      const char *p2 = strchr(p1 + 1, '|');
      if (p2 != nullptr) {
        novaDuracao = strtoul(p2 + 1, nullptr, 10);
        const char *p3 = strchr(p2 + 1, '|');
        if (p3 != nullptr) {
          const char *inicioTitulo = p3 + 1;
          const char *p4 = strchr(inicioTitulo, '|');
          if (p4 != nullptr) {
            size_t n = p4 - inicioTitulo;
            if (n > sizeof(novoTitulo) - 1) n = sizeof(novoTitulo) - 1;
            memcpy(novoTitulo, inicioTitulo, n);
            novoTitulo[n] = '\0';
            strncpy(novoArtista, p4 + 1, sizeof(novoArtista) - 1);
            novoArtista[sizeof(novoArtista) - 1] = '\0';
          } else {
            strncpy(novoTitulo, inicioTitulo, sizeof(novoTitulo) - 1);
            novoTitulo[sizeof(novoTitulo) - 1] = '\0';
          }
        }
      }
    }

    portENTER_CRITICAL(&mux);
    strcpy(titulo, novoTitulo);
    strcpy(artista, novoArtista);
    posicaoBaseMs = novaPosicao;
    duracaoMs = novaDuracao;
    instanteBase = millis();
    portEXIT_CRITICAL(&mux);
    tocando = estaTocando;
  }
};

// Pacote de barras: NUM_BARRAS bytes, cada um = 1 + altura (0..249)
class CallbacksBarras : public BLECharacteristicCallbacks {
  void onWrite(BLECharacteristic *caracteristica) {
    auto valor = caracteristica->getValue();
    const uint8_t *dados = (const uint8_t *)valor.c_str();
    size_t n = valor.length();
    if (n > NUM_BARRAS) n = NUM_BARRAS;
    for (size_t i = 0; i < n; i++) barras[i] = dados[i];
    ultimoBarras = millis();
  }
};

// Mensagens da IA vindas do app: 'P' = pensando, 'S'+texto = inicio da resposta,
// 'A'+texto = continuacao, 'E' = fim da resposta
class CallbacksIA : public BLECharacteristicCallbacks {
  void onWrite(BLECharacteristic *caracteristica) {
    auto valor = caracteristica->getValue();
    const char *dados = valor.c_str();
    size_t n = valor.length();
    if (n == 0) return;
    char tipo = dados[0];

    // 'M' + digito (0..9): o celular escolheu a emocao dos olhos; 'MX' = volta ao modo sozinho
    if (tipo == 'M') {
      if (n >= 2) {
        if (dados[1] == 'X') {
          emocaoRemota = -1;  // volta a trocar de emocao sozinha
        } else {
          int e = dados[1] - '0';
          if (e >= 0 && e <= 9) emocaoRemota = e;
        }
      }
      return;
    }

    portENTER_CRITICAL(&mux);
    if (tipo == 'P') {
      iaTamanho = 0;
      iaTexto[0] = '\0';
      iaEstado = IA_PENSANDO;
      iaInicio = millis();
    } else if (tipo == 'S' || tipo == 'A') {
      if (tipo == 'S') iaTamanho = 0;
      size_t copiar = n - 1;
      if (iaTamanho + copiar > IA_MAX_TEXTO - 1) copiar = IA_MAX_TEXTO - 1 - iaTamanho;
      memcpy(iaTexto + iaTamanho, dados + 1, copiar);
      iaTamanho += copiar;
      iaTexto[iaTamanho] = '\0';
      iaEstado = IA_RECEBENDO;
      iaInicio = millis();
    } else if (tipo == 'E') {
      iaEstado = IA_MOSTRANDO;
      iaInicio = millis();
    }
    portEXIT_CRITICAL(&mux);
  }
};

// ---------- Texto: UTF-8 -> ASCII (a fonte do display nao tem acentos) ----------
void paraAscii(const char *origem, char *destino, size_t tamanho) {
  static const char tabela[] =
    "AAAAAAACEEEEIIII"
    "DNOOOOO*OUUUUYTs"
    "aaaaaaaceeeeiiii"
    "dnooooo/ouuuuyty";
  size_t j = 0;
  size_t i = 0;
  while (origem[i] != '\0' && j < tamanho - 1) {
    uint8_t c = (uint8_t)origem[i];
    if (c < 0x80) {
      destino[j++] = (char)c;
      i++;
    } else if (c == 0xC3 && origem[i + 1] != '\0') {
      uint8_t d = (uint8_t)origem[i + 1];
      destino[j++] = (d >= 0x80 && d <= 0xBF) ? tabela[d - 0x80] : '?';
      i += 2;
    } else if (c == 0xE2 && (uint8_t)origem[i + 1] == 0x80 && origem[i + 2] != '\0') {
      uint8_t d = (uint8_t)origem[i + 2];
      if (d == 0x98 || d == 0x99) destino[j++] = '\'';
      else if (d == 0x9C || d == 0x9D) destino[j++] = '"';
      else destino[j++] = '?';
      i += 3;
    } else {
      destino[j++] = '?';
      if (c >= 0xF0) i += 4;
      else if (c >= 0xE0) i += 3;
      else i += 2;
    }
  }
  destino[j] = '\0';
}

// Escreve o texto na linha y; se for maior que a tela, rola da direita para a esquerda
void desenharTextoRolante(const char *texto, int y) {
  int largura = strlen(texto) * 6;
  display.setTextSize(1);
  display.setTextColor(SSD1306_WHITE);
  display.setTextWrap(false);  // evita quebrar o texto em varias linhas no fim da tela
  if (largura <= SCREEN_WIDTH) {
    display.setCursor(0, y);
    display.print(texto);
  } else {
    int espaco = 24;
    int x = -(int)((millis() / 40) % (unsigned long)(largura + espaco));
    display.setCursor(x, y);
    display.print(texto);
    display.setCursor(x + largura + espaco, y);
    display.print(texto);
  }
}

// ---------- Desenho ----------
void desenharArco(int cx, int baseY, int meiaLargura, int k) {
  for (int dx = -meiaLargura; dx <= meiaLargura; dx++) {
    int y = baseY + (dx * dx) / k;
    display.drawPixel(cx + dx, y, SSD1306_BLACK);
    display.drawPixel(cx + dx, y + 1, SSD1306_BLACK);
  }
}

void desenharLogo() {
  display.fillCircle(10, 10, 9, SSD1306_WHITE);
  desenharArco(10, 5, 6, 10);
  desenharArco(10, 9, 5, 10);
  desenharArco(10, 13, 3, 10);
}

void desenharOnda() {
  // Com musica tocando e dados chegando, as barras seguem o som de verdade
  bool dadosReais = tocando && (millis() - ultimoBarras < 400);
  unsigned long t = tocando ? millis() : 0;  // pausado: ondas paradas
  for (int i = 0; i < NUM_BARRAS; i++) {
    int h;
    if (dadosReais) {
      int v = barras[i];
      if (v > 0) v -= 1;           // 0..249
      h = 2 + (v * 14) / 249;
    } else {
      float fase = sin(t * 0.004 * (1.0 + (i % 5) * 0.3) + i * 1.3);
      h = 2 + (int)((fase + 1.0) * 0.5 * 14);
    }
    h = h & ~1;  // altura par para ficar centrada
    display.fillRect(24 + i * 4, 10 - h / 2, 2, h, SSD1306_WHITE);
  }
}

void desenharTelaTocando() {
  char tituloLocal[96];
  char tituloAscii[96];

  unsigned long posicao;
  unsigned long duracao;

  portENTER_CRITICAL(&mux);
  strncpy(tituloLocal, titulo, sizeof(tituloLocal));
  posicao = posicaoBaseMs;
  duracao = duracaoMs;
  unsigned long base = instanteBase;
  portEXIT_CRITICAL(&mux);
  // Tocando: a posicao anda com o tempo. Pausado: fica parada.
  if (tocando) posicao += millis() - base;
  if (duracao > 0 && posicao > duracao) posicao = duracao;
  tituloLocal[sizeof(tituloLocal) - 1] = '\0';
  paraAscii(tituloLocal, tituloAscii, sizeof(tituloAscii));

  display.clearDisplay();
  desenharLogo();
  desenharOnda();
  desenharTextoRolante(tituloAscii, 28);  // so o nome da musica, no meio da tela
  // Barra de progresso (so aparece se a duracao da musica for conhecida)
  if (duracao > 0) {
    display.drawFastHLine(6, 40, 116, SSD1306_WHITE);
    int xBolinha = 6 + (int)(((uint64_t)posicao * 116) / duracao);
    display.fillCircle(xBolinha, 40, 2, SSD1306_WHITE);
  }
  // Botao centralizado na parte de baixo
  display.fillCircle(64, 51, 6, SSD1306_WHITE);
  if (tocando) {
    // Tocando: icone de pausa
    display.fillRect(61, 48, 2, 6, SSD1306_BLACK);
    display.fillRect(65, 48, 2, 6, SSD1306_BLACK);
  } else {
    // Pausado: icone de play
    display.fillTriangle(62, 47, 62, 55, 68, 51, SSD1306_BLACK);
  }
  display.display();
}

bool temMusica() {
  bool tem;
  portENTER_CRITICAL(&mux);
  tem = (titulo[0] != '\0');
  portEXIT_CRITICAL(&mux);
  return tem;
}

// ---------- Tela de espera: rosto com dois olhos redondos ----------
Expressao expressaoNeutra() {
  Expressao e;
  e.olharX = 0;
  e.olharY = 0;
  e.escala = 1.0;
  for (int i = 0; i < 2; i++) {
    e.esc[i] = 1.0;
    e.tampa[i] = 0;
    e.incl[i] = 0;
    e.feliz[i] = 0;
  }
  e.tremor = 0;
  return e;
}

void suavizar(Expressao &a, const Expressao &b, float k) {
  a.olharX += (b.olharX - a.olharX) * k;
  a.olharY += (b.olharY - a.olharY) * k;
  a.escala += (b.escala - a.escala) * k;
  a.tremor += (b.tremor - a.tremor) * k;
  for (int i = 0; i < 2; i++) {
    a.esc[i] += (b.esc[i] - a.esc[i]) * k;
    a.tampa[i] += (b.tampa[i] - a.tampa[i]) * k;
    a.incl[i] += (b.incl[i] - a.incl[i]) * k;
    a.feliz[i] += (b.feliz[i] - a.feliz[i]) * k;
  }
}

// Desenha um olho redondo com centro (cx, cy) e raios rx e ry.
// lado: +1 olho esquerdo, -1 olho direito (a inclinacao da palpebra espelha).
void desenharOlho(float cx, float cy, float rx, float ry, int lado, float tampa, float incl, float feliz) {
  float base = (cy - ry) + tampa * 2.0 * ry;  // altura da palpebra no centro do olho
  float k = lado * incl;                       // inclinacao da palpebra
  float dMascara = 2.0 * ry * (1.0 - feliz) + 0.65 * ry * feliz;

  int yIni = (int)(cy - ry);
  int yFim = (int)(cy + ry) + 1;
  for (int y = yIni; y <= yFim; y++) {
    if (y < 0 || y >= SCREEN_HEIGHT) continue;
    float ny = (y - cy) / ry;
    if (ny > 1.0 || ny < -1.0) continue;
    float meia = rx * sqrt(1.0 - ny * ny);
    float xa = cx - meia;
    float xb = cx + meia;

    // Palpebra de cima (reta inclinada)
    if (k > 0.0001 || k < -0.0001) {
      float limite = cx + (y - base) / k;
      if (k > 0) {
        if (xb > limite) xb = limite;
      } else {
        if (xa < limite) xa = limite;
      }
    } else if (y < base) {
      continue;
    }
    if (xa > xb) continue;

    // Olho feliz: tira a parte de baixo, deixando um arco
    float my = (y - (cy + dMascara)) / ry;
    if (feliz > 0.01 && my > -1.0 && my < 1.0) {
      float mm = rx * sqrt(1.0 - my * my);
      float mxa = cx - mm;
      float mxb = cx + mm;
      // parte da esquerda
      int e0 = (int)(xa + 0.5);
      int e1 = (int)(fminf(xb, mxa) + 0.5);
      if (e1 >= e0) display.drawFastHLine(e0, y, e1 - e0 + 1, SSD1306_WHITE);
      // parte da direita
      int d0 = (int)(fmaxf(xa, mxb) + 0.5);
      int d1 = (int)(xb + 0.5);
      if (d1 >= d0) display.drawFastHLine(d0, y, d1 - d0 + 1, SSD1306_WHITE);
    } else {
      int x0 = (int)(xa + 0.5);
      int x1 = (int)(xb + 0.5);
      if (x1 >= x0) display.drawFastHLine(x0, y, x1 - x0 + 1, SSD1306_WHITE);
    }
  }
}

// Desenha o rosto: dois olhos. "fecha" = 0 aberto ... 1 piscando.
void desenharRosto(const Expressao &e, float fecha, unsigned long agora) {
  float tremorX = e.tremor * sin(agora * 0.09);
  for (int lado = 0; lado < 2; lado++) {
    float cx = (lado == 0 ? 38.0 : 90.0) + e.olharX + tremorX;
    float cy = 32.0 + e.olharY;
    float r = 16.0 * e.escala * e.esc[lado];
    float ry = r * (1.0 - 0.92 * fecha);
    if (ry < 1.5) ry = 1.5;
    desenharOlho(cx, cy, r, ry, lado == 0 ? 1 : -1, e.tampa[lado], e.incl[lado], e.feliz[lado]);
  }
}

// Comportamentos (emocoes) dos olhos
#define OLHOS_NEUTRO 0
#define OLHOS_FELIZ 1
#define OLHOS_TRISTE 2
#define OLHOS_BRAVO 3
#define OLHOS_SURPRESO 4
#define OLHOS_SONOLENTO 5
#define OLHOS_CURIOSO 6
#define OLHOS_PISCADINHA 7
#define OLHOS_TONTO 8
#define OLHOS_ENCANTADO 9
#define OLHOS_TOTAL 10

const unsigned long duracoesOlhos[OLHOS_TOTAL] = {3000, 3500, 4000, 3000, 2500, 5500, 4000, 2500, 3500, 3500};

// Para onde os olhos devem ir em cada comportamento (tc = tempo dentro dele, f = 0..1)
Expressao alvoComportamento(int c, unsigned long tc, float f) {
  Expressao e = expressaoNeutra();
  switch (c) {
    case OLHOS_NEUTRO:
      // Olha para a esquerda, para a direita e para cima
      if (f >= 0.2 && f < 0.4) e.olharX = -14;
      else if (f >= 0.6 && f < 0.8) e.olharX = 14;
      else if (f >= 0.8) e.olharY = -5;
      break;
    case OLHOS_FELIZ:
      // Olhos em arco, pulando de alegria
      e.feliz[0] = e.feliz[1] = 1.0;
      e.escala = 1.05;
      e.olharY = -3 + 3 * sin(tc * 2.0 * PI / 600.0);
      break;
    case OLHOS_TRISTE:
      // Palpebras caidas para fora, olhando para baixo
      e.incl[0] = e.incl[1] = -0.6;
      e.tampa[0] = e.tampa[1] = 0.15;
      e.olharY = 6;
      e.olharX = 5 * sin(tc * 2.0 * PI / 3000.0);
      e.escala = 0.95;
      break;
    case OLHOS_BRAVO:
      // Palpebras inclinadas para dentro e tremendo
      e.incl[0] = e.incl[1] = 0.6;
      e.tampa[0] = e.tampa[1] = 0.12;
      e.olharY = 2;
      e.tremor = 1.2;
      break;
    case OLHOS_SURPRESO:
      // Olhos bem abertos e grandes
      e.escala = 1.3;
      e.olharY = -2;
      break;
    case OLHOS_SONOLENTO: {
      // Vai fechando devagar, acorda de susto e fecha de novo
      float tp;
      if (f < 0.35) tp = 0.25 + 0.5 * (f / 0.35);
      else if (f < 0.45) tp = 0.0;
      else if (f < 0.9) tp = 0.05 + 0.85 * ((f - 0.45) / 0.45);
      else tp = 0.4;
      e.tampa[0] = e.tampa[1] = tp;
      e.olharY = -8 * tp;  // sobe um pouco para a fresta ficar perto do meio da tela
      break;
    }
    case OLHOS_CURIOSO:
      // Um olho maior que o outro, olhando para cima e para os lados
      e.esc[0] = 1.2;
      e.esc[1] = 0.8;
      e.tampa[1] = 0.2;
      e.incl[1] = 0.3;
      e.olharY = -6;
      e.olharX = (f < 0.5) ? 8 : -8;
      break;
    case OLHOS_PISCADINHA:
      // Pisca um olho so
      e.escala = 1.05;
      if (f > 0.25 && f < 0.7) {
        e.tampa[1] = 0.97;
        e.feliz[0] = 0.5;
      }
      break;
    case OLHOS_TONTO: {
      // Olhos girando
      float a = tc * 2.0 * PI / 900.0;
      e.olharX = 12 * cos(a);
      e.olharY = 6 * sin(a);
      e.escala = 1.1;
      break;
    }
    case OLHOS_ENCANTADO:
      // Olhos grandes pulsando, como um coracao batendo
      e.escala = 1.12 + 0.12 * sin(tc * 2.0 * PI / 700.0);
      e.feliz[0] = e.feliz[1] = 0.3;
      e.olharY = -1;
      break;
  }
  return e;
}

void desenharTelaEspera() {
  static int comportamento = OLHOS_NEUTRO;
  static int ultimaEmocao = 0;
  static unsigned long inicio = 0;
  static unsigned long duracao = 1500;
  static unsigned long ultimoQuadro = 0;
  static unsigned long proximaPiscada = 3000;
  static unsigned long inicioPiscada = 0;
  static bool piscando = false;
  static Expressao atual = expressaoNeutra();

  unsigned long agora = millis();

  int remota = emocaoRemota;
  if (remota >= 0) {
    // A IA do celular decidiu a emocao: repete essa animacao ate ela mudar de ideia
    if (comportamento != remota) {
      comportamento = remota;
      duracao = duracoesOlhos[remota];
      inicio = agora;
    } else if (agora - inicio >= duracao) {
      inicio = agora;
    }
  } else if (agora - inicio >= duracao) {
    // Sem a IA do celular: troca sozinho, sempre com um olhar neutro entre duas emocoes
    if (comportamento != OLHOS_NEUTRO) {
      comportamento = OLHOS_NEUTRO;
      duracao = 2000 + random(1500);
    } else {
      int novo;
      do {
        novo = 1 + random(OLHOS_TOTAL - 1);
      } while (novo == ultimaEmocao);
      ultimaEmocao = novo;
      comportamento = novo;
      duracao = duracoesOlhos[novo];
    }
    inicio = agora;
  }

  unsigned long tc = agora - inicio;
  float f = (float)tc / (float)duracao;
  Expressao alvo = alvoComportamento(comportamento, tc, f);

  // Movimento suave ate a expressao desejada
  unsigned long dt = agora - ultimoQuadro;
  if (dt > 100) dt = 100;
  ultimoQuadro = agora;
  suavizar(atual, alvo, 1.0 - expf(-(float)dt / 90.0));

  // Piscada a cada poucos segundos
  float fecha = 0;
  if (!piscando && agora >= proximaPiscada) {
    piscando = true;
    inicioPiscada = agora;
  }
  if (piscando) {
    float p = (float)(agora - inicioPiscada) / 180.0;
    if (p >= 1.0) {
      piscando = false;
      proximaPiscada = agora + 2200 + random(3000);
    } else {
      fecha = sin(p * PI);
    }
  }

  display.clearDisplay();
  desenharRosto(atual, fecha, agora);
  display.display();
}

// ---------- Tela da IA ----------
// Quebra o texto em linhas de ate 21 letras, sem cortar palavras
int quebrarLinhas(const char *texto, int *inicio, int *tamanho, int maxLinhas) {
  int n = strlen(texto);
  int linhas = 0;
  int i = 0;
  while (i < n && linhas < maxLinhas) {
    while (i < n && texto[i] == ' ') i++;  // pula espacos no comeco da linha
    if (i >= n) break;
    int fim = i + 21;
    if (fim >= n) {
      fim = n;
    } else {
      int corte = fim;
      while (corte > i && texto[corte] != ' ') corte--;
      if (corte > i) fim = corte;  // quebra no ultimo espaco
    }
    inicio[linhas] = i;
    tamanho[linhas] = fim - i;
    linhas++;
    i = fim;
  }
  return linhas;
}

void desenharTelaIa() {
  char copia[IA_MAX_TEXTO];
  uint8_t estado;
  unsigned long inicioFase;

  portENTER_CRITICAL(&mux);
  estado = iaEstado;
  inicioFase = iaInicio;
  memcpy(copia, iaTexto, sizeof(copia));
  portEXIT_CRITICAL(&mux);
  copia[sizeof(copia) - 1] = '\0';
  unsigned long decorrido = millis() - inicioFase;

  if (estado == IA_PENSANDO || estado == IA_RECEBENDO) {
    // Se o app sumir no meio da resposta, desiste depois de 90 s
    if (decorrido > 90000) {
      portENTER_CRITICAL(&mux);
      iaEstado = IA_NENHUM;
      portEXIT_CRITICAL(&mux);
      return;
    }
    display.clearDisplay();
    display.setTextSize(2);
    display.setTextColor(SSD1306_WHITE);
    display.setCursor(16, 14);
    display.print("Pensando");
    int pontos = (millis() / 350) % 4;
    for (int k = 0; k < pontos; k++) display.fillCircle(46 + k * 12, 46, 2, SSD1306_WHITE);
    display.setTextSize(1);
    display.display();
    return;
  }

  // Mostrando a resposta: texto parado se couber na tela, rolando para cima se for grande
  char ascii[IA_MAX_TEXTO];
  paraAscii(copia, ascii, sizeof(ascii));
  int ini[48];
  int tam[48];
  int total = quebrarLinhas(ascii, ini, tam, 48);

  unsigned long duracao;
  int rolagemPx = 0;
  int yTopo = 0;
  if (total <= 8) {
    duracao = 4000 + total * 1000UL;
    yTopo = (64 - total * 8) / 2;
  } else {
    const unsigned long inicioRolagem = 2500;
    const unsigned long msPorLinha = 1200;
    unsigned long rolagemTotal = (total - 8) * msPorLinha;
    if (decorrido > inicioRolagem) {
      unsigned long t = decorrido - inicioRolagem;
      if (t > rolagemTotal) t = rolagemTotal;
      rolagemPx = (int)((t * 8) / msPorLinha);
    }
    duracao = inicioRolagem + rolagemTotal + 3000;
  }

  if (decorrido > duracao) {
    portENTER_CRITICAL(&mux);
    if (iaEstado == IA_MOSTRANDO) iaEstado = IA_NENHUM;
    portEXIT_CRITICAL(&mux);
    return;
  }

  display.clearDisplay();
  display.setTextSize(1);
  display.setTextColor(SSD1306_WHITE);
  for (int l = 0; l < total; l++) {
    int y = yTopo + l * 8 - rolagemPx;
    if (y < -8 || y >= 64) continue;
    char linha[24];
    int n = tam[l];
    if (n > 21) n = 21;
    memcpy(linha, ascii + ini[l], n);
    linha[n] = '\0';
    display.setCursor(0, y);
    display.print(linha);
  }
  display.display();
}

void setup() {
  Wire.begin(SDA_PIN, SCL_PIN);
  Wire.setClock(400000);  // I2C mais rapido para as animacoes ficarem fluidas
  display.begin(SSD1306_SWITCHCAPVCC, OLED_ADDR);
  display.setTextWrap(false);  // desliga a quebra automatica de texto
  display.clearDisplay();
  display.display();

  BLEDevice::init("C3-Musica");
  BLEDevice::setMTU(185);
  BLEServer *servidor = BLEDevice::createServer();
  servidor->setCallbacks(new CallbacksServidor());

  BLEService *servico = servidor->createService(SERVICE_UUID);
  BLECharacteristic *caracteristica = servico->createCharacteristic(
    CHAR_UUID, BLECharacteristic::PROPERTY_WRITE);
  caracteristica->setCallbacks(new CallbacksCaracteristica());
  BLECharacteristic *caracteristicaBarras = servico->createCharacteristic(
    CHAR_BARRAS_UUID, BLECharacteristic::PROPERTY_WRITE | BLECharacteristic::PROPERTY_WRITE_NR);
  caracteristicaBarras->setCallbacks(new CallbacksBarras());
  BLECharacteristic *caracteristicaIa = servico->createCharacteristic(
    CHAR_IA_UUID, BLECharacteristic::PROPERTY_WRITE);
  caracteristicaIa->setCallbacks(new CallbacksIA());
  servico->start();

  BLEAdvertising *anuncio = BLEDevice::getAdvertising();
  anuncio->addServiceUUID(SERVICE_UUID);
  anuncio->setScanResponse(true);
  BLEDevice::startAdvertising();
}

void loop() {
  if (conectado && iaEstado != IA_NENHUM) {
    desenharTelaIa();
    delay(1);
  } else if (conectado && (tocando || temMusica())) {
    desenharTelaTocando();
    delay(40);
  } else {
    desenharTelaEspera();
    delay(1);
  }
}
