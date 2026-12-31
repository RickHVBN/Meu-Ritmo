# Meu Ritmo

Projeto Android `com.meuritmo.app`, versão de partida 0.1.105.10 (versionCode 1105010).

Para gerar um APK que atualize o app já instalado, a assinatura tem de ser a mesma. A chave não fica neste repositório. Ela vai no zip separado `Meu-Ritmo-chave.zip`.

## Para compilar

- JDK 17
- Android SDK 35
- Android Gradle Plugin 8.7.3
- Gradle 8.11.1 (já há `gradlew`)

Na pasta do projeto:

1. Copie `keystore.properties.example` para `keystore.properties`.
2. Deixe o `debug.keystore` na pasta pai do projeto, ou mude `storeFile` para o caminho real.
3. Suba `versionCode` e `versionName` antes de instalar por cima.
4. Rode `./gradlew assembleRelease`.

O APK sai em `app/build/outputs/apk/release/`.

A interface está em `app/src/main/assets/www/index.html`.
