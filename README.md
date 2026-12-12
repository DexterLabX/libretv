<div align="center">
  <img src="app/src/main/res/drawable-nodpi/icon_preview_classic.png" width="180" alt="Logotipo LibreTV">
  <h1>LibreTV</h1>
  <p><strong>Um leitor IPTV aberto para Android TV e Google TV.</strong></p>

  <a href="https://github.com/DexterLabX/libretv/releases">
    <img alt="GitHub Releases" src="https://img.shields.io/github/v/release/DexterLabX/libretv?style=for-the-badge">
  </a>
  <a href="LICENSE">
    <img alt="Licença GPL-3.0" src="https://img.shields.io/badge/licença-GPL--3.0-blue?style=for-the-badge">
  </a>
  <img alt="Android" src="https://img.shields.io/badge/Android-24%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white">
</div>

> [!IMPORTANT]
> O LibreTV é apenas um reprodutor. Não fornece, vende nem inclui canais, listas
> IPTV ou credenciais. O utilizador deve utilizar fontes às quais tenha direitos.

## Funcionalidades

- **Fontes IPTV** — M3U/M3U8, portais Xtream Codes e portais Stalker.
- **Guia de programação** — suporte a XMLTV/EPG.
- **TV em direto** — navegação por grupos, favoritos e pesquisa.
- **Filmes e séries** — biblioteca organizada para conteúdo VOD.
- **Catch-up** — reprodução de programas anteriores quando suportado pela fonte.
- **Gravações** — gravação e gestão de conteúdos suportados; canais HLS que enviam o som numa faixa separada ainda não podem ser gravados (o ficheiro sairia sem áudio).
- **Controlo parental** — proteção por PIN para categorias e conteúdos.
- **Leitura avançada** — legendas, pistas de áudio, opções de imagem e visualização múltipla.
- **Android TV e Google TV** — interface pensada para o ecrã grande e para o comando à distância.

## Reprodução

O LibreTV usa Media3/ExoPlayer e suporta formatos comuns de IPTV, incluindo HLS,
DASH e RTSP, conforme o conteúdo e as capacidades do dispositivo.

O armazenamento de listas, credenciais e preferências é mantido no dispositivo.
Consulte a [política de privacidade](PRIVACY.md) para mais detalhes.

## Instalação

Pode compilar uma versão de desenvolvimento ou descarregar uma build publicada
na página de [releases](https://github.com/DexterLabX/libretv/releases).

### Compilar a partir do código

Requisitos:

- JDK 17
- Android SDK 36

```bash
# Versão de desenvolvimento
./gradlew clean assembleDebug

# Executar os testes
./gradlew test

# Versão release
./gradlew clean assembleRelease
```

O ID da aplicação é `io.github.libretv.libretv`.

## Contribuir

Contribuições são bem-vindas. Antes de abrir uma alteração, consulte o guia em
[CONTRIBUTING.md](CONTRIBUTING.md).

Para reportar um problema, indique a versão do Android, o modelo do dispositivo,
a versão do LibreTV e os passos necessários para reproduzir o erro. Não inclua
URLs de playlists, credenciais ou dados pessoais.

## Privacidade

O LibreTV não cria contas nem recolhe análises. As listas, credenciais e
definições permanecem no dispositivo. A aplicação liga-se apenas às fontes e
serviços opcionais configurados pelo utilizador.

Leia a [política de privacidade](PRIVACY.md) completa.

## Licença

Distribuído sob a licença **GPL-3.0**. Consulte [LICENSE](LICENSE) para o texto
completo e [NOTICE](NOTICE) para informações sobre componentes de terceiros.
