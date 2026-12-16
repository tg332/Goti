"""
Envia a musica tocando no Windows para a ESP32-C3 por BLE.

1) Caracteristica de texto, formato: "estado|posicaoMs|duracaoMs|titulo|artista"
2) Caracteristica das barras: 25 bytes (1 + altura 0..249), do grave ao agudo,
   calculados a partir do audio que sai dos alto-falantes (WASAPI loopback).
"""
import asyncio
import threading
import time
from datetime import datetime, timezone

import numpy as np
import pyaudiowpatch as pyaudio
from bleak import BleakClient, BleakScanner
from winrt.windows.media.control import (
    GlobalSystemMediaTransportControlsSessionManager as GerenteMidia,
    GlobalSystemMediaTransportControlsSessionPlaybackStatus as StatusReproducao,
)

# Mesmos UUIDs do firmware da ESP32-C3
SERVICE_UUID = "7a3b0001-5c2e-4d9a-9b1f-0e2d6c4a8f10"
CHAR_UUID = "7a3b0002-5c2e-4d9a-9b1f-0e2d6c4a8f10"
CHAR_BARRAS_UUID = "7a3b0003-5c2e-4d9a-9b1f-0e2d6c4a8f10"
NOME_ESP = "C3-Musica"

NUM_BARRAS = 25
TAMANHO_FFT = 4096
INTERVALO_BARRAS = 0.05  # segundos (20 envios por segundo)

# Se a posicao real diferir da esperada por mais que isso (ms), reenvia (ex.: usuario avancou a musica)
TOLERANCIA_MS = 2000


# ---------------- Analise do audio ----------------
class EspectroAudio:
    """Captura o audio que sai dos alto-falantes e calcula 25 barras (grave -> agudo)."""

    def __init__(self):
        self.ativo = False
        self.barras = np.zeros(NUM_BARRAS, dtype=np.float32)
        self.maximo = 1.0
        self.buffer = np.zeros(TAMANHO_FFT, dtype=np.float32)
        self.trava = threading.Lock()
        self._pronto = threading.Event()
        self._parar = threading.Event()
        self._erro = None
        self.canais = 2
        self.taxa = 48000

    def iniciar(self):
        """Abre a captura de audio em uma thread separada.

        O PortAudio configura o COM do Windows como STA na thread que o inicia. Se isso
        acontecer na thread principal, o bleak (Bluetooth) deixa de funcionar e mostra o
        erro "Thread is configured for Windows GUI but callbacks are not working".
        """
        threading.Thread(target=self._executar, daemon=True).start()
        self._pronto.wait(10)
        if self._erro is not None:
            raise self._erro
        if not self.ativo:
            raise RuntimeError("tempo esgotado ao abrir a captura de audio")

    def _executar(self):
        p = None
        stream = None
        try:
            p = pyaudio.PyAudio()
            wasapi = p.get_host_api_info_by_type(pyaudio.paWASAPI)
            dispositivo = p.get_device_info_by_index(wasapi["defaultOutputDevice"])
            if not dispositivo["isLoopbackDevice"]:
                for loop in p.get_loopback_device_info_generator():
                    if dispositivo["name"] in loop["name"]:
                        dispositivo = loop
                        break
            self.canais = int(dispositivo["maxInputChannels"])
            self.taxa = int(dispositivo["defaultSampleRate"])

            # Limites das 25 faixas (escala logaritmica, 40 Hz ate 12 kHz)
            freqs = np.fft.rfftfreq(TAMANHO_FFT, 1.0 / self.taxa)
            f_max = min(12000.0, self.taxa / 2.0 - 1.0)
            bordas = np.geomspace(40.0, f_max, NUM_BARRAS + 1)
            self.faixas = []
            for i in range(NUM_BARRAS):
                k0 = int(np.searchsorted(freqs, bordas[i]))
                k1 = int(np.searchsorted(freqs, bordas[i + 1]))
                self.faixas.append((k0, max(k1, k0 + 1)))
            self.pesos = np.linspace(1.0, 3.0, NUM_BARRAS).astype(np.float32)  # reforco dos agudos
            self.janela = np.hanning(TAMANHO_FFT).astype(np.float32)

            stream = p.open(
                format=pyaudio.paInt16,
                channels=self.canais,
                rate=self.taxa,
                frames_per_buffer=1024,
                input=True,
                input_device_index=dispositivo["index"],
                stream_callback=self._callback,
            )
            self.ativo = True
            print("Analise de audio ativa:", dispositivo["name"])
            self._pronto.set()
            self._parar.wait()  # mantem a thread (e a captura) viva
        except Exception as erro:
            self._erro = erro
            self._pronto.set()
        finally:
            self.ativo = False
            try:
                if stream is not None:
                    stream.stop_stream()
                    stream.close()
                if p is not None:
                    p.terminate()
            except Exception:
                pass

    def _callback(self, dados, frames, tempo, status):
        amostras = np.frombuffer(dados, dtype=np.int16).astype(np.float32) / 32768.0
        if self.canais > 1:
            amostras = amostras.reshape(-1, self.canais).mean(axis=1)
        n = len(amostras)
        self.buffer = np.roll(self.buffer, -n)
        self.buffer[-n:] = amostras

        espectro = np.abs(np.fft.rfft(self.buffer * self.janela))
        niveis = np.zeros(NUM_BARRAS, dtype=np.float32)
        for i, (k0, k1) in enumerate(self.faixas):
            niveis[i] = espectro[k0:k1].max()
        niveis = np.log1p(niveis * self.pesos * 5.0)

        # Ajuste automatico de volume (o maximo vai caindo devagar)
        self.maximo = max(self.maximo * 0.998, float(niveis.max()), 1.0)
        normal = np.clip(niveis / self.maximo, 0.0, 1.0)

        with self.trava:
            # sobe rapido, desce devagar
            self.barras = np.maximum(normal, self.barras * 0.85)
        return (dados, pyaudio.paContinue)

    def bytes_barras(self):
        with self.trava:
            valores = self.barras.copy()
        return bytes(1 + int(v * 249) for v in valores)  # nunca 0

    def parar(self):
        self._parar.set()


