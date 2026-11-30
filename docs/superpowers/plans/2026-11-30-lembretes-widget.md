# Lembretes: plano de implementação

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** App Android de tarefas com lembrete por notificação e widget de tela inicial que lista as pendentes e permite concluí-las.

**Architecture:** Um módulo `app` em Kotlin. Toda alteração passa pelo `TaskRepository`, que grava no Room, agenda ou cancela o alarme (`ReminderScheduler`) e atualiza o widget (`WidgetUpdater`). A lógica pura (ordenação, regras de agendamento, datas e avisos) fica em `util` e é testada na JVM. A integração com o Android (AlarmManager, notificações, Glance, telas Compose) fica nas bordas.

**Tech Stack:** Kotlin 2.4.21 (Kotlin embutido do AGP 9.5.3), Gradle 9.9.3, Jetpack Compose (BOM 2026.11.01) + Material 3, Glance 1.2.0 (com WorkManager 2.12.0), Room 2.8.5 + KSP 2.3.14, Navigation Compose 2.10.2, Coroutines 1.11.0, JUnit 4.

**Especificação:** `docs/superpowers/specs/2026-11-30-lembretes-widget-design.md`

**Nota:** este plano foi atualizado durante a execução com as correções pedidas nas revisões de cada task; o código abaixo é o que está no repositório.

---

## Pré-requisitos (verificados neste ambiente)

- JDK 21.
- Android SDK com `platforms;android-37.1` e `build-tools;36.0.0`.
  - As bibliotecas da BOM 2026.11.01 exigem compilar contra a API 37.1. Por isso `compileSdk` é 37.1 e `targetSdk` continua 36, como diz a especificação.
- `local.properties` na raiz do projeto (fora do git) com `sdk.dir=/caminho/do/android-sdk`.
- Uma instalação do Gradle 9.x, só para gerar o wrapper na Task 1.

Todos os comandos rodam na raiz do repositório.

## Estrutura de arquivos

```
.gitignore
settings.gradle.kts
build.gradle.kts
gradle.properties
gradle/libs.versions.toml
gradle/wrapper/…                     (gerado)
gradlew, gradlew.bat                 (gerados)
README.md
.github/workflows/android.yml
app/build.gradle.kts
app/src/main/AndroidManifest.xml
app/src/main/res/values/strings.xml
app/src/main/res/values/colors.xml
app/src/main/res/drawable/ic_*.xml   (ícones vetoriais)
app/src/main/res/mipmap-anydpi/ic_launcher.xml
app/src/main/res/xml/tasks_widget_info.xml
app/src/main/java/app/lembretes/
  LembretesApp.kt          Application: cria o AppContainer e o canal de notificação
  AppContainer.kt          dependências compartilhadas (DI manual)
  AppIntents.kt            intents que abrem o app (nova tarefa / abrir tarefa)
  data/Task.kt             entidade Room
  data/TaskDao.kt          consultas
  data/AppDatabase.kt      banco Room
  data/TaskRepository.kt   ponto único de alteração
  reminder/ReminderScheduler.kt       interface (alarme + notificação)
  reminder/AlarmReminderScheduler.kt  implementação com AlarmManager
  reminder/Notifications.kt           canal, exibir e fechar notificações
  reminder/ReminderReceiver.kt        alarme disparou / botão "Concluir"
  reminder/SystemEventsReceiver.kt    reinício, atualização, hora e fuso → reagendar
  reminder/ReceiverAsync.kt           goAsync + coroutine
  widget/WidgetUpdater.kt             interface
  widget/GlanceWidgetUpdater.kt       implementação com Glance
  widget/TasksWidget.kt               visual do widget
  widget/TasksWidgetReceiver.kt       receiver do widget
  widget/CompleteTaskAction.kt        caixinha do widget
  util/TaskRules.kt        ordenação, agendar?, atrasada?
  util/DueFormat.kt        "Hoje 14:30" e conversões dos seletores
  util/PermissionBanner.kt qual aviso de permissão mostrar
  ui/theme/Theme.kt
  ui/MainActivity.kt
  ui/Routes.kt             rotas + intent → rota
  ui/LembretesNavHost.kt
  ui/list/TaskListViewModel.kt
  ui/list/TaskListScreen.kt
  ui/edit/TaskEditViewModel.kt
  ui/edit/TaskEditScreen.kt
app/src/test/java/app/lembretes/
  util/TaskRulesTest.kt
  util/DueFormatTest.kt
  util/PermissionBannerTest.kt
  data/Fakes.kt
  data/TaskRepositoryTest.kt
  ui/RoutesTest.kt
```

---

### Task 1: Esqueleto do projeto

Cria o projeto Gradle, os recursos (textos, ícones) e uma `MainActivity` provisória. Ao final, o APK compila.

**Files:**
- Create: `.gitignore`, `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `gradle/libs.versions.toml`
- Create: `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`
- Create: `app/src/main/res/values/strings.xml`, `app/src/main/res/values/colors.xml`
- Create: `app/src/main/res/drawable/ic_add.xml`, `ic_arrow_back.xml`, `ic_check.xml`, `ic_close.xml`, `ic_delete.xml`, `ic_notification.xml`, `ic_launcher_foreground.xml`
- Create: `app/src/main/res/mipmap-anydpi/ic_launcher.xml`
- Create: `app/src/main/java/app/lembretes/ui/theme/Theme.kt`, `app/src/main/java/app/lembretes/ui/MainActivity.kt`
- Generate: `gradlew`, `gradlew.bat`, `gradle/wrapper/*`

- [ ] **Step 1: Arquivos de configuração do Gradle**

**Arquivo:** `.gitignore`
```gitignore
.gradle/
.kotlin/
build/
local.properties
.idea/
*.iml
.DS_Store
captures/
```

**Arquivo:** `settings.gradle.kts`
```kotlin
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "Lembretes"
include(":app")
```

**Arquivo:** `build.gradle.kts`
```kotlin
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
}
```

**Arquivo:** `gradle.properties`
```properties
org.gradle.jvmargs=-Xmx3g -Dfile.encoding=UTF-8
android.useAndroidX=true
```

**Arquivo:** `gradle/libs.versions.toml`
```toml
[versions]
agp = "9.5.3"
kotlin = "2.4.21"
ksp = "2.3.14"
composeBom = "2026.11.01"
activityCompose = "1.13.0"
lifecycle = "2.11.1"
navigation = "2.10.2"
coreKtx = "1.19.1"
room = "2.8.5"
glance = "1.2.0"
work = "2.12.0"
coroutines = "1.11.0"
junit = "4.13.2"

[libraries]
androidx-core-ktx = { group = "androidx.core", name = "core-ktx", version.ref = "coreKtx" }
androidx-activity-compose = { group = "androidx.activity", name = "activity-compose", version.ref = "activityCompose" }
androidx-lifecycle-viewmodel-compose = { group = "androidx.lifecycle", name = "lifecycle-viewmodel-compose", version.ref = "lifecycle" }
androidx-lifecycle-runtime-compose = { group = "androidx.lifecycle", name = "lifecycle-runtime-compose", version.ref = "lifecycle" }
androidx-navigation-compose = { group = "androidx.navigation", name = "navigation-compose", version.ref = "navigation" }
androidx-compose-bom = { group = "androidx.compose", name = "compose-bom", version.ref = "composeBom" }
androidx-compose-ui = { group = "androidx.compose.ui", name = "ui" }
androidx-compose-material3 = { group = "androidx.compose.material3", name = "material3" }
androidx-room-runtime = { group = "androidx.room", name = "room-runtime", version.ref = "room" }
androidx-room-ktx = { group = "androidx.room", name = "room-ktx", version.ref = "room" }
androidx-room-compiler = { group = "androidx.room", name = "room-compiler", version.ref = "room" }
androidx-glance-appwidget = { group = "androidx.glance", name = "glance-appwidget", version.ref = "glance" }
androidx-work-runtime = { group = "androidx.work", name = "work-runtime", version.ref = "work" }
kotlinx-coroutines-android = { group = "org.jetbrains.kotlinx", name = "kotlinx-coroutines-android", version.ref = "coroutines" }
kotlinx-coroutines-test = { group = "org.jetbrains.kotlinx", name = "kotlinx-coroutines-test", version.ref = "coroutines" }
junit = { group = "junit", name = "junit", version.ref = "junit" }

[plugins]
android-application = { id = "com.android.application", version.ref = "agp" }
kotlin-compose = { id = "org.jetbrains.kotlin.plugin.compose", version.ref = "kotlin" }
ksp = { id = "com.google.devtools.ksp", version.ref = "ksp" }
```

O AGP 9 já compila Kotlin sozinho ("Kotlin embutido"), então **não** se aplica `org.jetbrains.kotlin.android`. O plugin do compilador do Compose, na versão 2.4.21, também sobe o Kotlin do build para 2.4.21.

**Arquivo:** `app/build.gradle.kts`
```kotlin
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "app.lembretes"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "app.lembretes"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.work.runtime)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
```

- [ ] **Step 2: Manifesto e recursos**

**Arquivo:** `app/src/main/AndroidManifest.xml`
```xml
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">

    <application
        android:allowBackup="false"
        android:icon="@mipmap/ic_launcher"
        android:label="@string/app_name"
        android:supportsRtl="true"
        android:theme="@android:style/Theme.Material.Light.NoActionBar">

        <activity
            android:name=".ui.MainActivity"
            android:exported="true"
            android:launchMode="singleTop">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>

    </application>
</manifest>
```

**Arquivo:** `app/src/main/res/values/strings.xml`
```xml
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <string name="app_name">Lembretes</string>
    <string name="new_task">Nova tarefa</string>
    <string name="edit_task">Editar tarefa</string>
    <string name="empty_list">Nenhuma tarefa. Toque em + para criar.</string>
    <string name="completed_header">Concluídas (%1$d)</string>
    <string name="title_label">Título</string>
    <string name="notes_label">Nota</string>
    <string name="reminder_label">Lembrete</string>
    <string name="no_reminder">Sem lembrete</string>
    <string name="remove_reminder">Remover lembrete</string>
    <string name="reminder_in_past">Esse horário já passou; não haverá notificação.</string>
    <string name="save">Salvar</string>
    <string name="delete">Excluir</string>
    <string name="delete_confirm_title">Excluir tarefa?</string>
    <string name="delete_confirm_text">Essa ação não pode ser desfeita.</string>
    <string name="cancel">Cancelar</string>
    <string name="next">Próximo</string>
    <string name="ok">OK</string>
    <string name="back">Voltar</string>
    <string name="banner_notifications">As notificações estão desativadas</string>
    <string name="banner_notifications_action">Ativar</string>
    <string name="banner_exact">Os lembretes podem atrasar até 1 hora</string>
    <string name="banner_exact_action">Permitir</string>
    <string name="channel_name">Lembretes</string>
    <string name="action_complete">Concluir</string>
    <string name="widget_complete">Concluir %1$s</string>
    <string name="widget_name">Tarefas</string>
    <string name="widget_title">Tarefas</string>
    <string name="widget_description">Suas tarefas pendentes na tela inicial</string>
    <string name="widget_empty">Nada pendente 🎉</string>
    <plurals name="widget_header">
        <item quantity="one">Tarefas (%d pendente)</item>
        <item quantity="other">Tarefas (%d pendentes)</item>
    </plurals>
</resources>
```

**Arquivo:** `app/src/main/res/values/colors.xml`
```xml
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <color name="ic_launcher_background">#FFF9A825</color>
</resources>
```

Ícones vetoriais (traços do Material Icons, brancos; o Compose e o Glance aplicam a cor na hora de desenhar):

**Arquivo:** `app/src/main/res/drawable/ic_add.xml`
```xml
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
    <path
        android:fillColor="#FFFFFFFF"
        android:pathData="M19,13h-6v6h-2v-6H5v-2h6V5h2v6h6v2z" />
</vector>
```

**Arquivo:** `app/src/main/res/drawable/ic_arrow_back.xml`
```xml
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:autoMirrored="true"
    android:viewportWidth="24"
    android:viewportHeight="24">
    <path
        android:fillColor="#FFFFFFFF"
        android:pathData="M20,11H7.83l5.59,-5.59L12,4l-8,8 8,8 1.41,-1.41L7.83,13H20v-2z" />
</vector>
```

**Arquivo:** `app/src/main/res/drawable/ic_check.xml`
```xml
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
    <path
        android:fillColor="#FFFFFFFF"
        android:pathData="M9,16.17L4.83,12l-1.42,1.41L9,19 21,7l-1.41,-1.41z" />
</vector>
```

**Arquivo:** `app/src/main/res/drawable/ic_close.xml`
```xml
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
    <path
        android:fillColor="#FFFFFFFF"
        android:pathData="M19,6.41L17.59,5 12,10.59 6.41,5 5,6.41 10.59,12 5,17.59 6.41,19 12,13.41 17.59,19 19,17.59 13.41,12z" />
</vector>
```

**Arquivo:** `app/src/main/res/drawable/ic_delete.xml`
```xml
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
    <path
        android:fillColor="#FFFFFFFF"
        android:pathData="M6,19c0,1.1 0.9,2 2,2h8c1.1,0 2,-0.9 2,-2V7H6v12zM19,4h-3.5l-1,-1h-5l-1,1H5v2h14V4z" />
</vector>
```

**Arquivo:** `app/src/main/res/drawable/ic_notification.xml`
```xml
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
    <path
        android:fillColor="#FFFFFFFF"
        android:pathData="M12,22c1.1,0 2,-0.9 2,-2h-4c0,1.1 0.89,2 2,2zM18,16v-5c0,-3.07 -1.64,-5.64 -4.5,-6.32V4c0,-0.83 -0.67,-1.5 -1.5,-1.5s-1.5,0.67 -1.5,1.5v0.68C7.63,5.36 6,7.92 6,11v5l-2,2v1h16v-1l-2,-2z" />
</vector>
```

**Arquivo:** `app/src/main/res/drawable/ic_launcher_foreground.xml`
```xml
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
    <group
        android:scaleX="2"
        android:scaleY="2"
        android:translateX="30"
        android:translateY="30">
        <path
            android:fillColor="#FFFFFFFF"
            android:pathData="M9,16.17L4.83,12l-1.42,1.41L9,19 21,7l-1.41,-1.41z" />
    </group>
</vector>
```

**Arquivo:** `app/src/main/res/mipmap-anydpi/ic_launcher.xml`
```xml
<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@color/ic_launcher_background" />
    <foreground android:drawable="@drawable/ic_launcher_foreground" />
    <monochrome android:drawable="@drawable/ic_launcher_foreground" />
</adaptive-icon>
```

- [ ] **Step 3: Tema e MainActivity provisória**

**Arquivo:** `app/src/main/java/app/lembretes/ui/theme/Theme.kt`
```kotlin
package app.lembretes.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

/** Cores do Material You no Android 12+; paleta padrão do Material 3 antes disso. */
@Composable
fun LembretesTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val colorScheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> darkColorScheme()
        else -> lightColorScheme()
    }
    MaterialTheme(colorScheme = colorScheme, content = content)
}
```

**Arquivo:** `app/src/main/java/app/lembretes/ui/MainActivity.kt`
```kotlin
package app.lembretes.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.lembretes.R
import app.lembretes.ui.theme.LembretesTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LembretesTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    Text(stringResource(R.string.app_name))
                }
            }
        }
    }
}
```

- [ ] **Step 4: Gerar o wrapper do Gradle**

Run:
```bash
echo "sdk.dir=$ANDROID_HOME" > local.properties   # ajuste o caminho do SDK se necessário
gradle wrapper --gradle-version 9.9.3
```
Expected: `BUILD SUCCESSFUL` e os arquivos `gradlew`, `gradlew.bat`, `gradle/wrapper/gradle-wrapper.jar` e `gradle/wrapper/gradle-wrapper.properties` criados.

- [ ] **Step 5: Compilar**

Run: `./gradlew assembleDebug`
Expected: `BUILD SUCCESSFUL` e o arquivo `app/build/outputs/apk/debug/app-debug.apk` existe.

- [ ] **Step 6: Commit**

```bash
git add .gitignore settings.gradle.kts build.gradle.kts gradle.properties gradle gradlew gradlew.bat app
git commit -m "build: esqueleto do projeto Android com Compose, Glance e Room"
```

---

### Task 2: Modelo `Task` e regras de tarefas

**Files:**
- Create: `app/src/main/java/app/lembretes/data/Task.kt`
- Create: `app/src/main/java/app/lembretes/util/TaskRules.kt`
- Test: `app/src/test/java/app/lembretes/util/TaskRulesTest.kt`

- [ ] **Step 1: Criar a entidade**

**Arquivo:** `app/src/main/java/app/lembretes/data/Task.kt`
```kotlin
package app.lembretes.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Uma tarefa, o único tipo de item do app.
 * Datas em milissegundos desde 1970 (epoch).
 */
