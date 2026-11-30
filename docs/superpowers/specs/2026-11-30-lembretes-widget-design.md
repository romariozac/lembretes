# Lembretes: app de tarefas com widget para Android

Especificação de design · 30/11/2026

## 1. Objetivo

Um app Android de anotações em forma de tarefas. Cada tarefa pode ter um
lembrete com data e hora. Um widget na tela inicial do celular mostra o que
está pendente e permite concluir tarefas sem abrir o app. No horário marcado,
uma notificação avisa da tarefa.

## 2. Escopo

**Dentro do escopo**

- Criar, editar, concluir, reabrir e excluir tarefas.
- Lembrete opcional com data e hora, que dispara uma notificação.
- Widget de tela inicial com a lista de pendentes, conclusão direta e atalho
  para criar tarefa.
- Funcionamento 100% offline, com dados guardados só no aparelho.
- APK gerado automaticamente pelo GitHub Actions.

**Fora do escopo (por enquanto)**

- Tarefas recorrentes (todo dia, toda semana etc.).
- Sincronização na nuvem, conta de usuário ou backup.
- Categorias, etiquetas, prioridades ou cores.
- iPhone (iOS).
- Publicação na Play Store e APK de release assinado.

## 3. Plataforma e tecnologias

| Item | Escolha |
|---|---|
| Linguagem | Kotlin |
| Interface do app | Jetpack Compose + Material 3 |
| Widget | Jetpack Glance (`glance-appwidget` + `glance-material3`) |
| Banco local | Room (com KSP) |
| Assíncrono | Coroutines + Flow |
| Estado de tela | `ViewModel` do AndroidX |
| Lembretes | `AlarmManager` + `BroadcastReceiver` |
| Injeção de dependências | Manual: um `AppContainer` criado na classe `Application` |
| Build | Gradle com Kotlin DSL e version catalog (`libs.versions.toml`) |

- Nome do app: **Lembretes**.
- `applicationId`: `app.lembretes`.
- `minSdk` 26 (Android 8.0). `targetSdk` 36. `compileSdk` 37.1, exigido pelas bibliotecas atuais do Compose.
- Textos da interface em português do Brasil, em `strings.xml`. Exceção: os rótulos de data ("Hoje", "Amanhã", "Ontem") ficam na função pura de formatação, para ela ser testável na JVM.
- Um único módulo Gradle: `app`.

## 4. Modelo de dados

Tabela `tasks` (entidade `Task`):

| Campo | Tipo | Regra |
|---|---|---|
| `id` | `Long` | Chave primária, gerada automaticamente |
| `title` | `String` | Obrigatório, não pode ser vazio nem só espaços |
| `notes` | `String` | Opcional; vazio por padrão |
| `dueAt` | `Long?` | Data e hora do lembrete em milissegundos (epoch); `null` = sem lembrete |
| `done` | `Boolean` | `false` por padrão |
| `createdAt` | `Long` | Momento da criação (epoch ms) |
| `completedAt` | `Long?` | Momento da conclusão; `null` enquanto pendente |

**Ordem das pendentes** (usada no app e no widget): `dueAt` crescente, com as
tarefas sem `dueAt` no final; empate resolvido por `createdAt` crescente.

**Ordem das concluídas**: `completedAt` decrescente (a mais recente primeiro).

**Atrasada**: tarefa pendente com `dueAt` diferente de `null` e menor que o
momento atual.

## 5. Arquitetura

Pacotes dentro de `app.lembretes`:

| Pacote | Componentes | Responsabilidade |
|---|---|---|
| `data` | `Task`, `TaskDao`, `AppDatabase`, `TaskRepository` | Persistência e as operações de negócio sobre tarefas |
| `reminder` | `ReminderScheduler`, `AlarmReminderScheduler`, `ReminderReceiver`, `SystemEventsReceiver`, `Notifications` | Agendar e cancelar alarmes, mostrar notificações, reagendar após eventos do sistema |
| `widget` | `TasksWidget`, `TasksWidgetReceiver`, `CompleteTaskAction`, `WidgetUpdater`, `GlanceWidgetUpdater` | Desenhar o widget e tratar o toque na caixinha |
| `ui` | `MainActivity`, `TaskListScreen`, `TaskEditScreen`, `TaskListViewModel`, `TaskEditViewModel` | Telas do app |
| `util` | Funções puras de ordenação, formatação de data e regra de agendamento | Lógica sem dependência do Android, testável na JVM |
| raiz | `LembretesApp`, `AppContainer` | Cria e expõe as dependências compartilhadas |

