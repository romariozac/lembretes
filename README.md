# Lembretes

App Android de tarefas com lembrete e widget na tela inicial.

- Crie tarefas com título, nota e, se quiser, data e hora de lembrete.
- No horário marcado chega uma notificação com o botão **Concluir**.
- O widget **Tarefas** mostra o que está pendente e deixa concluir sem abrir o app.

Funciona no Android 8.0 ou mais novo.

## Instalar no celular

1. No GitHub, abra a aba **Actions** do repositório e entre na execução mais recente do workflow **Android** que terminou com sucesso. (é preciso estar logado no GitHub para baixar)
2. Em **Artifacts**, baixe **lembretes-apk**. Vem um `.zip`: extraia e use o `app-debug.apk` que está dentro.
3. Passe o `app-debug.apk` para o celular e toque nele para instalar.
4. Se o Android pedir, permita "instalar apps desconhecidos" para o app que abriu o arquivo.
5. Se o Google Play Protect avisar que o app é desconhecido, toque em **Instalar mesmo assim** (o app foi gerado por este repositório e não está na Play Store).

Os arquivos das Actions expiram depois de 90 dias; use sempre uma execução recente.

## Adicionar o widget

Toque e segure num espaço vazio da tela inicial, escolha **Widgets**, procure **Lembretes** e arraste o widget **Tarefas** para a tela. Para mudar o tamanho, toque e segure o widget.

## Permissões

- **Notificações** (Android 13+): o app pede ao salvar uma tarefa com lembrete.
- **Alarmes e lembretes** (Android 12+): sem ela, o lembrete pode chegar até 1 hora atrasado. Se estiver desligada, a lista mostra um aviso com o botão **Permitir**.

## Roteiro de verificação manual

1. Crie uma tarefa com lembrete para daqui a 2 minutos e confira se a notificação chega.
2. Toque em **Concluir** na notificação e confira que a tarefa sumiu do widget.
3. Crie outra tarefa, marque a caixinha dela no widget e confira que ela aparece em **Concluídas** no app.
4. Crie uma tarefa com lembrete para daqui a 5 minutos, reinicie o celular e confira que a notificação chega.

## Desenvolvimento

Requisitos: JDK 21 e Android SDK com `platforms;android-37.1` e `build-tools;36.0.0`. Crie o arquivo `local.properties` com `sdk.dir=/caminho/do/android-sdk`.

Os testes têm nomes com acento: rode o Gradle num terminal com locale UTF-8 (por exemplo `export LC_ALL=C.UTF-8`).

```bash
./gradlew testDebugUnitTest   # testes de unidade
./gradlew assembleDebug       # gera app/build/outputs/apk/debug/app-debug.apk
```

- Especificação: [`docs/superpowers/specs/2026-11-30-lembretes-widget-design.md`](docs/superpowers/specs/2026-11-30-lembretes-widget-design.md)
- Plano de implementação: [`docs/superpowers/plans/2026-11-30-lembretes-widget.md`](docs/superpowers/plans/2026-11-30-lembretes-widget.md)