@Entity(tableName = "tasks")
data class Task(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val notes: String = "",
    /** Data e hora do lembrete; null = sem lembrete. */
    val dueAt: Long? = null,
    val done: Boolean = false,
    /** Preenchido pelo TaskRepository ao criar a tarefa. */
    val createdAt: Long = 0,
    /** Momento da conclusão; null enquanto pendente. */
    val completedAt: Long? = null,
)
```

- [ ] **Step 2: Escrever o teste que falha**

**Arquivo:** `app/src/test/java/app/lembretes/util/TaskRulesTest.kt`
```kotlin
package app.lembretes.util

import app.lembretes.data.Task
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskRulesTest {
    private fun task(
        id: Long,
        dueAt: Long? = null,
        createdAt: Long = 0,
        done: Boolean = false,
        completedAt: Long? = null,
    ) = Task(id = id, title = "t$id", dueAt = dueAt, createdAt = createdAt, done = done, completedAt = completedAt)

    @Test
    fun `pendentes com lembrete vêm antes, do mais cedo ao mais tarde`() {
        val sorted = sortPending(listOf(task(1, dueAt = 300), task(2), task(3, dueAt = 100)))
        assertEquals(listOf(3L, 1L, 2L), sorted.map { it.id })
    }

    @Test
    fun `empate no lembrete é resolvido pela criação`() {
        val sorted = sortPending(listOf(task(1, dueAt = 100, createdAt = 20), task(2, dueAt = 100, createdAt = 10)))
        assertEquals(listOf(2L, 1L), sorted.map { it.id })
    }

    @Test
    fun `pendentes sem lembrete ficam no fim na ordem de criação`() {
        val sorted = sortPending(listOf(task(1, createdAt = 20), task(2, createdAt = 10), task(3, dueAt = 5)))
        assertEquals(listOf(3L, 2L, 1L), sorted.map { it.id })
    }

    @Test
    fun `concluídas mais recentes vêm primeiro`() {
        val sorted = sortCompleted(
            listOf(
                task(1, done = true, completedAt = 10),
                task(2, done = true, completedAt = 30),
                task(3, done = true, completedAt = 20),
            ),
        )
        assertEquals(listOf(2L, 3L, 1L), sorted.map { it.id })
    }

    @Test
    fun `só agenda tarefa pendente com lembrete no futuro`() {
        assertTrue(shouldSchedule(task(1, dueAt = 1_001), now = 1_000))
        assertFalse(shouldSchedule(task(1, dueAt = 1_000), now = 1_000))
        assertFalse(shouldSchedule(task(1, dueAt = 999), now = 1_000))
        assertFalse(shouldSchedule(task(1), now = 1_000))
        assertFalse(shouldSchedule(task(1, dueAt = 2_000, done = true), now = 1_000))
    }

    @Test
    fun `atrasada é pendente com lembrete no passado`() {
        assertTrue(isOverdue(task(1, dueAt = 999), now = 1_000))
        assertFalse(isOverdue(task(1, dueAt = 1_001), now = 1_000))
        assertFalse(isOverdue(task(1), now = 1_000))
        assertFalse(isOverdue(task(1, dueAt = 999, done = true), now = 1_000))
    }
}
```

- [ ] **Step 3: Rodar e ver falhar**

Run: `./gradlew :app:testDebugUnitTest --tests "app.lembretes.util.TaskRulesTest"`
Expected: FAIL na compilação com `Unresolved reference 'sortPending'` (e as demais funções).

- [ ] **Step 4: Implementar**

**Arquivo:** `app/src/main/java/app/lembretes/util/TaskRules.kt`
```kotlin
package app.lembretes.util

import app.lembretes.data.Task

/** Pendentes: com lembrete primeiro (do mais cedo ao mais tarde), sem lembrete no fim; empate pela criação. */
fun sortPending(tasks: List<Task>): List<Task> =
    tasks.sortedWith(compareBy<Task>({ it.dueAt == null }, { it.dueAt }, { it.createdAt }, { it.id }))

/** Concluídas: a concluída mais recentemente primeiro. */
fun sortCompleted(tasks: List<Task>): List<Task> =
    tasks.sortedWith(compareByDescending<Task> { it.completedAt ?: 0L }.thenByDescending { it.id })

/** Só existe alarme para tarefa pendente com lembrete no futuro. */
fun shouldSchedule(task: Task, now: Long): Boolean =
    !task.done && task.dueAt != null && task.dueAt > now

/** Tarefa pendente cujo lembrete já passou. */
fun isOverdue(task: Task, now: Long): Boolean =
    !task.done && task.dueAt != null && task.dueAt < now
```

- [ ] **Step 5: Rodar e ver passar**

Run: `./gradlew :app:testDebugUnitTest --tests "app.lembretes.util.TaskRulesTest"`
Expected: `BUILD SUCCESSFUL` (6 testes).

- [ ] **Step 6: Commit**

```bash
git add app/src/main/java/app/lembretes/data/Task.kt app/src/main/java/app/lembretes/util/TaskRules.kt app/src/test/java/app/lembretes/util/TaskRulesTest.kt
git commit -m "feat: modelo de tarefa e regras de ordenação e agendamento"
```

---

### Task 3: Datas (formatação e seletores)

**Files:**
- Create: `app/src/main/java/app/lembretes/util/DueFormat.kt`
- Test: `app/src/test/java/app/lembretes/util/DueFormatTest.kt`

- [ ] **Step 1: Escrever o teste que falha**

**Arquivo:** `app/src/test/java/app/lembretes/util/DueFormatTest.kt`
```kotlin
package app.lembretes.util

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class DueFormatTest {
    private val zone = ZoneId.of("America/Sao_Paulo")

    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        LocalDateTime.of(year, month, day, hour, minute).atZone(zone).toInstant().toEpochMilli()

    private val now = at(2026, 11, 30, 10, 0)

    @Test
    fun `mesmo dia mostra Hoje`() =
        assertEquals("Hoje 14:30", formatDue(at(2026, 11, 30, 14, 30), now, zone))

    @Test
    fun `dia seguinte mostra Amanhã`() =
        assertEquals("Amanhã 09:00", formatDue(at(2026, 12, 1, 9, 0), now, zone))

    @Test
    fun `dia anterior mostra Ontem`() =
        assertEquals("Ontem 18:00", formatDue(at(2026, 11, 29, 18, 0), now, zone))

    @Test
    fun `outro dia do mesmo ano mostra dia e mês`() =
        assertEquals("12/12 10:00", formatDue(at(2026, 12, 12, 10, 0), now, zone))

    @Test
    fun `outro ano mostra a data completa`() =
        assertEquals("12/12/2027 10:00", formatDue(at(2027, 12, 12, 10, 0), now, zone))

    @Test
    fun `usa o fuso informado`() {
        val due = at(2026, 11, 30, 23, 30) // 02:30 do dia 1º em UTC
        assertEquals("Hoje 23:30", formatDue(due, now, zone))
        assertEquals("Amanhã 02:30", formatDue(due, now, ZoneOffset.UTC))
    }

    @Test
    fun `sugestão é a próxima hora cheia`() =
        assertEquals(at(2026, 11, 30, 11, 0), suggestedDueAt(at(2026, 11, 30, 10, 17), zone))

    @Test
    fun `sugestão perto da meia-noite vai para o dia seguinte`() =
        assertEquals(at(2026, 12, 1, 0, 0), suggestedDueAt(at(2026, 11, 30, 23, 40), zone))

    @Test
    fun `data do seletor é a meia-noite UTC do dia local`() =
        assertEquals(
            Instant.parse("2026-11-30T00:00:00Z").toEpochMilli(),
            toPickerDateMillis(at(2026, 11, 30, 22, 0), zone),
        )

    @Test
    fun `junta o dia do seletor com a hora local`() =
        assertEquals(
            at(2026, 12, 12, 14, 30),
            combineDateAndTime(Instant.parse("2026-12-12T00:00:00Z").toEpochMilli(), 14, 30, zone),
        )

    @Test
    fun `separa hora e minuto no fuso local`() =
        assertEquals(14 to 30, hourAndMinute(at(2026, 11, 30, 14, 30), zone))
}
```

- [ ] **Step 2: Rodar e ver falhar**

Run: `./gradlew :app:testDebugUnitTest --tests "app.lembretes.util.DueFormatTest"`
Expected: FAIL na compilação com `Unresolved reference 'formatDue'`.

- [ ] **Step 3: Implementar**

**Arquivo:** `app/src/main/java/app/lembretes/util/DueFormat.kt`
```kotlin
package app.lembretes.util

import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

private val TIME = DateTimeFormatter.ofPattern("HH:mm")
private val DAY_MONTH = DateTimeFormatter.ofPattern("dd/MM")
private val FULL_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy")