### 5.1 Ponto único de alteração: `TaskRepository`

Toda alteração em tarefas passa pelo `TaskRepository`, venha ela do app, do
widget ou da notificação. Cada operação faz três coisas, nesta ordem:

1. grava no Room;
2. agenda ou cancela o alarme pelo `ReminderScheduler`;
3. pede atualização do widget pelo `WidgetUpdater`.

`ReminderScheduler` e `WidgetUpdater` são interfaces, para que o repositório
possa ser testado com implementações falsas.

Operações:

| Operação | Efeito no alarme | Efeito na notificação já exibida |
|---|---|---|
| `save(task)` (criar ou editar) | Agenda se pendente e `dueAt` no futuro; senão cancela | Cancela, se houver |
| `complete(id)` | Cancela (mesmo se já estava concluída) | Cancela (mesmo se já estava concluída) |
| `reopen(id)` | Agenda se `dueAt` no futuro | Nenhum |
| `delete(id)` | Cancela | Cancela |
| `rescheduleAll()` | Reagenda todas as pendentes com `dueAt` no futuro; não cancela nenhum (o alarme aproximado de um lembrete recém-vencido pode estar a caminho) | Nenhum |

Regras de todas as operações:

- Ao atualizar uma tarefa existente, `save` só usa título, nota e lembrete do
  argumento; concluída e datas vêm do banco. Se a tarefa foi excluída nesse
  meio-tempo, nada é gravado.
- As alterações rodam uma por vez (mutex) e vão até o fim mesmo se a tela que
  pediu for fechada no meio.

Leitura: `observePending(): Flow<List<Task>>`,
`observeCompleted(): Flow<List<Task>>`, `get(id): Task?` e
`getPending(): List<Task>` (usado pelo widget).

### 5.2 Agendamento (`AlarmReminderScheduler`)

- Um alarme por tarefa. O `PendingIntent` usa o `id` da tarefa como
  `requestCode` e `FLAG_UPDATE_CURRENT | FLAG_IMMUTABLE`; reagendar substitui
  o alarme anterior.
- Se `AlarmManager.canScheduleExactAlarms()` for verdadeiro (ou o Android for
  anterior ao 12), usa `setExactAndAllowWhileIdle(RTC_WAKEUP, dueAt, …)`.
- Caso contrário, usa `setAndAllowWhileIdle(RTC_WAKEUP, dueAt, …)`. O lembrete
  chega, mas pode atrasar até 1 hora (janela que o Android 12+ permite).
- Regra pura (em `util`): só agenda se a tarefa estiver pendente, tiver `dueAt`
  e `dueAt > agora`.

### 5.3 Disparo do lembrete (`ReminderReceiver`)

Ao receber o alarme com o `id` da tarefa:

1. Busca a tarefa no banco. Se ela não existir mais, já estiver concluída ou
   tiver o lembrete removido ou mudado para mais tarde,
   não faz nada (cobre a corrida entre concluir e o alarme disparar).
2. Mostra a notificação (seção 7).
3. Atualiza o widget, para que a tarefa passe a aparecer como atrasada.

O mesmo receiver trata a ação "Concluir" da notificação, chamando
`TaskRepository.complete(id)`.

O trabalho assíncrono nos receivers usa `goAsync()` com uma coroutine.

### 5.4 Eventos do sistema (`SystemEventsReceiver`)

Chama `TaskRepository.rescheduleAll()` ao receber:

- `BOOT_COMPLETED` (o Android apaga os alarmes ao reiniciar);
- `MY_PACKAGE_REPLACED` (app atualizado);
- `TIME_SET` e `TIMEZONE_CHANGED`;
- `ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED` (o usuário liberou
  alarmes exatos; reagendar troca os alarmes aproximados por exatos).

