# Meu Ritmo

Projeto Android do Meu Ritmo (`com.meuritmo.app`), versão 0.1.105.10.

Este repositório tem o código nativo: atividade, notificações, Now Bar da água e widget de atividade diária da tela de bloqueio.

Não inclui, de propósito:

- o APK
- os arquivos HTML, inclusive a interface em `app/src/main/assets/www/index.html`

Para o app abrir a interface, coloque esse HTML de volta nesse caminho antes de gerar o APK.

## Compilar

- compileSdk / targetSdk 35
- minSdk 26
- JDK 17
- Android Gradle Plugin 8.7.3

O `release` usa a assinatura debug do computador, para instalar uma versão por cima da outra.
