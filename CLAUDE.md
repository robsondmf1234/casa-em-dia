# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Projeto

Casa em Dia é um app Android para controlar o estoque da casa (alimentos, limpeza, cuidados pessoais), datas de validade e uma lista de compras. Os dados de cada usuário ficam no **Cloud Firestore** (fonte da verdade) e são espelhados no Room local para uso offline. O login é com Google, via Credential Manager + **Firebase Auth** (projeto Firebase `casa-em-dia-72501`). Tem um único módulo (`:app`) e usa Kotlin, Jetpack Compose + Material 3, Room, Firebase (Auth + Firestore), Koin e Coroutines/Flow. Requisitos: JDK 17, compileSdk/targetSdk 35, minSdk 26. As versões das dependências ficam em `gradle/libs.versions.toml`.

O idioma da interface é português do Brasil. Tanto `res/values/strings.xml` quanto `res/values-pt-rBR/strings.xml` têm os textos em português, então toda string nova precisa ser adicionada **nos dois** arquivos. Nunca coloque texto visível ao usuário direto nos composables.

## Antes de implementar

Se houver qualquer dúvida sobre o que implementar (escopo, comportamento, textos, opções de menu, onde algo deve aparecer etc.), **pergunte ao usuário antes de começar**, em vez de presumir. Só siga com uma escolha própria quando não houver ambiguidade real.

## Comandos

```bash
./gradlew assembleDebug                 # gera o APK de debug
./gradlew installDebug                  # instala em dispositivo/emulador
./gradlew testDebugUnitTest             # todos os testes unitários
./gradlew testDebugUnitTest --tests "br.com.casaemdia.ui.viewmodel.HomeViewModelTest"            # uma classe
./gradlew testDebugUnitTest --tests "br.com.casaemdia.ui.viewmodel.HomeViewModelTest.updatesWhenInventoryChanges"  # um teste
```

O build precisa de `app/google-services.json` (baixado do console do Firebase; está no `.gitignore` e nunca deve ser commitado). O plugin `com.google.gms.google-services` gera dele o recurso `R.string.default_web_client_id`, usado no login com Google. A impressão SHA-1/SHA-256 da chave de assinatura precisa estar cadastrada no app Android do Firebase, senão o arquivo vem sem os clientes OAuth e o login falha. No CI (`.github/workflows/android-ci.yml`), a Action copia o `app/google-services.ci.json` (fictício, commitado) para `app/google-services.json` antes do build; o login não funciona nesse APK, mas o build e os testes passam.

Todos os testes rodam na JVM (JUnit 4, MockK, kotlinx-coroutines-test), inclusive os que precisam de Android: esses usam **Robolectric** (`@RunWith(AndroidJUnit4::class)`). Não há testes instrumentados nem ferramenta de lint/formatação configurada.

## Arquitetura

MVVM com camadas de Clean Architecture em `app/src/main/java/br/com/casaemdia`:

- **`domain/`** é Kotlin puro, sem imports de Android. Contém:
  - `model/`: os modelos de domínio.
  - `repository/`: as interfaces `InventoryRepository` e `ShoppingRepository` (`Repositories.kt`), `AuthRepository` (expõe `authState: StateFlow<AuthState>`) + `GoogleCredentialProvider`, que devolve um `GoogleCredential` com o ID token (`AuthRepository.kt`), e `SettingsRepository` (preferências do app, como o `ThemeMode`). Os ids de `InventoryItem`/`ShoppingItem` são `String` (id do documento no Firestore); id vazio = item ainda não salvo. `InventoryItem.createdAt` (epoch millis) ordena "Últimos itens adicionados".
  - `usecase/`: as regras de negócio. A maioria são funções de extensão de nível superior, como `expirationStatus`, `nearingExpiration`, `lowStock`, `suggestShoppingItems`, `filterInventory` e `parseQuantity`. As operações que usam repositórios são pequenas classes com `operator fun invoke`: `AddSuggestionToShoppingList` e `SetItemPurchased`. Esta última recebe o id do item, relê o estado atual na cópia local e calcula quanto somar ao estoque vinculado (ao desmarcar, nunca deixa o estoque negativo); `ShoppingRepository.setPurchased` grava a marcação e o ajuste juntos, num lote do Firestore com `FieldValue.increment`, que funciona offline. Chamá-la de novo com o mesmo valor não faz nada, o que evita reabastecer em dobro com toque duplo ou estado desatualizado da tela. Coloque lógica de negócio nova aqui, não nos ViewModels.
