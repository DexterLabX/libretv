# Design: Fase 6 — CI

## Estado actual (verificado)

- `build.yml`: push/PR para main, `contents: read`, checkout@v4.2.2,
  setup-java@v4.7.0 (temurin 17), setup-gradle@v4.2.2
  (`cache-read-only: false`), `assembleDebug`, `test`, `lintDebug`,
  uploads em failure + APK debug. Sem concurrency, sem i18n.
- `release.yml`: tags `v*`, `contents: write`; checkout
  (`fetch-depth: 0`), JDK 17, Gradle com cache, "Check signing
  secrets" (4 secrets, `::error::` + exit 1 se falta algum),
  "Reconstruct the keystore", `assembleRelease`, apksigner verify,
  "Prepare release files and notes" (`VERSION=${ref#v}`, cp para
  `LibreTV-<VERSION>.apk`, awk extrai `## <VERSION>` do CHANGELOG
  para `release-notes.md`, falha se vazio), publish via
  `softprops/action-gh-release@v2.2.2` com `files: LibreTV-*.apk`.
- `gradle.properties`: 6 linhas, sem configuration-cache.
  `app/build.gradle.kts:19` → `versionName = "0.1.0"`.
- `tools/i18n_coverage.py` hoje: exit 1 — 0 missing, 0 mismatches,
  **4 orphans**: `Backups include your playlist logins — keep the
  file private.` (curta, pt-PT:331; o código usa a longa, :340 —
  Fase 4), `Choose an M3U file first.` e `Code` (pt-PT:472-473, do
  PhonePanel removido na Fase 1; grep em `app/src` confirma 0 usos),
  e `Enter an address starting with http:// or https://` (:474) que
  **é usada** em `AddPlaylistScreen.kt:207` mas sem `t()` — o script
  só colhe literais dentro de `t()`/`tf()`, por isso a classifica de
  órfã. Os outros 3 ramos de `validate()` usam `t()`.

## Decisões

### 1. build.yml

- `concurrency` ao nível do workflow (não do job), para corridas de
  PR/push da mesma ref se cancelarem:
  ```yaml
  concurrency:
    group: ${{ github.workflow }}-${{ github.ref }}
    cancel-in-progress: true
  ```
- Passo i18n logo após o checkout (antes do JDK/Gradle — segundos,
  falha rápido):
  ```yaml
  - name: Check i18n coverage
    run: python3 tools/i18n_coverage.py
  ```
  Sem `|| true`: é um gate real, e a Fase 6 deixa-o a exit 0.

### 2. release.yml — ordem final dos passos

1. checkout (fetch-depth: 0 — mantém-se), JDK, Gradle cache
2. **Check tag matches versionName** (novo, antes dos secrets —
   falha barata e óbvia):
   ```bash
   set -eu
   TAG="${{ github.ref_name }}"
   VERSION="${TAG#v}"
   APP_VERSION="$(sed -n 's/.*versionName[[:space:]]*=[[:space:]]*"\([^"]*\)".*/\1/p' app/build.gradle.kts | head -n 1)"
   if [ -z "$APP_VERSION" ]; then echo "::error::..."; exit 1; fi
   if [ "$VERSION" != "$APP_VERSION" ]; then
     echo "::error::Tag $TAG does not match versionName $APP_VERSION ..."
     exit 1
   fi
   ```
3. Check signing secrets (intocado)
4. Reconstruct the keystore (intocado)
5. **Run unit tests** (novo): `./gradlew test`
6. **Lint** (novo): `./gradlew lintDebug`
7. Build release APK (`assembleRelease`)
8. Verify signed (intocado)
9. Prepare release files and notes (intocado, com um passo extra):
   depois do `cp`, gerar o checksum:
   ```bash
   (cd . && sha256sum "LibreTV-${VERSION}.apk" > "LibreTV-${VERSION}.apk.sha256")
   echo "SHA-256: $(cut -d' ' -f1 "LibreTV-${VERSION}.apk.sha256")" >> release-notes.md
   ```
   `sha256sum` escreve `<hash>  <filename>` (dois espaços = modo
   texto), verificável com `sha256sum -c LibreTV-<ver>.apk.sha256`.
   A linha no corpo (D19) fica por baixo das notas do CHANGELOG.
10. Publish: `files:` passa a duas linhas —
    ```
    LibreTV-*.apk
    LibreTV-*.apk.sha256
    ```
    (o glob `LibreTV-*.apk` **não** apanha `.apk.sha256`.)

### 3. Dependabot

```yaml
version: 2
updates:
  - package-ecosystem: gradle
    directory: /
    schedule:
      interval: weekly
  - package-ecosystem: github-actions
    directory: /
    schedule:
      interval: weekly
```
Sem grupos (D20), sem `open-pull-requests-limit` (Ficheiro sem
limites — o default são 5 PRs abertos por ecossistema, chega).

### 4. i18n

- `AddPlaylistScreen.kt:207`: `"Enter an address starting with
  http:// or https://"` → `t("Enter an address starting with
  http:// or https://")`. A chave já está traduzida em pt-PT:474 —
  deixa de ser órfã e passa a ser usada.
- Apagar do `pt-PT.json` as 3 órfãs verdadeiras (linhas 331, 472,
  473). Verificação: grep em `app/src` + `core/src` = 0 usos em
  código; `tools/i18n_coverage.py` deve sair 0 depois.
- O teste JVM que compara locales (`I18nFilesTest`) continua verde
  porque `./gradlew test` o corre (Fase 6 passo 2 do release também
  o apanharia).

### 5. Configuration cache (tentativa com rede de segurança)

Adicionar `org.gradle.configuration-cache=true` ao
`gradle.properties` e correr localmente, **na mesma sessão**:
`./gradlew test` (duas vezes — a 2.ª usa a cache guardada) e
`./gradlew assembleDebug`. Se qualquer um falhar por incompatibilidade
(tasks não-cacheable, `runBlocking`/inputs de ficheiro por resolver),
reverter a linha, registar o erro no commit/sumário, e seguir sem a
flag. Nota: com a flag activa, um checkout limpo na CI guarda a
configuration cache no `setup-gradle` — comportamento normal.

## Verificação

- `python3 tools/i18n_coverage.py` → exit 0 localmente.
- `./gradlew test` verde localmente (com ou sem configuration-cache,
  conforme o resultado do ponto 5).
- `git diff` dos workflows revisto à mão (não há CI local para
  validar YAML além de `python3 -c yaml.safe_load` — PyYAML pode não
  estar instalado; fallback: leitura atenta + `openspec validate`).
- Push e, se a corrida do build.yml disparar, confirmar verde via
  `gh run watch` (só CI normal — nenhum teste instrumentado).
