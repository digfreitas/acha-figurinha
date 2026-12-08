# Acha Figurinha

App Android que lê as figurinhas que você já tem no WhatsApp, separa por tema com IA **rodando no próprio celular** (sem internet) e deixa achar qualquer uma pela busca.

## Como instalar no celular

1. Abra a aba **Releases** deste repositório no celular.
2. Baixe o arquivo `AchaFigurinha.apk` da versão mais nova.
3. Toque no arquivo baixado. Se o Android pedir, libere "instalar apps desta fonte" para o navegador.
4. Abra o app e siga as telas: ele pede acesso à pasta `WhatsApp Stickers`.

Versões novas instalam por cima da anterior, sem perder nada.

## Como funciona

- **Importação:** lê a pasta `Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Stickers` (só leitura).
- **IA local (ML Kit):** lê o texto escrito na figurinha ("BOM DIA", "KKKK") e reconhece o que aparece na imagem (gato, bolo, sorriso).
- **Regras de tema:** em `app/src/main/java/br/com/achafigurinha/data/Rules.kt`. É lá que se ajusta a classificação.
- **Envio:** tocar numa figurinha abre o WhatsApp para escolher a conversa.

## Como gerar o APK

Todo `push` na branch `main` dispara o GitHub Actions (`.github/workflows/build.yml`), que compila e publica o APK em Releases.

A chave `app/debug.keystore` é só de teste e serve para as versões novas instalarem por cima das antigas. Não use em publicação na Play Store.