- **`data/`** contém:
  - `remote/`: o acesso ao Firestore. `FirestoreDataSource` grava em `users/{uid}/inventory` e `users/{uid}/shopping` **sem esperar o servidor** (o Task só completa online; falhas vão para o log) e expõe listeners das coleções. `FirestoreSync` (iniciado no `CasaEmDiaApp`) segue o `authState`: com usuário logado, substitui as tabelas do Room a cada snapshot; sem usuário, apaga a cópia local. O fluxo é só Firestore → Room; o Room nunca envia nada. `FirestoreMappers.kt` converte documentos ↔ entidades.
  - `local/`: as entidades, os DAOs e o `AppDatabase` do Room (em `Daos.kt`). O Room é só a cópia local do Firestore: os DAOs não têm escrita item a item, apenas `insertAll`/`deleteAll` usados pela sincronização. As entidades guardam enums como o nome em `String` e datas como epoch day. Ao ler um nome desconhecido, os mapeadores `toDomain()`/`toEntity()` em `Entities.kt` usam um valor padrão do enum.
  - `repository/`: as implementações das interfaces de domínio. `RepositoryImpls.kt` (estoque e compras: leem do Room e gravam pelo `FirestoreDataSource`), `AuthRepositoryImpl` (troca o ID token do Google por uma sessão do `FirebaseAuth`, que fica salva no aparelho; o estado inicial vem de `currentUser`) `CredentialManagerGoogleProvider`, que é a única classe que conhece `Context`/Credential Manager, e `SettingsRepositoryImpl`, que guarda as preferências em `SharedPreferences`.
- **`di/AppModule.kt`** é o único módulo Koin. Ele liga o banco, os DAOs, os repositórios, os casos de uso, o `java.time.Clock` e todos os ViewModels. Registre aqui qualquer ViewModel ou caso de uso novo. Os ViewModels que recebem um id de item o recebem via `parametersOf` do Koin. O `EditItemViewModel` converte `Routes.NEW_ITEM_ID` (`"new"`) em `null`, que significa "item novo". O `GoogleCredentialProvider` é uma `factory` que recebe o `Context` da Activity via `parametersOf` (a `LoginScreen` o obtém com `koinInject`).
- **`ui/`** tem um pacote por tela (`home`, `inventory`, `details`, `edit`, `shopping`, `login`) com o composable `*Screen.kt`. `ui/settings/SettingsMenu.kt` é o menu da engrenagem da Home (Tema, Sobre o app e Sair). Todos os ViewModels (e seus `*UiState`) ficam juntos em `ui/viewmodel/`. Os componentes compartilhados ficam em `ui/components/` e o tema em `ui/theme/`.
  - `ui/navigation/CasaEmDiaNavHost.kt` define as `Routes` e envolve os três destinos da barra inferior em `TabScaffold`. Detalhes e Edição são rotas de tela cheia. `Routes.NEW_ITEM_ID = "new"` abre a Edição no modo "criar" (os argumentos de id são `NavType.StringType`). O Estoque aceita `inventory?filterLowStock=true`. O `startDestination` é `LOGIN` quando não há sessão e `HOME` quando há (o `MainActivity` passa o `authState` do `AuthViewModel`). Se a sessão acabar (ex.: "Sair" no menu da engrenagem), o NavHost volta para `LOGIN` limpando a pilha. Fechar a escolha de conta lança `SignInCancelledException`, que não é mostrada como erro. O `TabScaffold` recebe as ações da barra superior pelo slot `actions`.
  - **Splash:** o `MainActivity` chama `installSplashScreen()` (core-splashscreen) com o tema `Theme.CasaEmDia.Starting`, que mostra só o fundo (`@color/splash_background`, com variante em `values-night`). Em seguida, só na abertura do zero, `ui/splash/IntroSplash.kt` traça o contorno da casa como uma caneta enquanto escreve o nome em Pacifico (`res/font/pacifico.ttf`, licença em `licenses/`), ~2 s; o `NavHost` só é montado quando a escrita termina, para não disputar quadros. A animação lê o progresso na fase de desenho (lambdas), sem recompor a cada quadro. No Android 12+, o `MainActivity` grava o `ThemeMode` com `UiModeManager.setApplicationNightMode` para a próxima splash já abrir no tema do app.
  - **Tema:** o `MainActivity` lê o `SettingsViewModel` e resolve `ThemeMode` (`LIGHT`, `DARK` ou `SYSTEM`) para o `darkTheme` do `CasaEmDiaTheme`, e também ajusta os ícones das barras do sistema com `enableEdgeToEdge`. Previews não usam Koin: passe a versão sem estado (`SettingsMenu`) em vez de `SettingsMenuButton`.