O app também chama `rescheduleAll()` ao abrir a `MainActivity`, como rede de
segurança.

## 6. Telas do app

Navegação simples entre duas telas com Navigation Compose. A `MainActivity`
aceita dois tipos de entrada vindos do widget e da notificação:

- extra `EXTRA_TASK_ID` → abre a tela de edição daquela tarefa;
- ação `ACTION_NEW_TASK` → abre a tela de edição vazia.

### 6.1 Lista

- Barra superior com o título "Lembretes".
- Lista de pendentes na ordem da seção 4. Cada item mostra a caixinha, o
  título, a primeira linha da nota (se houver) e o horário do lembrete (se
  houver). O horário fica em vermelho quando a tarefa está atrasada. Enquanto
  a lista está aberta, o "agora" usado nessa regra é recalculado a cada
  minuto, para a tarefa ficar vermelha sem precisar sair da tela.
- Seção "Concluídas (N)", recolhida por padrão, com os itens riscados.
  Desmarcar a caixinha reabre a tarefa.
- Tocar no item abre a edição. Tocar na caixinha conclui ou reabre.
- Botão flutuante "+" cria uma nova tarefa.
- Estado vazio: "Nenhuma tarefa. Toque em + para criar."
- Banner de aviso no topo, mostrado só quando existe ao menos uma tarefa
  pendente com lembrete no futuro **e** falta uma permissão:
  - notificações bloqueadas → "As notificações estão desativadas" + botão
    "Ativar", que abre as configurações de notificação do app;
  - alarme exato negado → "Os lembretes podem atrasar até 1 hora" + botão
    "Permitir", que abre `ACTION_REQUEST_SCHEDULE_EXACT_ALARM`.
  Se faltarem as duas, mostra primeiro o de notificações.

### 6.2 Criar / editar

- Campo "Título" (obrigatório; o botão "Salvar" fica desabilitado enquanto
  estiver vazio ou só com espaços).
- Campo "Nota", com várias linhas.
- Linha "Lembrete": mostra "Sem lembrete" ou a data e hora escolhidas. Tocar
  abre o seletor de data e depois o de hora (Material 3). Um botão "X" remove
  o lembrete.
- Se a data e hora escolhidas já passaram, mostra o aviso "Esse horário já
  passou; não haverá notificação", sem impedir o salvamento.
- Ações: "Salvar" na barra superior; "Excluir" (só ao editar) com diálogo de
  confirmação.
- No Android 13 ou mais novo, ao salvar uma tarefa com lembrete no futuro, se
  a permissão `POST_NOTIFICATIONS` ainda não foi concedida, o app pede a
  permissão. Se o usuário negar, a tarefa é salva do mesmo jeito. Depois de
  duas recusas o próprio Android para de mostrar o pedido; a partir daí só o
  banner da lista (seção 6.1) leva às configurações.

## 7. Notificação

- Canal `lembretes`, nome "Lembretes", importância alta (som e aparece no topo
  da tela). Criado na inicialização do app.
- ID da notificação = `id` da tarefa (assim dá para cancelá-la depois).
- Título = título da tarefa. Texto = nota (com estilo expansível quando longa).
- Tocar abre a tarefa no app e fecha a notificação.
- Botão "Concluir": conclui a tarefa sem abrir o app e fecha a notificação.

## 8. Widget

- Nome na lista de widgets do celular: "Tarefas".
- Tamanho inicial 4×2 células, redimensionável na horizontal e na vertical;
  tamanho mínimo 2×2.
- Visual com `GlanceTheme` (cores dinâmicas do Material You no Android 12+).

Conteúdo:

- Cabeçalho com "Tarefas (N pendentes)" e botão "+" (abre o app com
  `ACTION_NEW_TASK`).
- Lista rolável (`LazyColumn` do Glance) com todas as pendentes, na ordem da
  seção 4. Cada linha tem:
  - caixinha que conclui a tarefa ali mesmo, via `CompleteTaskAction`
    (`ActionCallback` que chama `TaskRepository.complete`);
  - título (uma linha, cortado com reticências);
  - horário do lembrete, quando houver, em vermelho se atrasada.
