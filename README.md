# Meu Ritmo

O Meu Ritmo (`com.meuritmo.app`) é um app pessoal de saúde para Android, feito no Brasil. Ele mostra, neste celular, o ritmo do dia: passos, movimento, calorias, sono, coração, peso, altura, oxigênio, água e os lembretes que a própria pessoa configurou.

A versão de partida deste repositório é 0.1.105.10 (versionCode 1105010).

## Autoria

O Meu Ritmo foi escrito do zero por [Tech Central](https://www.threads.com/@techcentral.br), com apoio de ferramentas de inteligência artificial (Grok Build, Claude e outras IAs) durante o desenvolvimento.

A autoria principal e a responsabilidade pelo app são de Tech Central (@techcentral.br).

## Comunidade

Grupo no Telegram: https://t.me/+i6vsd1YOv3w3MWI5

Perfil no Threads: https://www.threads.com/@techcentral.br

## O que ele faz

- Mostra a atividade do dia e os registros que a pessoa acompanha.
- Lê, quando a pessoa permite, os dados da Conexão Saúde (Health Connect) e preenche os cartões neste aparelho.
- Avisa com notificações de lembrete, inclusive a notificação ao vivo da água.
- Guarda as preferências e o que a pessoa anota no próprio app.

Não há conta, servidor nem painel do autor. Eu não recebo esses registros.

## O que ele lê

Por enquanto, a única leitura de informação da pessoa é pelas permissões que o app pede e pela Conexão Saúde.

Na Conexão Saúde, e só se a pessoa conceder cada uma, o app pode ler:

- passos, distância, exercícios e andares
- calorias ativas e calorias totais
- sono
- frequência cardíaca, frequência em repouso e variabilidade
- peso, altura, hidratação e saturação de oxigênio
- histórico e, se a pessoa permitir, leitura em segundo plano

A leitura da Conexão Saúde acontece neste celular. Esta versão não envia de volta para a Conexão Saúde o que a pessoa registra no Meu Ritmo.

Outras permissões do app, também só neste aparelho:

- notificações, para os lembretes
- serviço em primeiro plano, para a notificação ao vivo da água
- início após reiniciar o celular, para repor os lembretes
- fotos e vídeos, apenas se a pessoa escolher um arquivo

A permissão de internet está no manifesto. A tela abre de um arquivo local do próprio app. O código nativo só abre um endereço externo quando precisa levar a pessoa à página da Conexão Saúde na Play Store, para instalar ou atualizar esse app do Google. Isso não envia os dados de saúde para mim.

## Onde os dados ficam

Tudo do Meu Ritmo fica no aparelho. Apagar o app apaga o que ele guardou nele.

O que já estava na Conexão Saúde continua lá, porque esses registros pertencem aos outros apps do celular, não a uma cópia minha.

Se algum dia o app passar a sair do aparelho, guardar dado em outro lugar ou enviar algo para mim, eu aviso antes.

Cada pessoa usa o app do jeito que quiser. O código e os arquivos do projeto seguem a [GNU General Public License v3.0](LICENSE) e os [Termos de uso](TERMOS.md).

- [Privacidade](PRIVACIDADE.md)
- [Termos de uso](TERMOS.md)

## Para compilar

- JDK 17
- Android SDK 35
- Android Gradle Plugin 8.7.3
- Gradle 8.11.1 (já há `gradlew`)

A assinatura que atualiza o app já instalado não fica neste repositório.

1. Copie `keystore.properties.example` para `keystore.properties`.
2. Aponte `storeFile` para o `debug.keystore` guardado fora do Git.
3. Suba `versionCode` e `versionName` antes de instalar por cima.
4. Rode `./gradlew assembleRelease`.

O APK sai em `app/build/outputs/apk/release/`.

A interface está em `app/src/main/assets/www/index.html`.

## Licença

Este projeto está licenciado sob a [GNU General Public License v3.0](LICENSE).