/**
 * Texto curto do horário do lembrete: "Hoje 14:30", "Amanhã 09:00", "Ontem 18:00",
 * "12/12 10:00" (mesmo ano) ou "12/12/2027 10:00" (outro ano).
 * Os rótulos ficam aqui, e não em strings.xml, para a função ser testável na JVM.
 */
fun formatDue(dueAt: Long, now: Long, zone: ZoneId): String {
    val due = Instant.ofEpochMilli(dueAt).atZone(zone)
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val time = due.format(TIME)
    return when (due.toLocalDate()) {
        today -> "Hoje $time"
        today.plusDays(1) -> "Amanhã $time"
        today.minusDays(1) -> "Ontem $time"
        else -> if (due.year == today.year) "${due.format(DAY_MONTH)} $time" else "${due.format(FULL_DATE)} $time"
    }
}

/** Horário sugerido para um lembrete novo: a próxima hora cheia. */
fun suggestedDueAt(now: Long, zone: ZoneId): Long =
    Instant.ofEpochMilli(now).atZone(zone)
        .truncatedTo(ChronoUnit.HOURS)
        .plusHours(1)
        .toInstant()
        .toEpochMilli()

/** O DatePicker do Material 3 trabalha com a meia-noite UTC do dia escolhido. */
fun toPickerDateMillis(epochMillis: Long, zone: ZoneId): Long =
    Instant.ofEpochMilli(epochMillis).atZone(zone)
        .toLocalDate()
        .atStartOfDay(ZoneOffset.UTC)
        .toInstant()
        .toEpochMilli()

/** Junta o dia vindo do DatePicker (meia-noite UTC) com hora e minuto no fuso [zone]. */
fun combineDateAndTime(pickerDateMillis: Long, hour: Int, minute: Int, zone: ZoneId): Long {
    val date = Instant.ofEpochMilli(pickerDateMillis).atZone(ZoneOffset.UTC).toLocalDate()
    return LocalDateTime.of(date, LocalTime.of(hour, minute)).atZone(zone).toInstant().toEpochMilli()
}

/** Hora e minuto de um instante no fuso [zone], para iniciar o TimePicker. */
fun hourAndMinute(epochMillis: Long, zone: ZoneId): Pair<Int, Int> {
    val time = Instant.ofEpochMilli(epochMillis).atZone(zone)
    return time.hour to time.minute
}
```

- [ ] **Step 4: Rodar e ver passar**

Run: `./gradlew :app:testDebugUnitTest --tests "app.lembretes.util.DueFormatTest"`
Expected: `BUILD SUCCESSFUL` (11 testes).

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/app/lembretes/util/DueFormat.kt app/src/test/java/app/lembretes/util/DueFormatTest.kt
git commit -m "feat: formatação do horário do lembrete e conversões dos seletores"
```

---

### Task 4: Qual aviso de permissão mostrar

**Files:**
- Create: `app/src/main/java/app/lembretes/util/PermissionBanner.kt`
- Test: `app/src/test/java/app/lembretes/util/PermissionBannerTest.kt`

- [ ] **Step 1: Escrever o teste que falha**

**Arquivo:** `app/src/test/java/app/lembretes/util/PermissionBannerTest.kt`
```kotlin
package app.lembretes.util

import app.lembretes.data.Task
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PermissionBannerTest {
    private val now = 1_000L
    private val withFutureReminder = listOf(Task(id = 1, title = "a", dueAt = now + 1))
    private val withoutFutureReminder = listOf(Task(id = 1, title = "a", dueAt = now - 1), Task(id = 2, title = "b"))

    @Test
    fun `sem lembrete no futuro não mostra aviso`() =
        assertNull(bannerFor(withoutFutureReminder, now, notificationsEnabled = false, exactAlarmsAllowed = false))

    @Test
    fun `notificações bloqueadas mostram o aviso de notificações`() =
        assertEquals(
            Banner.NOTIFICATIONS,
            bannerFor(withFutureReminder, now, notificationsEnabled = false, exactAlarmsAllowed = true),
        )

    @Test
    fun `faltando as duas permissões o aviso de notificações vem primeiro`() =
        assertEquals(
            Banner.NOTIFICATIONS,
            bannerFor(withFutureReminder, now, notificationsEnabled = false, exactAlarmsAllowed = false),
        )

    @Test
    fun `alarme exato negado mostra o aviso de atraso`() =
        assertEquals(
            Banner.EXACT_ALARM,
            bannerFor(withFutureReminder, now, notificationsEnabled = true, exactAlarmsAllowed = false),
        )

    @Test
    fun `com tudo liberado não mostra aviso`() =
        assertNull(bannerFor(withFutureReminder, now, notificationsEnabled = true, exactAlarmsAllowed = true))
}
```

- [ ] **Step 2: Rodar e ver falhar**

Run: `./gradlew :app:testDebugUnitTest --tests "app.lembretes.util.PermissionBannerTest"`
Expected: FAIL na compilação com `Unresolved reference 'bannerFor'`.

- [ ] **Step 3: Implementar**

**Arquivo:** `app/src/main/java/app/lembretes/util/PermissionBanner.kt`
```kotlin
package app.lembretes.util

import app.lembretes.data.Task

/** Aviso de permissão mostrado no topo da lista. */
enum class Banner { NOTIFICATIONS, EXACT_ALARM }

/**
 * Só avisa quando existe lembrete no futuro; sem isso a permissão não faz diferença.
 * Notificações bloqueadas têm prioridade sobre alarme exato negado.
 */
fun bannerFor(
    pending: List<Task>,
    now: Long,
    notificationsEnabled: Boolean,
    exactAlarmsAllowed: Boolean,
): Banner? = when {
    pending.none { shouldSchedule(it, now) } -> null
    !notificationsEnabled -> Banner.NOTIFICATIONS
    !exactAlarmsAllowed -> Banner.EXACT_ALARM
    else -> null
}
```

- [ ] **Step 4: Rodar e ver passar**

Run: `./gradlew :app:testDebugUnitTest --tests "app.lembretes.util.PermissionBannerTest"`
Expected: `BUILD SUCCESSFUL` (5 testes).

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/app/lembretes/util/PermissionBanner.kt app/src/test/java/app/lembretes/util/PermissionBannerTest.kt
git commit -m "feat: regra do aviso de permissões"
```

---

### Task 5: Banco Room e `TaskRepository`

**Files:**
- Create: `app/src/main/java/app/lembretes/data/TaskDao.kt`
- Create: `app/src/main/java/app/lembretes/data/AppDatabase.kt`
- Create: `app/src/main/java/app/lembretes/reminder/ReminderScheduler.kt`
- Create: `app/src/main/java/app/lembretes/widget/WidgetUpdater.kt`
- Create: `app/src/main/java/app/lembretes/data/TaskRepository.kt`
- Test: `app/src/test/java/app/lembretes/data/Fakes.kt`
- Test: `app/src/test/java/app/lembretes/data/TaskRepositoryTest.kt`

- [ ] **Step 1: DAO, banco e as duas interfaces**

**Arquivo:** `app/src/main/java/app/lembretes/data/TaskDao.kt`
```kotlin
package app.lembretes.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** Acesso à tabela de tarefas. A ordenação é feita no TaskRepository. */
@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks WHERE done = 0")
    fun observePending(): Flow<List<Task>>

    @Query("SELECT * FROM tasks WHERE done = 1")
    fun observeCompleted(): Flow<List<Task>>

    @Query("SELECT * FROM tasks")
    fun observeAll(): Flow<List<Task>>

    @Query("SELECT * FROM tasks WHERE done = 0")
    suspend fun getPending(): List<Task>

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun get(id: Long): Task?

    @Insert
    suspend fun insert(task: Task): Long

    @Update
    suspend fun update(task: Task)

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun delete(id: Long)
}
```

**Arquivo:** `app/src/main/java/app/lembretes/data/AppDatabase.kt`
```kotlin
package app.lembretes.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [Task::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun taskDao(): TaskDao

    companion object {
        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "lembretes.db").build()
    }
}
```

**Arquivo:** `app/src/main/java/app/lembretes/reminder/ReminderScheduler.kt`
```kotlin
package app.lembretes.reminder

/** Alarmes e notificações de lembrete de cada tarefa. */
interface ReminderScheduler {
    /** Agenda (ou reagenda) o alarme da tarefa para [dueAt]. */
    fun schedule(taskId: Long, dueAt: Long)

    /** Cancela o alarme da tarefa, se houver. */
    fun cancel(taskId: Long)

    /** Fecha a notificação da tarefa, se estiver aparecendo. */
    fun dismissNotification(taskId: Long)
}
```

**Arquivo:** `app/src/main/java/app/lembretes/widget/WidgetUpdater.kt`
```kotlin
package app.lembretes.widget

/** Pede ao widget da tela inicial que se redesenhe. */
interface WidgetUpdater {
    suspend fun update()
}
```

- [ ] **Step 2: Escrever os dublês de teste**

**Arquivo:** `app/src/test/java/app/lembretes/data/Fakes.kt`
```kotlin
package app.lembretes.data

import app.lembretes.reminder.ReminderScheduler
import app.lembretes.widget.WidgetUpdater
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/** TaskDao em memória. */
class FakeTaskDao : TaskDao {
    val tasks = MutableStateFlow<List<Task>>(emptyList())
    private var nextId = 1L

    override fun observePending(): Flow<List<Task>> = tasks.map { list -> list.filter { !it.done } }

    override fun observeCompleted(): Flow<List<Task>> = tasks.map { list -> list.filter { it.done } }

    override fun observeAll(): Flow<List<Task>> = tasks

    override suspend fun getPending(): List<Task> = tasks.value.filter { !it.done }

    override suspend fun get(id: Long): Task? = tasks.value.firstOrNull { it.id == id }

    override suspend fun insert(task: Task): Long {
        val id = nextId++
        tasks.value = tasks.value + task.copy(id = id)
        return id
    }

    override suspend fun update(task: Task) {
        tasks.value = tasks.value.map { if (it.id == task.id) task else it }
    }

    override suspend fun delete(id: Long) {
        tasks.value = tasks.value.filterNot { it.id == id }
    }
}

/** Registra as chamadas, na ordem, como texto. */
class FakeReminderScheduler : ReminderScheduler {
    val calls = mutableListOf<String>()

    override fun schedule(taskId: Long, dueAt: Long) {
        calls += "schedule $taskId at $dueAt"
    }

    override fun cancel(taskId: Long) {
        calls += "cancel $taskId"
    }

    override fun dismissNotification(taskId: Long) {
        calls += "dismiss $taskId"
    }
}

/** Conta quantas vezes o widget foi atualizado. */
class FakeWidgetUpdater : WidgetUpdater {
    var updates = 0

    override suspend fun update() {
        updates++
    }
}
```

- [ ] **Step 3: Escrever o teste que falha**

**Arquivo:** `app/src/test/java/app/lembretes/data/TaskRepositoryTest.kt`
```kotlin
package app.lembretes.data