### Convenções a manter

- Cada ViewModel expõe um único `StateFlow<XUiState>`, criado com `stateIn(viewModelScope, WhileSubscribed(5_000), initial)`. As telas o coletam com `collectAsStateWithLifecycle`. O UiState tem as flags `isLoading`/`hasError`. Para tentar de novo, o ViewModel incrementa um gatilho `MutableStateFlow`, que passa por `flatMapLatest` até o flow do repositório.
- A data de "hoje" sempre vem do `Clock` injetado (`LocalDate.now(clock)`), nunca de `LocalDate.now()`, para que os testes possam fixar a data.
- **Schema do Room:** o `AppDatabase` está na versão 3, e o KSP exporta o schema para `app/schemas/`. A `MIGRATION_1_2` só cria índices; a `MIGRATION_2_3` recria as tabelas vazias (ids passaram a ser texto; os dados vêm de novo do Firestore), usando o SQL de `Migration3Sql.kt`, copiado do `3.json`. Alterar uma entidade exige subir a versão, adicionar uma migration, registrá-la em `AppModule.kt` com `addMigrations` e commitar o JSON de schema gerado. Um campo novo também precisa entrar em `FirestoreMappers.kt`.
- Gravações vão sempre para o Firestore, nunca direto no Room. Operações que mexem em mais de um documento devem ser um único lote (`WriteBatch`) e reler o estado atual no repositório em vez de confiar no objeto vindo da tela. Não use transações do Firestore: elas falham offline.
- **Regras de segurança:** ficam versionadas em `firestore.rules` (cada usuário só acessa `users/{uid}`). Ao mudá-las, publique no console do Firebase (Firestore Database → Regras).

## Testes

`app/src/test/java/br/com/casaemdia/testing/Fakes.kt` reúne os utilitários de teste compartilhados:

- `FakeInventoryRepository`/`FakeShoppingRepository`, que guardam os dados em memória
- o builder `inventoryItem(...)`
- `TODAY` (2025-01-10) e `FIXED_CLOCK`
- `FakeAuthRepository` e `FakeSettingsRepository`
- `MainDispatcherRule`, que substitui o `Dispatchers.Main`

Testes com Robolectric (`app/src/test/resources/robolectric.properties` usa um `Application` simples e SDK 35, para não subir o Koin nem o Firebase do `CasaEmDiaApp`):

- **Room:** `DaoTest` usa um banco real em memória; `MigrationTest` usa o `MigrationTestHelper` contra os schemas de `app/schemas/`, expostos como assets **só da variante debug** (no Robolectric os assets vêm do app). Toda migration nova ganha um teste aqui.
- **Integração com o Firebase:** os testes do pacote `integration` rodam contra o Firebase Emulator Suite (Auth em 9099, Firestore em 8080, regras de `firestore.rules`, configurado em `firebase.json`, projeto `demo-casa-em-dia`). Ficam **fora** do `./gradlew test`; só rodam com `-PfirebaseEmulator=true`, o que o job `integration` da Action faz dentro de `firebase emulators:exec`. Não há Firebase CLI no Mac de desenvolvimento: esses testes rodam só no GitHub. Cada `EmulatorClient` é um `FirebaseApp` separado (um usuário); use `awaitResult()`/`idleUntil {}` para esperar, porque no Robolectric os callbacks do Firebase chegam pela fila principal.
- **Telas em Compose:** `createComposeRule()` (precisa do `ui-test-manifest` em `debugImplementation`). Teste a versão sem estado da tela (`SettingsMenu`, `LoginContent`) ou passe o ViewModel real montado com os fakes (`ShoppingScreen(viewModel = …)`), nunca via Koin. Busque os textos com `context.getString(R.string.…)`, não com o texto fixo. Para animações e esperas, use `compose.mainClock` (`autoAdvance = false` + `advanceTimeBy`).

Os testes de ViewModel seguem um padrão comum. Aplique `@get:Rule val mainDispatcherRule = MainDispatcherRule()` e crie o VM com os fakes e o `FIXED_CLOCK`. Depois comece a coletar `uiState` em `backgroundScope.launch(UnconfinedTestDispatcher(testScheduler))`, porque sem isso o `WhileSubscribed` não emite nada.