# ---------------- Midia do Windows ----------------
def ler_linha_do_tempo(sessao, tocando):
    """Retorna (posicaoMs, duracaoMs). Duracao 0 = o player nao informa."""
    try:
        linha = sessao.get_timeline_properties()
        if linha is None:
            return 0, 0
        duracao = int((linha.end_time - linha.start_time).total_seconds() * 1000)
        posicao = int(linha.position.total_seconds() * 1000)
        if tocando and linha.last_updated_time is not None:
            atualizado = linha.last_updated_time
            if atualizado.tzinfo is None:
                atualizado = atualizado.replace(tzinfo=timezone.utc)
            passado = (datetime.now(timezone.utc) - atualizado).total_seconds()
            if passado > 0:
                posicao += int(passado * 1000)
        if duracao <= 0:
            return 0, 0
        return max(0, min(posicao, duracao)), duracao
    except Exception:
        return 0, 0


async def ler_midia(gerente):
    """Retorna (tocando, posicaoMs, duracaoMs, titulo, artista) da midia do Windows."""
    sessoes = list(gerente.get_sessions())

    escolhida = None
    tocando = False
    for sessao in sessoes:
        info = sessao.get_playback_info()
        if info is not None and info.playback_status == StatusReproducao.PLAYING:
            escolhida = sessao
            tocando = True
            break

    if escolhida is None:
        escolhida = gerente.get_current_session()
    if escolhida is None:
        return False, 0, 0, "", ""

    propriedades = await escolhida.try_get_media_properties_async()
    titulo = propriedades.title or ""
    artista = propriedades.artist or ""
    posicao, duracao = ler_linha_do_tempo(escolhida, tocando)
    return tocando, posicao, duracao, titulo, artista


def montar_texto(tocando, posicao, duracao, titulo, artista):
    limpar = lambda s: s.replace("|", "/").replace("\n", " ")
    return (
        ("1" if tocando else "0")
        + "|" + str(posicao)
        + "|" + str(duracao)
        + "|" + limpar(titulo)
        + "|" + limpar(artista)
    )


def montar_dados(texto, mtu):
    """Corta o texto para caber no MTU, sem partir um caractere UTF-8 no meio."""
    maximo = max(mtu - 3, 20)
    dados = texto.encode("utf-8")
    if len(dados) <= maximo:
        return dados
    n = maximo
    while n > 0 and (dados[n] & 0xC0) == 0x80:
        n -= 1
    return dados[:n]


def e_a_esp(dispositivo, anuncio):
    uuids = [u.lower() for u in (anuncio.service_uuids or [])]
    return SERVICE_UUID in uuids or dispositivo.name == NOME_ESP


# ---------------- Programa principal ----------------
async def principal():
    gerente = await GerenteMidia.request_async()

    espectro = EspectroAudio()
    try:
        espectro.iniciar()
    except Exception as erro:
        print("Nao foi possivel capturar o audio:", erro)

    while True:
        print("Procurando a ESP32...")
        dispositivo = await BleakScanner.find_device_by_filter(e_a_esp, timeout=10)
        if dispositivo is None:
            continue

        try:
            async with BleakClient(dispositivo) as cliente:
                print("Conectado a", dispositivo.name or dispositivo.address)
                ultimo = None  # (tocando, duracao, titulo, artista, posicao enviada, instante do envio)
                ultima_leitura = 0.0
                while cliente.is_connected:
                    agora = time.monotonic()

                    # Nome, estado e posicao da musica: verifica 1 vez por segundo
                    if agora - ultima_leitura >= 1.0:
                        ultima_leitura = agora
                        tocando, posicao, duracao, titulo, artista = await ler_midia(gerente)

                        enviar = False
                        if ultimo is None or ultimo[:4] != (tocando, duracao, titulo, artista):
                            enviar = True
                        else:
                            esperada = ultimo[4]
                            if tocando:
                                esperada += int((agora - ultimo[5]) * 1000)
                            if abs(posicao - esperada) > TOLERANCIA_MS:
                                enviar = True

                        if enviar:
                            texto = montar_texto(tocando, posicao, duracao, titulo, artista)
                            dados = montar_dados(texto, cliente.mtu_size)
                            await cliente.write_gatt_char(CHAR_UUID, dados, response=True)
                            ultimo = (tocando, duracao, titulo, artista, posicao, agora)
                            print("Enviado:", texto)

                    # Barras de onda: 20 vezes por segundo
                    if espectro.ativo:
                        await cliente.write_gatt_char(
                            CHAR_BARRAS_UUID, espectro.bytes_barras(), response=False
                        )

                    await asyncio.sleep(INTERVALO_BARRAS)
        except Exception as erro:
            print("Conexao perdida:", erro)

        await asyncio.sleep(2)


if __name__ == "__main__":
    try:
        asyncio.run(principal())
    except KeyboardInterrupt:
        print("Encerrado.")