import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskRepositoryTest {
    private val now = 1_000_000L
    private val dao = FakeTaskDao()
    private val scheduler = FakeReminderScheduler()
    private val widget = FakeWidgetUpdater()
    private val repository = TaskRepository(
        dao = dao,
        scheduler = scheduler,
        widgetUpdater = widget,
        clock = Clock.fixed(Instant.ofEpochMilli(now), ZoneOffset.UTC),
    )

    @Test
    fun `criar tarefa com lembrete no futuro agenda o alarme`() = runTest {
        val id = repository.save(Task(title = "  Comprar pão  ", notes = " na padaria ", dueAt = now + 60_000))

        val saved = dao.get(id)!!
        assertEquals("Comprar pão", saved.title)
        assertEquals("na padaria", saved.notes)
        assertEquals(now, saved.createdAt)
        assertEquals(listOf("dismiss $id", "schedule $id at ${now + 60_000}"), scheduler.calls)
        assertEquals(1, widget.updates)
    }

    @Test
    fun `criar tarefa com lembrete no passado não agenda`() = runTest {
        val id = repository.save(Task(title = "Antiga", dueAt = now - 1))
        assertEquals(listOf("dismiss $id", "cancel $id"), scheduler.calls)
    }

    @Test
    fun `criar tarefa sem lembrete não agenda`() = runTest {
        val id = repository.save(Task(title = "Sem hora"))
        assertEquals(listOf("dismiss $id", "cancel $id"), scheduler.calls)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `título em branco é recusado`() = runTest {
        repository.save(Task(title = "   "))
    }

    @Test
    fun `editar o horário reagenda o alarme`() = runTest {
        val id = repository.save(Task(title = "Reunião", dueAt = now + 60_000))
        scheduler.calls.clear()

        repository.save(dao.get(id)!!.copy(dueAt = now + 120_000))

        assertEquals(listOf("dismiss $id", "schedule $id at ${now + 120_000}"), scheduler.calls)
        assertEquals(1, dao.tasks.value.size)
    }

    @Test
    fun `remover o lembrete cancela o alarme`() = runTest {
        val id = repository.save(Task(title = "Reunião", dueAt = now + 60_000))
        scheduler.calls.clear()

        repository.save(dao.get(id)!!.copy(dueAt = null))

        assertEquals(listOf("dismiss $id", "cancel $id"), scheduler.calls)
    }

    @Test
    fun `concluir marca a data e cancela alarme e notificação`() = runTest {
        val id = repository.save(Task(title = "Pagar conta", dueAt = now + 60_000))
        scheduler.calls.clear()
        widget.updates = 0

        repository.complete(id)

        val task = dao.get(id)!!
        assertTrue(task.done)
        assertEquals(now, task.completedAt)
        assertEquals(listOf("cancel $id", "dismiss $id"), scheduler.calls)
        assertEquals(1, widget.updates)
    }

    @Test
    fun `concluir de novo ou tarefa inexistente só fecha alarme e notificação`() = runTest {
        val id = repository.save(Task(title = "Feita"))
        repository.complete(id)
        val completedAt = dao.get(id)!!.completedAt
        scheduler.calls.clear()
        widget.updates = 0

        repository.complete(id)
        repository.complete(999)

        assertEquals(listOf("cancel $id", "dismiss $id", "cancel 999", "dismiss 999"), scheduler.calls)
        assertEquals(2, widget.updates)
        assertEquals(completedAt, dao.get(id)!!.completedAt)
    }

    @Test
    fun `reabrir com lembrete no futuro agenda de novo`() = runTest {
        val id = repository.save(Task(title = "Ligar", dueAt = now + 60_000))
        repository.complete(id)
        scheduler.calls.clear()

        repository.reopen(id)

        val task = dao.get(id)!!
        assertFalse(task.done)
        assertNull(task.completedAt)
        assertEquals(listOf("schedule $id at ${now + 60_000}"), scheduler.calls)
    }

    @Test
    fun `reabrir com lembrete no passado volta como atrasada sem alarme`() = runTest {
        val id = repository.save(Task(title = "Ligar", dueAt = now - 60_000))
        repository.complete(id)
        scheduler.calls.clear()

        repository.reopen(id)

        assertFalse(dao.get(id)!!.done)
        assertEquals(listOf("cancel $id"), scheduler.calls)
    }

    @Test
    fun `editar tarefa concluída mantém concluída e sem alarme`() = runTest {
        val id = repository.save(Task(title = "Velha", dueAt = now + 60_000))
        repository.complete(id)
        scheduler.calls.clear()

        repository.save(dao.get(id)!!.copy(title = "Velha editada"))

        assertTrue(dao.get(id)!!.done)
        assertEquals(listOf("dismiss $id", "cancel $id"), scheduler.calls)
    }

    @Test
    fun `excluir remove e cancela alarme e notificação`() = runTest {
        val id = repository.save(Task(title = "Lixo", dueAt = now + 60_000))
        scheduler.calls.clear()
        widget.updates = 0

        repository.delete(id)

        assertNull(dao.get(id))
        assertEquals(listOf("cancel $id", "dismiss $id"), scheduler.calls)
        assertEquals(1, widget.updates)
    }

    @Test
    fun `reagendar tudo só agenda pendentes com lembrete no futuro e não cancela nada`() = runTest {
        val future = repository.save(Task(title = "Futura", dueAt = now + 60_000))
        val past = repository.save(Task(title = "Passada", dueAt = now - 60_000))
        val noReminder = repository.save(Task(title = "Sem hora"))
        val done = repository.save(Task(title = "Feita", dueAt = now + 60_000))
        repository.complete(done)
        scheduler.calls.clear()
        widget.updates = 0

        repository.rescheduleAll()

        assertEquals(listOf("schedule $future at ${now + 60_000}"), scheduler.calls)
        assertEquals(1, widget.updates)
    }

    @Test
    fun `alarme de tarefa pendente devolve a tarefa para notificar`() = runTest {
        val id = repository.save(Task(title = "Remédio", dueAt = now))
        widget.updates = 0

        val notified = mutableListOf<Task>()
        repository.onReminderFired(id) { notified += it }

        assertEquals(listOf("Remédio"), notified.map { it.title })
        assertEquals(1, widget.updates)
    }

    @Test
    fun `alarme de tarefa concluída ou excluída é ignorado`() = runTest {
        val id = repository.save(Task(title = "Remédio", dueAt = now + 60_000))
        repository.complete(id)

        val notified = mutableListOf<Task>()
        repository.onReminderFired(id) { notified += it }
        repository.onReminderFired(999) { notified += it }

        assertTrue(notified.isEmpty())
    }

    @Test
    fun `alarme de lembrete mudado para mais tarde é ignorado`() = runTest {
        val id = repository.save(Task(title = "Remédio", dueAt = now + 60_000))

        val notified = mutableListOf<Task>()
        repository.onReminderFired(id) { notified += it }

        assertTrue(notified.isEmpty())
    }

    @Test
    fun `aviso sai antes da atualização do widget`() = runTest {
        val events = mutableListOf<String>()
        val recordingWidget = object : app.lembretes.widget.WidgetUpdater {
            override suspend fun update() {
                events += "widget"
            }
        }
        val repo = TaskRepository(
            dao = dao,
            scheduler = scheduler,
            widgetUpdater = recordingWidget,
            clock = Clock.fixed(Instant.ofEpochMilli(now), ZoneOffset.UTC),
        )
        val id = repo.save(Task(title = "Remédio", dueAt = now))
        events.clear()

        repo.onReminderFired(id) { events += "notify" }

        assertEquals(listOf("notify", "widget"), events)
    }

    @Test
    fun `salvar cópia antiga de tarefa concluída não a reabre`() = runTest {
        val id = repository.save(Task(title = "Reunião", dueAt = now + 60_000))
        val stale = dao.get(id)!!
        repository.complete(id)
        scheduler.calls.clear()

        repository.save(stale.copy(title = "Reunião editada"))

        val task = dao.get(id)!!
        assertTrue(task.done)
        assertEquals(now, task.completedAt)
        assertEquals("Reunião editada", task.title)
        assertEquals(listOf("dismiss $id", "cancel $id"), scheduler.calls)
    }

    @Test
    fun `salvar tarefa já excluída não recria nem agenda`() = runTest {
        val id = repository.save(Task(title = "Lixo", dueAt = now + 60_000))
        val stale = dao.get(id)!!
        repository.delete(id)
        scheduler.calls.clear()
        widget.updates = 0

        assertEquals(id, repository.save(stale.copy(title = "Editada")))

        assertNull(dao.get(id))
        assertEquals(emptyList<String>(), scheduler.calls)
        assertEquals(1, widget.updates)
    }

    @Test
    fun `listas de pendentes vêm ordenadas`() = runTest {
        val late = repository.save(Task(title = "Tarde", dueAt = now + 120_000))
        val early = repository.save(Task(title = "Cedo", dueAt = now + 60_000))
        val noReminder = repository.save(Task(title = "Sem hora"))

        assertEquals(listOf(early, late, noReminder), repository.observePending().first().map { it.id })
        assertEquals(listOf(early, late, noReminder), repository.getPending().map { it.id })
    }

    @Test
    fun `lista de concluídas vem da mais recente para a mais antiga`() = runTest {
        val first = repository.save(Task(title = "Primeira"))
        val second = repository.save(Task(title = "Segunda"))
        repository.complete(first)
        dao.update(dao.get(first)!!.copy(completedAt = now - 10))
        repository.complete(second)

        assertEquals(listOf(second, first), repository.observeCompleted().first().map { it.id })
    }

    @Test
    fun `observar tudo traz pendentes e concluídas numa lista só`() = runTest {
        val pending = repository.save(Task(title = "Pendente"))
        val done = repository.save(Task(title = "Feita"))
        repository.complete(done)

        val all = repository.observeAll().first()

        assertEquals(setOf(pending, done), all.map { it.id }.toSet())
        assertEquals(listOf(done), all.filter { it.done }.map { it.id })
    }
}
```

- [ ] **Step 4: Rodar e ver falhar**

Run: `./gradlew :app:testDebugUnitTest --tests "app.lembretes.data.TaskRepositoryTest"`
Expected: FAIL na compilação com `Unresolved reference 'TaskRepository'`.

- [ ] **Step 5: Implementar o repositório**

**Arquivo:** `app/src/main/java/app/lembretes/data/TaskRepository.kt`
```kotlin
package app.lembretes.data

import app.lembretes.reminder.ReminderScheduler
import app.lembretes.util.shouldSchedule
import app.lembretes.util.sortCompleted
import app.lembretes.util.sortPending
import app.lembretes.widget.WidgetUpdater
import java.time.Clock
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Ponto único de alteração de tarefas (app, widget e notificação passam por aqui).
 * Cada operação grava no banco, acerta alarme e notificação e atualiza o widget.
 */
class TaskRepository(
    private val dao: TaskDao,
    private val scheduler: ReminderScheduler,
    private val widgetUpdater: WidgetUpdater,
    private val clock: Clock,
) {
    /** Serializa as alterações: leitura, gravação e alarme de uma operação não se misturam com os de outra. */
    private val mutex = Mutex()

    fun observePending(): Flow<List<Task>> = dao.observePending().map { sortPending(it) }

    fun observeCompleted(): Flow<List<Task>> = dao.observeCompleted().map { sortCompleted(it) }

    /** Todas as tarefas numa leitura só (a lista do app separa pendentes e concluídas a partir dela). */
    fun observeAll(): Flow<List<Task>> = dao.observeAll()

    suspend fun getPending(): List<Task> = sortPending(dao.getPending())

    suspend fun get(id: Long): Task? = dao.get(id)

    /**
     * Cria (id == 0) ou atualiza a tarefa e devolve o id dela.
     * Ao atualizar, só título, nota e lembrete vêm de [task]; o resto é lido do banco, para uma tela
     * aberta há tempo não desfazer uma conclusão feita pelo widget ou pela notificação.
     * Se a tarefa foi excluída nesse meio-tempo, nada é gravado.
     */
    suspend fun save(task: Task): Long {
        val title = task.title.trim()
        require(title.isNotEmpty()) { "O título não pode ficar vazio" }
        val notes = task.notes.trim()
        val id = mutate {
            val saved = if (task.id == 0L) {
                val created = task.copy(title = title, notes = notes, createdAt = now())
                created.copy(id = dao.insert(created))
            } else {
                val current = dao.get(task.id) ?: return@mutate task.id
                current.copy(title = title, notes = notes, dueAt = task.dueAt).also { dao.update(it) }
            }
            scheduler.dismissNotification(saved.id)
            syncAlarm(saved)
            saved.id
        }
        return id
    }

    suspend fun complete(id: Long) {
        mutate {
            val task = dao.get(id)
            if (task != null && !task.done) {
                dao.update(task.copy(done = true, completedAt = now()))
            }
            // Mesmo se já estava concluída: fecha alarme ou notificação que tenham sobrado.
            scheduler.cancel(id)
            scheduler.dismissNotification(id)
        }
    }

    suspend fun reopen(id: Long) {
        mutate {
            val task = dao.get(id)
            if (task != null && task.done) {
                val reopened = task.copy(done = false, completedAt = null)
                dao.update(reopened)
                syncAlarm(reopened)
            }
        }
    }

    suspend fun delete(id: Long) {
        mutate {
            dao.delete(id)
            scheduler.cancel(id)
            scheduler.dismissNotification(id)
        }
    }

    /**
     * Agenda de novo os alarmes das pendentes com lembrete no futuro (após reinício, atualização,
     * mudança de hora). Não cancela nada: o alarme aproximado de um lembrete que acabou de vencer
     * ainda pode estar a caminho.
     */
    suspend fun rescheduleAll() {
        mutate {
            val now = now()
            dao.getPending().forEach { task ->
                val dueAt = task.dueAt
                if (dueAt != null && shouldSchedule(task, now)) scheduler.schedule(task.id, dueAt)
            }
        }
    }

    /**
     * Chamado quando o alarme dispara. Se a tarefa ainda merece aviso (pendente, com lembrete vencido),
     * chama [notify] com ela; depois atualiza o widget. Tarefa excluída, concluída, sem lembrete ou
     * com o lembrete mudado para mais tarde não gera aviso.
     * [notify] roda com o mutex travado: ele não pode chamar o repositório (o mutex não é reentrante).
     */
    suspend fun onReminderFired(id: Long, notify: (Task) -> Unit) {
        mutate {
            dao.get(id)?.takeIf { !it.done && it.dueAt != null && it.dueAt <= now() }?.let(notify)
        }
    }

    private fun syncAlarm(task: Task) {
        val dueAt = task.dueAt
        if (dueAt != null && shouldSchedule(task, now())) {
            scheduler.schedule(task.id, dueAt)
        } else {
            scheduler.cancel(task.id)
        }
    }

    private fun now(): Long = clock.millis()

    /**
     * Alterações rodam uma por vez e vão até o fim, atualização do widget incluída, mesmo se quem
     * pediu for cancelado (ex.: tela fechada). O widget é atualizado fora do mutex.
     */
    private suspend fun <T> mutate(block: suspend () -> T): T =
        withContext(NonCancellable) {
            val result = mutex.withLock { block() }
            widgetUpdater.update()
            result
        }
}
```

- [ ] **Step 6: Rodar e ver passar**

Run: `./gradlew :app:testDebugUnitTest --tests "app.lembretes.data.TaskRepositoryTest"`
Expected: `BUILD SUCCESSFUL` (22 testes).

- [ ] **Step 7: Conferir que o Room compila (KSP valida as consultas)**

Run: `./gradlew testDebugUnitTest assembleDebug`
Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 8: Commit**

```bash
git add app/src/main/java/app/lembretes/data app/src/main/java/app/lembretes/reminder/ReminderScheduler.kt app/src/main/java/app/lembretes/widget/WidgetUpdater.kt app/src/test/java/app/lembretes/data
git commit -m "feat: banco Room e TaskRepository como ponto único de alteração"
```

---

### Task 6: Ligação do app, alarmes e notificações

Liga as peças: `LembretesApp` cria o `AppContainer`, os alarmes viram notificações, e eventos do sistema reagendam tudo. Para o `AppContainer` compilar, esta task já cria o `GlanceWidgetUpdater` e uma primeira versão simples do widget (só títulos). A Task 7 completa o widget.

**Files:**
- Create: `app/src/main/java/app/lembretes/AppIntents.kt`
- Create: `app/src/main/java/app/lembretes/AppContainer.kt`
- Create: `app/src/main/java/app/lembretes/LembretesApp.kt`
- Create: `app/src/main/java/app/lembretes/reminder/ReceiverAsync.kt`
- Create: `app/src/main/java/app/lembretes/reminder/Notifications.kt`
- Create: `app/src/main/java/app/lembretes/reminder/AlarmReminderScheduler.kt`
- Create: `app/src/main/java/app/lembretes/reminder/ReminderReceiver.kt`
- Create: `app/src/main/java/app/lembretes/reminder/SystemEventsReceiver.kt`
- Create: `app/src/main/java/app/lembretes/widget/GlanceWidgetUpdater.kt`
- Create: `app/src/main/java/app/lembretes/widget/TasksWidget.kt`
- Create: `app/src/main/java/app/lembretes/widget/TasksWidgetReceiver.kt`
- Create: `app/src/main/res/xml/tasks_widget_info.xml`
- Create: `app/src/main/res/values/themes.xml`, `app/src/main/res/values-night/themes.xml`
- Modify: `app/src/main/AndroidManifest.xml` (substituir o arquivo inteiro)

- [ ] **Step 1: Intents que abrem o app**

**Arquivo:** `app/src/main/java/app/lembretes/AppIntents.kt`
```kotlin
package app.lembretes

import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import app.lembretes.ui.MainActivity

/** Intents usadas pelo widget e pela notificação para abrir o app. */
object AppIntents {
    const val ACTION_NEW_TASK = "app.lembretes.action.NEW_TASK"
    const val ACTION_OPEN_TASK = "app.lembretes.action.OPEN_TASK"
    const val EXTRA_TASK_ID = "app.lembretes.extra.TASK_ID"

    fun newTask(context: Context): Intent =
        Intent(context, MainActivity::class.java)
            .setAction(ACTION_NEW_TASK)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

    fun openTask(context: Context, taskId: Long): Intent =
        Intent(context, MainActivity::class.java)
            .setAction(ACTION_OPEN_TASK)
            // O endereço único impede o Android de confundir as intents de tarefas diferentes.
            .setData("lembretes://task/$taskId".toUri())
            .putExtra(EXTRA_TASK_ID, taskId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
}
```

- [ ] **Step 2: Notificações e agendamento de alarmes**

**Arquivo:** `app/src/main/java/app/lembretes/reminder/ReceiverAsync.kt`
```kotlin
package app.lembretes.reminder

import android.content.BroadcastReceiver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Roda [block] fora da thread principal sem o Android encerrar o receiver no meio do trabalho. */
fun BroadcastReceiver.launchAsync(scope: CoroutineScope, block: suspend () -> Unit) {
    val pending = goAsync()
    scope.launch {
        try {
            block()
        } finally {
            pending.finish()
        }
    }
}
```

**Arquivo:** `app/src/main/java/app/lembretes/reminder/Notifications.kt`
```kotlin
package app.lembretes.reminder

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.lembretes.AppIntents
import app.lembretes.R
import app.lembretes.data.Task

/** Canal "Lembretes" e as notificações de cada tarefa (id da notificação = id da tarefa). */
object Notifications {
    private const val CHANNEL_ID = "lembretes"

    private fun notificationId(taskId: Long): Int = taskId.toInt()

    fun createChannel(context: Context) {
        val channel = NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_HIGH)
            .setName(context.getString(R.string.channel_name))
            .build()
        NotificationManagerCompat.from(context).createNotificationChannel(channel)
    }

    fun areEnabled(context: Context): Boolean =
        NotificationManagerCompat.from(context).areNotificationsEnabled()

    fun show(context: Context, task: Task) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val open = PendingIntent.getActivity(
            context,
            notificationId(task.id),
            AppIntents.openTask(context, task.id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(task.title)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .addAction(
                R.drawable.ic_check,
                context.getString(R.string.action_complete),
                ReminderReceiver.completeIntent(context, task.id),
            )
        if (task.notes.isNotBlank()) {
            builder
                .setContentText(task.notes)
                .setStyle(NotificationCompat.BigTextStyle().bigText(task.notes))
        }
        NotificationManagerCompat.from(context).notify(notificationId(task.id), builder.build())
    }

    fun dismiss(context: Context, taskId: Long) {
        NotificationManagerCompat.from(context).cancel(notificationId(taskId))
    }
}
```

**Arquivo:** `app/src/main/java/app/lembretes/reminder/AlarmReminderScheduler.kt`
```kotlin
package app.lembretes.reminder

import android.app.AlarmManager
import android.content.Context
import android.os.Build

/** Um alarme por tarefa no AlarmManager; exato quando permitido, aproximado senão. */
class AlarmReminderScheduler(private val context: Context) : ReminderScheduler {
    private val alarmManager: AlarmManager = context.getSystemService(AlarmManager::class.java)

    override fun schedule(taskId: Long, dueAt: Long) {
        val intent = ReminderReceiver.remindIntent(context, taskId)
        if (canScheduleExactAlarms(context)) {
            try {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, dueAt, intent)
                return
            } catch (e: SecurityException) {
                // A permissão foi retirada entre a checagem e o agendamento: usa o alarme aproximado.
            }
        }
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, dueAt, intent)
    }

    override fun cancel(taskId: Long) {
        alarmManager.cancel(ReminderReceiver.remindIntent(context, taskId))
    }

    override fun dismissNotification(taskId: Long) {
        Notifications.dismiss(context, taskId)
    }
}

