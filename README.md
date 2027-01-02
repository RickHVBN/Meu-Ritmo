# Meu Ritmo

O Meu Ritmo (`com.meuritmo.app`) é um app pessoal de saúde para Android. Ele mostra, neste celular, o ritmo do dia: passos, movimento, calorias, sono, coração, peso, altura, oxigênio, água e os lembretes que a própria pessoa configurou.

A versão de partida deste repositório é 0.1.105.56 (versionCode 1105050). A versão nativa pode aparecer em português, inglês ou espanhol. A interface atual continua em `app/src/main/assets/www/index.html`. As primeiras telas nativas estão em `app/src/main/java/com/meuritmo/app/nativo/`.

## O que ele faz

- Mostra a atividade do dia e os registros que a pessoa acompanha.
- Lê, quando a pessoa permite, os dados da Conexão Saúde (Health Connect) e preenche os cartões neste aparelho.
- Avisa com notificações de lembrete, inclusive a notificação ao vivo da água.
- Guarda as preferências e o que a pessoa anota no próprio app.

Não há conta, servidor nem painel do autor. Eu não recebo esses registros.

## O que ele lê

O app lê pelas permissões que pede, pela Conexão Saúde e pelos arquivos que a pessoa escolher importar (Samsung Health, Zepp Life e OpenVitals).

Na Conexão Saúde, e só se a pessoa conceder cada uma, o app pode ler:

- acompanhamento do ciclo: atividade sexual, escape, menstruação, muco cervical e teste de ovulação
- atividade: andares, calorias, distância, exercícios, elevação, cadeira de rodas, passos, planos de treino, potência, trajeto, velocidade e VO₂ máx.
- bem-estar: mindfulness
- medidas corporais: água corporal, altura, gordura, massa magra, massa óssea, peso e taxa metabólica basal
- nutrição e hidratação
- sinais vitais: frequência cardíaca, repouso, glicemia, pressão, ritmo respiratório, oxigênio, temperatura corporal, temperatura basal, temperatura da pele e variabilidade
- sono
- dados anteriores, leitura em segundo plano e trajeto do exercício, se a pessoa permitir

Os tipos que ainda não têm tela ficam guardados neste aparelho, na cópia local da leitura.

A leitura da Conexão Saúde acontece neste celular. Esta versão não envia de volta para a Conexão Saúde o que a pessoa registra no Meu Ritmo.

Outras permissões do app, também só neste aparelho:

- notificações, para os lembretes
- serviço em primeiro plano, para a notificação ao vivo da água
- início após reiniciar o celular, para repor os lembretes
- fotos e vídeos, apenas se a pessoa escolher um arquivo

A permissão de internet está no manifesto. A tela abre de um arquivo local do próprio app. Ao abrir o mapa de um treino com rota, o app baixa as imagens do mapa da CARTO ou do OpenStreetMap. Esses serviços recebem o endereço IP do aparelho e a região do mapa que está sendo mostrada. O app também pode abrir a página da Conexão Saúde na Play Store. Isso não envia os dados de saúde para mim.

## Onde os dados ficam

Os dados do Meu Ritmo ficam no aparelho. Apagar o app apaga o que está nele no aparelho. O backup automático do Android fica ativado neste app. Se o backup também estiver ligado no celular, o Android pode enviar uma cópia dos dados do app para a conta Google da própria pessoa que o usa, e essa cópia pode voltar em uma reinstalação. Ela não vai para a minha conta, e eu não tenho acesso a ela.

O que já estava na Conexão Saúde continua lá, porque esses registros pertencem aos outros apps do celular, não a uma cópia minha.

Se algum dia o app passar a sair do aparelho, guardar dado em outro lugar ou enviar algo para mim, eu aviso antes.

O código é distribuído sob a GPL 3 (arquivo LICENSE). O nome, o ícone e o Broto seguem o que está nos termos. Em Sobre o app, a versão nativa mostra as novidades e a tela Política e licença, com privacidade, termos de uso e a GPL 3. A versão nativa também tem a paleta, o estilo e o contraste dos Temas, o apagar de dados, o adicionar resultado de exame, os termos da primeira abertura e a tela de boas-vindas. As telas de detalhe, a Conexão Saúde, os treinos, os exames e a prévia da importação também estão na versão nativa.

- [Privacidade](PRIVACIDADE.md)
- [Termos de uso](TERMOS.md)
- [Uso de IA](AI-USE.md)

Link da nossa comunidade no Telegram: https://t.me/+i6vsd1YOv3w3MWI5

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
