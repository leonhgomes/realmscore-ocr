# CLAUDE.md: guia do projeto para o Claude Code

Este arquivo é carregado em toda sessão. Mantenha-o curto.

## Idioma

- **Responda sempre em português do Brasil**, inclusive em planos, resumos e pull requests.
- Identificadores no código ficam em inglês.
- A documentação interna e parte dos comentários do autor original estão em alemão. Explique em
  português quando for relevante e não traduza esses arquivos sem que alguém peça.

## O que é o projeto

**RealmLens**: app Android que pontua mãos do jogo de cartas *Fantasy Realms*. É um fork do
[RealmScore](https://github.com/BastianSetter/realmscore), de Bastian Setter.

Objetivo do fork: fotografar a mão no fim da rodada, reconhecer as cartas no próprio celular, deixar
o jogador conferir a lista e mostrar os pontos de cada carta e o total.

Decisões já tomadas:

- OCR no aparelho com Google ML Kit, sem internet. A API do Claude é só plano B.
- A variante usada é **`playDebug`**.
- Jogo base em português (edição brasileira) e expansão Cursed Hoard em inglês, com a tradução
  colada por cima das cartas.
- Os nomes em português vêm das cartas físicas do Leonardo. **Não invente nem traduza nomes de
  cartas**; se faltar um, pergunte.
- O `applicationId` é `io.github.leonhgomes.realmlens` e **não muda mais**. Os pacotes Kotlin continuam
  `de.morzo.realmscore`. Versão própria a partir da 1.0.0; a cada release, aumente `versionCode`.
- O app só pede a câmera. As permissões de Bluetooth (partidas escondidas) e de internet (métricas do
  ML Kit) ficam fora do `AndroidManifest.xml` de propósito.
- Cada carta tem um `key` único. Os nomes em cada idioma apontam para esse `key`.

## Onde ficam as partes principais

Código em `app/src/main/java/de/morzo/realmscore/`, salvo indicação:

| Parte | Onde |
|---|---|
| Motor de pontuação (Kotlin puro, sem Android) | `domain/scoring/`, entrada em `ScoringEngine.kt` |
| Regras das cartas | `domain/scoring/rules/` (`BaseGameRules.kt`, `ExpansionRules.kt`) |
| OCR comum e comparação de nomes | `data/ocr/` (`CardNameMatcher.kt`, `StringDistance.kt`; itens amaldiçoados em `CursedItemFinder.kt`) |
| Scanner ML Kit (o que usamos) | `app/src/play/java/de/morzo/realmscore/data/ocr/MlKitCardScanner.kt` |
| Scanner Tesseract (não usamos) | `app/src/fdroid/java/de/morzo/realmscore/data/ocr/` |
| Dados das cartas | `app/src/main/assets/cards/*.json`, lidos por `data/cards/CardLookup.kt` |
| Telas de câmera e de teste do scanner | `ui/scan/` |
| Captura e correção da mão | `ui/game/RoundCaptureScreen.kt`, `ui/handentry/` |
| Mesa da rodada (tela inicial: jogadores, descarte e placar) | `ui/table/` |
| Sandbox de uma mão (escondido; a mesa reaproveita partes dele) | `ui/sandbox/` |
| Modo só mesa | `SANDBOX_ONLY` em `ui/nav/AppMode.kt`: esconde o Sandbox de uma mão, partidas, histórico, estatísticas e onboarding; `false` traz tudo de volta |
| Comparar mãos e favoritos | `HIDE_COMPARE_AND_FAVORITES` no mesmo `AppMode.kt`: esconde os dois do Sandbox; `false` traz de volta |
| Banco de dados (Room) | `data/db/`, esquemas em `app/schemas/` |
| Injeção de dependências (manual, sem Hilt) | `di/AppContainer.kt` |
| Textos da interface | `app/src/main/res/values/` (alemão, padrão), `values-en/` e `values-pt/`; todo texto novo entra nos três |
| Testes unitários | `app/src/test/` |

`domain/` não deve depender do Android. As exceções existentes são `domain/stats/random/Providers.kt` e
`domain/usecase/settings/ResetUseCase.kt`.

## Compilar e testar (Windows)

Rode na raiz do projeto. A forma `./gradlew.bat` funciona no PowerShell e no Git Bash; no Prompt de
Comando, use `gradlew.bat`.

```powershell
# Testes unitários: rode depois de qualquer mudança de lógica
./gradlew.bat :app:testPlayDebugUnitTest --console=plain

# Uma classe de teste só
./gradlew.bat :app:testPlayDebugUnitTest --tests "*ExpansionScoringTest" --console=plain

# Só compilar o Kotlin: a checagem mais rápida
./gradlew.bat :app:compilePlayDebugKotlin --console=plain

# APK de debug: valida recursos, KSP/Room e empacotamento
./gradlew.bat :app:assemblePlayDebug --console=plain
```

- Use sempre o nome com a variante. `assembleDebug` compila as duas (`play` e `fdroid`), e tarefas
  como `compileDebugKotlin`, citadas em documentos antigos, não existem mais.
- O Gradle usa o Java 21 embutido no Android Studio. Se aparecer erro de `JAVA_HOME`, aponte a
  variável de ambiente do Windows para a pasta `jbr` do Android Studio (normalmente
  `C:\Program Files\Android\Android Studio\jbr`) e abra um terminal novo. Não grave esse caminho no
  repositório.
- APK para publicar: `./gradlew.bat :app:assemblePlayRelease`, que é minificado e só sai assinado se
  houver `keystore.properties` na raiz (ignorado pelo Git). A chave e as senhas ficam só no computador
  do Leonardo: nunca as versione, mostre ou copie. Textos ou classes buscados por nome precisam de
  regra em `res/raw/keep.xml` ou `proguard-rules.pro`.
- Para encurtar a saída no PowerShell, acrescente `2>&1 | Select-Object -Last 80`.

## Testar no celular

O Leonardo roda o app pelo botão Run do Android Studio, com `playDebug` em **Build Variants** e o
celular no cabo. O emulador não serve para testar a câmera. Compilar não prova que a tela funciona:
ao terminar uma mudança visível, diga o que ele deve conferir no celular.

O texto bruto do OCR aparece em Options (engrenagem no alto da tela) > Debug > **Scanner-Test**, que só existe em builds de
debug.

## Versões e problemas conhecidos

- Kotlin 2.2.10, AGP 9.2.1, Gradle 9.4.1, KSP 2.2.10-2.0.2, Room 2.7.2, Compose BOM 2026.02.01,
  minSdk 29. A fonte da verdade é `gradle/libs.versions.toml` e `app/build.gradle.kts`.
- **AGP 9 + KSP:** `android.disallowKotlinSourceSets=false` em `gradle.properties` é necessário
  enquanto o KSP não for compatível com o AGP 9. O aviso na compilação é esperado.
- **Ícones:** `Icons.Default.*` depende de `androidx-compose-material-icons-extended`, já declarado.
  Use `Icons.AutoMirrored.Filled.List`, porque `Icons.Filled.List` está obsoleto.
- **Banco de dados:** toda mudança de esquema precisa de uma `Migration` em
  `data/db/migration/Migrations.kt`, registrada no `AppContainer`. Sem ela, o Room apaga todos os
  dados do usuário. Hoje falta a migração 8 para 9.
- **Variante `fdroid`:** não pode conter bibliotecas do Google. Ao mexer em dependências, mantenha o
  ML Kit só em `playImplementation`. Este comando não deve devolver nada:
  `./gradlew.bat :app:dependencies --configuration fdroidDebugRuntimeClasspath | Select-String -Pattern "(gms|firebase|mlkit|google-services)"`

## Documentação do autor original (em alemão)

- `docs/`: arquitetura, modelo de dados, telas e motor de pontuação. É a melhor referência, mas
  descreve a versão 1.1.0; câmera, sincronização e expansão vieram depois. Em caso de conflito, vale
  o código.
- `specs/`: especificações por fase, começando por `00-vision.md`. São registro histórico; não edite.
- `HANDOFF*.md` e `PLAN-*.md`: anotações de fases passadas. O `HANDOFF.md` está quase todo
  desatualizado.

## Regras de trabalho

- Faça uma mudança pequena por vez, com teste unitário junto quando houver lógica.
- Não versione `.claude/settings.local.json`: ele guarda permissões e caminhos de um computador só.
- Licença GPL-3.0-or-later: mantenha o `LICENSE`, os créditos ao autor original e o aviso de app não
  oficial do `README.md`.