/** No Android 12+ o usuário pode negar alarmes exatos; antes disso eles sempre são permitidos. */
fun canScheduleExactAlarms(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
```

- [ ] **Step 3: Receivers**

**Arquivo:** `app/src/main/java/app/lembretes/reminder/ReminderReceiver.kt`
```kotlin
package app.lembretes.reminder

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.lembretes.LembretesApp

/** Recebe o alarme do lembrete e o botão "Concluir" da notificação. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getLongExtra(EXTRA_TASK_ID, -1L)
        if (taskId <= 0L) return
        val container = (context.applicationContext as LembretesApp).container
        launchAsync(container.appScope) {
            when (intent.action) {
                ACTION_REMIND -> container.repository.onReminderFired(taskId) { Notifications.show(context, it) }
                ACTION_COMPLETE -> container.repository.complete(taskId)
            }
        }
    }

    companion object {
        private const val ACTION_REMIND = "app.lembretes.action.REMIND"
        private const val ACTION_COMPLETE = "app.lembretes.action.COMPLETE"
        private const val EXTRA_TASK_ID = "app.lembretes.extra.TASK_ID"

        fun remindIntent(context: Context, taskId: Long): PendingIntent = broadcast(context, taskId, ACTION_REMIND)

        fun completeIntent(context: Context, taskId: Long): PendingIntent = broadcast(context, taskId, ACTION_COMPLETE)

        private fun broadcast(context: Context, taskId: Long, action: String): PendingIntent {
            val intent = Intent(context, ReminderReceiver::class.java)
                .setAction(action)
                .putExtra(EXTRA_TASK_ID, taskId)
            return PendingIntent.getBroadcast(
                context,
                taskId.toInt(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
    }
}
```

**Arquivo:** `app/src/main/java/app/lembretes/reminder/SystemEventsReceiver.kt`
```kotlin
package app.lembretes.reminder

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.lembretes.LembretesApp

/**
 * Reagenda os lembretes quando o Android apaga ou invalida os alarmes:
 * reinício, atualização do app, mudança de hora ou fuso e liberação de alarmes exatos.
 */
class SystemEventsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in HANDLED_ACTIONS) return
        val container = (context.applicationContext as LembretesApp).container
        launchAsync(container.appScope) { container.repository.rescheduleAll() }
    }

    private companion object {
        val HANDLED_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
        )
    }
}
```

- [ ] **Step 4: Widget mínimo e atualizador**

**Arquivo:** `app/src/main/java/app/lembretes/widget/GlanceWidgetUpdater.kt`
```kotlin
package app.lembretes.widget

import android.content.Context
import android.util.Log
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.CancellationException

class GlanceWidgetUpdater(private val context: Context) : WidgetUpdater {
    override suspend fun update() {
        try {
            TasksWidget().updateAll(context)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // O widget é um extra: uma falha ao redesenhá-lo não pode derrubar a alteração já gravada.
            Log.w("Lembretes", "Falha ao atualizar o widget", e)
        }
    }
}
```

**Arquivo:** `app/src/main/java/app/lembretes/widget/TasksWidget.kt`
```kotlin
package app.lembretes.widget

import android.content.Context
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Column
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.text.Text
import app.lembretes.LembretesApp

/** Widget "Tarefas". Primeira versão: só os títulos das pendentes (a Task 7 completa o visual). */
class TasksWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repository = (context.applicationContext as LembretesApp).container.repository
        val initial = repository.getPending()
        provideContent {
            val pendingFlow = remember { repository.observePending() }
            val tasks by pendingFlow.collectAsState(initial)
            GlanceTheme {
                Column(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .background(GlanceTheme.colors.widgetBackground)
                        .padding(12.dp),
                ) {
                    tasks.take(10).forEach { Text(it.title) }
                }
            }
        }
    }
}
```

**Arquivo:** `app/src/main/java/app/lembretes/widget/TasksWidgetReceiver.kt`
```kotlin
package app.lembretes.widget

import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver

class TasksWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TasksWidget()
}
```

**Arquivo:** `app/src/main/res/xml/tasks_widget_info.xml`
```xml
<?xml version="1.0" encoding="utf-8"?>
<appwidget-provider xmlns:android="http://schemas.android.com/apk/res/android"
    android:description="@string/widget_description"
    android:initialLayout="@layout/glance_default_loading_layout"
    android:minWidth="250dp"
    android:minHeight="110dp"
    android:minResizeWidth="110dp"
    android:minResizeHeight="110dp"
    android:resizeMode="horizontal|vertical"
    android:targetCellWidth="4"
    android:targetCellHeight="2"
    android:updatePeriodMillis="3600000"
    android:widgetCategory="home_screen" />
```

`minWidth` 250dp e `targetCellWidth` 4 fazem o widget nascer com 4×2 células. `minResize*` em 110dp deixa diminuir até 2×2. `updatePeriodMillis` de 1 hora corrige "Hoje"/"Amanhã" depois da meia-noite.

- [ ] **Step 5: Container e Application**

**Arquivo:** `app/src/main/java/app/lembretes/AppContainer.kt`
```kotlin
package app.lembretes

import android.content.Context
import android.util.Log
import app.lembretes.data.AppDatabase
import app.lembretes.data.TaskRepository
import app.lembretes.reminder.AlarmReminderScheduler
import app.lembretes.widget.GlanceWidgetUpdater
import java.time.Clock
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Dependências compartilhadas do app (injeção de dependências manual). */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    /** Só os milissegundos importam; o fuso é lido na hora de mostrar, com ZoneId.systemDefault(). */
    val clock: Clock = Clock.systemUTC()

    /** Escopo para trabalho que não pertence a uma tela (receivers, widget). Erros vão para o log em vez de derrubar o app. */
    val appScope = CoroutineScope(
        SupervisorJob() + Dispatchers.Default +
            CoroutineExceptionHandler { _, e -> Log.e("Lembretes", "Falha em trabalho em segundo plano", e) },
    )

    val repository = TaskRepository(
        dao = AppDatabase.build(appContext).taskDao(),
        scheduler = AlarmReminderScheduler(appContext),
        widgetUpdater = GlanceWidgetUpdater(appContext),
        clock = clock,
    )
}
```

**Arquivo:** `app/src/main/java/app/lembretes/LembretesApp.kt`
```kotlin
package app.lembretes