- Tocar no título abre a tarefa no app.
- Sem pendentes: "Nada pendente 🎉".

Formato do horário (app e widget), por função pura em `util`:

- mesmo dia → "Hoje 14:30";
- dia seguinte → "Amanhã 09:00";
- ontem → "Ontem 18:00";
- outros dias do mesmo ano → "12/12 10:00";
- outro ano → "12/12/2027 10:00".

Atualização do widget:

- após toda operação do `TaskRepository`;
- quando um lembrete dispara (seção 5.3);
- a cada 1 hora via `updatePeriodMillis`, para corrigir rótulos como "Hoje" e
  "Amanhã" depois da meia-noite.

## 9. Permissões no `AndroidManifest.xml`

| Permissão | Para quê |
|---|---|
| `POST_NOTIFICATIONS` | Mostrar lembretes (pedida em tempo de execução no Android 13+) |
| `SCHEDULE_EXACT_ALARM` | Lembretes no minuto exato (o usuário libera nas configurações) |
| `RECEIVE_BOOT_COMPLETED` | Reagendar alarmes após reiniciar o celular |

Não usamos `USE_EXACT_ALARM`, porque a política da Play Store a reserva para
apps de despertador e calendário.

## 10. Casos de borda

| Situação | Comportamento |
|---|---|
| Lembrete salvo com horário no passado | Nenhum alarme; a tarefa aparece como atrasada |
| Horário do lembrete alterado | O alarme antigo é substituído pelo novo |
| Lembrete removido | Alarme cancelado |
| Tarefa concluída pelo app, widget ou notificação | Alarme e notificação cancelados; widget atualizado |
| Tarefa reaberta com lembrete no futuro | Alarme agendado de novo |
| Tarefa reaberta com lembrete no passado | Volta como atrasada, sem alarme |
| Tarefa excluída | Alarme e notificação cancelados |
| Alarme dispara para tarefa já concluída ou excluída | Ignorado |
| Alarme dispara depois de o lembrete ser removido ou mudado para mais tarde | Ignorado |
| Tela de edição aberta enquanto a tarefa é concluída pelo widget ou pela notificação | Salvar não reabre a tarefa: só título, nota e lembrete são gravados |
| Tela de edição aberta enquanto a tarefa é excluída | Salvar não recria a tarefa |
| Celular reiniciado, app atualizado, hora ou fuso alterado | `rescheduleAll()` |
| Permissão de notificação negada | Tarefa salva normalmente; banner na lista |
| Alarme exato negado | Alarme aproximado; banner na lista |

## 11. Testes

**Testes de unidade na JVM** (`app/src/test`), sem emulador:

- ordenação das pendentes e das concluídas;
- regra de agendamento (pendente + `dueAt` no futuro);
- detecção de tarefa atrasada;
- formatação do horário ("Hoje", "Amanhã", "Ontem", data curta e data com
  ano), com relógio e fuso fixos passados por parâmetro;
- `TaskRepository` com `TaskDao`, `ReminderScheduler` e `WidgetUpdater` falsos,
  cobrindo cada linha da tabela da seção 5.1 e os casos da seção 10 que não
  dependem do Android.

Para isso, as funções de `util` e o `TaskRepository` recebem o "agora" por um
`Clock` (ou função `() -> Long`) injetado.

**Verificação manual no aparelho** (roteiro no README):

1. Criar tarefa com lembrete para daqui a 2 minutos e conferir a notificação.
2. Concluir pela notificação e conferir o widget.
3. Concluir pelo widget e conferir o app.
4. Reiniciar o celular com um lembrete pendente e conferir que ele dispara.

## 12. Build e entrega

- Workflow `.github/workflows/android.yml`, disparado em push e pull request:
  1. JDK 21 (Temurin);
  2. cache do Gradle;
  3. `./gradlew testDebugUnitTest assembleDebug`;
  4. publica `app-debug.apk` como artefato `lembretes-apk`.
- O APK de debug é assinado com a chave de debug, o que basta para instalar no
  celular (habilitando "instalar apps desconhecidos").
- `README.md` em português explica como baixar o APK nas Actions, instalar,
  adicionar o widget e rodar o roteiro de verificação manual.