import android.app.Application
import app.lembretes.reminder.Notifications

class LembretesApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        Notifications.createChannel(this)
    }
}
```

- [ ] **Step 6: Tema da janela e manifesto completo**

O tema da janela segue o modo escuro do sistema, para o app não piscar em branco ao abrir.

**Arquivo:** `app/src/main/res/values/themes.xml`
```xml
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <style name="Theme.Lembretes" parent="android:Theme.Material.Light.NoActionBar" />
</resources>
```

**Arquivo:** `app/src/main/res/values-night/themes.xml`
```xml
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <style name="Theme.Lembretes" parent="android:Theme.Material.NoActionBar" />
</resources>
```

**Arquivo:** `app/src/main/AndroidManifest.xml`
```xml
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">

    <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
    <uses-permission android:name="android.permission.SCHEDULE_EXACT_ALARM" />
    <uses-permission android:name="android.permission.RECEIVE_BOOT_COMPLETED" />

    <application
        android:name=".LembretesApp"
        android:allowBackup="false"
        android:icon="@mipmap/ic_launcher"
        android:label="@string/app_name"
        android:supportsRtl="true"
        android:theme="@style/Theme.Lembretes">

        <activity
            android:name=".ui.MainActivity"
            android:exported="true"
            android:launchMode="singleTop"
            android:windowSoftInputMode="adjustResize">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>

        <receiver
            android:name=".reminder.ReminderReceiver"
            android:exported="false" />

        <receiver
            android:name=".reminder.SystemEventsReceiver"
            android:exported="false">
            <intent-filter>
                <action android:name="android.intent.action.BOOT_COMPLETED" />
                <action android:name="android.intent.action.MY_PACKAGE_REPLACED" />
                <action android:name="android.intent.action.TIME_SET" />
                <action android:name="android.intent.action.TIMEZONE_CHANGED" />
                <action android:name="android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED" />
            </intent-filter>
        </receiver>

        <receiver
            android:name=".widget.TasksWidgetReceiver"
            android:exported="true"
            android:label="@string/widget_name">
            <intent-filter>
                <action android:name="android.appwidget.action.APPWIDGET_UPDATE" />
            </intent-filter>
            <meta-data
                android:name="android.appwidget.provider"
                android:resource="@xml/tasks_widget_info" />
        </receiver>

    </application>
</manifest>
```

- [ ] **Step 7: Compilar e rodar os testes**

Run: `./gradlew testDebugUnitTest assembleDebug`
Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 8: Commit**

```bash
git add app/src/main
git commit -m "feat: alarmes, notificações, reagendamento e primeira versão do widget"
```

---

### Task 7: Widget completo

**Files:**
- Create: `app/src/main/java/app/lembretes/widget/CompleteTaskAction.kt`
- Modify: `app/src/main/java/app/lembretes/widget/TasksWidget.kt` (substituir o arquivo inteiro)

- [ ] **Step 1: Ação da caixinha**

**Arquivo:** `app/src/main/java/app/lembretes/widget/CompleteTaskAction.kt`
```kotlin
package app.lembretes.widget

import android.content.Context
import android.util.Log
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import app.lembretes.LembretesApp
import kotlinx.coroutines.CancellationException

/** Caixinha do widget: conclui a tarefa sem abrir o app. */
class CompleteTaskAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val taskId = parameters[TaskIdKey] ?: return
        try {
            (context.applicationContext as LembretesApp).container.repository.complete(taskId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Redesenha o widget para a caixinha voltar a ficar desmarcada.
            Log.e("Lembretes", "Falha ao concluir pelo widget", e)
            TasksWidget().update(context, glanceId)
        }
    }

    companion object {
        val TaskIdKey = ActionParameters.Key<Long>("taskId")
    }
}
```

- [ ] **Step 2: Visual completo do widget**

**Arquivo:** `app/src/main/java/app/lembretes/widget/TasksWidget.kt`
```kotlin
package app.lembretes.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.CheckBox
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import app.lembretes.AppIntents
import app.lembretes.LembretesApp
import app.lembretes.R
import app.lembretes.data.Task
import app.lembretes.util.formatDue
import app.lembretes.util.isOverdue
import java.time.ZoneId
import kotlinx.coroutines.delay

/**
 * Widget "Tarefas": cabeçalho com "+", lista rolável das pendentes com caixinha para concluir.
 * A lista vem de um Flow do Room e o horário é relido a cada minuto, então o widget se atualiza mesmo com a sessão do Glance aberta.
 */
class TasksWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repository = (context.applicationContext as LembretesApp).container.repository
        val initial = repository.getPending()
        provideContent {
            val pendingFlow = remember { repository.observePending() }
            val tasks by pendingFlow.collectAsState(initial)
            // Relógio que vira a cada minuto cheio: com a sessão do Glance aberta, o lembrete que vence
            // fica vermelho na hora (os lembretes são sempre em minutos cheios).
            val now by produceState(System.currentTimeMillis()) {
                while (true) {
                    delay(60_000 - System.currentTimeMillis() % 60_000 + 50)
                    value = System.currentTimeMillis()
                }
            }
            GlanceTheme {
                TasksWidgetContent(tasks = tasks, now = now, zone = ZoneId.systemDefault())
            }
        }
    }
}

@Composable
private fun TasksWidgetContent(tasks: List<Task>, now: Long, zone: ZoneId) {
    val context = LocalContext.current
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(GlanceTheme.colors.widgetBackground)
            .cornerRadius(16.dp)
            .padding(12.dp),
    ) {
        Header(pendingCount = tasks.size)
        Spacer(modifier = GlanceModifier.height(8.dp))
        if (tasks.isEmpty()) {
            Text(
                text = context.getString(R.string.widget_empty),
                style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 14.sp),
            )
        } else {
            LazyColumn(modifier = GlanceModifier.fillMaxSize()) {
                items(tasks, itemId = { it.id }) { task ->
                    TaskRow(task = task, now = now, zone = zone)
                }
            }
        }
    }
}

@Composable
private fun Header(pendingCount: Int) {
    val context = LocalContext.current
    val title = if (pendingCount == 0) {
        context.getString(R.string.widget_title)
    } else {
        context.resources.getQuantityString(R.plurals.widget_header, pendingCount, pendingCount)
    }
    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = title,
            maxLines = 1,
            modifier = GlanceModifier.defaultWeight(),
            style = TextStyle(
                color = GlanceTheme.colors.onSurface,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
            ),
        )
        Image(
            provider = ImageProvider(R.drawable.ic_add),
            contentDescription = context.getString(R.string.new_task),
            colorFilter = ColorFilter.tint(GlanceTheme.colors.primary),
            modifier = GlanceModifier
                .size(32.dp)
                .clickable(actionStartActivity(AppIntents.newTask(context))),
        )
    }
}

@Composable
private fun TaskRow(task: Task, now: Long, zone: ZoneId) {
    val context = LocalContext.current
    Row(
        modifier = GlanceModifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CheckBox(
            checked = false,
            modifier = GlanceModifier.semantics {
                contentDescription = context.getString(R.string.widget_complete, task.title)
            },
            onCheckedChange = actionRunCallback<CompleteTaskAction>(
                actionParametersOf(CompleteTaskAction.TaskIdKey to task.id),
            ),
        )
        Column(
            modifier = GlanceModifier
                .defaultWeight()
                .clickable(actionStartActivity(AppIntents.openTask(context, task.id))),
        ) {
            Text(
                text = task.title,
                maxLines = 1,
                style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 14.sp),
            )
            val dueAt = task.dueAt
            if (dueAt != null) {
                Text(
                    text = formatDue(dueAt, now, zone),
                    maxLines = 1,
                    style = TextStyle(
                        color = if (isOverdue(task, now)) GlanceTheme.colors.error else GlanceTheme.colors.onSurfaceVariant,
                        fontSize = 12.sp,
                    ),
                )
            }
        }
    }
}
```

- [ ] **Step 3: Compilar e rodar os testes**

Run: `./gradlew testDebugUnitTest assembleDebug`
Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 4: Commit**

```bash
git add app/src/main/java/app/lembretes/widget
git commit -m "feat: widget com lista de pendentes, horário, botão + e conclusão direta"
```

---

### Task 8: Rotas e tela de criar/editar

**Files:**
- Create: `app/src/main/java/app/lembretes/ui/Routes.kt`
- Test: `app/src/test/java/app/lembretes/ui/RoutesTest.kt`
- Create: `app/src/main/java/app/lembretes/ui/edit/TaskEditViewModel.kt`
- Create: `app/src/main/java/app/lembretes/ui/edit/TaskEditScreen.kt`
- Test: `app/src/test/java/app/lembretes/ui/edit/TaskEditViewModelTest.kt`

- [ ] **Step 1: Escrever o teste que falha**

**Arquivo:** `app/src/test/java/app/lembretes/ui/RoutesTest.kt`
```kotlin
package app.lembretes.ui

import app.lembretes.AppIntents
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RoutesTest {
    @Test
    fun `botão mais do widget abre nova tarefa`() =
        assertEquals("edit/0", Routes.fromIntent(AppIntents.ACTION_NEW_TASK, -1L))

    @Test
    fun `tocar numa tarefa abre a edição dela`() =
        assertEquals("edit/42", Routes.fromIntent(AppIntents.ACTION_OPEN_TASK, 42L))

    @Test
    fun `abrir tarefa sem id só abre o app`() =
        assertNull(Routes.fromIntent(AppIntents.ACTION_OPEN_TASK, -1L))

    @Test
    fun `abrir pelo ícone do app não muda de tela`() {
        assertNull(Routes.fromIntent("android.intent.action.MAIN", 42L))
        assertNull(Routes.fromIntent(null, -1L))
    }
}
```

- [ ] **Step 2: Rodar e ver falhar**

Run: `./gradlew :app:testDebugUnitTest --tests "app.lembretes.ui.RoutesTest"`
Expected: FAIL na compilação com `Unresolved reference 'Routes'`.

- [ ] **Step 3: Implementar as rotas**

**Arquivo:** `app/src/main/java/app/lembretes/ui/Routes.kt`
```kotlin
package app.lembretes.ui

import app.lembretes.AppIntents

/** Rotas do Navigation Compose. */
object Routes {
    const val LIST = "list"
    const val ARG_TASK_ID = "taskId"
    const val EDIT = "edit/{$ARG_TASK_ID}"

    /** Id usado na rota de edição para "nova tarefa". */
    const val NEW_TASK_ID = 0L

    fun edit(taskId: Long): String = "edit/$taskId"

    /** Rota a abrir a partir de uma intent do widget ou da notificação; null = só abrir o app. */
    fun fromIntent(action: String?, taskId: Long): String? = when (action) {
        AppIntents.ACTION_NEW_TASK -> edit(NEW_TASK_ID)
        AppIntents.ACTION_OPEN_TASK -> if (taskId > 0L) edit(taskId) else null
        else -> null
    }
}
```

- [ ] **Step 4: Rodar e ver passar**

Run: `./gradlew :app:testDebugUnitTest --tests "app.lembretes.ui.RoutesTest"`
Expected: `BUILD SUCCESSFUL` (4 testes).

- [ ] **Step 5: ViewModel da edição**

**Arquivo:** `app/src/main/java/app/lembretes/ui/edit/TaskEditViewModel.kt`
```kotlin
package app.lembretes.ui.edit

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.lembretes.data.Task
import app.lembretes.data.TaskRepository
import app.lembretes.ui.Routes
import java.time.Clock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TaskEditState(
    val loading: Boolean = true,
    val isNew: Boolean = true,
    val title: String = "",
    val notes: String = "",
    val dueAt: Long? = null,
    /** true quando a tela deve fechar (salvou, excluiu ou a tarefa não existe mais). */
    val finished: Boolean = false,
) {
    val canSave: Boolean get() = !loading && title.isNotBlank()
}

class TaskEditViewModel(
    private val repository: TaskRepository,
    private val clock: Clock,
    private val taskId: Long,
    private val savedState: SavedStateHandle,
) : ViewModel() {
    private val _state = MutableStateFlow(
        TaskEditState(loading = taskId != Routes.NEW_TASK_ID, isNew = taskId == Routes.NEW_TASK_ID),
    )
    val state: StateFlow<TaskEditState> = _state.asStateFlow()

    private var original: Task? = null
    private var busy = false

    init {
        viewModelScope.launch {
            if (taskId == Routes.NEW_TASK_ID) {
                _state.value = TaskEditState(
                    loading = false,
                    isNew = true,
                    title = savedState[KEY_TITLE] ?: "",
                    notes = savedState[KEY_NOTES] ?: "",
                    dueAt = if (savedState.contains(KEY_DUE_AT)) savedState.get<Long?>(KEY_DUE_AT) else null,
                )
            } else {
                val task = repository.get(taskId)
                original = task
                _state.value = if (task == null) {
                    TaskEditState(loading = false, isNew = false, finished = true)
                } else {
                    TaskEditState(
                        loading = false,
                        isNew = false,
                        title = savedState[KEY_TITLE] ?: task.title,
                        notes = savedState[KEY_NOTES] ?: task.notes,
                        dueAt = if (savedState.contains(KEY_DUE_AT)) savedState.get<Long?>(KEY_DUE_AT) else task.dueAt,
                    )
                }
            }
        }
    }

    fun now(): Long = clock.millis()

    fun onTitleChange(title: String) {
        val clean = title.replace('\n', ' ')
        savedState[KEY_TITLE] = clean
        _state.update { it.copy(title = clean) }
    }

    fun onNotesChange(notes: String) {
        savedState[KEY_NOTES] = notes
        _state.update { it.copy(notes = notes) }
    }

    fun onDueAtChange(dueAt: Long?) {
        savedState[KEY_DUE_AT] = dueAt
        _state.update { it.copy(dueAt = dueAt) }
    }

    fun save() {
        val current = _state.value
        if (!current.canSave || busy) return
        busy = true
        viewModelScope.launch {
            val base = original ?: Task(title = current.title)
            repository.save(base.copy(title = current.title, notes = current.notes, dueAt = current.dueAt))
            _state.update { it.copy(finished = true) }
        }
    }

    fun delete() {
        val id = original?.id ?: return
        if (busy) return
        busy = true
        viewModelScope.launch {
            repository.delete(id)
            _state.update { it.copy(finished = true) }
        }
    }

    private companion object {
        const val KEY_TITLE = "title"
        const val KEY_NOTES = "notes"
        const val KEY_DUE_AT = "dueAt"
    }
}
```

- [ ] **Step 6: Tela de criar/editar**

**Arquivo:** `app/src/main/java/app/lembretes/ui/edit/TaskEditScreen.kt`
```kotlin
package app.lembretes.ui.edit

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lembretes.R
import app.lembretes.util.combineDateAndTime
import app.lembretes.util.formatDue
import app.lembretes.util.hourAndMinute
import app.lembretes.util.suggestedDueAt
import app.lembretes.util.toPickerDateMillis
import java.time.ZoneId
import kotlinx.coroutines.delay

private enum class PickerStep { NONE, DATE, TIME }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskEditScreen(viewModel: TaskEditViewModel, onClose: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showDeleteDialog by rememberSaveable { mutableStateOf(false) }
    var pickerStep by rememberSaveable { mutableStateOf(PickerStep.NONE) }
    var pickedDate by rememberSaveable { mutableStateOf<Long?>(null) }
    val now by produceState(viewModel.now()) {
        while (true) {
            delay(60_000 - value % 60_000)
            value = viewModel.now()
        }
    }

    LaunchedEffect(state.finished) {
        if (state.finished) onClose()
    }

    // Salva com ou sem a permissão: negar a notificação não impede de guardar a tarefa.
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        viewModel.save()
    }
    val onSave: () -> Unit = {
        val dueAt = state.dueAt
        val needsPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            dueAt != null && dueAt > viewModel.now() &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        if (needsPermission) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.save()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (state.isNew) R.string.new_task else R.string.edit_task)) },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    if (!state.isNew) {
                        IconButton(onClick = { showDeleteDialog = true }) {
                            Icon(painterResource(R.drawable.ic_delete), contentDescription = stringResource(R.string.delete))
                        }
                    }
                    TextButton(onClick = onSave, enabled = state.canSave) {
                        Text(stringResource(R.string.save))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            OutlinedTextField(
                value = state.title,
                onValueChange = viewModel::onTitleChange,
                label = { Text(stringResource(R.string.title_label)) },
                singleLine = true,
                enabled = !state.loading,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.notes,
                onValueChange = viewModel::onNotesChange,
                label = { Text(stringResource(R.string.notes_label)) },
                minLines = 3,
                enabled = !state.loading,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
            ReminderRow(
                dueAt = state.dueAt,
                now = now,
                enabled = !state.loading,
                onPick = { pickerStep = PickerStep.DATE },
                onClear = { viewModel.onDueAtChange(null) },
            )
        }
    }

    val zone = ZoneId.systemDefault()
    val initialDueAt = state.dueAt ?: suggestedDueAt(now, zone)

    if (pickerStep == PickerStep.DATE) {
        val dateState = rememberDatePickerState(initialSelectedDateMillis = toPickerDateMillis(initialDueAt, zone))
        DatePickerDialog(
            onDismissRequest = { pickerStep = PickerStep.NONE },
            confirmButton = {
                TextButton(
                    enabled = dateState.selectedDateMillis != null,
                    onClick = {
                        pickedDate = dateState.selectedDateMillis
                        pickerStep = if (pickedDate != null) PickerStep.TIME else PickerStep.NONE
                    },
                ) { Text(stringResource(R.string.next)) }
            },
            dismissButton = {
                TextButton(onClick = { pickerStep = PickerStep.NONE }) { Text(stringResource(R.string.cancel)) }
            },
        ) {
            DatePicker(state = dateState)
        }
    }

    if (pickerStep == PickerStep.TIME) {
        val (hour, minute) = hourAndMinute(initialDueAt, zone)
        val timeState = rememberTimePickerState(initialHour = hour, initialMinute = minute, is24Hour = true)
        TimePickerDialog(
            onDismissRequest = { pickerStep = PickerStep.NONE },
            title = { Text(stringResource(R.string.reminder_label)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickedDate?.let { date ->
                            viewModel.onDueAtChange(combineDateAndTime(date, timeState.hour, timeState.minute, zone))
                        }
                        pickerStep = PickerStep.NONE
                    },
                ) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = {
                TextButton(onClick = { pickerStep = PickerStep.NONE }) { Text(stringResource(R.string.cancel)) }
            },
        ) {
            TimePicker(state = timeState)
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text(stringResource(R.string.delete_confirm_title)) },
            text = { Text(stringResource(R.string.delete_confirm_text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        viewModel.delete()
                    },
                ) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

@Composable
private fun ReminderRow(dueAt: Long?, now: Long, enabled: Boolean, onPick: () -> Unit, onClear: () -> Unit) {
    Column {
        Text(stringResource(R.string.reminder_label), style = MaterialTheme.typography.labelLarge)
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onPick, enabled = enabled) {
                Text(
                    if (dueAt == null) {
                        stringResource(R.string.no_reminder)
                    } else {
                        formatDue(dueAt, now, ZoneId.systemDefault())
                    },
                )
            }
            if (dueAt != null) {
                IconButton(onClick = onClear, enabled = enabled) {
                    Icon(painterResource(R.drawable.ic_close), contentDescription = stringResource(R.string.remove_reminder))
                }
            }
        }
        if (dueAt != null && dueAt <= now) {
            Text(
                text = stringResource(R.string.reminder_in_past),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
```

- [ ] **Step 6b: Testes do ViewModel**

**Arquivo:** `app/src/test/java/app/lembretes/ui/edit/TaskEditViewModelTest.kt`
```kotlin
package app.lembretes.ui.edit

import androidx.lifecycle.SavedStateHandle
import app.lembretes.data.FakeReminderScheduler
import app.lembretes.data.FakeTaskDao
import app.lembretes.data.FakeWidgetUpdater
import app.lembretes.data.Task
import app.lembretes.data.TaskRepository
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TaskEditViewModelTest {
    private val now = 1_000_000L
    private val clock = Clock.fixed(Instant.ofEpochMilli(now), ZoneOffset.UTC)
    private val dao = FakeTaskDao()
    private val repository = TaskRepository(dao, FakeReminderScheduler(), FakeWidgetUpdater(), clock)

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(taskId: Long, savedState: SavedStateHandle = SavedStateHandle()) =
        TaskEditViewModel(repository, clock, taskId, savedState)

    private suspend fun existingTask(): Long =
        repository.save(Task(title = "Do banco", notes = "notas", dueAt = now + 60_000))

    @Test
    fun `tarefa inexistente fecha a tela`() = runTest {
        val vm = viewModel(99L)
        assertTrue(vm.state.value.finished)
        assertFalse(vm.state.value.loading)
    }

    @Test
    fun `editar carrega os dados da tarefa`() = runTest {
        val vm = viewModel(existingTask())
        val state = vm.state.value
        assertFalse(state.isNew)
        assertFalse(state.loading)
        assertEquals("Do banco", state.title)
        assertEquals("notas", state.notes)
        assertEquals(now + 60_000, state.dueAt)
    }

    @Test
    fun `texto digitado sobrevive à recriação`() = runTest {
        val id = existingTask()
        val saved = SavedStateHandle()
        viewModel(id, saved).onTitleChange("Digitado")
        assertEquals("Digitado", viewModel(id, saved).state.value.title)
    }

    @Test
    fun `lembrete removido sobrevive à recriação`() = runTest {
        val id = existingTask()
        val saved = SavedStateHandle()
        viewModel(id, saved).onDueAtChange(null)
        assertNull(viewModel(id, saved).state.value.dueAt)
    }

    @Test
    fun `título em branco não salva`() = runTest {
        val vm = viewModel(0L)
        vm.onTitleChange("   ")
        vm.save()
        assertTrue(dao.tasks.value.isEmpty())
        assertFalse(vm.state.value.finished)
    }

    @Test
    fun `salvar duas vezes cria uma tarefa só`() = runTest {
        val vm = viewModel(0L)
        vm.onTitleChange("Nova")
        vm.save()
        vm.save()
        assertEquals(1, dao.tasks.value.size)
    }

    @Test
    fun `quebra de linha no título vira espaço`() = runTest {
        val vm = viewModel(0L)
        vm.onTitleChange("a\nb")
        assertEquals("a b", vm.state.value.title)
    }
}
```

- [ ] **Step 7: Compilar e rodar os testes**

Run: `./gradlew testDebugUnitTest assembleDebug`
Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 8: Commit**

```bash
git add app/src/main/java/app/lembretes/ui app/src/test/java/app/lembretes/ui
git commit -m "feat: rotas e tela de criar e editar tarefa com seletor de data e hora"
```

---

### Task 9: Lista, navegação e `MainActivity`

**Files:**
- Create: `app/src/main/java/app/lembretes/ui/list/TaskListViewModel.kt`
- Create: `app/src/main/java/app/lembretes/ui/list/TaskListScreen.kt`
- Create: `app/src/main/java/app/lembretes/ui/LembretesNavHost.kt`
- Modify: `app/src/main/java/app/lembretes/ui/MainActivity.kt` (substituir o arquivo inteiro)

- [ ] **Step 1: ViewModel da lista**

**Arquivo:** `app/src/main/java/app/lembretes/ui/list/TaskListViewModel.kt`
```kotlin
package app.lembretes.ui.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.lembretes.data.Task
import app.lembretes.data.TaskRepository
import app.lembretes.util.sortCompleted
import app.lembretes.util.sortPending
import java.time.Clock
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class TaskListState(
    val loading: Boolean = true,
    val pending: List<Task> = emptyList(),
    val completed: List<Task> = emptyList(),
    val now: Long = 0L,
)

class TaskListViewModel(
    private val repository: TaskRepository,
    private val clock: Clock,
) : ViewModel() {
    /** "Agora" recalculado a cada minuto, para a tarefa ficar vermelha sem sair da tela. */
    private val ticker = flow {
        while (true) {
            emit(clock.millis())
            delay(60_000 - clock.millis() % 60_000 + 50)
        }
    }

    val state: StateFlow<TaskListState> =
        combine(repository.observeAll(), ticker) { all, now ->
            TaskListState(
                loading = false,
                pending = sortPending(all.filter { !it.done }),
                completed = sortCompleted(all.filter { it.done }),
                now = now,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TaskListState(now = clock.millis()))

    fun setDone(task: Task, done: Boolean) {
        viewModelScope.launch {
            if (done) repository.complete(task.id) else repository.reopen(task.id)
        }
    }
}
```

- [ ] **Step 2: Tela da lista**

**Arquivo:** `app/src/main/java/app/lembretes/ui/list/TaskListScreen.kt`
```kotlin
package app.lembretes.ui.list

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lembretes.R
import app.lembretes.data.Task
import app.lembretes.reminder.Notifications
import app.lembretes.reminder.canScheduleExactAlarms
import app.lembretes.util.Banner
import app.lembretes.util.bannerFor
import app.lembretes.util.formatDue
import app.lembretes.util.isOverdue
import java.time.ZoneId

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskListScreen(
    viewModel: TaskListViewModel,
    onOpenTask: (Long) -> Unit,
    onNewTask: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var notificationsEnabled by remember { mutableStateOf(Notifications.areEnabled(context)) }
    var exactAlarmsAllowed by remember { mutableStateOf(canScheduleExactAlarms(context)) }
    // Relê as permissões ao voltar para o app (o usuário pode tê-las mudado nas configurações).
    LifecycleResumeEffect(Unit) {
        notificationsEnabled = Notifications.areEnabled(context)
        exactAlarmsAllowed = canScheduleExactAlarms(context)
        onPauseOrDispose { }
    }
    val banner = bannerFor(state.pending, state.now, notificationsEnabled, exactAlarmsAllowed)
    var showCompleted by rememberSaveable { mutableStateOf(false) }
    val zone = ZoneId.systemDefault()

    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.app_name)) }) },
        floatingActionButton = {
            FloatingActionButton(onClick = onNewTask) {
                Icon(painterResource(R.drawable.ic_add), contentDescription = stringResource(R.string.new_task))
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(bottom = 88.dp),
        ) {
            if (banner != null) {
                item(key = "banner") { PermissionBanner(banner) }
            }
            if (!state.loading && state.pending.isEmpty() && state.completed.isEmpty()) {
                item(key = "empty") {
                    Text(
                        text = stringResource(R.string.empty_list),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(24.dp),
                    )
                }
            }
            items(state.pending, key = { "p${it.id}" }) { task ->
                TaskItem(
                    task = task,
                    now = state.now,
                    zone = zone,
                    onToggle = { viewModel.setDone(task, it) },
                    onClick = { onOpenTask(task.id) },
                )
            }
            if (state.completed.isNotEmpty()) {
                item(key = "completed-header") {
                    TextButton(
                        onClick = { showCompleted = !showCompleted },
                        modifier = Modifier.padding(horizontal = 8.dp),
                    ) {
                        val arrow = if (showCompleted) "▾ " else "▸ "
                        Text(arrow + stringResource(R.string.completed_header, state.completed.size))
                    }
                }
                if (showCompleted) {
                    items(state.completed, key = { "c${it.id}" }) { task ->
                        TaskItem(
                            task = task,
                            now = state.now,
                            zone = zone,
                            onToggle = { viewModel.setDone(task, it) },
                            onClick = { onOpenTask(task.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TaskItem(
    task: Task,
    now: Long,
    zone: ZoneId,
    onToggle: (Boolean) -> Unit,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = task.done,
            onCheckedChange = onToggle,
            modifier = Modifier.semantics { contentDescription = task.title },
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = task.title,
                style = MaterialTheme.typography.bodyLarge,
                textDecoration = if (task.done) TextDecoration.LineThrough else null,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val firstLine = task.notes.lineSequence().firstOrNull().orEmpty()
            if (firstLine.isNotBlank()) {
                Text(
                    text = firstLine,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val dueAt = task.dueAt
            if (dueAt != null) {
                Text(
                    text = formatDue(dueAt, now, zone),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isOverdue(task, now)) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun PermissionBanner(banner: Banner) {
    val context = LocalContext.current
    val (message, action) = when (banner) {
        Banner.NOTIFICATIONS -> R.string.banner_notifications to R.string.banner_notifications_action
        Banner.EXACT_ALARM -> R.string.banner_exact to R.string.banner_exact_action
    }
    Card(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(message),
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { openSettings(context, banner) }) {
                Text(stringResource(action))
            }
        }
    }
}

/** Abre a tela de configuração do aviso; se ela não existir no aparelho, abre os detalhes do app. */
private fun openSettings(context: Context, banner: Banner) {
    try {
        context.startActivity(settingsIntent(context, banner))
    } catch (_: ActivityNotFoundException) {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri()),
        )
    }
}

/** O aviso de alarme exato só aparece no Android 12+, onde essa tela de configuração existe. */
@SuppressLint("InlinedApi")
private fun settingsIntent(context: Context, banner: Banner): Intent = when (banner) {
    Banner.NOTIFICATIONS ->
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    Banner.EXACT_ALARM ->
        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, "package:${context.packageName}".toUri())
}
```

- [ ] **Step 3: Navegação**

**Arquivo:** `app/src/main/java/app/lembretes/ui/LembretesNavHost.kt`
```kotlin
package app.lembretes.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.lembretes.AppContainer
import app.lembretes.ui.edit.TaskEditScreen
import app.lembretes.ui.edit.TaskEditViewModel
import app.lembretes.ui.list.TaskListScreen
import app.lembretes.ui.list.TaskListViewModel
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Lista → edição. [requestedRoute] recebe rotas vindas do widget e da notificação
 * (ver Routes.fromIntent) e é zerado depois de navegar.
 */
@Composable
fun LembretesNavHost(container: AppContainer, requestedRoute: MutableStateFlow<String?>) {
    val navController = rememberNavController()
    val route by requestedRoute.collectAsStateWithLifecycle()

    NavHost(navController = navController, startDestination = Routes.LIST) {
        composable(Routes.LIST) {
            val viewModel: TaskListViewModel = viewModel(
                factory = viewModelFactory {
                    initializer { TaskListViewModel(container.repository, container.clock) }
                },
            )
            TaskListScreen(
                viewModel = viewModel,
                // Só navega a partir da lista: um segundo toque durante a transição é ignorado.
                onOpenTask = {
                    if (navController.currentDestination?.route == Routes.LIST) navController.navigate(Routes.edit(it))
                },
                onNewTask = {
                    if (navController.currentDestination?.route == Routes.LIST) {
                        navController.navigate(Routes.edit(Routes.NEW_TASK_ID))
                    }
                },
            )
        }
        composable(
            route = Routes.EDIT,
            arguments = listOf(navArgument(Routes.ARG_TASK_ID) { type = NavType.LongType }),
        ) { entry ->
            val taskId = entry.arguments?.getLong(Routes.ARG_TASK_ID) ?: Routes.NEW_TASK_ID
            val viewModel: TaskEditViewModel = viewModel(
                factory = viewModelFactory {
                    initializer {
                        TaskEditViewModel(container.repository, container.clock, taskId, createSavedStateHandle())
                    }
                },
            )
            // Volta para a lista; se ela já estiver no topo, não faz nada (evita esvaziar a pilha).
            TaskEditScreen(viewModel = viewModel, onClose = { navController.popBackStack(Routes.LIST, inclusive = false) })
        }
    }

    LaunchedEffect(route) {
        val target = route ?: return@LaunchedEffect
        navController.navigate(target) { popUpTo(Routes.LIST) }
        requestedRoute.value = null
    }
}
```

- [ ] **Step 4: MainActivity final**

**Arquivo:** `app/src/main/java/app/lembretes/ui/MainActivity.kt`
```kotlin
package app.lembretes.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.lembretes.AppIntents
import app.lembretes.LembretesApp
import app.lembretes.ui.theme.LembretesTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val requestedRoute = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as LembretesApp).container
        // Aberto pelo Recentes, o intent é o antigo (widget/notificação): não repete a navegação.
        val fromHistory = (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0
        if (savedInstanceState == null && !fromHistory) handleIntent(intent)
        // Rede de segurança: garante os alarmes agendados sempre que o app abre.
        if (savedInstanceState == null) container.appScope.launch { container.repository.rescheduleAll() }
        setContent {
            LembretesTheme {
                LembretesNavHost(container = container, requestedRoute = requestedRoute)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent) {
        requestedRoute.value = Routes.fromIntent(
            intent.action,
            intent.getLongExtra(AppIntents.EXTRA_TASK_ID, -1L),
        )
    }
}
```

- [ ] **Step 5: Compilar e rodar os testes**

Run: `./gradlew testDebugUnitTest assembleDebug`
Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 6: Commit**

```bash
git add app/src/main/java/app/lembretes/ui
git commit -m "feat: lista de tarefas, aviso de permissões e navegação"
```

---

### Task 10: GitHub Actions, README e ajustes na especificação

**Files:**
- Create: `.github/workflows/android.yml`
- Create: `README.md`
- Modify: `docs/superpowers/specs/2026-11-30-lembretes-widget-design.md`

- [ ] **Step 1: Workflow que testa e gera o APK**

**Arquivo:** `.github/workflows/android.yml`
```yaml
name: Android

on:
  push:
  pull_request:

permissions:
  contents: read

concurrency:
  group: ${{ github.workflow }}-${{ github.ref }}
  cancel-in-progress: true

jobs:
  build:
    runs-on: ubuntu-latest
    timeout-minutes: 30
    env:
      # Os testes têm nomes com acento; o compilador precisa de um locale UTF-8.
      LC_ALL: C.UTF-8
      LANG: C.UTF-8
    steps:
      - uses: actions/checkout@v7

      - uses: actions/setup-java@v6
        with:
          distribution: temurin
          java-version: 21

      - uses: gradle/actions/setup-gradle@v6

      - name: Testes e APK
        run: ./gradlew testDebugUnitTest assembleDebug

      - uses: actions/upload-artifact@v7
        with:
          name: lembretes-apk
          path: app/build/outputs/apk/debug/app-debug.apk
          if-no-files-found: error

      - uses: actions/upload-artifact@v7
        if: failure()
        with:
          name: relatorios-de-teste
          path: |
            app/build/reports/tests/
            app/build/test-results/
```

O SDK do Android já vem instalado no runner. A plataforma 37.1, se faltar, é baixada pelo próprio AGP.

- [ ] **Step 2: README**

**Arquivo:** `README.md`
````markdown
# Lembretes

App Android de tarefas com lembrete e widget na tela inicial.

- Crie tarefas com título, nota e, se quiser, data e hora de lembrete.
- No horário marcado chega uma notificação com o botão **Concluir**.
- O widget **Tarefas** mostra o que está pendente e deixa concluir sem abrir o app.

Funciona no Android 8.0 ou mais novo.

## Instalar no celular

1. No GitHub, abra a aba **Actions** do repositório e entre na execução mais recente do workflow **Android** que terminou com sucesso (é preciso estar logado no GitHub para baixar).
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
````

- [ ] **Step 3: Ajustar a especificação ao que foi verificado**

Em `docs/superpowers/specs/2026-11-30-lembretes-widget-design.md`:

1. Na seção 3, troque a linha
   `` - `minSdk` 26 (Android 8.0). `compileSdk` e `targetSdk` 36. ``
   por
   `` - `minSdk` 26 (Android 8.0). `targetSdk` 36. `compileSdk` 37.1, exigido pelas bibliotecas atuais do Compose. ``
2. Na seção 3, troque a linha
   `` - Textos da interface em português do Brasil, em `strings.xml`. ``
   por
   `` - Textos da interface em português do Brasil, em `strings.xml`. Exceção: os rótulos de data ("Hoje", "Amanhã", "Ontem") ficam na função pura de formatação, para ela ser testável na JVM. ``
3. Na seção 12, troque `1. JDK 17 (Temurin);` por `1. JDK 21 (Temurin);`.

- [ ] **Step 4: Rodar tudo de novo**

Run: `./gradlew clean testDebugUnitTest assembleDebug`
Expected: `BUILD SUCCESSFUL`, com 55 testes passando.

- [ ] **Step 5: Commit**

```bash
git add .github README.md docs/superpowers/specs/2026-11-30-lembretes-widget-design.md
git commit -m "ci: workflow que testa e gera o APK; README em português"
```

---

### Task 11: Verificação final e envio

- [ ] **Step 1: Cobertura da especificação**

Confira, item a item, a especificação contra o código:

| Seção | Onde |
|---|---|
| 4 Modelo e ordenação | `data/Task.kt`, `util/TaskRules.kt` |
| 5.1 Repositório | `data/TaskRepository.kt` + `TaskRepositoryTest` |
| 5.2 Agendamento | `reminder/AlarmReminderScheduler.kt` |
| 5.3 Disparo | `reminder/ReminderReceiver.kt`, `TaskRepository.onReminderFired` |
| 5.4 Eventos do sistema | `reminder/SystemEventsReceiver.kt`, manifesto, `MainActivity.onCreate` |
| 6.1 Lista e aviso | `ui/list/*`, `util/PermissionBanner.kt` |
| 6.2 Edição e permissão | `ui/edit/*` |
| 7 Notificação | `reminder/Notifications.kt` |
| 8 Widget | `widget/*`, `res/xml/tasks_widget_info.xml` |
| 9 Permissões | manifesto |
| 11 Testes | `app/src/test` |
| 12 Build | `.github/workflows/android.yml`, `README.md` |

- [ ] **Step 2: Build limpo**

Run: `./gradlew clean testDebugUnitTest assembleDebug`
Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 3: Enviar**

```bash
git push -u origin main
```

- [ ] **Step 4: Conferir o GitHub Actions**

Abra a aba **Actions** do repositório e confira que o workflow **Android** terminou com sucesso e publicou o artefato **lembretes-apk**.
